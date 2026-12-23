package eu.kanade.tachiyomi.util.system

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * App-wide queue for the custom toast overlay ([tachiyomi.presentation.core.components.InAppToastHost]).
 *
 * The overlay lives in each activity's Compose tree. When no host is attached - no activity
 * showing, a login activity, a Shizuku user service - [Context.toast] falls back to the
 * platform Toast, so a message is never silently lost.
 */
object InAppToastManager {

    private val nextId = AtomicLong(0)
    private val hosts = AtomicInteger(0)

    private val _events = MutableSharedFlow<InAppToastEvent>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val events: SharedFlow<InAppToastEvent> = _events.asSharedFlow()

    val hasHost: Boolean
        get() = hosts.get() > 0

    fun registerHost() {
        hosts.incrementAndGet()
    }

    fun unregisterHost() {
        hosts.updateAndGet { count -> (count - 1).coerceAtLeast(0) }
    }

    fun show(
        text: String,
        duration: InAppToastDuration = InAppToastDuration.Short,
        replaceKey: String? = null,
    ): Long {
        val id = nextId.incrementAndGet()
        _events.tryEmit(InAppToastEvent.Show(InAppToastMessage(id, text, duration, replaceKey)))
        return id
    }

    fun cancel(id: Long) {
        _events.tryEmit(InAppToastEvent.Cancel(id))
    }
}

enum class InAppToastDuration(val millis: Long) {
    Short(3_000),
    Long(5_000),
}

data class InAppToastMessage(
    val id: Long,
    val text: String,
    val duration: InAppToastDuration,
    val replaceKey: String?,
)

sealed interface InAppToastEvent {
    data class Show(val message: InAppToastMessage) : InAppToastEvent
    data class Cancel(val id: Long) : InAppToastEvent
}

/** Handle to one in-app toast, for call sites that used to cancel the previous toast. */
class InAppToastHandle internal constructor(private val id: Long) {
    fun cancel() = InAppToastManager.cancel(id)
}
