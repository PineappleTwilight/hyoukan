package eu.kanade.tachiyomi.ui.reader.viewer.novel

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

@Execution(ExecutionMode.CONCURRENT)
class TtsQueueTest {
    @Test
    fun `start speaks the first chunk`() {
        val queue = TtsQueue()

        queue.start(listOf("one", "two")) shouldBe TtsStep.Speak("one")
        queue.active shouldBe true
        queue.paused shouldBe false
    }

    @Test
    fun `completions advance through the document and end it`() {
        val queue = TtsQueue()
        queue.start(listOf("one", "two"))

        queue.onDone() shouldBe TtsStep.Speak("two")
        queue.onDone() shouldBe TtsStep.DocumentEnd
        queue.active shouldBe false
    }

    @Test
    fun `an empty document ends immediately`() {
        TtsQueue().start(emptyList()) shouldBe TtsStep.DocumentEnd
    }

    @Test
    fun `a paused queue ignores the late completion of the interrupted chunk`() {
        val queue = TtsQueue()
        queue.start(listOf("one", "two"))

        queue.pause() shouldBe true
        queue.onDone() shouldBe TtsStep.None
        queue.paused shouldBe true
    }

    @Test
    fun `resume repeats the interrupted chunk instead of skipping it`() {
        val queue = TtsQueue()
        queue.start(listOf("one", "two"))
        queue.pause()

        queue.resume() shouldBe TtsStep.Speak("one")
        queue.onDone() shouldBe TtsStep.Speak("two")
    }

    @Test
    fun `pause and resume are no-ops when nothing is speaking`() {
        val queue = TtsQueue()

        queue.pause() shouldBe false
        queue.resume() shouldBe null
    }

    @Test
    fun `a stopped queue ignores late callbacks`() {
        val queue = TtsQueue()
        queue.start(listOf("one"))

        queue.stop()

        queue.onDone() shouldBe TtsStep.None
        queue.active shouldBe false
    }
}
