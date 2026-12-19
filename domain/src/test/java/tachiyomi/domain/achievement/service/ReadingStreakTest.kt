package tachiyomi.domain.achievement.service

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

@Execution(ExecutionMode.CONCURRENT)
class ReadingStreakTest {

    @Test
    fun `consecutive days ending today count in full`() {
        readingStreak(listOf(1L, 2L, 3L), today = 3L) shouldBe 3
    }

    @Test
    fun `unsorted input is ordered first`() {
        readingStreak(listOf(3L, 1L, 2L), today = 3L) shouldBe 3
    }

    @Test
    fun `one missed day is tolerated`() {
        readingStreak(listOf(1L, 3L, 4L), today = 4L) shouldBe 3
    }

    @Test
    fun `two missed days end the streak`() {
        readingStreak(listOf(1L, 4L), today = 4L) shouldBe 1
    }

    @Test
    fun `future days and duplicates are ignored`() {
        readingStreak(listOf(2L, 2L, 3L, 9L), today = 3L) shouldBe 2
    }

    @Test
    fun `no history is no streak`() {
        readingStreak(emptyList(), today = 10L) shouldBe 0
    }
}
