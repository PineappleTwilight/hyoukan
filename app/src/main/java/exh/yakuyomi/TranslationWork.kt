package exh.yakuyomi

import android.content.Context
import android.net.ConnectivityManager
import android.os.BatteryManager
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.data.download.preprocess.PreprocessKind
import eu.kanade.tachiyomi.data.download.preprocess.PreprocessQueuePolicy
import eu.kanade.tachiyomi.data.download.preprocess.PreprocessStatus
import eu.kanade.tachiyomi.util.lang.compareToCaseInsensitiveNaturalOrder
import exh.log.xLogD
import exh.log.xLogE
import mihon.app.di.globalAppGraph
import mihon.core.archive.archiveReader
import mtl.sched.PageOutcome
import tachiyomi.core.common.util.system.ImageUtil

/**
 * Drains the translation half of the preprocessing queue: takes the oldest queued chapter,
 * translates its downloaded pages, records the outcome, and schedules itself again while work
 * remains.
 */
class TranslationWork(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val store = globalAppGraph.preprocessQueueStore
        val downloadPreferences = globalAppGraph.downloadPreferences
        val paused = downloadPreferences.preprocessPaused().get()
        val canRun = PreprocessQueuePolicy.canRun(
            paused = paused,
            unmetered = isUnmetered(),
            charging = isCharging(),
            onlyOnWifi = downloadPreferences.preprocessOnlyOnWifi().get(),
            onlyWhileCharging = downloadPreferences.preprocessOnlyWhileCharging().get(),
        )
        if (!canRun) return Result.success()

        val task = PreprocessQueuePolicy.next(store.value, PreprocessKind.TRANSLATE, paused)
            ?: return Result.success()
        store.update { tasks ->
            tasks.map { if (it.key == task.key) it.copy(status = PreprocessStatus.RUNNING) else it }
        }

        val error = try {
            if (processChapter(task.mangaId, task.chapterId, task.attempts)) null else "translation incomplete"
        } catch (e: Exception) {
            xLogE("TranslationWork failed", e)
            e.message ?: "translation failed"
        }
        store.update { PreprocessQueuePolicy.finish(it, task.key, success = error == null, error = error) }
        globalAppGraph.preprocessScheduler.ensure(PreprocessKind.TRANSLATE)
        return Result.success()
    }

    private fun isUnmetered(): Boolean {
        val manager = applicationContext.getSystemService(ConnectivityManager::class.java) ?: return true
        return !manager.isActiveNetworkMetered
    }

    private fun isCharging(): Boolean {
        val manager = applicationContext.getSystemService(BatteryManager::class.java) ?: return true
        return manager.isCharging
    }

    /**
     * Translates one chapter. Returns false when a page failed, so the queue retries it; every
     * "nothing to do" path returns true.
     */
    private suspend fun processChapter(mangaId: Long, chapterId: Long, attempts: Int): Boolean {
        val manager = globalAppGraph.mtlController
        val prefs = globalAppGraph.translationPreferences
        if (!manager.isEnabled()) return true
        if (!globalAppGraph.yakuyomiEngine.isHardwareSupported()) {
            xLogD("TranslationWork skipped: device has too little RAM manga=$mangaId chapter=$chapterId")
            return true
        }
        if (manager.isGated()) {
            xLogD("TranslationWork gated: incognito/censor, skip manga=$mangaId chapter=$chapterId")
            return true
        }
        if (!manager.isPerMangaEnabled(mangaId)) {
            xLogD("TranslationWork per-manga disabled manga=$mangaId")
            return true
        }
        // Prewarm native components so the background run (and later reading) is not cold.
        globalAppGraph.yakuyomiEngine.prewarm()
        if (!prefs.autoTranslateOnDownload().get()) {
            xLogD("TranslationWork autoTranslate disabled, prewarmed only manga=$mangaId chapter=$chapterId")
            return true
        }
        val manga = globalAppGraph.getManga.await(mangaId) ?: return true
        val chapter = globalAppGraph.getChapter.await(chapterId) ?: return true
        // Prewarm breadcrumbs so the first page request has context ready.
        try {
            globalAppGraph.breadcrumbNotes.buildContextPrompt(mangaId)
        } catch (_: Exception) {}

        // Translate pages from downloaded chapter dir
        val provider = globalAppGraph.downloadProvider
        val sourceManager = globalAppGraph.sourceManager
        val source = sourceManager.getOrStub(manga.source)
        val mangaTitle = manga.ogTitle.ifBlank { manga.title }
        val chapterDir: UniFile? =
            provider.findChapterDir(chapter.name, chapter.scanlator, chapter.url, mangaTitle, source)
        xLogD("TranslationWork lookup mangaTitle='$mangaTitle' source=${source.id} chapter='${chapter.name}' scanlator='${chapter.scanlator}' url='${chapter.url}' dir='${chapterDir?.toString()}' exists=${chapterDir?.exists()} isDir=${chapterDir?.isDirectory}")

        if (chapterDir == null || !chapterDir.exists()) {
            xLogD("TranslationWork chapter dir not found manga=$mangaId chapter=$chapterId")
            return true
        }

        val pages = mutableListOf<Pair<Int, ByteArray>>()
        if (chapterDir.isDirectory) {
            val files = chapterDir.listFiles().orEmpty()
            xLogD("TranslationWork chapterDir name='${chapterDir.name}' fileCount=${files.size}")
            val sortedFiles = files.filter { !it.isDirectory && ImageUtil.isImage(it.name) { it.openInputStream() } }
                .sortedWith { f1, f2 -> f1.name.orEmpty().compareToCaseInsensitiveNaturalOrder(f2.name.orEmpty()) }
            xLogD("TranslationWork processing ${sortedFiles.size} image pages manga=$mangaId chapter=$chapterId (skipped ${files.size - sortedFiles.size} non-images)")
            for ((index, file) in sortedFiles.withIndex()) {
                try {
                    val bytes = file.openInputStream().use { it.readBytes() }
                    pages.add(index to bytes)
                } catch (e: Exception) {
                    xLogE("TranslationWork page $index failed", e)
                }
            }
        } else if (chapterDir.isFile) {
            try {
                chapterDir.archiveReader(applicationContext).use { reader ->
                    val allEntries = reader.useEntries { it.toList() }
                    val entries = allEntries.filter { it.isFile && ImageUtil.isImage(it.name) { reader.getInputStream(it.name)!! } }
                        .sortedWith { a, b -> a.name.compareToCaseInsensitiveNaturalOrder(b.name) }
                    xLogD("TranslationWork archive chapterDir name='${chapterDir.name}' entryCount=${allEntries.size} imageCount=${entries.size}")
                    for ((index, entry) in entries.withIndex()) {
                        try {
                            val bytes = reader.getInputStream(entry.name)?.use { it.readBytes() } ?: continue
                            pages.add(index to bytes)
                        } catch (e: Exception) {
                            xLogE("TranslationWork archive page $index failed", e)
                        }
                    }
                }
            } catch (e: Exception) {
                xLogE("TranslationWork archive read failed", e)
            }
        }

        // Translate collected pages in order
        var translated = 0
        var cached = 0
        var errored = 0
        val orderedPages = pages.sortedBy { it.first }
        // On a retry, drop the previous run's stale ERROR/DONE states so the chapter list
        // doesn't keep showing an error badge while this attempt re-translates.
        if (attempts > 0) {
            globalAppGraph.mtlStatus.resetChapter(mangaId, chapterId)
        }
        // Declare the page count up front so the chapter list shows live progress instead of 0%.
        globalAppGraph.mtlStatus.setTotalPages(mangaId, chapterId, orderedPages.size)
        for ((index, bytes) in orderedPages) {
            try {
                // The outcome names its own case - no cross-checking the status store
                // afterwards, the way the bytes-or-null API forced.
                when (val outcome = manager.translatePage(mangaId, chapterId, index, bytes).await()) {
                    is PageOutcome.Done -> translated++
                    is PageOutcome.Cached -> cached++
                    // A skip the provider caused (as opposed to a page with genuinely
                    // no text) belongs with the failures: counting it as a success is
                    // what let one unreachable provider quietly finish a whole chapter
                    // with nothing translated and no retry.
                    is PageOutcome.Skipped -> cached++
                    is PageOutcome.Failed -> {
                        errored++
                        if (outcome.retryable) {
                            xLogE("TranslationWork page $index failed (retryable): ${outcome.error}")
                        } else {
                            xLogE("TranslationWork page $index failed: ${outcome.error}")
                        }
                    }
                }
            } catch (e: Exception) {
                errored++
                xLogE("TranslationWork translate page $index failed", e)
            }
        }
        xLogD("TranslationWork processed ${pages.size} pages manga=$mangaId chapter=$chapterId translated=$translated cached/skipped=$cached errored=$errored")
        // A failed page (e.g. transient LLM/network error) is a failed attempt: the queue retries
        // it with backoff a bounded number of times; the cache/saved-page fast paths make re-runs cheap.
        return errored == 0
    }
}
