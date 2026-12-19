package eu.kanade.tachiyomi.data.export

import eu.kanade.tachiyomi.data.backup.models.BackupChapter
import eu.kanade.tachiyomi.data.backup.models.BackupHistory
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.backup.models.BackupTracking
import eu.kanade.tachiyomi.source.model.UpdateStrategy
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import tachiyomi.domain.category.model.Category

/**
 * The database-to-portable-schema half of issue #194: which fields survive for each target, and
 * how category memberships are keyed. [LibraryBackupFormatTest] covers the wire contract.
 */
@Execution(ExecutionMode.CONCURRENT)
class LibraryBackupExportTest {

    private val categories = listOf(
        Category(id = 10, name = "Reading", order = 0, flags = 0, hidden = false),
        // A subcategory shares its parent's sort value, which is why the export renumbers.
        Category(id = 11, name = "Child", order = 0, flags = 0, hidden = false),
        Category(id = 12, name = "Finished", order = 1, flags = 0, hidden = false),
    )

    @Test
    fun `category memberships map to unique order keys`() {
        val orderById = categories.toLibraryBackupCategoryOrder()

        orderById.values.toSet().size shouldBe categories.size
        categories.toLibraryBackupCategories().map { it.order } shouldBe listOf(0L, 1L, 2L)
    }

    @Test
    fun `a mihon entry keeps mihon's fields and drops the app-only ones`() {
        val portable = manga()
            .toLibraryBackup(categories.toLibraryBackupCategoryOrder())
            .forTarget(LibraryBackupFormat.Target.MIHON)

        portable.nextUpdate shouldBe 8L
        portable.lastModifiedAt shouldBe null
        portable.version shouldBe null
        portable.customTitle shouldBe null
        portable.chapters.single().lastModifiedAt shouldBe null
        portable.chapters.single().version shouldBe null
        portable.categories shouldBe listOf(1L, 2L)
        portable.updateStrategy shouldBe UpdateStrategy.ONLY_FETCH_ONCE.ordinal
    }

    @Test
    fun `a komikku entry keeps komikku's fields and drops mihon's`() {
        val portable = manga()
            .toLibraryBackup(emptyMap())
            .forTarget(LibraryBackupFormat.Target.KOMIKKU)

        portable.nextUpdate shouldBe null
        portable.lastModifiedAt shouldBe 7L
        portable.version shouldBe 3L
        portable.customTitle shouldBe "Edited"
        portable.chapters.single().lastModifiedAt shouldBe 77L
        portable.chapters.single().version shouldBe 4L
    }

    private fun manga() = BackupManga(
        source = 42,
        url = "/manga/1",
        chapters = listOf(
            BackupChapter(url = "/ch/1", name = "Ch 1", lastModifiedAt = 77, version = 4),
        ),
        categoryIds = listOf(11, 12),
        tracking = listOf(BackupTracking(syncId = 2, libraryId = 9, private = true)),
        history = listOf(BackupHistory(url = "/ch/1", lastRead = 5)),
        updateStrategy = UpdateStrategy.ONLY_FETCH_ONCE,
        lastModifiedAt = 7,
        version = 3,
        nextUpdate = 8,
        customTitle = "Edited",
    )
}
