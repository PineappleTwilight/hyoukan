package eu.kanade.tachiyomi.data.library

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.service.ChapterRecognition

@Execution(ExecutionMode.CONCURRENT)
class LibraryUpdateNotificationPolicyTest {

    private fun chapter(id: Long, number: Double, scanlator: String = "Group") = Chapter.create().copy(
        id = id,
        number = ChapterRecognition.fromDouble(number),
        scanlators = listOf(scanlator),
    )

    private fun List<Chapter>.notifiable() =
        notifiableReleases(Chapter::chapterNumber, Chapter::isRecognizedNumber)

    @Test
    fun `same chapter from two scanlators is one release`() {
        val chapters = listOf(
            chapter(1, 5.0, "GroupA"),
            chapter(2, 5.0, "GroupB"),
        )

        chapters.notifiable().map { it.id } shouldBe listOf(1L)
    }

    @Test
    fun `decimal chapters do not notify`() {
        val chapters = listOf(
            chapter(1, 10.0),
            chapter(2, 10.5),
            chapter(3, 0.5),
        )

        chapters.notifiable().map { it.id } shouldBe listOf(1L)
    }

    @Test
    fun `unrecognized numbers are kept`() {
        val chapters = listOf(
            chapter(1, -1.0).copy(number = "Omake"),
            chapter(2, -1.0).copy(number = "Extra"),
        )

        chapters.notifiable().map { it.id } shouldBe listOf(1L, 2L)
    }

    @Test
    fun `order is preserved`() {
        val chapters = listOf(
            chapter(1, 7.0),
            chapter(2, 6.5),
            chapter(3, 7.0),
            chapter(4, 6.0),
        )

        chapters.notifiable().map { it.id } shouldBe listOf(1L, 4L)
    }

    @Test
    fun `empty list stays empty`() {
        emptyList<Chapter>().notifiable() shouldBe emptyList()
    }
}
