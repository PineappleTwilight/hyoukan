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
import eu.kanade.tachiyomi.data.track.DiscoveryFilterOption
import eu.kanade.tachiyomi.data.track.DiscoveryFilterSelection
import eu.kanade.tachiyomi.data.track.DiscoveryPage
import eu.kanade.tachiyomi.data.track.DiscoveryRequest
import eu.kanade.tachiyomi.data.track.DiscoverySection
import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.data.track.TrackerDiscovery
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.model.TrackSearch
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
) : StateViewModel<DiscoveryViewModel.State>(State()) {

    /** One paged list: the catalogue in the chosen order, or the search results. */
    @Immutable
    data class PagedEntries(
        val entries: List<TrackSearch> = emptyList(),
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
            )
        }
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
        val discovery = selectedTracker() as? TrackerDiscovery ?: return
        mutableState.update { it.copy(filtersOpen = true) }
        viewModelScope.launchIO {
            val options = discovery.discoveryFilters.associate { filter ->
                filter.key to try {
                    discovery.discoveryFilterOptions(filter)
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    logcat(LogPriority.ERROR, e) { "Discovery filter options failed for ${filter.key}" }
                    emptyList()
                }
            }
            mutableState.update {
                it.copy(
                    filterOptions = options,
                    filterLabels = mergeLabels(it.filterLabels, options),
                )
            }
        }
    }

    fun dismissFilters() {
        mutableState.update { it.copy(filtersOpen = false) }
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

    fun clearFilters() {
        mutableState.update { it.copy(filters = emptyMap()) }
        reload()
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
        viewModelScope.launchIO {
            val answer = request(tracker, DiscoveryRequest(section = section, page = page, filters = mutableState.value.filters))
            if (!DiscoveryPolicy.isCurrent(token, trackerToken)) return@launchIO
            mutableState.update { state ->
                state.copy(
                    list = answer.fold(
                        onSuccess = { result ->
                            state.list.copy(
                                entries = merge(state.list.entries, result.entries, page),
                                nextPage = page + 1,
                                hasNextPage = result.hasNextPage,
                                loading = false,
                            )
                        },
                        onFailure = { state.list.copy(loading = false, error = true) },
                    ),
                )
            }
        }
    }

    private fun loadSearch(token: Long, tracker: TrackerDiscovery, query: String, page: Int) {
        if (!DiscoveryPolicy.isCurrent(token, searchToken)) return
        mutableState.update { it.copy(search = (it.search ?: PagedEntries()).copy(loading = true, error = false)) }
        viewModelScope.launchIO {
            val answer = request(tracker, DiscoveryRequest(query = query, page = page, filters = mutableState.value.filters))
            if (!DiscoveryPolicy.isCurrent(token, searchToken)) return@launchIO
            mutableState.update { state ->
                val current = state.search ?: PagedEntries()
                state.copy(
                    search = answer.fold(
                        onSuccess = { result ->
                            current.copy(
                                entries = merge(current.entries, result.entries, page),
                                nextPage = page + 1,
                                hasNextPage = result.hasNextPage,
                                loading = false,
                            )
                        },
                        onFailure = { current.copy(loading = false, error = true) },
                    ),
                )
            }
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
                val answer = request(
                    discovery,
                    DiscoveryRequest(query = query, page = 1, filters = mutableState.value.filters),
                )
                if (!DiscoveryPolicy.isCurrent(token, searchToken)) return@collectLatest
                mutableState.update { state ->
                    state.copy(
                        search = answer.fold(
                            onSuccess = { result ->
                                PagedEntries(
                                    entries = merge(emptyList(), result.entries, 1),
                                    nextPage = 2,
                                    hasNextPage = result.hasNextPage,
                                )
                            },
                            onFailure = { PagedEntries(error = true) },
                        ),
                    )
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

    /** Appends a page, dropping entries that are already shown and those the content setting hides. */
    private fun merge(current: List<TrackSearch>, page: List<TrackSearch>, pageNumber: Int): List<TrackSearch> {
        val base = if (pageNumber == 1) emptyList() else current
        return (base + page.filterVisible())
            .distinctBy { it.tracker_id to it.remote_id }
    }

    private fun List<TrackSearch>.filterVisible(): List<TrackSearch> =
        if (ContentWarning.NSFW in sourcePreferences.enabledContentWarnings().get()) {
            this
        } else {
            filterNot { it.isAdult }
        }

    private companion object {
        const val SEARCH_DEBOUNCE_MILLIS = 400L
    }
}
