package eu.kanade.tachiyomi.data.backup

import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.matchers.types.shouldBeSameInstanceAs
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import java.io.IOException

/**
 * Issue #194, the restore direction: a Mihon backup writes `BackupManga` 114/115 and chapter 14
 * as types this fork does not declare, and the entry used to fail as a whole. The mirrors are
 * written independently from both apps' models; the fork's own shape must pass through untouched.
 */
@Execution(ExecutionMode.CONCURRENT)
class BackupEntryCompatTest {

    @Test
    fun `mihon's alt titles, banner and volume are dropped and the entry still decodes`() {
        val foreign = ProtoBuf.encodeToByteArray(
            MihonManga.serializer(),
            MihonManga(
                source = 42,
                url = "/manga/1",
                title = "Series",
                chapters = listOf(MihonChapter(url = "/ch/1", name = "Chapter 1", volume = "2")),
                altTitles = listOf("Alt one", "Alt two"),
                banner = "https://example.com/banner.jpg",
            ),
        )

        val sanitized = removeForeignFieldShapes(foreign)

        val manga = ProtoBuf.decodeFromByteArray(ForkManga.serializer(), sanitized)
        manga.source shouldBe 42
        manga.url shouldBe "/manga/1"
        manga.title shouldBe "Series"
        manga.nextUpdate shouldBe 0
        manga.fetchInterval shouldBe 0
        manga.chapters.single().url shouldBe "/ch/1"
        manga.chapters.single().name shouldBe "Chapter 1"
        manga.chapters.single().bookmarkColor shouldBe 0
    }

    @Test
    fun `the fork's own shape is returned untouched`() {
        val own = ProtoBuf.encodeToByteArray(
            ForkManga.serializer(),
            ForkManga(
                source = 1,
                url = "/manga/1",
                chapters = listOf(ForkChapter(url = "/ch/1", name = "Chapter 1", bookmarkColor = 2)),
                nextUpdate = 5,
                fetchInterval = 7,
            ),
        )

        val sanitized = removeForeignFieldShapes(own)

        // No copy at all: the scan decides, and a Hyoukan backup keeps its exact bytes.
        sanitized shouldBeSameInstanceAs own
        val manga = ProtoBuf.decodeFromByteArray(ForkManga.serializer(), sanitized)
        manga.nextUpdate shouldBe 5
        manga.fetchInterval shouldBe 7
        manga.chapters.single().bookmarkColor shouldBe 2
    }

    @Test
    fun `only the foreign record of a shared number is dropped`() {
        // The same field number twice: this fork's varint next update and Mihon's string alt
        // title. The varint must survive.
        val mixed = ProtoBuf.encodeToByteArray(ForkManga.serializer(), ForkManga(nextUpdate = 5)) +
            ProtoBuf.encodeToByteArray(MihonManga.serializer(), MihonManga(altTitles = listOf("x")))

        val manga = ProtoBuf.decodeFromByteArray(ForkManga.serializer(), removeForeignFieldShapes(mixed))

        manga.nextUpdate shouldBe 5
    }

    @Test
    fun `a truncated payload is an IO error, not a crash`() {
        // A field-1 record claims five bytes but the message ends.
        runCatching { removeForeignFieldShapes(byteArrayOf(0x0A, 0x05)) }
            .exceptionOrNull()
            .shouldBeInstanceOf<IOException>()
    }

    // ---- independent schema mirrors ---------------------------------------------------------

    @Serializable
    private class MihonManga(
        @ProtoNumber(1) val source: Long = 0,
        @ProtoNumber(2) val url: String = "",
        @ProtoNumber(3) val title: String = "",
        @ProtoNumber(16) val chapters: List<MihonChapter> = emptyList(),
        @ProtoNumber(114) val altTitles: List<String> = emptyList(),
        @ProtoNumber(115) val banner: String? = null,
    )

    @Serializable
    private class MihonChapter(
        @ProtoNumber(1) val url: String = "",
        @ProtoNumber(2) val name: String = "",
        @ProtoNumber(14) val volume: String? = null,
    )

    @Serializable
    private class ForkManga(
        @ProtoNumber(1) val source: Long = 0,
        @ProtoNumber(2) val url: String = "",
        @ProtoNumber(3) val title: String = "",
        @ProtoNumber(16) val chapters: List<ForkChapter> = emptyList(),
        @ProtoNumber(114) val nextUpdate: Long = 0,
        @ProtoNumber(115) val fetchInterval: Int = 0,
    )

    @Serializable
    private class ForkChapter(
        @ProtoNumber(1) val url: String = "",
        @ProtoNumber(2) val name: String = "",
        @ProtoNumber(14) val bookmarkColor: Int = 0,
    )
}
