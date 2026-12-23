package eu.kanade.tachiyomi.ui.reader

import android.content.Context
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.net.Uri
import ca.mpreg.imagedecoder.ImageDecoder
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.loader.PageLoader
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.kmk.KMR

/** The outcome of an export the reader reports once the job is over. */
sealed interface ReaderPdfExportResult {
    data object Success : ReaderPdfExportResult

    /** [message] is already user-facing text, from a string resource where possible. */
    data class Error(val message: String) : ReaderPdfExportResult
}

/**
 * Writes one chapter's image pages into a PDF document at [Uri] chosen by the reader.
 *
 * It reads through the chapter's own [PageLoader], the same object the viewer uses, so a page the
 * reader has already seen is exported from cache and an unseen one is loaded on demand. Pages are
 * decoded and drawn one at a time and their bitmaps recycled immediately; [PdfDocument] keeps the
 * encoded pages, not the decoded bitmaps.
 *
 * Cancellation is cooperative per page: cancelling the calling job stops between pages, deletes
 * the just-created document and never leaves a half-written PDF behind.
 */
internal class ReaderPdfExport(
    private val context: Context,
    private val provideChapter: () -> ReaderChapter?,
) {
    suspend fun export(
        chapter: ReaderChapter,
        uri: Uri,
        onProgress: (done: Int, total: Int) -> Unit,
    ): ReaderPdfExportResult = withIOContext {
        val loader = chapter.pageLoader
        val pages = chapter.pages.orEmpty().filter { PdfExportPolicy.isExportablePage(it.textPage != null) }
        if (loader == null || pages.isEmpty()) {
            deleteDocument(uri)
            return@withIOContext ReaderPdfExportResult.Error(context.stringResource(KMR.strings.pdf_export_no_pages))
        }

        val document = PdfDocument()
        try {
            pages.forEachIndexed { position, page ->
                // The reader may have moved on to another chapter, whose load can recycle this
                // chapter's loader (and close its archive) while we still hold it.
                if (provideChapter() !== chapter) throw CancellationException("Chapter changed")
                ensureLoaded(loader, page, position + 1)

                val stream = page.stream
                    ?: throw IllegalStateException(
                        context.stringResource(KMR.strings.pdf_export_page_failed, position + 1, "no image"),
                    )
                val bitmap = ImageDecoder.open(stream()).use { it.decodeToBitmap() }
                try {
                    val pageInfo = PdfDocument.PageInfo.Builder(bitmap.width, bitmap.height, position + 1).create()
                    val pdfPage = document.startPage(pageInfo)
                    // Pages are transparent by default; a PNG with alpha would read as a black
                    // page in most viewers once flattened.
                    pdfPage.canvas.drawColor(Color.WHITE)
                    pdfPage.canvas.drawBitmap(bitmap, 0f, 0f, null)
                    document.finishPage(pdfPage)
                } finally {
                    bitmap.recycle()
                }
                onProgress(position + 1, pages.size)
            }

            val output = context.contentResolver.openOutputStream(uri)
                ?: throw IllegalStateException("Could not open the destination file")
            output.use { document.writeTo(it) }
            ReaderPdfExportResult.Success
        } catch (e: CancellationException) {
            deleteDocument(uri)
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "PDF export failed" }
            deleteDocument(uri)
            ReaderPdfExportResult.Error(e.message ?: e.javaClass.simpleName)
        } finally {
            document.close()
        }
    }

    /**
     * Makes sure [page] has its bytes. An unloaded page is asked of the loader and awaited
     * through its status flow; the loader call itself is a wait that only ends when its job is
     * cancelled, so it always runs in a child job that this method cancels once the status is known.
     */
    private suspend fun ensureLoaded(loader: PageLoader, page: ReaderPage, position: Int) {
        if (page.status == Page.State.Ready && page.stream != null) return
        (page.status as? Page.State.Error)?.let { throwFailedPage(position, it.error) }

        coroutineScope {
            val loadJob = launch { loader.loadPage(page) }
            try {
                val status = page.statusFlow.first { it is Page.State.Ready || it is Page.State.Error }
                (status as? Page.State.Error)?.let { throwFailedPage(position, it.error) }
            } finally {
                loadJob.cancel()
            }
        }
    }

    private fun throwFailedPage(position: Int, error: Throwable) {
        throw IllegalStateException(
            context.stringResource(
                KMR.strings.pdf_export_page_failed,
                position,
                error.message ?: error.javaClass.simpleName,
            ),
        )
    }

    /** The reader just created this document, so a failed export removes the empty file again. */
    private fun deleteDocument(uri: Uri) {
        runCatching { context.contentResolver.delete(uri, null, null) }
    }
}
