package eu.kanade.tachiyomi.data.download.preprocess

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.data.download.DownloadUpscaleWork
import exh.yakuyomi.TranslationWork
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import tachiyomi.domain.download.service.DownloadPreferences

/**
 * Puts chapters in the preprocessing queue and keeps the two queue workers alive while there is
 * work. The queue itself is [PreprocessQueueStore]; this is the WorkManager side.
 *
 * The mutating calls are fire-and-forget: callers are UI handlers and the download job, which
 * must not wait on the queue's file IO. They run on the scheduler's own IO scope.
 */
@Inject
@SingleIn(AppScope::class)
class PreprocessScheduler(
    private val context: Context,
    private val store: PreprocessQueueStore,
    private val downloadPreferences: DownloadPreferences,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Queues a chapter and starts its worker, if the feature is on and the queue is not paused. */
    fun enqueue(kind: PreprocessKind, mangaId: Long, chapterId: Long) {
        scope.launch {
            store.update {
                PreprocessQueuePolicy.enqueue(
                    it,
                    PreprocessTask(
                        mangaId = mangaId,
                        chapterId = chapterId,
                        kind = kind,
                        addedAt = System.currentTimeMillis(),
                    ),
                )
            }
            ensure(kind)
        }
    }

    /** Starts the worker for [kind] when there is queued work, nothing is paused, and it isn't running. */
    fun ensure(kind: PreprocessKind) {
        if (downloadPreferences.preprocessPaused().get()) return
        if (store.value.none { it.kind == kind && it.status == PreprocessStatus.QUEUED }) return
        val request = when (kind) {
            PreprocessKind.TRANSLATE ->
                OneTimeWorkRequestBuilder<TranslationWork>().setConstraints(constraints()).build()
            PreprocessKind.UPSCALE ->
                OneTimeWorkRequestBuilder<DownloadUpscaleWork>().setConstraints(constraints()).build()
        }
        WorkManager.getInstance(context).enqueueUniqueWork(uniqueName(kind), ExistingWorkPolicy.KEEP, request)
    }

    /** Removes a queued chapter, and stops the worker when nothing is left. */
    fun cancel(kind: PreprocessKind, chapterId: Long) {
        scope.launch {
            val key = PreprocessTask.keyOf(kind, chapterId)
            store.update { PreprocessQueuePolicy.cancel(it, key) }
            if (store.value.none { it.kind == kind && it.status == PreprocessStatus.QUEUED }) {
                WorkManager.getInstance(context).cancelUniqueWork(uniqueName(kind))
            }
        }
    }

    /** Drops every queued chapter of [kind], for when its feature is turned off. */
    fun cancelAll(kind: PreprocessKind) {
        scope.launch {
            store.update { tasks ->
                tasks.filterNot { it.kind == kind && it.status != PreprocessStatus.DONE }
            }
            WorkManager.getInstance(context).cancelUniqueWork(uniqueName(kind))
        }
    }

    fun retry(kind: PreprocessKind, chapterId: Long) {
        scope.launch {
            val key = PreprocessTask.keyOf(kind, chapterId)
            store.update { PreprocessQueuePolicy.retry(it, key) }
            ensure(kind)
        }
    }

    fun clearFinished() {
        scope.launch { store.update(PreprocessQueuePolicy::clearFinished) }
    }

    /** Pause stops both workers; resume restarts whichever kind still has work. */
    fun setPaused(paused: Boolean) {
        downloadPreferences.preprocessPaused().set(paused)
        scope.launch {
            if (paused) {
                PreprocessKind.entries.forEach {
                    store.update { tasks -> tasks.map { t -> if (t.status == PreprocessStatus.RUNNING) t.copy(status = PreprocessStatus.QUEUED) else t } }
                    WorkManager.getInstance(context).cancelUniqueWork(uniqueName(it))
                }
            } else {
                PreprocessKind.entries.forEach(::ensure)
            }
        }
    }

    private fun constraints(): Constraints = Constraints.Builder()
        .setRequiredNetworkType(
            if (downloadPreferences.preprocessOnlyOnWifi().get()) NetworkType.UNMETERED else NetworkType.CONNECTED,
        )
        .setRequiresCharging(downloadPreferences.preprocessOnlyWhileCharging().get())
        .build()

    private fun uniqueName(kind: PreprocessKind) = "preprocess-queue-${kind.name.lowercase()}"
}
