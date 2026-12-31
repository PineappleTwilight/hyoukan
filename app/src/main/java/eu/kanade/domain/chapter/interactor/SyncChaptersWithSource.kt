package eu.kanade.domain.chapter.interactor

import dev.zacsweers.metro.Inject
import eu.kanade.domain.chapter.model.copyFromSChapter
import eu.kanade.domain.chapter.model.toSChapter
import eu.kanade.domain.manga.interactor.GetExcludedScanlators
import eu.kanade.domain.manga.interactor.UpdateManga
import eu.kanade.domain.manga.model.toSManga
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.download.DownloadProvider
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.EntryType
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.online.HttpSource
import exh.source.isEhBasedManga
import tachiyomi.data.chapter.ChapterSanitizer
import tachiyomi.domain.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.chapter.interactor.NeedsChapterUpdate
import tachiyomi.domain.chapter.interactor.UpdateChapter
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.model.NoChaptersException
import tachiyomi.domain.chapter.model.toChapterUpdate
import tachiyomi.domain.chapter.repository.ChapterRepository
import tachiyomi.domain.chapter.service.ChapterRecognition
import tachiyomi.domain.chapter.service.ChapterTombstones
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.interactor.FetchInterval
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.entryType
import tachiyomi.source.local.isLocal
import java.lang.Long.max
import java.time.ZonedDateTime
import java.util.TreeSet

@Inject
class SyncChaptersWithSource(
    private val downloadManager: DownloadManager,
    private val downloadProvider: DownloadProvider,
    private val chapterRepository: ChapterRepository,
    private val needsChapterUpdate: NeedsChapterUpdate,
    private val updateManga: UpdateManga,
    private val updateChapter: UpdateChapter,
    private val getChaptersByMangaId: GetChaptersByMangaId,
    private val getExcludedScanlators: GetExcludedScanlators,
    private val libraryPreferences: LibraryPreferences,
    private val fetchInterval: FetchInterval,
    // SY -->
    private val chapterTombstones: ChapterTombstones = ChapterTombstones { },
    // SY <--
) {

    /**
     * Method to synchronize db chapters with source ones
     *
     * @param rawSourceChapters the chapters from the source.
     * @param manga the manga the chapters belong to.
     * @param source the source the manga belongs to.
     * @return Newly added chapters
     */
    suspend fun await(
        rawSourceChapters: List<SChapter>,
        manga: Manga,
        source: Source,
        manualFetch: Boolean = false,
        fetchWindow: Pair<Long, Long> = Pair(0, 0),
    ): List<Chapter> {
        if (rawSourceChapters.isEmpty() && !source.isLocal()) {
            throw NoChaptersException()
        }

        val now = ZonedDateTime.now()
        val nowMillis = now.toInstant().toEpochMilli()

        val sourceChapters = rawSourceChapters
            .distinctBy { it.url }
            .mapIndexed { i, sChapter ->
                Chapter.create()
                    .copyFromSChapter(sChapter)
                    // KMK --> A book entry's chapter name *is* the book's own title, and a book
                    // title BEGINS with its series title — the fourth volume under "Harry Potter"
                    // is "Harry Potter and the Goblet of Fire", not a chapter-shaped name. The
                    // sanitizer below exists for chapter-shaped names ("One Piece Ch. 1000" under
                    // manga "One Piece"), where dropping the series prefix is de-noising; applied
                    // to a book it ate the series half off every title and named six volumes
                    // "and the Prisoner of Azkaban". Comic entries keep the strip.
                    // KMK <--
                    .copy(
                        name = if (manga.entryType() == EntryType.BOOK) {
                            sChapter.name
                        } else {
                            with(ChapterSanitizer) { sChapter.name.sanitize(manga.title) }
                        },
                    )
                    .copy(
                        mangaId = manga.id,
                        sourceOrder = i.toLong(),
                        // The chapter's own language, else the entry's, else the source's
                        language = (sChapter.language?.ifEmpty { null } ?: manga.language ?: source.language)
                            .lowercase(),
                    )
            }

        val dbChapters = getChaptersByMangaId.await(manga.id)

        // URL is a chapter's identity here, so both lookups below key on it instead of scanning
        // the other list per element - that was two O(db x source) passes over every entry's
        // whole chapter list. The map keeps the first row per URL, which is what find() returned
        // when the table still allowed duplicate URLs.
        val dbChaptersByUrl = HashMap<String, Chapter>(dbChapters.size)
        dbChapters.forEach { dbChapter -> dbChaptersByUrl.getOrPut(dbChapter.url) { dbChapter } }
        val sourceChapterUrls = sourceChapters.mapTo(HashSet(sourceChapters.size)) { it.url }

        // Read once here: both the sync and FetchInterval need it, and each used to query it.
        val excludedScanlators = getExcludedScanlators.await(manga.id).toHashSet()
        fun Chapter.isExcluded() = scanlators.isNotEmpty() && scanlators.all { it in excludedScanlators }

        val newChapters = mutableListOf<Chapter>()
        val updatedChapters = mutableListOf<Chapter>()
        val removedChapters = dbChapters.filterNot { it.url in sourceChapterUrls }

        // Used to not set upload date of older chapters
        // to a higher value than newer chapters
        var maxSeenUploadDate = 0L

        for (sourceChapter in sourceChapters) {
            var chapter = sourceChapter

            // Update metadata from source if necessary.
            if (source is HttpSource) {
                val sChapter = chapter.toSChapter()
                @Suppress("DEPRECATION")
                source.prepareNewChapter(sChapter, manga.toSManga())
                chapter = chapter.copyFromSChapter(sChapter)
            }

            // Recognize chapter number for the chapter, only when the source didn't give one.
            if (chapter.number == null || chapter.number == Chapter.NAN) {
                val chapterNumber = ChapterRecognition.parseChapterNumber(
                    manga.title,
                    chapter.name,
                    chapter.chapterNumber,
                )
                chapter = chapter.copy(number = ChapterRecognition.fromDouble(chapterNumber))
            }

            val dbChapter = dbChaptersByUrl[chapter.url]

            if (dbChapter == null) {
                val toAddChapter = if (chapter.dateUpload == 0L) {
                    val altDateUpload = if (maxSeenUploadDate == 0L) nowMillis else maxSeenUploadDate
                    chapter.copy(dateUpload = altDateUpload)
                } else {
                    maxSeenUploadDate = max(maxSeenUploadDate, sourceChapter.dateUpload)
                    chapter
                }
                newChapters.add(toAddChapter)
            } else {
                if (needsChapterUpdate.await(dbChapter, chapter)) {
                    val shouldRenameChapter = downloadProvider.isChapterDirNameChanged(dbChapter, chapter) &&
                        downloadManager.isChapterDownloaded(
                            dbChapter.name,
                            dbChapter.scanlator,
                            dbChapter.url,
                            // SY -->
                            // manga.title,
                            manga.ogTitle,
                            // SY <--
                            manga.source,
                        )

                    if (shouldRenameChapter) {
                        downloadManager.renameChapter(source, manga, dbChapter, chapter)
                    }

                    var toChangeChapter = dbChapter.copy(
                        name = chapter.name,
                        volume = chapter.volume,
                        number = chapter.number,
                        scanlators = chapter.scanlators,
                        language = chapter.language,
                        contentAccess = chapter.contentAccess,
                        note = chapter.note,
                        thumbnail = chapter.thumbnail,
                        stats = chapter.stats,
                        hasMusic = chapter.hasMusic,
                        sourceOrder = chapter.sourceOrder,
                        memo = chapter.memo,
                    )

                    if (chapter.dateUpload != 0L) {
                        toChangeChapter = toChangeChapter.copy(dateUpload = chapter.dateUpload)
                    }
                    updatedChapters.add(toChangeChapter)
                }
            }
        }

        // Return if there's nothing to add, delete, or update to avoid unnecessary db transactions.
        if (newChapters.isEmpty() && removedChapters.isEmpty() && updatedChapters.isEmpty()) {
            if (manualFetch || manga.fetchInterval == 0 || manga.nextUpdate < fetchWindow.first) {
                updateManga.awaitUpdateFetchInterval(
                    manga,
                    now,
                    fetchWindow,
                    // Nothing was written to the chapter table on this path, so the rows
                    // already in hand are exactly what FetchInterval would read back.
                    chapters = dbChapters,
                    excludedScanlators = excludedScanlators,
                )
            }
            return emptyList()
        }

        val changedOrDuplicateReadUrls = mutableSetOf<String>()

        val deletedChapterNumbers = TreeSet<Double>()
        val deletedReadChapterNumbers = TreeSet<Double>()
        val deletedBookmarkedChapterNumbers = TreeSet<Double>()

        val readChapterNumbers = dbChapters
            .asSequence()
            .filter { it.read && it.isRecognizedNumber }
            .map { it.chapterNumber }
            .toSet()

        removedChapters.forEach { chapter ->
            if (chapter.read) deletedReadChapterNumbers.add(chapter.chapterNumber)
            if (chapter.bookmark) deletedBookmarkedChapterNumbers.add(chapter.chapterNumber)
            deletedChapterNumbers.add(chapter.chapterNumber)
        }

        val deletedChapterNumberDateFetchMap = removedChapters.sortedByDescending { it.dateFetch }
            .associate { it.chapterNumber to it.dateFetch }

        val markDuplicateAsRead = libraryPreferences.markDuplicateReadChapterAsRead().get()
            .contains(LibraryPreferences.MARK_DUPLICATE_CHAPTER_READ_NEW)

        // Date fetch is set in such a way that the upper ones will have bigger value than the lower ones
        // Sources MUST return the chapters from most to less recent, which is common.
        var itemCount = newChapters.size
        var updatedToAdd = newChapters.map { toAddItem ->
            var chapter = toAddItem.copy(dateFetch = nowMillis + itemCount--)

            if (chapter.chapterNumber in readChapterNumbers && markDuplicateAsRead) {
                changedOrDuplicateReadUrls.add(chapter.url)
                chapter = chapter.copy(read = true)
            }

            if (!chapter.isRecognizedNumber || chapter.chapterNumber !in deletedChapterNumbers) return@map chapter

            chapter = chapter.copy(
                read = chapter.chapterNumber in deletedReadChapterNumbers,
                bookmark = chapter.chapterNumber in deletedBookmarkedChapterNumbers,
            )

            // Try to use the fetch date of the original entry to not pollute 'Updates' tab
            deletedChapterNumberDateFetchMap[chapter.chapterNumber]?.let {
                chapter = chapter.copy(dateFetch = it)
            }

            changedOrDuplicateReadUrls.add(chapter.url)

            chapter
        }

        // --> EXH (carry over reading progress)
        if (manga.isEhBasedManga()) {
            val hasNewChapters = updatedToAdd.any { it.url !in changedOrDuplicateReadUrls }
            if (hasNewChapters) {
                val max = dbChapters.maxOfOrNull { it.lastPageRead }
                if (max != null && max > 0) {
                    updatedToAdd = updatedToAdd.map {
                        if (it.url !in changedOrDuplicateReadUrls) {
                            it.copy(lastPageRead = max)
                        } else {
                            it
                        }
                    }
                }
            }
        }
        // <-- EXH

        if (removedChapters.isNotEmpty()) {
            // SY --> Source-dropped chapters must be tombstoned so they stop reappearing via SyncYomi v2.
            chapterTombstones.remember(
                removedChapters.map { ChapterTombstones.key(manga.source, manga.url, it.url) },
            )
            // SY <--
            val toDeleteIds = removedChapters.map { it.id }
            chapterRepository.removeChaptersWithIds(toDeleteIds)
        }

        if (updatedToAdd.isNotEmpty()) {
            updatedToAdd = chapterRepository.addAll(updatedToAdd)
        }

        if (updatedChapters.isNotEmpty()) {
            val chapterUpdates = updatedChapters.map { it.toChapterUpdate() }
            updateChapter.awaitAll(chapterUpdates)
        }
        // KMK: a schedule re-counts from the release this check found, which differs from a metadata
        // refresh that changed only the details of chapters already on the device (issue #81).
        // A first fetch lists the back catalogue, and chapters coming back under a deleted number
        // were out already, so neither counts as a release (ported from Mihon).
        val foundRelease = dbChapters.isNotEmpty() &&
            updatedToAdd.any { chapter ->
                !chapter.isExcluded() &&
                    !(chapter.isRecognizedNumber && chapter.chapterNumber in deletedChapterNumbers)
            }
        // One write for the schedule and last-update stamp, fed the in-memory list.
        val removedIds = removedChapters.mapTo(HashSet()) { it.id }
        val updatedById = updatedChapters.associateBy { it.id }
        val mergedChapters = dbChapters.filterNot { it.id in removedIds }
            .map { updatedById[it.id] ?: it } + updatedToAdd
        val intervalUpdate = fetchInterval.toMangaUpdate(
            manga = manga,
            dateTime = now,
            window = fetchWindow,
            chapters = mergedChapters,
            foundRelease = foundRelease,
            excludedScanlators = excludedScanlators,
        )
        updateManga.await(intervalUpdate.copy(lastUpdate = nowMillis))

        return updatedToAdd.filterNot { it.url in changedOrDuplicateReadUrls || it.isExcluded() }
    }
}
