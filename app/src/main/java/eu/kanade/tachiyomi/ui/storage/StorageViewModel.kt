package eu.kanade.tachiyomi.ui.storage

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hippo.unifile.UniFile
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.domain.manga.interactor.UpdateManga
import eu.kanade.tachiyomi.data.download.DownloadCache
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.download.DownloadProvider
import eu.kanade.tachiyomi.data.download.chapterDirNameOf
import exh.source.MERGED_SOURCE_ID
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import tachiyomi.core.common.util.lang.launchNonCancellable
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.manga.interactor.GetLibraryManga
import tachiyomi.domain.manga.interactor.GetMergedMangaById
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.source.local.io.Archive
import tachiyomi.source.local.io.LocalSourceFileSystem
import tachiyomi.source.local.isLocal
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

// KMK -->
/** Storage overview: per-entry space, largest first, by category, with deletion. */
@OptIn(FlowPreview::class)
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class StorageViewModel(
    downloadCache: DownloadCache,
    private val downloadManager: DownloadManager,
    private val downloadProvider: DownloadProvider,
    getLibraryManga: GetLibraryManga,
    getCategories: GetCategories,
    private val getMergedMangaById: GetMergedMangaById,
    private val updateManga: UpdateManga,
    private val sourceManager: SourceManager,
    private val localFileSystem: LocalSourceFileSystem,
) : ViewModel() {

    @Immutable
    data class Item(val entry: StorageEntry, val color: Color)

    sealed interface State {
        data class Loading(val progress: Int) : State

        @Immutable
        data class Success(
            val items: List<Item>,
            val categories: List<Category>,
            val selectedCategoryId: Long,
        ) : State
    }

    private val entries = MutableStateFlow<List<StorageEntry>?>(null)
    private val progress = MutableStateFlow(0)
    private val selectedCategoryId = MutableStateFlow(StorageOverview.ALL_CATEGORY_ID)
    private val categories = getCategories.subscribe()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * The measured list filtered to the selected category, or null while the first pass runs.
     * Kept apart from [progress] on purpose: progress ticks once per entry, and folding it into
     * the same combine would re-filter and re-color the whole list on every one of them.
     */
    private val selection = combine(entries, categories, selectedCategoryId) { entries, categories, selected ->
        if (entries == null) {
            null
        } else {
            State.Success(
                items = StorageOverview.filter(entries, selected).map { Item(it, colorOf(it.manga)) },
                categories = categories.filterNot { it.isSystemCategory },
                selectedCategoryId = selected,
            )
        }
    }

    val state: StateFlow<State> = combine(selection, progress) { selection, progress ->
        selection ?: State.Loading(progress)
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), State.Loading(0))

    init {
        viewModelScope.launch {
            combine(
                downloadCache.changes.debounce(500L),
                getLibraryManga.subscribe().distinctUntilChanged { old, new ->
                    old.map { it.manga.id to it.categories } == new.map { it.manga.id to it.categories }
                },
                categories,
            ) { _, library, categories -> library to categories }
                .collect { (library, categories) ->
                    progress.value = 0
                    entries.value = compute(library.map { it.manga to it.categories }, categories)
                }
        }
    }

    fun selectCategory(categoryId: Long) {
        selectedCategoryId.value = categoryId
    }

    /** Deletes [item]'s downloads (or local folder) and optionally removes it from the library. */
    fun delete(item: Item, removeFromLibrary: Boolean) {
        val manga = item.entry.manga
        entries.update { current -> current?.filterNot { it.manga.id == manga.id } }
        viewModelScope.launchNonCancellable {
            when {
                manga.isLocal() -> localFileSystem.getMangaDirectoryOrFile(manga.url)?.delete()
                manga.source == MERGED_SOURCE_ID -> downloadedMembers(manga).forEach { member ->
                    sourceManager.get(member.source)?.let { downloadManager.deleteManga(member, it) }
                }
                else -> sourceManager.get(manga.source)?.let { downloadManager.deleteManga(manga, it) }
            }
            if (removeFromLibrary) updateManga.awaitUpdateFavorite(manga.id, false)
        }
    }

    /**
     * Measures every entry once.
     *
     * Directory lookups go through one index per source ([localIndex], [downloadIndex]) instead
     * of a fresh filesystem search per entry: on SAF storage each search lists the whole parent,
     * which made the overview quadratic in library size. The tree walks themselves are blocking
     * metadata calls, so [MAX_PARALLEL_FILE_OPS] of them run at a time and hide the per-call
     * latency of slow document providers.
     */
    private suspend fun compute(
        library: List<Pair<Manga, List<Long>>>,
        categories: List<Category>,
    ): List<StorageEntry> = withIOContext {
        val rows = library.distinctBy { it.first.id }
        val members = rows.map { it.first }
            .filter { it.source == MERGED_SOURCE_ID }
            .associate { it.id to downloadedMembers(it) }
        // Merged entries are measured through their members, so those are the units to size.
        val toMeasure = (rows.map { it.first } + members.values.flatten()).distinctBy { it.id }

        val semaphore = Semaphore(MAX_PARALLEL_FILE_OPS)
        val localIndex = localFileSystem.getBaseDirectory()
            ?.listFiles().orEmpty()
            .mapNotNull { file -> file.name?.let { it to file } }
            .toMap()
        val downloadIndex = downloadIndexes(toMeasure)

        val total = toMeasure.size.coerceAtLeast(1)
        val done = AtomicInteger(0)
        val measured = toMeasure.map { manga ->
            async {
                measure(manga, semaphore, localIndex, downloadIndex).also {
                    progress.value = (done.incrementAndGet() * 100 / total).coerceAtMost(100)
                }
            }
        }.awaitAll()
        val sizes = toMeasure.map { it.id }.zip(measured).toMap()

        StorageOverview.entries(
            library = library,
            categories = categories,
            members = { members[it.id] },
            sizeOf = { sizes[it.id] ?: StoredSize(size = 0, chapterCount = 0) },
        )
    }

    /** One directory listing per source directory, so resolving a manga's folder is O(1). */
    private fun downloadIndexes(manga: List<Manga>): Map<Long, Map<String, UniFile>> {
        // Several source ids can share one physical directory (built-in + delegated Komga), and
        // listing it once per id would double that source's cost for every entry.
        val byDirName = mutableMapOf<String, Map<String, UniFile>>()
        return manga.asSequence()
            .filterNot { it.isLocal() }
            .map { it.source }
            .distinct()
            .associateWith { sourceId ->
                val source = sourceManager.getOrStub(sourceId)
                byDirName.getOrPut(downloadProvider.getSourceDirName(source)) {
                    downloadProvider.findSourceDir(source)
                        ?.listFiles().orEmpty()
                        .mapNotNull { file -> file.name?.takeIf { file.isDirectory }?.let { it to file } }
                        .toMap()
                }
            }
    }

    private suspend fun measure(
        manga: Manga,
        semaphore: Semaphore,
        localIndex: Map<String, UniFile>,
        downloadIndex: Map<Long, Map<String, UniFile>>,
    ): StoredSize {
        return if (manga.isLocal()) {
            StorageOverview.measure(localIndex[manga.url], semaphore) { child ->
                child.isDirectory || Archive.isSupportedSingleFile(child) || Archive.isSupported(child)
            }
        } else {
            val dir = downloadIndex[manga.source]?.get(downloadProvider.getMangaDirName(manga.ogTitle))
            StorageOverview.measure(dir, semaphore) { chapterDirNameOf(it) != null }
        }
    }

    /** A merged entry's members whose downloads it shows; local members are never touched from here. */
    private suspend fun downloadedMembers(merged: Manga): List<Manga> =
        getMergedMangaById.await(merged.id).filterNot { it.isLocal() || it.source == MERGED_SOURCE_ID }

    private fun colorOf(manga: Manga): Color {
        val random = Random(manga.id)
        return Color(random.nextInt(256), random.nextInt(256), random.nextInt(256))
    }
}

/** How many directory walks run at once; each one is a sequence of blocking metadata calls. */
private const val MAX_PARALLEL_FILE_OPS = 16
// KMK <--
