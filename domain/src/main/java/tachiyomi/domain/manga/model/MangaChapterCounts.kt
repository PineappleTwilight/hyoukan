package tachiyomi.domain.manga.model

/** Chapter tallies for one entry, on the library-count basis (distinct numbers, or uploads when merge is off). */
data class MangaChapterCounts(
    val mangaId: Long,
    val totalChapters: Long,
    val readCount: Long,
    val bookmarkCount: Long,
    val bookmarkReadCount: Long,
    val chapterFlags: Long,
) {
    // Mirrors LibraryManga.unreadCount.
    val unreadCount: Long
        get() = when {
            chapterFlags and Manga.CHAPTER_SHOW_NOT_BOOKMARKED != 0L -> totalChapters - bookmarkCount - (readCount - bookmarkReadCount)
            chapterFlags and Manga.CHAPTER_SHOW_BOOKMARKED != 0L -> bookmarkCount - bookmarkReadCount
            else -> totalChapters - readCount
        }

    val hasStarted: Boolean
        get() = readCount > 0
}
