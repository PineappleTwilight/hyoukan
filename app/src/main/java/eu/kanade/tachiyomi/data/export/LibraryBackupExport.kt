package eu.kanade.tachiyomi.data.export

import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import eu.kanade.tachiyomi.data.backup.models.BackupChapter
import eu.kanade.tachiyomi.data.backup.models.BackupHistory
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.backup.models.BackupSource
import eu.kanade.tachiyomi.data.backup.models.BackupTracking
import tachiyomi.domain.category.model.Category

/**
 * The one mapping from this app's backup models to the portable schema in [LibraryBackupFormat].
 *
 * The numbers that differ between the apps are dropped here and decided per target afterwards
 * ([LibraryBackupFormat.Manga.forTarget]): this file only carries what the source row has.
 */

internal fun BackupManga.toLibraryBackup(categoryOrderById: Map<Long, Long>): LibraryBackupFormat.Manga =
    LibraryBackupFormat.Manga(
        source = source,
        url = url,
        title = title,
        artist = artist,
        author = author,
        description = description,
        genre = genre,
        status = status,
        thumbnailUrl = thumbnailUrl,
        dateAdded = dateAdded,
        viewer = viewer,
        chapters = chapters.map { it.toLibraryBackup() },
        // `categories` holds per-parent sort values, which subcategories make ambiguous; the
        // entry ids are the real membership, and the target gets renumbered unique order keys.
        categories = categoryIds.mapNotNull(categoryOrderById::get),
        tracking = tracking.map { it.toLibraryBackup() },
        favorite = favorite,
        chapterFlags = chapterFlags,
        viewerFlags = viewer_flags,
        history = history.map { it.toLibraryBackup() },
        updateStrategy = updateStrategy.ordinal,
        lastModifiedAt = lastModifiedAt,
        favoriteModifiedAt = favoriteModifiedAt,
        excludedScanlators = excludedScanlators,
        version = version,
        notes = notes,
        initialized = initialized,
        memo = memo,
        nextUpdate = nextUpdate,
        customStatus = customStatus.takeIf { it != 0 },
        customThumbnailUrl = customThumbnailUrl,
        customTitle = customTitle,
        customArtist = customArtist,
        customAuthor = customAuthor,
        customDescription = customDescription,
        customGenre = customGenre,
    )

internal fun BackupChapter.toLibraryBackup(): LibraryBackupFormat.Chapter =
    LibraryBackupFormat.Chapter(
        url = url,
        name = name,
        scanlator = scanlator,
        read = read,
        bookmark = bookmark,
        lastPageRead = lastPageRead,
        dateFetch = dateFetch,
        dateUpload = dateUpload,
        chapterNumber = chapterNumber,
        sourceOrder = sourceOrder,
        lastModifiedAt = lastModifiedAt,
        version = version,
        memo = memo,
    )

@Suppress("DEPRECATION")
internal fun BackupTracking.toLibraryBackup(): LibraryBackupFormat.Tracking =
    LibraryBackupFormat.Tracking(
        syncId = syncId,
        libraryId = libraryId,
        mediaIdInt = mediaIdInt,
        trackingUrl = trackingUrl,
        title = title,
        lastChapterRead = lastChapterRead,
        totalChapters = totalChapters,
        score = score,
        status = status,
        startedReadingDate = startedReadingDate,
        finishedReadingDate = finishedReadingDate,
        private = private,
        mediaId = mediaId,
    )

internal fun BackupHistory.toLibraryBackup(): LibraryBackupFormat.History =
    LibraryBackupFormat.History(
        url = url,
        lastRead = lastRead,
        readDuration = readDuration,
    )

/**
 * A category with the unique order key it gets in the export. The receiving apps use that key
 * only to join a library entry to its categories (they match the name afterwards), so it must be
 * unique even though this app's per-parent sort values are not.
 */
internal fun Category.toLibraryBackup(order: Long): LibraryBackupFormat.Category =
    LibraryBackupFormat.Category(
        name = name,
        order = order,
        id = id,
        flags = flags,
    )

internal fun BackupSource.toLibraryBackup(): LibraryBackupFormat.Source =
    LibraryBackupFormat.Source(
        name = name,
        sourceId = sourceId,
    )

/** The category rows of a library, in the order the export keys them. */
internal fun List<Category>.toLibraryBackupCategories(): List<LibraryBackupFormat.Category> =
    mapIndexed { index, category -> category.toLibraryBackup(order = index.toLong()) }

/** Category id -> the unique order key [toLibraryBackupCategories] gives it. */
internal fun List<Category>.toLibraryBackupCategoryOrder(): Map<Long, Long> =
    mapIndexed { index, category -> category.id to index.toLong() }.toMap()
