package mihon.domain.source.models

import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga

data class RemoteMangaUpdate(
    val manga: Manga,
    val newChapters: List<Chapter>,
    // Where the entry's wall time went, for the library update's per-source report
    // (issue #181): the source round trip versus the local sync. Zero for callers that
    // do not time the phases.
    val sourceMs: Long = 0,
    val syncMs: Long = 0,
)
