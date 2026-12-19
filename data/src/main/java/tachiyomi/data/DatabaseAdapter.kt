package tachiyomi.data

import app.cash.sqldelight.ColumnAdapter
import eu.kanade.tachiyomi.source.model.UpdateStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.util.Date
import kotlin.time.Instant

object DateColumnAdapter : ColumnAdapter<Date, Long> {
    override fun decode(databaseValue: Long): Date = Date(databaseValue)
    override fun encode(value: Date): Long = value.time
}

// KMK --> tachiyomix 1.7 stores a chapter's scheduled unlock as an Instant.
object InstantColumnAdapter : ColumnAdapter<Instant, Long> {
    override fun decode(databaseValue: Long): Instant = Instant.fromEpochMilliseconds(databaseValue)
    override fun encode(value: Instant): Long = value.toEpochMilliseconds()
}
// KMK <--

private const val LIST_OF_STRINGS_SEPARATOR = ", "
object StringListColumnAdapter : ColumnAdapter<List<String>, String> {
    override fun decode(databaseValue: String) = if (databaseValue.isEmpty()) {
        emptyList()
    } else {
        databaseValue.split(LIST_OF_STRINGS_SEPARATOR)
    }
    override fun encode(value: List<String>) = value.joinToString(
        separator = LIST_OF_STRINGS_SEPARATOR,
    )
}

object UpdateStrategyColumnAdapter : ColumnAdapter<UpdateStrategy, Long> {
    override fun decode(databaseValue: Long): UpdateStrategy =
        UpdateStrategy.entries.getOrElse(databaseValue.toInt()) { UpdateStrategy.ALWAYS_UPDATE }

    override fun encode(value: UpdateStrategy): Long = value.ordinal.toLong()
}

object MemoColumnAdapter : ColumnAdapter<JsonObject, ByteArray> {
    override fun decode(databaseValue: ByteArray): JsonObject {
        return Json.decodeFromString<JsonObject>(databaseValue.decodeToString())
    }

    override fun encode(value: JsonObject): ByteArray {
        return value.toString().encodeToByteArray()
    }
}

// KMK --> tachiyomix 1.7 columns. JSON rather than the shared ", " join, because a scanlator
// name may itself contain ", " and a list that comes back split would silently rename chapters.
private val jsonColumnAdapter = Json { ignoreUnknownKeys = true }

object StringListJsonColumnAdapter : ColumnAdapter<List<String>, String> {
    override fun decode(databaseValue: String): List<String> = if (databaseValue.isEmpty()) {
        emptyList()
    } else {
        jsonColumnAdapter.decodeFromString(databaseValue)
    }

    override fun encode(value: List<String>): String = jsonColumnAdapter.encodeToString(value)
}

object ChapterStatsColumnAdapter : ColumnAdapter<tachiyomi.domain.chapter.model.ChapterStats, String> {
    override fun decode(databaseValue: String): tachiyomi.domain.chapter.model.ChapterStats =
        jsonColumnAdapter.decodeFromString(databaseValue)

    override fun encode(value: tachiyomi.domain.chapter.model.ChapterStats): String =
        jsonColumnAdapter.encodeToString(value)
}

object ChapterThumbnailColumnAdapter : ColumnAdapter<tachiyomi.domain.chapter.model.ChapterThumbnail, String> {
    override fun decode(databaseValue: String): tachiyomi.domain.chapter.model.ChapterThumbnail =
        jsonColumnAdapter.decodeFromString(databaseValue)

    override fun encode(value: tachiyomi.domain.chapter.model.ChapterThumbnail): String =
        jsonColumnAdapter.encodeToString(value)
}

object MangaRatingColumnAdapter : ColumnAdapter<tachiyomi.domain.manga.model.MangaRating, String> {
    override fun decode(databaseValue: String): tachiyomi.domain.manga.model.MangaRating =
        jsonColumnAdapter.decodeFromString(databaseValue)

    override fun encode(value: tachiyomi.domain.manga.model.MangaRating): String =
        jsonColumnAdapter.encodeToString(value)
}

object MangaStatsColumnAdapter : ColumnAdapter<tachiyomi.domain.manga.model.MangaStats, String> {
    override fun decode(databaseValue: String): tachiyomi.domain.manga.model.MangaStats =
        jsonColumnAdapter.decodeFromString(databaseValue)

    override fun encode(value: tachiyomi.domain.manga.model.MangaStats): String =
        jsonColumnAdapter.encodeToString(value)
}

object ExternalLinksColumnAdapter :
    ColumnAdapter<List<tachiyomi.domain.manga.model.ExternalLink>, String> {
    override fun decode(databaseValue: String): List<tachiyomi.domain.manga.model.ExternalLink> =
        jsonColumnAdapter.decodeFromString(databaseValue)

    override fun encode(value: List<tachiyomi.domain.manga.model.ExternalLink>): String =
        jsonColumnAdapter.encodeToString(value)
}

object ExtraInfoColumnAdapter : ColumnAdapter<List<tachiyomi.domain.manga.model.ExtraInfo>, String> {
    override fun decode(databaseValue: String): List<tachiyomi.domain.manga.model.ExtraInfo> =
        jsonColumnAdapter.decodeFromString(databaseValue)

    override fun encode(value: List<tachiyomi.domain.manga.model.ExtraInfo>): String =
        jsonColumnAdapter.encodeToString(value)
}

object MangaTrackersColumnAdapter :
    ColumnAdapter<Map<tachiyomi.domain.manga.model.MangaTracker, String>, String> {
    override fun decode(
        databaseValue: String,
    ): Map<tachiyomi.domain.manga.model.MangaTracker, String> =
        jsonColumnAdapter.decodeFromString<Map<String, String>>(databaseValue)
            .mapNotNull { (key, id) -> tachiyomi.domain.manga.model.MangaTracker.fromKey(key)?.let { it to id } }
            .toMap()

    override fun encode(value: Map<tachiyomi.domain.manga.model.MangaTracker, String>): String =
        jsonColumnAdapter.encodeToString(value.mapKeys { it.key.key })
}
// KMK <--
