package eu.kanade.tachiyomi.ui.reader

/**
 * Android-free rules of the chapter → PDF export, so the reader's offline harness can assert
 * them without a device.
 *
 * The export writes one PDF page per *image* page of the chapter. A book's pages are documents,
 * not images, so they never become PDF pages; the export itself is offered only for chapters whose
 * loader is not a text loader, and this is the second, cheap line of defence.
 */
internal object PdfExportPolicy {
    /**
     * Export progress as a fraction in `0..1`.
     *
     * Clamped rather than computed naively: the dialog renders this while the page count is still
     * unknown (0, which would otherwise divide by zero into NaN and blank the bar) and a late
     * callback can report one page past a total that changed under it.
     */
    fun progress(done: Int, total: Int): Float {
        if (total <= 0) return 0f
        return (done.toFloat() / total).coerceIn(0f, 1f)
    }

    /** Whether a page can become a PDF page: only an image can; a book page is a document. */
    fun isExportablePage(isTextPage: Boolean): Boolean = !isTextPage

    /** PDF pages a chapter yields: its image pages, never negative. */
    fun pdfPageCount(pageCount: Int, textPageCount: Int): Int =
        (pageCount - textPageCount).coerceIn(0, pageCount.coerceAtLeast(0))
}
