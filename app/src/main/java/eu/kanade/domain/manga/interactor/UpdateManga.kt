package eu.kanade.domain.manga.interactor

import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.data.event.AppEvent
import eu.kanade.tachiyomi.data.event.AppEventBus
import mihon.app.di.globalAppGraph
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.interactor.FetchInterval
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaUpdate
import tachiyomi.domain.manga.repository.MangaRepository
import java.time.Instant
import java.time.ZonedDateTime

@Inject
class UpdateManga(
    private val mangaRepository: MangaRepository,
    private val fetchInterval: FetchInterval,
    private val getExcludedScanlators: GetExcludedScanlators,
) {
    // KMK -->
    private val appEventBus: AppEventBus get() = globalAppGraph.appEventBus
    // KMK <--

    suspend fun await(mangaUpdate: MangaUpdate): Boolean {
        return mangaRepository.update(mangaUpdate)
    }

    suspend fun awaitAll(mangaUpdates: List<MangaUpdate>): Boolean {
        return mangaRepository.updateAll(mangaUpdates)
    }

    suspend fun awaitUpdateFetchInterval(
        manga: Manga,
        dateTime: ZonedDateTime = ZonedDateTime.now(),
        window: Pair<Long, Long> = fetchInterval.getWindow(dateTime),
        foundRelease: Boolean = false,
        // A caller that already holds the chapter list (and the entry's excluded scanlators)
        // passes them in; otherwise FetchInterval reads the whole chapter list back and this
        // reads the excluded scanlators, two extra database queries per library entry.
        chapters: List<Chapter>? = null,
        excludedScanlators: Set<String>? = null,
    ): Boolean {
        // Excluded scanlators are user-preference, not release cadence
        val excluded = excludedScanlators ?: getExcludedScanlators.await(manga.id).toSet()
        val mangaUpdate = if (chapters != null) {
            fetchInterval.toMangaUpdate(
                manga = manga,
                dateTime = dateTime,
                window = window,
                chapters = chapters,
                foundRelease = foundRelease,
                excludedScanlators = excluded,
            )
        } else {
            fetchInterval.toMangaUpdate(
                manga = manga,
                dateTime = dateTime,
                window = window,
                foundRelease = foundRelease,
                excludedScanlators = excluded,
            )
        }
        return mangaRepository.update(mangaUpdate)
    }

    suspend fun awaitUpdateLastUpdate(mangaId: Long): Boolean {
        return mangaRepository.update(MangaUpdate(id = mangaId, lastUpdate = Instant.now().toEpochMilli()))
    }

    suspend fun awaitUpdateCoverLastModified(mangaId: Long): Boolean {
        return mangaRepository.update(MangaUpdate(id = mangaId, coverLastModified = Instant.now().toEpochMilli()))
    }

    suspend fun awaitUpdateFavorite(mangaId: Long, favorite: Boolean): Boolean {
        val dateAdded = when (favorite) {
            true -> Instant.now().toEpochMilli()
            false -> 0
        }
        val result = mangaRepository.update(
            MangaUpdate(id = mangaId, favorite = favorite, dateAdded = dateAdded),
        )
        // KMK -->
        if (result) {
            val manga = mangaRepository.getMangaById(mangaId)
            appEventBus.emit(
                AppEvent.FavoriteToggled(
                    mangaTitle = manga.title,
                    favorite = favorite,
                    sourceId = manga.source,
                    mangaId = manga.id,
                ),
            )
            // Bulk adds use awaitAll, so this is the single-manga path and the count
            // query is not per item.
            if (favorite) {
                awaitFavoriteAchievements(1)
            }
        }
        // KMK <--
        return result
    }

    // HYO -->
    suspend fun awaitFavoriteAchievements(addedCount: Int = 1) {
        runCatching {
            val graph = globalAppGraph
            graph.achievementManager.onLibraryCountChanged(mangaRepository.getLibraryCount())
            if (addedCount > 0) {
                graph.rotatingAchievementPool.markProgress("rotating_daily_library_add_3", addedCount)
                graph.rotatingAchievementPool.markProgress("rotating_weekly_library_10", addedCount)
                graph.rotatingAchievementPool.markProgress("rotating_weekly_extra_8", addedCount)
            }
            // onLibraryCountChanged documents that its caller refreshes the backlog,
            // because the count is a query it cannot run synchronously. Nobody did:
            // the stale-unstarted figures (and the backlog tiers built on them) stayed
            // frozen until the next app start or chapter read.
            graph.achievementManager.refreshBacklog(force = addedCount > 1)
        }
    }
    // HYO <--
}
