package tachiyomi.domain.category.interactor

import dev.zacsweers.metro.Inject
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.category.repository.CategoryRepository
import tachiyomi.domain.manga.repository.MangaRepository

@Inject
class SetMangaCategories(
    private val mangaRepository: MangaRepository,
    private val categoryRepository: CategoryRepository,
) {

    suspend fun await(mangaId: Long, categoryIds: List<Long>) {
        if (mangaId <= 0L) {
            logcat(LogPriority.WARN) { "SetMangaCategories: invalid mangaId $mangaId" }
            return
        }
        try {
            val filtered = categoryIds.filter { it != 0L }.distinct()
            if (filtered.isEmpty()) {
                mangaRepository.setMangaCategories(mangaId, filtered)
                return
            }
            val byId = categoriesById()
            if (byId == null) {
                mangaRepository.setMangaCategories(mangaId, filtered)
                return
            }
            mangaRepository.setMangaCategories(mangaId, expandAndValidate(filtered, byId))
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
        }
    }

    // HYO -->
    // Batch form of [await]: categories loaded and validated once, all writes in one transaction.
    suspend fun awaitAll(updates: List<Pair<Long, List<Long>>>) {
        val valid = updates.filter { it.first > 0L }
        if (valid.isEmpty()) return
        try {
            val byId = categoriesById()
            val updatesByManga = if (byId == null) {
                valid.map { (mangaId, ids) -> mangaId to ids.filter { it != 0L }.distinct() }
            } else {
                valid.map { (mangaId, ids) -> mangaId to expandAndValidate(ids, byId) }
            }
            mangaRepository.setMangasCategories(updatesByManga)
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
        }
    }

    private suspend fun categoriesById(): Map<Long, Category>? = try {
        categoryRepository.getAll().associateBy { it.id }
    } catch (e: Exception) {
        logcat(LogPriority.ERROR, e) { "SetMangaCategories: getAll failed" }
        null
    }

    private fun expandAndValidate(categoryIds: List<Long>, byId: Map<Long, Category>): List<Long> {
        val filtered = categoryIds.filter { it != 0L }.distinct()
        val expanded = filtered.toMutableSet()
        for (id in filtered) {
            var cur = byId[id] ?: continue
            while (cur.parentId != 0L) {
                val parent = byId[cur.parentId] ?: break
                if (!expanded.add(parent.id)) break
                cur = parent
            }
        }
        return expanded.filter { byId.containsKey(it) }
    }
    // HYO <--
}
