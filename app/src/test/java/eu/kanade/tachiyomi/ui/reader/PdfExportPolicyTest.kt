package eu.kanade.tachiyomi.ui.reader

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

@Execution(ExecutionMode.CONCURRENT)
class PdfExportPolicyTest {
    @Test
    fun `progress is a clamped fraction`() {
        PdfExportPolicy.progress(0, 10) shouldBe 0f
        PdfExportPolicy.progress(5, 10) shouldBe 0.5f
        PdfExportPolicy.progress(10, 10) shouldBe 1f
        PdfExportPolicy.progress(11, 10) shouldBe 1f
        PdfExportPolicy.progress(-1, 10) shouldBe 0f
    }

    @Test
    fun `an unknown total is no progress, never NaN`() {
        PdfExportPolicy.progress(3, 0) shouldBe 0f
        PdfExportPolicy.progress(3, 0).isNaN() shouldBe false
        PdfExportPolicy.progress(3, -2) shouldBe 0f
    }

    @Test
    fun `only image pages become PDF pages`() {
        PdfExportPolicy.isExportablePage(isTextPage = false) shouldBe true
        PdfExportPolicy.isExportablePage(isTextPage = true) shouldBe false
    }

    @Test
    fun `pdf page count subtracts text pages and never goes negative`() {
        PdfExportPolicy.pdfPageCount(pageCount = 20, textPageCount = 0) shouldBe 20
        PdfExportPolicy.pdfPageCount(pageCount = 20, textPageCount = 3) shouldBe 17
        PdfExportPolicy.pdfPageCount(pageCount = 3, textPageCount = 3) shouldBe 0
        PdfExportPolicy.pdfPageCount(pageCount = 0, textPageCount = 0) shouldBe 0
        PdfExportPolicy.pdfPageCount(pageCount = 2, textPageCount = 5) shouldBe 0
        PdfExportPolicy.pdfPageCount(pageCount = -1, textPageCount = 0) shouldBe 0
    }
}
