package eu.kanade.domain.track.service

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import eu.kanade.domain.track.interactor.TrackChapter
import eu.kanade.domain.track.store.DelayedTrackingStore
import eu.kanade.tachiyomi.util.system.workManager
import logcat.LogPriority
import mihon.app.di.globalAppGraph
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.track.interactor.GetTracks
import java.util.concurrent.TimeUnit

class DelayedTrackingUpdateJob(private val context: Context, workerParams: WorkerParameters) :
    CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        if (runAttemptCount > 3) {
            return Result.failure()
        }

        val getTracks = globalAppGraph.getTracks
        val trackChapter = globalAppGraph.trackChapter

        val delayedTrackingStore = globalAppGraph.delayedTrackingStore

        withIOContext {
            // KMK --> one TrackChapter run per manga: it already updates every track of that
            // manga, so one queued item per failed track used to repeat the whole pipeline
            // (network included) k times for the same manga.
            val pendingByManga = LinkedHashMap<Long, Double>()
            delayedTrackingStore.getItems().forEach {
                val track = getTracks.awaitOne(it.trackId)
                if (track == null) {
                    delayedTrackingStore.remove(it.trackId)
                } else {
                    pendingByManga.merge(
                        track.mangaId,
                        it.lastChapterRead.toDouble(),
                    ) { old, new -> maxOf(old, new) }
                }
            }
            pendingByManga.forEach { (mangaId, lastChapterRead) ->
                logcat(LogPriority.DEBUG) {
                    "Updating delayed track item: $mangaId, last chapter read: $lastChapterRead"
                }
                trackChapter.await(context, mangaId, lastChapterRead, setupJobOnFailure = false)
            }
            // KMK <--
        }

        return if (delayedTrackingStore.getItems().isEmpty()) Result.success() else Result.retry()
    }

    companion object {
        private const val TAG = "DelayedTrackingUpdate"

        fun setupTask(context: Context) {
            val constraints = Constraints(
                requiredNetworkType = NetworkType.CONNECTED,
            )

            val request = OneTimeWorkRequestBuilder<DelayedTrackingUpdateJob>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
                .addTag(TAG)
                .build()

            context.workManager.enqueueUniqueWork(TAG, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
