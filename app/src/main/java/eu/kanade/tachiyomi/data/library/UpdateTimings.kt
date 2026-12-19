package eu.kanade.tachiyomi.data.library

import java.util.concurrent.ConcurrentHashMap

/**
 * Per-source wall-clock totals for one library update, so a multi-hour run can be attributed
 * from logcat instead of guessed at (issue #181). Each entry's total is also split into the
 * source round trip and the local sync, which separates a slow site from a slow database.
 *
 * Entries update concurrently: [record] runs from several coroutines at once, so the map is
 * concurrent and each source's counters are only touched inside [ConcurrentHashMap.compute].
 *
 * Kept free of Android and database types so the arithmetic can be asserted directly
 * (`scripts/kotlinc-check/harness/LibraryUpdateTimingsHarness.kt`).
 */
internal class UpdateTimings {

    data class SourceTiming(
        val sourceId: Long,
        val entries: Int,
        val totalMs: Long,
        /** Time spent inside the source's chapter-list round trip. */
        val sourceMs: Long,
        /** Time spent syncing the response into the database. */
        val syncMs: Long,
        val slowestMs: Long,
    )

    private class Counters(
        var entries: Int = 0,
        var totalMs: Long = 0,
        var sourceMs: Long = 0,
        var syncMs: Long = 0,
        var slowestMs: Long = 0,
    )

    private val bySource = ConcurrentHashMap<Long, Counters>()

    fun record(sourceId: Long, elapsedMs: Long, sourceMs: Long = 0, syncMs: Long = 0) {
        val bounded = elapsedMs.coerceAtLeast(0)
        val boundedSource = sourceMs.coerceAtLeast(0)
        val boundedSync = syncMs.coerceAtLeast(0)
        bySource.compute(sourceId) { _, current ->
            val counters = current ?: Counters()
            counters.entries++
            counters.totalMs += bounded
            counters.sourceMs += boundedSource
            counters.syncMs += boundedSync
            counters.slowestMs = maxOf(counters.slowestMs, bounded)
            counters
        }
    }

    fun isEmpty(): Boolean = bySource.isEmpty()

    /** Slowest source first: the first line read should be the one most worth blaming. */
    fun report(): List<SourceTiming> = bySource.entries
        .map { (sourceId, counters) ->
            SourceTiming(
                sourceId = sourceId,
                entries = counters.entries,
                totalMs = counters.totalMs,
                sourceMs = counters.sourceMs,
                syncMs = counters.syncMs,
                slowestMs = counters.slowestMs,
            )
        }
        .sortedByDescending { it.totalMs }
}
