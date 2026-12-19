package eu.kanade.tachiyomi.data.backup.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.protobuf.ProtoNumber
import mihon.core.common.extensions.JsonObjectEmptyBytes
import tachiyomi.data.MemoColumnAdapter
import tachiyomi.domain.chapter.model.BookmarkColor
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.model.ChapterStats
import tachiyomi.domain.chapter.model.ChapterThumbnail
import tachiyomi.domain.chapter.model.ContentAccess
import tachiyomi.domain.chapter.service.ChapterRecognition
import kotlin.time.Instant

@Serializable
class BackupChapter(
    // in 1.x some of these values have different names
    // url is called key in 1.x
    @ProtoNumber(1) var url: String = "",
    @ProtoNumber(2) var name: String = "",
    @ProtoNumber(3) var scanlator: String? = null,
    @ProtoNumber(4) var read: Boolean = false,
    @ProtoNumber(5) var bookmark: Boolean = false,
    // lastPageRead is called progress in 1.x
    @ProtoNumber(6) var lastPageRead: Long = 0,
    @ProtoNumber(7) var dateFetch: Long = 0,
    @ProtoNumber(8) var dateUpload: Long = 0,
    // chapterNumber is called number is 1.x
    @ProtoNumber(9) var chapterNumber: Float = 0F,
    @ProtoNumber(10) var sourceOrder: Long = 0,
    @ProtoNumber(11) var lastModifiedAt: Long = 0,
    @ProtoNumber(12) var version: Long = 0,
    @ProtoNumber(13) var memo: ByteArray = JsonObjectEmptyBytes,
    // KMK -->
    @ProtoNumber(14) var bookmarkColor: Int = BookmarkColor.NONE.value,
    // KMK --> tachiyomix 1.7 details. The numbers start past this fork's own 14
    // (bookmarkColor), not at upstream's 14 (volume), because a fork backup is not
    // an upstream one: cross-app exchange goes through LibraryBackupFormat.
    @ProtoNumber(15) var volume: String? = null,
    @ProtoNumber(16) var number: String? = null,
    @ProtoNumber(17) var scanlators: List<String> = emptyList(),
    @ProtoNumber(18) var language: String? = null,
    @ProtoNumber(19) var contentAccess: Int = 0,
    @ProtoNumber(20) var note: String? = null,
    @ProtoNumber(21) var unlockAt: Long? = null,
    @ProtoNumber(22) var thumbnailUrl: String? = null,
    @ProtoNumber(23) var thumbnailAspectRatio: Double = 1.0,
    @ProtoNumber(24) var views: Long? = null,
    @ProtoNumber(25) var likes: Long? = null,
    @ProtoNumber(26) var hasMusic: Boolean = false,
    // KMK <--
) {
    fun toChapterImpl(): Chapter {
        return Chapter.create().copy(
            url = this@BackupChapter.url,
            name = this@BackupChapter.name,
            volume = this@BackupChapter.volume?.takeIf(Chapter.numberPattern::matches),
            number = this@BackupChapter.number?.takeIf(Chapter.numberPattern::matches)
                ?: ChapterRecognition.fromDouble(this@BackupChapter.chapterNumber.toDouble()),
            scanlators = this@BackupChapter.scanlators.ifEmpty { listOfNotNull(this@BackupChapter.scanlator) }
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct(),
            language = this@BackupChapter.language,
            contentAccess = ContentAccess.of(
                this@BackupChapter.contentAccess,
                this@BackupChapter.unlockAt?.let(Instant::fromEpochMilliseconds),
            ),
            note = this@BackupChapter.note,
            thumbnail = ChapterThumbnail.of(this@BackupChapter.thumbnailUrl, this@BackupChapter.thumbnailAspectRatio),
            stats = ChapterStats(
                views = this@BackupChapter.views?.takeIf { it >= 0 },
                likes = this@BackupChapter.likes?.takeIf { it >= 0 },
            ),
            hasMusic = this@BackupChapter.hasMusic,
            read = this@BackupChapter.read,
            bookmark = this@BackupChapter.bookmark,
            lastPageRead = this@BackupChapter.lastPageRead,
            dateFetch = this@BackupChapter.dateFetch,
            dateUpload = this@BackupChapter.dateUpload,
            sourceOrder = this@BackupChapter.sourceOrder,
            lastModifiedAt = this@BackupChapter.lastModifiedAt,
            version = this@BackupChapter.version,
            memo = MemoColumnAdapter.decode(this@BackupChapter.memo),
            // KMK -->
            bookmarkColor = BookmarkColor.fromValue(this@BackupChapter.bookmarkColor.toLong()),
            // KMK <--
        )
    }
}

// KMK: parameters in the chapter table's column order, as every chapter query projects them
val backupChapterMapper = {
        _: Long,
        _: Long,
        url: String,
        name: String,
        // KMK --> tachiyomix 1.7 source data
        scanlators: List<String>,
        volume: String?,
        number: String?,
        language: String?,
        contentAccess: Long,
        unlockAt: Instant?,
        note: String?,
        thumbnail: ChapterThumbnail?,
        stats: ChapterStats,
        hasMusic: Boolean,
        // KMK <--
        dateUpload: Long,
        sourceOrder: Long,
        memo: JsonObject,
        read: Boolean,
        bookmark: Boolean,
        // KMK --> bookmark_color
        bookmarkColor: Long,
        // KMK <--
        lastPageRead: Long,
        dateFetch: Long,
        // SY --> the sync-era columns this fork still ships
        lastModifiedAt: Long,
        version: Long,
        _: Long,
    // SY <--
    ->
    BackupChapter(
        url = url,
        name = name,
        scanlator = scanlators.joinToString().ifEmpty { null },
        chapterNumber = number.toChapterNumberLegacy().toFloat(),
        volume = volume,
        number = number,
        scanlators = scanlators,
        language = language,
        contentAccess = contentAccess.toInt(),
        note = note,
        unlockAt = unlockAt?.toEpochMilliseconds(),
        thumbnailUrl = thumbnail?.url,
        thumbnailAspectRatio = thumbnail?.aspectRatio ?: 1.0,
        views = stats.views,
        likes = stats.likes,
        hasMusic = hasMusic,
        read = read,
        bookmark = bookmark,
        lastPageRead = lastPageRead,
        dateFetch = dateFetch,
        dateUpload = dateUpload,
        sourceOrder = sourceOrder,
        lastModifiedAt = lastModifiedAt,
        version = version,
        memo = MemoColumnAdapter.encode(memo),
        // KMK -->
        bookmarkColor = bookmarkColor.toInt(),
        // KMK <--
    )
}

private fun String?.toChapterNumberLegacy(): Double =
    this?.takeIf(Chapter.numberPattern::matches)?.let(ChapterRecognition::toDouble) ?: -1.0
