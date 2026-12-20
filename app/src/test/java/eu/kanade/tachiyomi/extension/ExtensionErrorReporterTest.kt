package eu.kanade.tachiyomi.extension

import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.source.service.SourcePreferences
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.feature.service.AppFeaturePreferences
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread

/**
 * The watchdog's decisions: what re-prompts, what waits, what a source success clears, and what
 * survives a restart.
 *
 * Runs on the JVM against an in-memory preference store, because the whole reporter is Android-free
 * and the rules it encodes are all read-modify-write decisions that a device would only exercise
 * one failure at a time.
 */
@Execution(ExecutionMode.CONCURRENT)
class ExtensionErrorReporterTest {

    private fun newReporter(
        store: InMemoryPreferenceStore = InMemoryPreferenceStore(),
    ): ExtensionErrorReporter = ExtensionErrorReporter(
        sourcePreferences = SourcePreferences(store, mockk<BasePreferences>(relaxed = true)),
        appFeaturePreferences = AppFeaturePreferences(store),
    )

    private fun report(
        reason: String = "HTTP error 500",
        pkgName: String = PKG,
        versionCode: Long = 1L,
        sourceId: Long? = null,
        sourceName: String? = null,
    ) = ExtensionErrorReport(
        pkgName = pkgName,
        extensionName = "Example",
        versionName = "1.0",
        versionCode = versionCode,
        reason = reason,
        sourceName = sourceName,
        sourceId = sourceId,
        searchUrl = "https://github.com/search",
    )

    @Test
    fun `volatile parts of a message do not re-prompt`() {
        val reporter = newReporter()
        reporter.report(report(reason = "HTTP error 500 for https://example.org/a"))
        reporter.dismissPrompt()

        reporter.report(report(reason = "HTTP error 500 for https://example.org/b"))

        reporter.pendingPrompt.value shouldBe null
    }

    @Test
    fun `a genuinely different failure still prompts`() {
        val reporter = newReporter()
        reporter.report(report(reason = "HTTP error 500"))
        reporter.dismissPrompt()

        reporter.report(report(reason = "Unable to parse chapter list"))

        reporter.pendingPrompt.value?.reason shouldBe "Unable to parse chapter list"
    }

    @Test
    fun `a failure arriving while a prompt is up is shown after it`() {
        val reporter = newReporter()
        reporter.report(report(reason = "first"))
        reporter.report(report(reason = "second"))

        reporter.pendingPrompt.value?.reason shouldBe "first"
        reporter.dismissPrompt()
        reporter.pendingPrompt.value?.reason shouldBe "second"
    }

    @Test
    fun `a dismissed failure does not prompt again`() {
        val reporter = newReporter()
        reporter.report(report(reason = "same"))
        reporter.dismissPrompt()

        reporter.report(report(reason = "same"))

        reporter.pendingPrompt.value shouldBe null
    }

    @Test
    fun `suppressing a version drops its queued prompts too`() {
        val reporter = newReporter()
        val first = report(reason = "first")
        reporter.report(first)
        reporter.report(report(reason = "second"))

        reporter.beginSuppress(first)
        reporter.pendingPrompt.value?.reason shouldBe "second"

        reporter.suppressCurrentVersion(first)

        reporter.pendingPrompt.value shouldBe null
    }

    @Test
    fun `a cancelled suppression leaves the failure able to prompt again`() {
        val reporter = newReporter()
        val failure = report(reason = "same")
        reporter.report(failure)
        reporter.beginSuppress(failure)
        reporter.pendingPrompt.value shouldBe null

        reporter.report(failure)

        reporter.pendingPrompt.value?.reason shouldBe "same"
    }

    @Test
    fun `a source success keeps a sibling source's error`() {
        val reporter = newReporter()
        reporter.report(report(reason = "source one", sourceId = 1, sourceName = "One"), prompt = false)
        reporter.report(report(reason = "source two", sourceId = 2, sourceName = "Two"), prompt = false)
        reporter.errorsByPkg.value[PKG]?.reason shouldBe "source two"

        reporter.clearForSource(1)

        reporter.errorsByPkg.value[PKG]?.reason shouldBe "source two"
        reporter.clearForSource(2)
        reporter.errorsByPkg.value[PKG] shouldBe null
    }

    @Test
    fun `a source success keeps the extension's load error`() {
        val reporter = newReporter()
        reporter.report(report(reason = "load failed"), prompt = false)
        reporter.report(report(reason = "source failed", sourceId = 1), prompt = false)

        reporter.clearForSource(1)

        reporter.errorsByPkg.value[PKG]?.reason shouldBe "load failed"
    }

    @Test
    fun `forget drops the recorded failure and the persisted answers`() {
        val store = InMemoryPreferenceStore()
        val reporter = newReporter(store)
        reporter.report(report())
        reporter.dismissPrompt()

        reporter.forget(PKG)

        reporter.errorsByPkg.value shouldBe emptyMap()
        SourcePreferences(store, mockk(relaxed = true))
            .extensionErrorPromptsShown().get() shouldBe emptySet()
    }

    @Test
    fun `recorded failures and pending prompts survive a new reporter`() {
        val store = InMemoryPreferenceStore()
        val first = newReporter(store)
        first.report(report(reason = "first"))
        first.report(report(reason = "second"))

        val second = newReporter(store)
        // The prompt is held back until reconciliation knows the extension still exists.
        second.pendingPrompt.value shouldBe null
        second.reconcile(mapOf(PKG to 1L), dropMissing = true)

        second.pendingPrompt.value?.reason shouldBe "first"
        second.dismissPrompt()
        second.pendingPrompt.value?.reason shouldBe "second"
    }

    @Test
    fun `reconcile drops state for a version that is no longer installed`() {
        val reporter = newReporter()
        val failure = report(versionCode = 1)
        reporter.report(failure)
        reporter.dismissPrompt()

        reporter.reconcile(mapOf(PKG to 2L), dropMissing = true)

        reporter.errorsByPkg.value shouldBe emptyMap()
        // The shown key went with it, so the same failure may prompt again rather than being
        // remembered against a version that no longer exists.
        reporter.report(failure)
        reporter.pendingPrompt.value shouldBe failure
    }

    @Test
    fun `reconcile keeps an unknown version`() {
        val reporter = newReporter()
        reporter.report(report(versionCode = 0), prompt = false)

        reporter.reconcile(mapOf(PKG to 5L), dropMissing = true)

        reporter.errorsByPkg.value[PKG]?.versionCode shouldBe 0
    }

    @Test
    fun `reconcile leaves packages it was not told about alone`() {
        val reporter = newReporter()
        reporter.report(report(), prompt = false)

        reporter.reconcile(emptyMap(), dropMissing = false)

        reporter.errorsByPkg.value[PKG] shouldBe report()
    }

    @Test
    fun `concurrent reports of the same failure raise one prompt`() {
        val reporter = newReporter()
        val threads = 16
        val start = CountDownLatch(1)
        val done = CountDownLatch(threads)
        repeat(threads) {
            thread {
                start.await()
                repeat(20) { reporter.report(report(reason = "same failure")) }
                done.countDown()
            }
        }
        start.countDown()
        done.await()

        reporter.pendingPrompt.value?.reason shouldBe "same failure"
        // A duplicate queued by a lost update would surface here instead of the queue emptying.
        reporter.dismissPrompt()
        reporter.pendingPrompt.value shouldBe null
    }

    private companion object {
        const val PKG = "eu.example.ext"
    }
}
