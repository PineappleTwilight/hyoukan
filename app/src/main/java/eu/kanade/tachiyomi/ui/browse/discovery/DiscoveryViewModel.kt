package eu.kanade.tachiyomi.ui.browse.discovery

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.data.track.DiscoveryFilter
import eu.kanade.tachiyomi.data.track.DiscoveryFilterOption
import eu.kanade.tachiyomi.data.track.DiscoveryFilterPreset
import eu.kanade.tachiyomi.data.track.DiscoveryFilterPresetCodec
import eu.kanade.tachiyomi.data.track.DiscoveryFilterSelection
import eu.kanade.tachiyomi.data.track.DiscoveryPage
import eu.kanade.tachiyomi.data.track.DiscoveryRequest
import eu.kanade.tachiyomi.data.track.DiscoverySection
import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.data.track.TrackerDiscovery
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import logcat.LogPriority
import mihon.core.viewmodel.StateViewModel
import mihon.domain.extension.model.ContentWarning
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.feature.model.AppFeature
import tachiyomi.domain.feature.service.AppFeaturePreferences
import tachiyomi.domain.source.model.legacyLang
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.domain.track.interactor.GetTracks
import tachiyomi.source.local.isLocal

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class DiscoveryViewModel(
    private val trackerManager: TrackerManager,
    private val sourceManager: SourceManager,
    private val sourcePreferences: SourcePreferences,
    private val getTracks: GetTracks,
    private val appFeaturePreferences: AppFeaturePreferences,
) : StateViewModel<DiscoveryViewModel.State>(State()) {

    /**
     * One paged list: the catalogue in the chosen order, or the search results.
     *
     * [entries] is persistent so appending a page shares the list already loaded instead of
     * copying it: an endless browse must not allocate a second whole list per page, which is
     * exactly the transient spike that could run out of memory late in a long session.
     */
    @Immutable
    data class PagedEntries(
        val entries: PersistentList<TrackSearch> = persistentListOf(),
        val nextPage: Int = 1,
        val hasNextPage: Boolean = true,
        val loading: Boolean = false,
        val error: Boolean = false,
    )

    @Immutable
    data class State(
        val trackers: List<Tracker> = emptyList(),
        val selectedTrackerId: Long? = null,
        val query: String = "",
        /** The section (ordering) the catalogue list is showing; one of the tracker's sections. */
        val sortKey: String? = null,
        val list: PagedEntries = PagedEntries(),
        val search: PagedEntries? = null,
        val selectedEntry: TrackSearch? = null,
        /** Remote ids of the library entries tracked with [selectedTrackerId]; the marker set. */
        val trackedRemoteIds: Set<Long> = emptySet(),
        /**
         * Whether entries already in the library are hidden from the lists. A local filter: it
         * changes what is drawn, never what is requested. Off (show) by default.
         */
        val hideInLibrary: Boolean = false,
        /** Filter key -> its included and excluded values. */
        val filters: Map<String, DiscoveryFilterSelection> = emptyMap(),
        val filtersOpen: Boolean = false,
        /** Filter key -> the values its sheet lists, loaded when the sheet opens. */
        val filterOptions: Map<String, List<DiscoveryFilterOption>> = emptyMap(),
        /**
         * Filter key -> value -> label. Labels survive the option list that produced them, so an
         * active value is still shown by name after a search replaces its options.
         */
        val filterLabels: Map<String, Map<String, String>> = emptyMap(),
        /** The selected tracker's saved filter presets, in the order they were saved. */
        val presets: List<DiscoveryFilterPreset> = emptyList(),
    )

    /** Answers for a trackers selection or a search older than the latest are dropped. */
    private var trackerToken = 0L
    private var searchToken = 0L

    private val searchQueries = MutableStateFlow("")

    /** Filter key and query the filter sheet is searching for, debounced like the main search. */
    private val filterSearches = MutableStateFlow<Pair<String, String>?>(null)

    /** The tracker whose library tracks the marker set follows; null until one is opened. */
    private val trackedTrackerId = MutableStateFlow<Long?>(null)

    /**
     * Drawers whose children are being fetched, so a double tap cannot request twice. A state
     * flow because the fetch removes its key from the IO thread while taps add from the main one.
     */
    private val loadingFilterChildren = MutableStateFlow<Set<Pair<String, String>>>(emptySet())

    /**
     * Keys already shown in each list. Kept beside the list so appending a page is O(page):
     * scanning the whole loaded list for duplicates on every page would make a long browse
     * quadratic in time and allocate a set of every entry each time.
     */
    private val catalogueSeen = HashSet<Pair<Long, Long>>()
    private val searchSeen = HashSet<Pair<Long, Long>>()

    init {
        val offered = offeredTrackers()
        val saved = sourcePreferences.discoveryTrackerId().get().takeIf { it >= 0 }
        val selected = DiscoveryPolicy.selectedAfterChange(offered, saved, Tracker::id)
        mutableState.update { it.copy(trackers = offered, selectedTrackerId = selected?.id) }
        selected?.let(::openTracker)
        observeSearch()
        observeFilterSearches()
        observeTrackedEntries()
    }

    private fun offeredTrackers(): List<Tracker> = DiscoveryPolicy.offeredTrackers(
        all = trackerManager.trackers,
        isLoggedIn = { it.isLoggedIn },
        sectionCount = { (it as? TrackerDiscovery)?.discoverySections?.size ?: 0 },
    )

    private fun selectedTracker(): Tracker? =
        mutableState.value.trackers.firstOrNull { it.id == mutableState.value.selectedTrackerId }

    private fun openTracker(tracker: Tracker) {
        val discovery = tracker as? TrackerDiscovery ?: return
        val token = ++trackerToken
        val sort = DiscoveryPolicy.defaultSection(discovery.discoverySections, { it.isDefault })
        val presets = presetsFor(tracker.id)
        mutableState.update {
            it.copy(
                sortKey = sort?.key,
                list = PagedEntries(),
                search = null,
                query = "",
                filters = emptyMap(),
                filterOptions = emptyMap(),
                filterLabels = emptyMap(),
                trackedRemoteIds = emptySet(),
                presets = presets,
            )
        }
        catalogueSeen.clear()
        searchSeen.clear()
        searchQueries.value = ""
        filterSearches.value = null
        trackedTrackerId.value = tracker.id
        sort?.let { loadList(token, discovery, it, page = 1) }
    }

    fun selectTracker(id: Long) {
        if (mutableState.value.selectedTrackerId == id) return
        sourcePreferences.discoveryTrackerId().set(id)
        mutableState.update { it.copy(selectedTrackerId = id) }
        selectedTracker()?.let(::openTracker)
    }

    /** Switches the catalogue ordering; the filter sheet's sort group calls this. */
    fun selectSort(key: String) {
        if (mutableState.value.sortKey == key) return
        val discovery = selectedTracker() as? TrackerDiscovery ?: return
        val section = discovery.discoverySections.firstOrNull { it.key == key } ?: return
        mutableState.update { it.copy(sortKey = key, list = PagedEntries()) }
        loadList(++trackerToken, discovery, section, page = 1)
    }

    fun setFilter(filterKey: String, selection: DiscoveryFilterSelection) {
        mutableState.update {
            it.copy(
                filters = if (selection.isEmpty) it.filters - filterKey else it.filters + (filterKey to selection),
            )
        }
        reload()
    }

    /** Opens the filter sheet and loads the values of this tracker's filters. */
    fun openFilters() {
        mutableState.update { it.copy(filtersOpen = true) }
        loadFilterOptions()
    }

    fun dismissFilters() {
        // A tag filter can hold a whole tree; the lists are reloaded when the sheet opens
        // again. Labels stay, so chosen values are still shown by name.
        mutableState.update { it.copy(filtersOpen = false, filterOptions = emptyMap()) }
    }

    /**
     * Loads the option lists of this tracker's filters, or only of [only], caching their labels.
     * The sheet opening asks for all of them; applying a preset asks only for the filters it
     * brings, so its chosen values render by name.
     */
    private fun loadFilterOptions(only: Set<String>? = null) {
        val discovery = selectedTracker() as? TrackerDiscovery ?: return
        val filters = discovery.discoveryFilters.filter { only == null || it.key in only }
        if (filters.isEmpty()) return
        // The selection as it stands when the load starts: a preset restores values by id, and
        // those ids may be absent from every list this tracker loads wholesale.
        val chosen = mutableState.value.filters
        viewModelScope.launchIO {
            val options = filters.associate { filter ->
                filter.key to loadOptions(discovery, filter)
            }
            val labels = mergeLabels(mutableState.value.filterLabels, options)
            // A tree filter's root list does not hold its nested values, so a restored preset
            // would still show raw ids. Ask for exactly the chosen ones the lists could not name.
            val resolved = filters.mapNotNull { filter ->
                val missing = DiscoveryPolicy.unnamedValues(chosen[filter.key], labels[filter.key].orEmpty())
                if (missing.isEmpty()) null else filter.key to loadLabels(discovery, filter, missing)
            }.toMap()
            mutableState.update {
                it.copy(
                    filterOptions = it.filterOptions + options,
                    filterLabels = mergeLabels(it.filterLabels, options + resolved),
                )
            }
        }
    }

    private suspend fun loadOptions(
        discovery: TrackerDiscovery,
        filter: DiscoveryFilter,
    ): List<DiscoveryFilterOption> = try {
        discovery.discoveryFilterOptions(filter)
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        logcat(LogPriority.ERROR, e) { "Discovery filter options failed for ${filter.key}" }
        emptyList()
    }

    private suspend fun loadLabels(
        discovery: TrackerDiscovery,
        filter: DiscoveryFilter,
        values: List<String>,
    ): List<DiscoveryFilterOption> = try {
        discovery.discoveryFilterLabels(filter, values)
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        logcat(LogPriority.ERROR, e) { "Discovery filter labels failed for ${filter.key}" }
        emptyList()
    }

    /** Narrows a searchable filter's values; the sheet calls this per keystroke. */
    fun searchFilterOptions(filterKey: String, query: String) {
        filterSearches.value = filterKey to query
    }

    /**
     * Loads the options nested under a drawer, once. The sheet calls this the first time a
     * drawer expands; what is already loaded is never requested again.
     */
    fun expandFilterOption(filterKey: String, option: DiscoveryFilterOption) {
        val discovery = selectedTracker() as? TrackerDiscovery ?: return
        val filter = discovery.discoveryFilters.firstOrNull { it.key == filterKey } ?: return
        val request = filterKey to option.value
        if (mutableState.value.filterOptions[filterKey].orEmpty().any { it.parent == option.value }) return
        if (loadingFilterChildren.value.contains(request)) return
        loadingFilterChildren.update { it + request }
        viewModelScope.launchIO {
            try {
                val children = discovery.discoveryFilterChildren(filter, option)
                if (children.isNotEmpty()) {
                    mutableState.update { state ->
                        val current = state.filterOptions[filterKey].orEmpty()
                        state.copy(
                            filterOptions = state.filterOptions +
                                (filterKey to (current + children).distinctBy { it.value }),
                            filterLabels = mergeLabels(state.filterLabels, mapOf(filterKey to children)),
                        )
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                logcat(LogPriority.ERROR, e) { "Discovery filter children failed for $filterKey/${option.value}" }
            } finally {
                loadingFilterChildren.update { it - request }
            }
        }
    }

    private fun observeFilterSearches() {
        viewModelScope.launch {
            filterSearches.filterNotNull().collectLatest { (key, query) ->
                val trackerId = mutableState.value.selectedTrackerId
                delay(SEARCH_DEBOUNCE_MILLIS)
                // A search typed for the tracker that was open must not land on the next one.
                if (mutableState.value.selectedTrackerId != trackerId) return@collectLatest
                val discovery = selectedTracker() as? TrackerDiscovery ?: return@collectLatest
                val filter = discovery.discoveryFilters.firstOrNull { it.key == key } ?: return@collectLatest
                val options = try {
                    discovery.discoveryFilterOptions(filter, query)
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    logcat(LogPriority.ERROR, e) { "Discovery filter search failed for $key" }
                    emptyList()
                }
                mutableState.update {
                    it.copy(
                        filterOptions = it.filterOptions + (key to options),
                        filterLabels = mergeLabels(it.filterLabels, mapOf(key to options)),
                    )
                }
            }
        }
    }

    /**
     * Shows or hides the entries already in the library. Local to the tab, so the lists update
     * in place: nothing is reloaded.
     */
    fun setHideInLibrary(hide: Boolean) {
        mutableState.update { it.copy(hideInLibrary = hide) }
    }

    fun clearFilters() {
        mutableState.update { it.copy(filters = emptyMap(), hideInLibrary = false) }
        reload()
    }

    /** Saves the current filters under [name], replacing a preset of the same name. */
    fun savePreset(name: String) {
        val trackerId = mutableState.value.selectedTrackerId ?: return
        val filters = mutableState.value.filters.filterValues { !it.isEmpty }
        if (filters.isEmpty()) return
        val preset = DiscoveryFilterPreset(name.trim(), filters)
        if (preset.name.isEmpty()) return
        val presets = DiscoveryFilterPresetCodec.upsert(mutableState.value.presets, preset)
        writePresets(trackerId, presets)
        mutableState.update { it.copy(presets = presets) }
    }

    /** Applies a saved preset: its filters replace the current ones and the list reloads. */
    fun applyPreset(preset: DiscoveryFilterPreset) {
        val filters = preset.filters.filterValues { !it.isEmpty }
        if (filters == mutableState.value.filters) return
        mutableState.update { it.copy(filters = filters) }
        loadFilterOptions(filters.keys)
        reload()
    }

    fun deletePreset(preset: DiscoveryFilterPreset) {
        val trackerId = mutableState.value.selectedTrackerId ?: return
        val presets = DiscoveryFilterPresetCodec.remove(mutableState.value.presets, preset.name)
        writePresets(trackerId, presets)
        mutableState.update { it.copy(presets = presets) }
    }

    private fun presetsFor(trackerId: Long): List<DiscoveryFilterPreset> =
        DiscoveryFilterPresetCodec.decode(sourcePreferences.discoveryFilterPresets().get())[trackerId].orEmpty()

    private fun writePresets(trackerId: Long, presets: List<DiscoveryFilterPreset>) {
        val all = DiscoveryFilterPresetCodec.decode(sourcePreferences.discoveryFilterPresets().get()).toMutableMap()
        if (presets.isEmpty()) all.remove(trackerId) else all[trackerId] = presets
        sourcePreferences.discoveryFilterPresets().set(DiscoveryFilterPresetCodec.encode(all))
    }

    fun search(query: String) {
        mutableState.update { it.copy(query = query) }
        searchQueries.value = query
    }

    /** The infinite list's footer asked for the next page. */
    fun loadMore() {
        val discovery = selectedTracker() as? TrackerDiscovery ?: return
        val state = mutableState.value
        val section = discovery.discoverySections.firstOrNull { it.key == state.sortKey } ?: return
        if (state.list.loading || state.list.error || !state.list.hasNextPage) return
        loadList(trackerToken, discovery, section, page = state.list.nextPage)
    }

    fun retry() {
        val discovery = selectedTracker() as? TrackerDiscovery ?: return
        val state = mutableState.value
        val section = discovery.discoverySections.firstOrNull { it.key == state.sortKey } ?: return
        loadList(trackerToken, discovery, section, page = state.list.nextPage)
    }

    fun loadMoreSearch() {
        val discovery = selectedTracker() as? TrackerDiscovery ?: return
        val search = mutableState.value.search ?: return
        if (search.loading || search.error || !search.hasNextPage) return
        loadSearch(searchToken, discovery, mutableState.value.query, page = search.nextPage)
    }

    fun retrySearch() {
        val discovery = selectedTracker() as? TrackerDiscovery ?: return
        val search = mutableState.value.search ?: return
        loadSearch(searchToken, discovery, mutableState.value.query, page = search.nextPage)
    }

    fun selectEntry(entry: TrackSearch) {
        mutableState.update { it.copy(selectedEntry = entry) }
    }

    fun dismissEntry() {
        mutableState.update { it.copy(selectedEntry = null) }
    }

    /**
     * Whether Add to library can search: at least one pinned source is enabled. The sheet shows
     * a hint when it is false.
     */
    fun canSearchPinnedSources(): Boolean {
        val enabled = sourceManager.getVisibleSources()
            .filter {
                (it.legacyLang in sourcePreferences.enabledLanguages().get() || it.isLocal()) &&
                    it.id.toString() !in sourcePreferences.disabledSources().get()
            }
            .map { it.id.toString() }
            .toSet()
        return DiscoveryPolicy.canSearchPinned(sourcePreferences.pinnedSources().get(), enabled)
    }

    /** Re-runs the catalogue list and the open search with the current sort and filters. */
    private fun reload() {
        val discovery = selectedTracker() as? TrackerDiscovery ?: return
        val section = discovery.discoverySections.firstOrNull { it.key == mutableState.value.sortKey } ?: return
        val token = ++trackerToken
        mutableState.update { it.copy(list = PagedEntries()) }
        loadList(token, discovery, section, page = 1)
        val query = mutableState.value.query
        if (query.isNotBlank()) {
            searchQueries.value = ""
            searchQueries.value = query
        }
    }

    private fun loadList(token: Long, tracker: TrackerDiscovery, section: DiscoverySection, page: Int = 1) {
        if (!DiscoveryPolicy.isCurrent(token, trackerToken)) return
        mutableState.update { it.copy(list = it.list.copy(loading = true, error = false)) }
        // Read together with the loading update: anything that replaces the list afterwards
        // (a sort or filter change) is a different instance, and its page 1 wins over this page.
        val base = mutableState.value.list
        viewModelScope.launchIO {
            val answer = request(tracker, DiscoveryRequest(section = section, page = page, filters = mutableState.value.filters))
            if (!DiscoveryPolicy.isCurrent(token, trackerToken)) return@launchIO
            answer.fold(
                onSuccess = { result ->
                    // Merged once, outside update: update retries its block on contention, and
                    // the dedupe set must not be fed the same page twice.
                    val merged = merge(base.entries, result.entries, page, catalogueSeen)
                    mutableState.update { state ->
                        if (state.list !== base) {
                            state
                        } else {
                            state.copy(
                                list = state.list.copy(
                                    entries = merged,
                                    nextPage = page + 1,
                                    hasNextPage = result.hasNextPage,
                                    loading = false,
                                ),
                            )
                        }
                    }
                },
                onFailure = {
                    mutableState.update { state ->
                        if (state.list !== base) state else state.copy(list = state.list.copy(loading = false, error = true))
                    }
                },
            )
        }
    }

    private fun loadSearch(token: Long, tracker: TrackerDiscovery, query: String, page: Int) {
        if (!DiscoveryPolicy.isCurrent(token, searchToken)) return
        mutableState.update { it.copy(search = (it.search ?: PagedEntries()).copy(loading = true, error = false)) }
        val base = mutableState.value.search ?: PagedEntries()
        viewModelScope.launchIO {
            val answer = request(tracker, DiscoveryRequest(query = query, page = page, filters = mutableState.value.filters))
            if (!DiscoveryPolicy.isCurrent(token, searchToken)) return@launchIO
            answer.fold(
                onSuccess = { result ->
                    val merged = merge(base.entries, result.entries, page, searchSeen)
                    mutableState.update { state ->
                        val current = state.search
                        if (current !== base) {
                            state
                        } else {
                            state.copy(
                                search = base.copy(
                                    entries = merged,
                                    nextPage = page + 1,
                                    hasNextPage = result.hasNextPage,
                                    loading = false,
                                ),
                            )
                        }
                    }
                },
                onFailure = {
                    mutableState.update { state ->
                        if (state.search !== base) {
                            state
                        } else {
                            state.copy(search = base.copy(loading = false, error = true))
                        }
                    }
                },
            )
        }
    }

    private fun observeSearch() {
        viewModelScope.launch {
            searchQueries.collectLatest { query ->
                if (query.isBlank()) {
                    searchToken++
                    mutableState.update { it.copy(search = null) }
                    return@collectLatest
                }
                val discovery = selectedTracker() as? TrackerDiscovery ?: return@collectLatest
                delay(SEARCH_DEBOUNCE_MILLIS)
                val token = ++searchToken
                mutableState.update { it.copy(search = PagedEntries(loading = true)) }
                val base = mutableState.value.search
                val answer = request(
                    discovery,
                    DiscoveryRequest(query = query, page = 1, filters = mutableState.value.filters),
                )
                if (!DiscoveryPolicy.isCurrent(token, searchToken)) return@collectLatest
                val next = answer.fold(
                    onSuccess = { result ->
                        PagedEntries(
                            entries = merge(persistentListOf(), result.entries, 1, searchSeen),
                            nextPage = 2,
                            hasNextPage = result.hasNextPage,
                        )
                    },
                    onFailure = { PagedEntries(error = true) },
                )
                mutableState.update { state ->
                    // A newer query replaced the list while this answer was being merged.
                    if (state.search !== base) state else state.copy(search = next)
                }
            }
        }
    }

    /**
     * Follows the open tracker's library tracks so the marker is right when an entry is added
     * to the library (or untracked) while the tab stays open.
     */
    private fun observeTrackedEntries() {
        viewModelScope.launch {
            trackedTrackerId
                .filterNotNull()
                .flatMapLatest { getTracks.subscribeLibraryRemoteIds(it) }
                .collect { ids -> mutableState.update { it.copy(trackedRemoteIds = ids) } }
        }
    }

    private suspend fun request(tracker: TrackerDiscovery, request: DiscoveryRequest): Result<DiscoveryPage> {
        return try {
            Result.success(tracker.discoveryPage(request))
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logcat(LogPriority.ERROR, e) { "Discovery request failed for ${request.section?.key ?: request.query}" }
            Result.failure(e)
        }
    }

    /**
     * Adds the labels of freshly loaded options to the cache. Values already cached keep their
     * first label: the same id always names the same option, and the cache exists because a later
     * option list may no longer contain it.
     */
    private fun mergeLabels(
        labels: Map<String, Map<String, String>>,
        options: Map<String, List<DiscoveryFilterOption>>,
    ): Map<String, Map<String, String>> {
        var merged = labels
        options.forEach { (key, list) ->
            if (list.isNotEmpty()) {
                merged = merged + (key to (merged[key].orEmpty() + list.associate { it.value to it.label }))
            }
        }
        return merged
    }

    /**
     * Appends a page, dropping entries that are already shown and those the content setting
     * hides. A first page starts a new list and a new identity set; a later page only looks at
     * itself and appends to the persistent list, so the memory a long browse holds stays the
     * entries themselves instead of a fresh copy of every entry per page.
     */
    private fun merge(
        current: PersistentList<TrackSearch>,
        page: List<TrackSearch>,
        pageNumber: Int,
        seen: MutableSet<Pair<Long, Long>>,
    ): PersistentList<TrackSearch> {
        if (pageNumber == 1) seen.clear()
        // Adult entries need both the content-warning choice and the onboarding adult gate; the
        // stored choice is not changed when the gate is off.
        val showAdult = appFeaturePreferences.isActive(AppFeature.ADULT_DISCOVERY) &&
            ContentWarning.NSFW in sourcePreferences.enabledContentWarnings().get()
        var merged = if (pageNumber == 1) persistentListOf() else current
        page.forEach { entry ->
            if (entry.isAdult && !showAdult) return@forEach
            if (seen.add(entry.tracker_id to entry.remote_id)) merged = merged.add(entry)
        }
        return merged
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MILLIS = 400L
    }
}
