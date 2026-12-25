package exh.yakuyomi

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

@Execution(ExecutionMode.CONCURRENT)
class DualOcrMergeTest {

    private fun read(text: String, confidence: Float) = DualOcrMerge.Read(text, confidence)

    @Test
    fun `only blank or uncertain primary reads need verification`() {
        DualOcrMerge.needsVerification(read("", 0.99f)) shouldBe true
        DualOcrMerge.needsVerification(read("hello", 0.5f)) shouldBe true
        DualOcrMerge.needsVerification(read("hello", 0.9f)) shouldBe false
    }

    @Test
    fun `a stronger secondary read wins over a weak primary read`() {
        DualOcrMerge.pick(read("hell0", 0.6f), read("hello", 0.9f)) shouldBe read("hello", 0.9f)
    }

    @Test
    fun `a confident primary read is not overwritten`() {
        DualOcrMerge.pick(read("hello", 0.95f), read("hell0", 0.8f)) shouldBe read("hello", 0.95f)
    }

    @Test
    fun `a blank primary read accepts a non-blank secondary read`() {
        DualOcrMerge.pick(read("", 0f), read("hello", 0.6f)) shouldBe read("hello", 0.6f)
    }

    @Test
    fun `a blank secondary read never clears the primary read`() {
        DualOcrMerge.pick(read("hello", 0.4f), read("", 0.99f)) shouldBe read("hello", 0.4f)
    }
}
