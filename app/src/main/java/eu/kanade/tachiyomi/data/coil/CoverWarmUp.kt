package eu.kanade.tachiyomi.data.coil

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Cold-start debounce for the library cover warm-up.
 *
 * Every cover Coil displays also feeds [MangaCoverMetadata.setRatioAndColors], which decodes the
 * cover a second time to extract its aspect ratio and dominant colours. Nothing on screen waits
 * for that result: the library draws immediately with placeholders, and the metadata only fills in
 * covers that have no cached entry yet. Running it in the same first seconds as the library's own
 * load and its first cover decodes spends the startup window on work the user is not waiting on.
 *
 * So the warm-up parks here until the first screen reports it is interactive - the same `ready`
 * signal that dismisses the splash - and then settles for [settle] before running, because
 * "interactive" is not the same as "idle": the first covers are decoding at that very moment. A
 * timeout keeps a launch that never reaches that signal (a reader opened straight from a
 * notification) from parking the warm-up forever.
 */
class CoverWarmUpGate(private val settle: Duration = DEFAULT_SETTLE) {
    private val released = CompletableDeferred<Unit>()

    /** Lets every current and future waiter through. Idempotent. */
    fun release() {
        released.complete(Unit)
    }

    /**
     * Suspends until [release] (or [timeout]), then for [settle].
     *
     * @return true when released, false when the timeout won.
     */
    suspend fun awaitTurn(timeout: Duration = DEFAULT_TIMEOUT): Boolean {
        val releasedInTime = if (released.isCompleted) {
            true
        } else {
            withTimeoutOrNull(timeout) {
                released.await()
                true
            } ?: false
        }
        delay(settle)
        return releasedInTime
    }

    companion object {
        /**
         * Long enough for a large library's first screen to land, short enough that the colours
         * still arrive while the user is browsing.
         */
        val DEFAULT_TIMEOUT = 8.seconds

        /** Head start for the first screen's cover decodes before the warm-up joins them. */
        val DEFAULT_SETTLE = 1.seconds
    }
}

/** Process-wide gate for the cover warm-up. */
object CoverWarmUp {
    private val gate = CoverWarmUpGate()

    fun release() = gate.release()

    suspend fun awaitTurn(timeout: Duration = CoverWarmUpGate.DEFAULT_TIMEOUT) = gate.awaitTurn(timeout)
}
