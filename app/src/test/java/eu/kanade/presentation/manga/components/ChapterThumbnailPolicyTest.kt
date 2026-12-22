package eu.kanade.presentation.manga.components

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import tachiyomi.domain.chapter.model.ChapterThumbnail

@Execution(ExecutionMode.CONCURRENT)
class ChapterThumbnailPolicyTest {
    @Test
    fun `width follows the source aspect ratio at the row height`() {
        ChapterThumbnailPolicy.widthDp(1.0) shouldBe ChapterThumbnailPolicy.HEIGHT_DP
        ChapterThumbnailPolicy.widthDp(0.5) shouldBe ChapterThumbnailPolicy.HEIGHT_DP * 0.5f
        ChapterThumbnailPolicy.widthDp(2.0) shouldBe ChapterThumbnailPolicy.HEIGHT_DP * 2f
    }

    @Test
    fun `out of range or non-finite ratios are clamped`() {
        ChapterThumbnailPolicy.widthDp(0.1) shouldBe ChapterThumbnailPolicy.HEIGHT_DP * 0.5f
        ChapterThumbnailPolicy.widthDp(9.0) shouldBe ChapterThumbnailPolicy.HEIGHT_DP * 2f
        ChapterThumbnailPolicy.widthDp(Double.NaN) shouldBe ChapterThumbnailPolicy.HEIGHT_DP
        ChapterThumbnailPolicy.widthDp(Double.POSITIVE_INFINITY) shouldBe ChapterThumbnailPolicy.HEIGHT_DP
    }

    @Test
    fun `the toggle hides an available thumbnail but never invents one`() {
        val thumbnail = ChapterThumbnail("https://example.org/chapter.jpg", 0.75)

        ChapterThumbnailPolicy.visible(showThumbnails = true, thumbnail) shouldBe thumbnail
        ChapterThumbnailPolicy.visible(showThumbnails = false, thumbnail) shouldBe null
        ChapterThumbnailPolicy.visible(showThumbnails = true, thumbnail = null) shouldBe null
    }
}
