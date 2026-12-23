package eu.kanade.tachiyomi.util.system

import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

/**
 * The toast overlay's routing rules. Each test filters for its own uniquely-worded event, since
 * the manager is a process-wide singleton and tests run concurrently.
 */
@Execution(ExecutionMode.CONCURRENT)
class InAppToastManagerTest {

    @Test
    fun `show emits a Show event carrying the message and a unique id`() = runBlocking {
        val text = "toast-manager-test-unique-message"
        val received = CompletableDeferred<InAppToastEvent.Show>()
        val collector = launch(start = CoroutineStart.UNDISPATCHED, context = Dispatchers.Default) {
            InAppToastManager.events
                .filterIsInstance<InAppToastEvent.Show>()
                .first { it.message.text == text }
                .let(received::complete)
        }

        val firstId = InAppToastManager.show(text, InAppToastDuration.Long, replaceKey = "key-1")
        val secondId = InAppToastManager.show(text, InAppToastDuration.Long, replaceKey = "key-1")

        val event = received.await()
        collector.cancel()
        event.message.text shouldBe text
        event.message.duration shouldBe InAppToastDuration.Long
        event.message.replaceKey shouldBe "key-1"
        event.message.id shouldBe firstId
        (secondId > firstId) shouldBe true
    }

    @Test
    fun `cancel emits a Cancel event for the given id`() = runBlocking {
        val text = "toast-manager-test-cancel"
        val received = CompletableDeferred<InAppToastEvent.Cancel>()
        val collector = launch(start = CoroutineStart.UNDISPATCHED, context = Dispatchers.Default) {
            InAppToastManager.events
                .filterIsInstance<InAppToastEvent.Cancel>()
                .first()
                .let(received::complete)
        }

        val id = InAppToastManager.show(text)
        InAppToastManager.cancel(id)
        InAppToastHandle(id).cancel()

        received.await().id shouldBe id
        collector.cancel()
    }

    @Test
    fun `a registered host keeps hasHost true until it unregisters`() {
        InAppToastManager.registerHost()
        try {
            // Never false here: others' balanced register/unregister pairs cannot remove
            // this test's own registration.
            InAppToastManager.hasHost shouldBe true
        } finally {
            InAppToastManager.unregisterHost()
        }
    }

    @Test
    fun `duration carries the message lifetime`() {
        InAppToastDuration.Short.millis shouldBe 3_000L
        InAppToastDuration.Long.millis shouldBe 5_000L
    }

    @Test
    fun `events are the sealed Show and Cancel shapes`() {
        val show: InAppToastEvent = InAppToastEvent.Show(InAppToastMessage(1L, "text", InAppToastDuration.Short, null))
        show.shouldBeInstanceOf<InAppToastEvent.Show>()
        InAppToastEvent.Cancel(1L).shouldBeInstanceOf<InAppToastEvent.Cancel>()
    }
}
