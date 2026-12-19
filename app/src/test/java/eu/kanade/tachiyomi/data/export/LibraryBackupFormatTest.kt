package eu.kanade.tachiyomi.data.export

import eu.kanade.tachiyomi.data.backup.create.BackupStreamWrite
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import okio.Buffer
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

/**
 * Issue #194: a Hyoukan backup restored on Mihon fails as "corrupted" because the two schemas use
 * the same field numbers for different types. The mirrors below are written independently from
 * each app's own models (mihonapp/mihon and komikku-app/komikku, `data/backup/models`) - the
 * export has to decode against them, while the fork-shaped message must not.
 */
@Execution(ExecutionMode.CONCURRENT)
class LibraryBackupFormatTest {

    private val entry = LibraryBackupFormat.Manga(
        source = 42,
        url = "/manga/1",
        title = "First Series",
        artist = "Artist",
        author = "Writer",
        description = "About it",
        genre = listOf("Action"),
        status = 1,
        chapters = listOf(
            LibraryBackupFormat.Chapter(
                url = "/chapter/1",
                name = "Chapter 1",
                scanlator = "Team",
                read = true,
                lastPageRead = 12,
                chapterNumber = 1.5f,
                lastModifiedAt = 77,
                version = 3,
                memo = byteArrayOf(1, 2),
            ),
        ),
        categories = listOf(0),
        tracking = listOf(LibraryBackupFormat.Tracking(syncId = 2, libraryId = 9, mediaId = 1000)),
        history = listOf(LibraryBackupFormat.History(url = "/chapter/1", lastRead = 123)),
        chapterFlags = 5,
        viewerFlags = 7,
        lastModifiedAt = 777,
        version = 4,
        nextUpdate = 555,
        memo = byteArrayOf(9),
        customTitle = "Edited title",
    )

    private val categories = listOf(
        LibraryBackupFormat.Category(name = "Reading", order = 0, id = 10),
        LibraryBackupFormat.Category(name = "Finished", order = 1, id = 11),
    )

    @Test
    fun `a mihon export decodes with mihon's schema`() {
        val bytes = backupFile(
            target = LibraryBackupFormat.Target.MIHON,
            mangas = listOf(entry),
            categories = categories,
            sources = listOf(LibraryBackupFormat.Source(name = "Source", sourceId = 42)),
        )

        val backup = ProtoBuf.decodeFromByteArray(MihonBackup.serializer(), bytes)
        val manga = backup.backupManga.single()

        manga.source shouldBe 42
        manga.url shouldBe "/manga/1"
        manga.title shouldBe "First Series"
        manga.genre shouldBe listOf("Action")
        // 113 is Mihon's next update; the fork's own 113 means last update.
        manga.nextUpdate shouldBe 555
        manga.favorite shouldBe true
        manga.chapters.single().name shouldBe "Chapter 1"
        manga.chapters.single().lastPageRead shouldBe 12
        manga.tracking.single().libraryId shouldBe 9
        manga.history.single().lastRead shouldBe 123
        // The category order key joins the entry to its category by name on restore.
        manga.categories shouldBe listOf(0)
        backup.backupCategories.map { it.name } shouldBe listOf("Reading", "Finished")
        backup.backupSources.single().sourceId shouldBe 42
    }

    @Test
    fun `a komikku export decodes with komikku's schema`() {
        val bytes = LibraryBackupFormat.encodeEntry(
            target = LibraryBackupFormat.Target.KOMIKKU,
            manga = entry,
        )

        val manga = ProtoBuf.decodeFromByteArray(KomikkuBackupManga.serializer(), bytes)

        manga.title shouldBe "First Series"
        // Komikku knows 106/109, which Mihon leaves unassigned.
        manga.lastModifiedAt shouldBe 777
        manga.version shouldBe 4
        manga.customTitle shouldBe "Edited title"
        manga.chapters.single().lastModifiedAt shouldBe 77
        manga.chapters.single().version shouldBe 3
    }

    @Test
    fun `the fork's own next update field is what mihon cannot decode`() {
        // What a native Hyoukan backup writes at 114/115: next update as a Long and the fetch
        // interval as an Int, where Mihon reads alt titles and the banner.
        val forkShaped = ForkShapedManga(
            source = 1,
            url = "/manga/1",
            nextUpdate = 123,
            fetchInterval = 24,
        )
        val bytes = ProtoBuf.encodeToByteArray(ForkShapedManga.serializer(), forkShaped)

        runCatching { ProtoBuf.decodeFromByteArray(MihonBackupManga.serializer(), bytes) }
            .exceptionOrNull()
            .shouldBeInstanceOf<SerializationException>()
    }

    @Test
    fun `the fork's bookmark colour is what mihon cannot decode in a chapter`() {
        val forkShaped = ForkShapedChapter(url = "/chapter/1", name = "Chapter 1", bookmarkColor = 2)
        val bytes = ProtoBuf.encodeToByteArray(ForkShapedChapter.serializer(), forkShaped)

        runCatching { ProtoBuf.decodeFromByteArray(MihonBackupChapter.serializer(), bytes) }
            .exceptionOrNull()
            .shouldBeInstanceOf<SerializationException>()
    }

    @Test
    fun `the target decides which app-only fields are written`() {
        val mihon = entry.forTarget(LibraryBackupFormat.Target.MIHON)
        mihon.nextUpdate shouldBe 555
        mihon.lastModifiedAt shouldBe null
        mihon.version shouldBe null
        mihon.customTitle shouldBe null
        mihon.chapters.single().lastModifiedAt shouldBe null
        mihon.chapters.single().version shouldBe null

        val komikku = entry.forTarget(LibraryBackupFormat.Target.KOMIKKU)
        komikku.nextUpdate shouldBe null
        komikku.lastModifiedAt shouldBe 777
        komikku.version shouldBe 4
        komikku.customTitle shouldBe "Edited title"
        komikku.chapters.single().lastModifiedAt shouldBe 77
    }

    @Test
    fun `required fields are written even when empty`() {
        // Mihon declares source/url without defaults: a field equal to its default is omitted in
        // proto3, so an empty url must still be on the wire or the restore rejects the entry.
        val bytes = LibraryBackupFormat.encodeEntry(
            target = LibraryBackupFormat.Target.MIHON,
            manga = LibraryBackupFormat.Manga(source = 0, url = ""),
        )

        val manga = ProtoBuf.decodeFromByteArray(MihonBackupManga.serializer(), bytes)
        manga.source shouldBe 0
        manga.url shouldBe ""
    }

    /**
     * The file exactly as the exporter writes it: each entry framed as a field-1 record, then the
     * rest. The framing is the production writer, so this also pins the streaming path.
     */
    private fun backupFile(
        target: LibraryBackupFormat.Target,
        mangas: List<LibraryBackupFormat.Manga>,
        categories: List<LibraryBackupFormat.Category> = emptyList(),
        sources: List<LibraryBackupFormat.Source> = emptyList(),
    ): ByteArray {
        val buffer = Buffer()
        val write = BackupStreamWrite(buffer)
        mangas.forEach { write.writeEntry(LibraryBackupFormat.encodeEntry(target, it)) }
        write.writeRest(LibraryBackupFormat.encodeRest(categories, sources))
        return buffer.readByteArray()
    }

    // ---- independent schema mirrors ---------------------------------------------------------

    @Serializable
    private class MihonBackup(
        @ProtoNumber(1) val backupManga: List<MihonBackupManga> = emptyList(),
        @ProtoNumber(2) val backupCategories: List<MihonBackupCategory> = emptyList(),
        @ProtoNumber(101) val backupSources: List<MihonBackupSource> = emptyList(),
    )

    @Serializable
    private class MihonBackupManga(
        @ProtoNumber(1) val source: Long,
        @ProtoNumber(2) val url: String,
        @ProtoNumber(3) val title: String = "",
        @ProtoNumber(7) val genre: List<String> = emptyList(),
        @ProtoNumber(13) val dateAdded: Long = 0,
        @ProtoNumber(14) val viewer: Int = 0,
        @ProtoNumber(16) val chapters: List<MihonBackupChapter> = emptyList(),
        @ProtoNumber(17) val categories: List<Long> = emptyList(),
        @ProtoNumber(18) val tracking: List<MihonBackupTracking> = emptyList(),
        @ProtoNumber(100) val favorite: Boolean = true,
        @ProtoNumber(101) val chapterFlags: Int = 0,
        @ProtoNumber(103) val viewerFlags: Int? = null,
        @ProtoNumber(104) val history: List<MihonBackupHistory> = emptyList(),
        @ProtoNumber(105) val updateStrategy: Int = 0,
        @ProtoNumber(107) val favoriteModifiedAt: Long? = null,
        @ProtoNumber(108) val excludedScanlators: List<String> = emptyList(),
        @ProtoNumber(110) val notes: String = "",
        @ProtoNumber(111) val initialized: Boolean = false,
        @ProtoNumber(112) val memo: ByteArray = ByteArray(0),
        @ProtoNumber(113) val nextUpdate: Long = 0,
        @ProtoNumber(114) val altTitles: List<String> = emptyList(),
        @ProtoNumber(115) val banner: String? = null,
    )

    @Serializable
    private class MihonBackupChapter(
        @ProtoNumber(1) val url: String,
        @ProtoNumber(2) val name: String,
        @ProtoNumber(3) val scanlator: String? = null,
        @ProtoNumber(4) val read: Boolean = false,
        @ProtoNumber(5) val bookmark: Boolean = false,
        @ProtoNumber(6) val lastPageRead: Long = 0,
        @ProtoNumber(7) val dateFetch: Long = 0,
        @ProtoNumber(8) val dateUpload: Long = 0,
        @ProtoNumber(9) val chapterNumber: Float = 0F,
        @ProtoNumber(10) val sourceOrder: Long = 0,
        @ProtoNumber(13) val memo: ByteArray = ByteArray(0),
        @ProtoNumber(14) val volume: String? = null,
    )

    @Serializable
    private class MihonBackupTracking(
        @ProtoNumber(1) val syncId: Int,
        @ProtoNumber(2) val libraryId: Long,
        @ProtoNumber(3) val mediaIdInt: Int = 0,
        @ProtoNumber(4) val trackingUrl: String = "",
        @ProtoNumber(6) val lastChapterRead: Float = 0F,
        @ProtoNumber(100) val mediaId: Long = 0,
    )

    @Serializable
    private class MihonBackupHistory(
        @ProtoNumber(1) val url: String,
        @ProtoNumber(2) val lastRead: Long,
        @ProtoNumber(3) val readDuration: Long = 0,
    )

    @Serializable
    private class MihonBackupCategory(
        @ProtoNumber(1) val name: String,
        @ProtoNumber(2) val order: Long = 0,
        @ProtoNumber(3) val id: Long = 0,
        @ProtoNumber(100) val flags: Long = 0,
    )

    @Serializable
    private class MihonBackupSource(
        @ProtoNumber(1) val name: String = "",
        @ProtoNumber(2) val sourceId: Long,
        @ProtoNumber(3) val language: String = "",
    )

    @Serializable
    private class KomikkuBackupManga(
        @ProtoNumber(1) val source: Long,
        @ProtoNumber(2) val url: String,
        @ProtoNumber(3) val title: String = "",
        @ProtoNumber(7) val genre: List<String> = emptyList(),
        @ProtoNumber(13) val dateAdded: Long = 0,
        @ProtoNumber(14) val viewer: Int = 0,
        @ProtoNumber(16) val chapters: List<KomikkuBackupChapter> = emptyList(),
        @ProtoNumber(17) val categories: List<Long> = emptyList(),
        @ProtoNumber(18) val tracking: List<KomikkuBackupTracking> = emptyList(),
        @ProtoNumber(100) val favorite: Boolean = true,
        @ProtoNumber(101) val chapterFlags: Int = 0,
        @ProtoNumber(103) val viewerFlags: Int? = null,
        @ProtoNumber(104) val history: List<KomikkuBackupHistory> = emptyList(),
        @ProtoNumber(105) val updateStrategy: Int = 0,
        @ProtoNumber(106) val lastModifiedAt: Long = 0,
        @ProtoNumber(107) val favoriteModifiedAt: Long? = null,
        @ProtoNumber(108) val excludedScanlators: List<String> = emptyList(),
        @ProtoNumber(109) val version: Long = 0,
        @ProtoNumber(110) val notes: String = "",
        @ProtoNumber(111) val initialized: Boolean = false,
        @ProtoNumber(112) val memo: ByteArray = ByteArray(0),
        @ProtoNumber(602) val customStatus: Int = 0,
        @ProtoNumber(603) val customThumbnailUrl: String? = null,
        @ProtoNumber(800) val customTitle: String? = null,
    )

    @Serializable
    private class KomikkuBackupChapter(
        @ProtoNumber(1) val url: String,
        @ProtoNumber(2) val name: String,
        @ProtoNumber(3) val scanlator: String? = null,
        @ProtoNumber(4) val read: Boolean = false,
        @ProtoNumber(5) val bookmark: Boolean = false,
        @ProtoNumber(6) val lastPageRead: Long = 0,
        @ProtoNumber(7) val dateFetch: Long = 0,
        @ProtoNumber(8) val dateUpload: Long = 0,
        @ProtoNumber(9) val chapterNumber: Float = 0F,
        @ProtoNumber(10) val sourceOrder: Long = 0,
        @ProtoNumber(11) val lastModifiedAt: Long = 0,
        @ProtoNumber(12) val version: Long = 0,
        @ProtoNumber(13) val memo: ByteArray = ByteArray(0),
    )

    @Serializable
    private class KomikkuBackupTracking(
        @ProtoNumber(1) val syncId: Int,
        @ProtoNumber(2) val libraryId: Long,
        @ProtoNumber(100) val mediaId: Long = 0,
    )

    @Serializable
    private class KomikkuBackupHistory(
        @ProtoNumber(1) val url: String,
        @ProtoNumber(2) val lastRead: Long,
        @ProtoNumber(3) val readDuration: Long = 0,
    )

    /** What this fork's own backup writes at the numbers Mihon reassigned. */
    @Serializable
    private class ForkShapedManga(
        @ProtoNumber(1) val source: Long = 0,
        @ProtoNumber(2) val url: String = "",
        @ProtoNumber(113) val lastUpdate: Long = 0,
        @ProtoNumber(114) val nextUpdate: Long = 0,
        @ProtoNumber(115) val fetchInterval: Int = 0,
    )

    @Serializable
    private class ForkShapedChapter(
        @ProtoNumber(1) val url: String = "",
        @ProtoNumber(2) val name: String = "",
        @ProtoNumber(14) val bookmarkColor: Int = 0,
    )
}
