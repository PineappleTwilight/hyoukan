package tachiyomi.data.chapter

import kotlinx.serialization.json.JsonObject
import tachiyomi.domain.chapter.model.BookmarkColor
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.model.ChapterStats
import tachiyomi.domain.chapter.model.ChapterThumbnail
import tachiyomi.domain.chapter.model.ContentAccess
import kotlin.time.Instant

object ChapterMapper {
    // KMK --> Parameters follow the SELECT list's order: the chapter's own columns, then the
    // tachiyomix 1.7 ones where the legacy remote_scanlator / remote_chapter_number sat.
    fun mapChapter(
        id: Long,
        mangaId: Long,
        remoteUrl: String,
        remoteName: String,
        remoteScanlators: List<String>,
        remoteVolume: String?,
        remoteNumber: String?,
        remoteLanguage: String?,
        remoteContentAccess: Long,
        remoteUnlockAt: Instant?,
        remoteNote: String?,
        remoteThumbnail: ChapterThumbnail?,
        remoteStats: ChapterStats,
        remoteHasMusic: Boolean,
        remoteDateUpload: Long,
        remoteOrder: Long,
        remoteMemo: JsonObject,
        userRead: Boolean,
        userBookmark: Boolean,
        // KMK -->
        userBookmarkColor: Long,
        // KMK <--
        userLastPageRead: Long,
        stateDateFetch: Long,
        // SY --> The sync-era columns this fork still ships
        lastModifiedAt: Long,
        version: Long,
        @Suppress("UNUSED_PARAMETER")
        isSyncing: Long,
        // SY <--
    ): Chapter = Chapter(
        id = id,
        mangaId = mangaId,
        read = userRead,
        bookmark = userBookmark,
        lastPageRead = userLastPageRead,
        dateFetch = stateDateFetch,
        sourceOrder = remoteOrder,
        url = remoteUrl,
        name = remoteName,
        dateUpload = remoteDateUpload,
        volume = remoteVolume,
        number = remoteNumber,
        scanlators = remoteScanlators,
        language = remoteLanguage,
        contentAccess = ContentAccess.of(remoteContentAccess.toInt(), remoteUnlockAt),
        note = remoteNote,
        thumbnail = remoteThumbnail,
        stats = remoteStats,
        hasMusic = remoteHasMusic,
        lastModifiedAt = lastModifiedAt,
        version = version,
        memo = remoteMemo,
        // KMK -->
        bookmarkColor = BookmarkColor.fromValue(userBookmarkColor),
        // KMK <--
    )
}
