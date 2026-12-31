package eu.kanade.domain.chapter.model

import eu.kanade.tachiyomi.data.database.models.ChapterImpl
import eu.kanade.tachiyomi.source.model.SChapter
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.model.ChapterStats
import tachiyomi.domain.chapter.model.ChapterThumbnail
import tachiyomi.domain.chapter.model.ContentAccess
import kotlin.time.Instant
import eu.kanade.tachiyomi.data.database.models.Chapter as DbChapter

// TODO: Remove when all deps are migrated
fun Chapter.toSChapter(): SChapter {
    return SChapter.create().also {
        it.url = url
        it.name = name
        it.date_upload = dateUpload
        it.volume = volume
        it.number = number
        it.scanlators = scanlators
        it.language = language
        it.contentAccess = contentAccess.toSChapter()
        it.note = note
        it.thumbnail = thumbnail?.toSChapter()
        it.stats = SChapter.Stats(stats.views, stats.likes)
        it.hasMusic = hasMusic
        it.memo = memo
    }
}

fun Chapter.copyFromSChapter(sChapter: SChapter): Chapter {
    return this.copy(
        name = sChapter.name,
        url = sChapter.url,
        dateUpload = sChapter.date_upload,
        volume = sChapter.volume,
        number = sChapter.number,
        scanlators = sChapter.scanlators.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
        language = sChapter.language,
        contentAccess = sChapter.contentAccess.toDomain(),
        note = sChapter.note,
        thumbnail = sChapter.thumbnail?.let { ChapterThumbnail.of(it.url, it.aspectRatio) },
        stats = ChapterStats(
            views = sChapter.stats.views?.takeIf { it >= 0 },
            likes = sChapter.stats.likes?.takeIf { it >= 0 },
        ),
        hasMusic = sChapter.hasMusic,
        memo = sChapter.memo,
    )
}

private fun ChapterThumbnail.toSChapter(): SChapter.Thumbnail = SChapter.Thumbnail(url, aspectRatio)

private fun SChapter.ContentAccess.toDomain(): ContentAccess = when (this) {
    SChapter.ContentAccess.Open -> ContentAccess.Open
    SChapter.ContentAccess.Unlocked -> ContentAccess.Unlocked
    SChapter.ContentAccess.Locked -> ContentAccess.Locked
    // Stored in milliseconds, so a finer time would read back as a change on every sync
    is SChapter.ContentAccess.Scheduled -> ContentAccess.Scheduled(
        Instant.fromEpochMilliseconds(unlockAt.toEpochMilliseconds()),
    )
}

private fun ContentAccess.toSChapter(): SChapter.ContentAccess = when (this) {
    ContentAccess.Open -> SChapter.ContentAccess.Open
    ContentAccess.Unlocked -> SChapter.ContentAccess.Unlocked
    ContentAccess.Locked -> SChapter.ContentAccess.Locked
    is ContentAccess.Scheduled -> SChapter.ContentAccess.Scheduled(unlockAt)
}

fun Chapter.toDbChapter(): DbChapter = ChapterImpl().also {
    it.id = id
    it.manga_id = mangaId
    it.url = url
    it.name = name
    it.scanlator = scanlator
    it.read = read
    it.bookmark = bookmark
    it.last_page_read = lastPageRead.toInt()
    it.date_fetch = dateFetch
    it.date_upload = dateUpload
    it.chapter_number = chapterNumber.toFloat()
    it.source_order = sourceOrder.toInt()
    it.memo = memo
    // SY -->
    it.last_modified = lastModifiedAt
    // SY <--
    // KMK --> Preserved through the legacy model, or the reader's chapter list loses them.
    it.bookmark_color = bookmarkColor.value.toLong()
    it.hasMusic = hasMusic
    // KMK <--
}
