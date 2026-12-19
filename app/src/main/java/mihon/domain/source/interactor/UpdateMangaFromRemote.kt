package mihon.domain.source.interactor

import dev.zacsweers.metro.Inject
import eu.kanade.domain.chapter.interactor.SyncChaptersWithSource
import eu.kanade.domain.chapter.model.toSChapter
import eu.kanade.domain.manga.model.hasCustomCover
import eu.kanade.domain.manga.model.toSManga
import eu.kanade.tachiyomi.data.cache.CoverCache
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.all.EHentai
import eu.kanade.tachiyomi.source.online.all.MergedSource
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import logcat.LogPriority
import mihon.domain.manga.model.toDomain
import mihon.domain.source.models.RemoteMangaUpdate
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.repository.ChapterRepository
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaUpdate
import tachiyomi.domain.manga.repository.MangaRepository
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.source.local.isLocal
import java.time.Instant

@Inject
class UpdateMangaFromRemote(
    private val sourceManager: SourceManager,
    private val chapterRepository: ChapterRepository,
    private val mangaRepository: MangaRepository,
    private val syncChaptersWithSource: SyncChaptersWithSource,
    private val coverCache: CoverCache,
    private val libraryPreferences: LibraryPreferences,
    private val downloadManager: DownloadManager,
) {
    /**
     * @param manualFetch Default: `false`. If `true`, it will update cover's last modified date & fetchInterval.
     * It will also mean `downloadChapters = true` if source is [MergedSource].
     *
     * If neither [fetchDetails] nor [fetchChapters] is `true`, it will only update cover's last modified date & fetchInterval,
     * and also perform renaming downloaded folders.
     */
    suspend operator fun invoke(
        manga: Manga,
        fetchDetails: Boolean = false,
        fetchChapters: Boolean = false,
        manualFetch: Boolean = false,
        fetchWindow: Pair<Long, Long> = Pair(0, 0),
        // SY -->
        throttleFunc: suspend () -> Unit = {},
        // SY <--
    ): Result<RemoteMangaUpdate> {
        val source = sourceManager.getOrStub(manga.source)
        return invoke(
            source = source,
            manga = manga,
            fetchDetails = fetchDetails,
            fetchChapters = fetchChapters,
            manualFetch = manualFetch,
            // KMK -->
            fetchWindow = fetchWindow,
            // KMK <--
            // SY -->
            throttleFunc = throttleFunc,
            // SY <--
        )
    }

    /**
     * @param source Manually specify a source instead of getting it from `manga.source`.
     *
     * @param manualFetch Default: `false`. If `true`, it will update cover's last modified date & fetchInterval.
     * It will also mean `downloadChapters = true` if source is [MergedSource].
     *
     * If neither [fetchDetails] nor [fetchChapters] is `true`, it will only update cover's last modified date & fetchInterval,
     * and also perform renaming downloaded folders.
     */
    suspend operator fun invoke(
        source: Source,
        manga: Manga,
        fetchDetails: Boolean = false,
        fetchChapters: Boolean = false,
        manualFetch: Boolean = false,
        fetchWindow: Pair<Long, Long> = Pair(0, 0),
        // SY -->
        throttleFunc: suspend () -> Unit = {},
        // SY <--
    ): Result<RemoteMangaUpdate> {
        return try {
            val chapters = chapterRepository.getChapterByMangaId(manga.id)
                .sortedBy { it.sourceOrder }
            // KMK --> Timed for the split in the library update's per-source report (#181):
            // the source round trip and the local sync are what a slow entry has to divide between.
            val sourceStartedAt = System.nanoTime()
            // KMK <--
            val update = withIOContext {
                // SY -->
                if (source is EHentai) {
                    source.getMangaUpdate(
                        manga = manga.toSManga(),
                        chapters = chapters.map(Chapter::toSChapter),
                        fetchDetails = fetchDetails,
                        fetchChapters = fetchChapters,
                        throttleFunc = throttleFunc,
                    )
                } else {
                    // SY <--
                    source.getMangaUpdate(
                        manga = manga.toSManga(),
                        chapters = chapters.map(Chapter::toSChapter),
                        fetchDetails = fetchDetails,
                        fetchChapters = fetchChapters,
                    )
                }
            }
            // KMK -->
            val sourceMs = (System.nanoTime() - sourceStartedAt) / 1_000_000
            val syncStartedAt = System.nanoTime()
            val updateResult = withIOContext {
                // KMK <--
                coroutineScope {
                    // Fetch the chapter list concurrently with the details, as tachiyomix 1.7 lets a source
                    // return each lazily.
                    val sourceChapters = async { update.chapters() }
                    val fetchedManga = update.manga()
                    val language = (fetchedManga.language?.takeIf { it.isNotEmpty() } ?: source.language).lowercase()
                    awaitUpdateFromSource(manga, fetchedManga, language, manualFetch)
                    // SY -->
                    val newChapters = if (source is MergedSource) {
                        source.fetchChaptersAndSync(manga, downloadChapters = manualFetch)
                    } else {
                        // SY <--
                        syncChaptersWithSource.await(
                            rawSourceChapters = sourceChapters.await(),
                            manga = manga.copy(language = language),
                            source = source,
                            manualFetch = manualFetch,
                            fetchWindow = fetchWindow,
                        )
                    }
                    val updatedManga = mangaRepository.getMangaById(manga.id)
                    // KMK -->
                    RemoteMangaUpdate(manga = updatedManga, newChapters = newChapters)
                }
            }
            val syncMs = (System.nanoTime() - syncStartedAt) / 1_000_000
            Result.success(updateResult.copy(sourceMs = sourceMs, syncMs = syncMs))
            // KMK <--
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            Result.failure(e)
        }
    }

    private suspend fun awaitUpdateFromSource(
        localManga: Manga,
        remoteManga: SManga,
        language: String,
        manualFetch: Boolean,
    ): Boolean {
        val remoteTitle = try {
            remoteManga.title
        } catch (_: UninitializedPropertyAccessException) {
            ""
        }

        // if the manga isn't a favorite (or 'update titles' preference is enabled), set its title from source and update in db
        val title =
            if (remoteTitle.isNotEmpty() && (!localManga.favorite || libraryPreferences.updateMangaTitles().get())) {
                remoteTitle
            } else {
                null
            }

        val coverLastModified = when {
            // Never refresh covers if the url is empty to avoid "losing" existing covers
            remoteManga.thumbnail_url.isNullOrEmpty() -> null
            !manualFetch && localManga.thumbnailUrl == remoteManga.thumbnail_url -> null
            localManga.isLocal() -> Instant.now().toEpochMilli()
            // Not in the library, so there is no fetch that will put the cover back: deleting it
            // here simply drops a cover the retention window is holding, and the reader is told a
            // new one exists while browsing a title that is only being kept around on disk. This
            // interactor is reachable for a removed manga - the library refresh it started before
            // the removal lands, or an update of a details screen still open.
            !localManga.favorite -> null
            localManga.hasCustomCover(coverCache) -> {
                coverCache.deleteFromCache(localManga, false)
                null
            }
            else -> {
                coverCache.deleteFromCache(localManga, false)
                Instant.now().toEpochMilli()
            }
        }

        val thumbnailUrl = remoteManga.thumbnail_url?.takeIf { it.isNotEmpty() }

        val success = mangaRepository.update(
            MangaUpdate(
                id = localManga.id,
                title = title,
                coverLastModified = coverLastModified,
                author = remoteManga.author,
                artist = remoteManga.artist,
                description = remoteManga.description,
                genre = remoteManga.genres.ifEmpty { null },
                thumbnailUrl = thumbnailUrl,
                // KMK --> tachiyomix 1.7 source metadata
                altTitles = remoteManga.altTitles,
                banner = remoteManga.banner?.takeIf { it.isNotEmpty() },
                language = language,
                contentRating = remoteManga.contentRating?.toDomain(),
                rating = remoteManga.rating?.toDomain(),
                preferredReadingMode = remoteManga.readingMode?.toDomain(),
                originalLanguage = remoteManga.originalLanguage?.ifEmpty { null }?.lowercase(),
                externalLinks = remoteManga.externalLinks.toDomain(),
                extraInfo = remoteManga.extraInfo.toDomain(),
                trackers = remoteManga.trackers.toDomain(),
                stats = remoteManga.stats.toDomain(),
                // KMK <--
                status = remoteManga.status.toLong(),
                updateStrategy = remoteManga.update_strategy,
                initialized = true,
                memo = remoteManga.memo,
            ),
        )
        if (success && title != null) {
            downloadManager.renameManga(localManga, title)
        }
        return success
    }
}
