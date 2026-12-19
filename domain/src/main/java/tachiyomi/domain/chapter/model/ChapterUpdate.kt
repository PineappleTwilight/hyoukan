package tachiyomi.domain.chapter.model

import kotlinx.serialization.json.JsonObject

data class ChapterUpdate(
    val id: Long,
    val mangaId: Long? = null,
    val read: Boolean? = null,
    val bookmark: Boolean? = null,
    val lastPageRead: Long? = null,
    val dateFetch: Long? = null,
    val sourceOrder: Long? = null,
    val url: String? = null,
    val name: String? = null,
    val dateUpload: Long? = null,
    val chapterNumber: Double? = null,
    val scanlator: String? = null,
    // KMK --> tachiyomix 1.7 source data
    val scanlators: List<String>? = null,
    val volume: String? = null,
    val number: String? = null,
    val language: String? = null,
    val contentAccess: ContentAccess? = null,
    val note: String? = null,
    val thumbnail: ChapterThumbnail? = null,
    val stats: ChapterStats? = null,
    val hasMusic: Boolean? = null,
    // KMK <--
    val version: Long? = null,
    val memo: JsonObject? = null,
    // KMK -->
    val bookmarkColor: BookmarkColor? = null,
    // KMK <--
)

fun Chapter.toChapterUpdate(): ChapterUpdate {
    return ChapterUpdate(
        id,
        mangaId,
        read,
        bookmark,
        lastPageRead,
        dateFetch,
        sourceOrder,
        url,
        name,
        dateUpload,
        chapterNumber,
        scanlator,
        // KMK --> tachiyomix 1.7 source data
        scanlators,
        volume,
        number,
        language,
        contentAccess,
        note,
        thumbnail,
        stats,
        hasMusic,
        // KMK <--
        version,
        memo,
        // KMK -->
        bookmarkColor,
        // KMK <--
    )
}
