package eu.kanade.tachiyomi.ui.reader.viewer.webgpu

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

@Execution(ExecutionMode.CONCURRENT)
class WebGpuChapterResidencyTest {
    private fun mayPreloadBehind(
        candidateChapterId: Long?,
        candidateIndex: Int?,
        anchorChapterId: Long? = 7L,
    ): Boolean = continuousMayPreloadBehind(candidateChapterId, candidateIndex, anchorChapterId)

    private fun retires(
        pageChapterId: Long?,
        currentChapterId: Long? = 7L,
        nextChapterId: Long? = 8L,
        onScreen: Boolean = false,
        current: Boolean = false,
        pinned: Boolean = false,
        inFlight: Boolean = false,
    ): Boolean = retiresAfterChapterChange(
        pageChapterId = pageChapterId,
        currentChapterId = currentChapterId,
        nextChapterId = nextChapterId,
        isOnScreen = onScreen,
        isCurrent = current,
        isPinned = pinned,
        isInFlight = inFlight,
    )

    @Test
    fun `the behind window stays inside the anchor's chapter`() {
        mayPreloadBehind(7L, 2) shouldBe true
        mayPreloadBehind(7L, 0) shouldBe false
        mayPreloadBehind(6L, 4) shouldBe false
        mayPreloadBehind(7L, null) shouldBe false
    }

    @Test
    fun `the current chapter and the one ahead are kept`() {
        retires(7L) shouldBe false
        retires(8L) shouldBe false
    }

    @Test
    fun `a chapter left behind retires once off screen`() {
        retires(6L) shouldBe true
        retires(5L) shouldBe true
        retires(6L, onScreen = true) shouldBe false
    }

    @Test
    fun `ordinary residency protections still apply`() {
        retires(6L, current = true) shouldBe false
        retires(6L, pinned = true) shouldBe false
        retires(6L, inFlight = true) shouldBe false
    }

    @Test
    fun `unknown identities are kept rather than guessed`() {
        retires(null) shouldBe false
        retires(6L, currentChapterId = null) shouldBe false
    }

    @Test
    fun `the last chapter has no next chapter to keep`() {
        retires(6L, nextChapterId = null) shouldBe true
        retires(7L, nextChapterId = null) shouldBe false
    }

    @Test
    fun `scrolling back keeps the chapter behind`() {
        mayRetireDepartedChapters(1) shouldBe true
        mayRetireDepartedChapters(0) shouldBe true
        mayRetireDepartedChapters(-1) shouldBe false
    }
}
