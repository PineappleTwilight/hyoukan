// KMK -->
package eu.kanade.tachiyomi.data.download

import android.content.Context
import android.media.MediaMetadataRetriever
import android.webkit.MimeTypeMap
import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.data.cache.MusicCache
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.util.storage.saveTo
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import okio.buffer
import okio.source
import tachiyomi.core.common.storage.extension
import tachiyomi.core.common.storage.nameWithoutExtension
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.core.metadata.comicinfo.ComicInfo
import java.util.Locale

/** Saves the music of a chapter next to its downloaded pages. */
internal class MusicDownloader(
    private val context: Context,
    private val musicCache: MusicCache,
) {

    /**
     * Saves the tracks [pages] play into [tmpDir], which holds all of the chapter's images already.
     *
     * @return the tracks to list in the chapter's ComicInfo.xml, or null when the chapter has no music.
     */
    suspend fun download(pages: List<Page>, source: HttpSource, tmpDir: UniFile): ComicInfo.Music? = withIOContext {
        val pagesByTrack = pages.withIndex()
            .filter { (_, page) -> page.musicKey != null }
            .groupBy { (_, page) -> page.musicKey }
        if (pagesByTrack.isEmpty()) return@withIOContext null

        val savedPages = sourcePagesOf(tmpDir.listFiles().orEmpty().mapNotNull { it.name })
        val tracks = pagesByTrack.values.mapIndexed { i, trackPages ->
            val firstPage = trackPages.first().value
            val sourcePages = trackPages.mapTo(HashSet()) { it.index }
            ComicInfo.Track(
                key = firstPage.musicKey,
                file = downloadTrack(source, firstPage, tmpDir, "$TRACK_PREFIX%02d".format(Locale.ENGLISH, i + 1)),
                pages = savedPages.indices.filter { savedPages[it] in sourcePages }.joinToString(","),
            )
        }
        ComicInfo.Music(tracks)
    }

    /** Saves the track of [page], or skips it when it fails so the chapter's pages still count as downloaded. */
    private suspend fun downloadTrack(source: HttpSource, page: Page, tmpDir: UniFile, name: String): String? {
        return try {
            val savedFile = tmpDir.listFiles()?.firstOrNull { it.nameWithoutExtension == name && it.extension != "tmp" }
            if (savedFile != null) return savedFile.name

            tmpDir.findFile("$name.tmp")?.delete()
            val file = tmpDir.createFile("$name.tmp")!!
            val track = musicCache.openTrack(source, page)?.source()?.buffer()
                ?: source.client.newCall(source.getMusicRequest(page)).awaitSuccess().body.source()
            track.saveTo(file.openOutputStream())
            check(file.renameTo("$name.${getTrackExtension(file)}"))
            // The storage provider may change the extension to match the file's type
            file.name
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Failed to download music ${page.musicKey}" }
            tmpDir.findFile("$name.tmp")?.delete()
            null
        }
    }

    /** Returns the extension for the type of the track in [file], failing when it isn't one, such as an error page. */
    private fun getTrackExtension(file: UniFile): String {
        val retriever = MediaMetadataRetriever()
        val mimeType = try {
            retriever.setDataSource(context, file.uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
        } finally {
            retriever.release()
        }
        return MimeTypeMap.getSingleton().getExtensionFromMimeType(checkNotNull(mimeType)) ?: "audio"
    }

    companion object {
        const val TRACK_PREFIX = "music_"
    }
}

/**
 * The 0-based page of the source each saved image comes from, in reading order.
 *
 * Splitting tall images saves one page as several files (`001__001.jpg`, `001__002.jpg`), and the reader counts each
 * of them as a page.
 */
internal fun sourcePagesOf(fileNames: List<String>): List<Int> {
    return fileNames
        .filter { it.first().isDigit() && !it.endsWith(".tmp") }
        .sorted()
        .map { it.takeWhile(Char::isDigit).toInt() - 1 }
}
// KMK <--
