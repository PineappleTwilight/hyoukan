package tachiyomi.domain.chapter.model

import kotlinx.serialization.json.JsonObject
import mihon.core.common.extensions.EMPTY
import tachiyomi.domain.chapter.service.ChapterRecognition

data class Chapter(
    val id: Long,
    val mangaId: Long,
    val read: Boolean,
    val bookmark: Boolean,
    val lastPageRead: Long,
    val dateFetch: Long,
    val sourceOrder: Long,
    val url: String,
    val name: String,
    val dateUpload: Long,
    // KMK --> tachiyomix 1.7 fields default so the fork's many construction sites stay concise;
    // sync fills them from the source.
    val volume: String? = NAN,
    val number: String? = NAN,
    val scanlators: List<String> = emptyList(),
    val language: String? = null,
    val contentAccess: ContentAccess = ContentAccess.Open,
    val note: String? = null,
    val thumbnail: ChapterThumbnail? = null,
    val stats: ChapterStats = ChapterStats(),
    val hasMusic: Boolean = false,
    // KMK <--
    val lastModifiedAt: Long,
    val version: Long,
    val memo: JsonObject,
    // KMK -->
    val bookmarkColor: BookmarkColor = BookmarkColor.NONE,
    // KMK <--
) {
    /** [number] as a double, -1 when unknown, for code that doesn't handle [number] yet. */
    val chapterNumber: Double = number.toChapterNumber()

    val scanlator: String?
        get() = scanlators.toScanlator()

    val isRecognizedNumber: Boolean
        get() = chapterNumber >= 0f

    fun copyFrom(other: Chapter): Chapter {
        return copy(
            name = other.name,
            url = other.url,
            dateUpload = other.dateUpload,
            volume = other.volume,
            number = other.number,
            scanlators = other.scanlators,
            language = other.language,
            contentAccess = other.contentAccess,
            note = other.note,
            thumbnail = other.thumbnail,
            stats = other.stats,
            hasMusic = other.hasMusic,
        )
    }

    companion object {
        const val NAN = "nan"

        val numberPattern = Regex("""-?\d+(?:\.\d+)?[a-z]?""")

        fun create() = Chapter(
            id = -1,
            mangaId = -1,
            read = false,
            bookmark = false,
            lastPageRead = 0,
            dateFetch = 0,
            sourceOrder = 0,
            url = "",
            name = "",
            dateUpload = -1,
            volume = NAN,
            number = NAN,
            scanlators = emptyList(),
            language = null,
            contentAccess = ContentAccess.Open,
            note = null,
            thumbnail = null,
            stats = ChapterStats(),
            hasMusic = false,
            lastModifiedAt = 0,
            version = 1,
            memo = JsonObject.EMPTY,
        )
    }
}

fun String?.toChapterNumber(): Double {
    return this?.takeIf(Chapter.numberPattern::matches)?.let(ChapterRecognition::toDouble) ?: -1.0
}

fun List<String>.toScanlator(): String? = joinToString().ifEmpty { null }
