package eu.kanade.tachiyomi.extension

import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

/**
 * The prompt dedupe key is built from the error message, so the message has to be reduced to the
 * part that actually identifies the failure before it is used as one.
 */
@Execution(ExecutionMode.CONCURRENT)
class ExtensionErrorReasonTest {

    @Test
    fun `the fetched url does not make a new failure`() {
        ExtensionErrorReason.fingerprint("Failed to fetch https://example.org/a") shouldBe
            ExtensionErrorReason.fingerprint("Failed to fetch https://example.org/b")
    }

    @Test
    fun `long numbers do not make a new failure`() {
        ExtensionErrorReason.fingerprint("timeout after 30000ms") shouldBe
            ExtensionErrorReason.fingerprint("timeout after 45000ms")
    }

    @Test
    fun `hex identifiers do not make a new failure`() {
        ExtensionErrorReason.fingerprint("request 8f14e45fceea167a failed") shouldBe
            ExtensionErrorReason.fingerprint("request 1c383cd30b7c298a failed")
    }

    @Test
    fun `http status codes stay distinct`() {
        ExtensionErrorReason.fingerprint("HTTP error 404") shouldNotBe
            ExtensionErrorReason.fingerprint("HTTP error 500")
    }

    @Test
    fun `case and whitespace are collapsed`() {
        ExtensionErrorReason.fingerprint("  Unable\tTO Parse \n chapter list ") shouldBe
            "unable to parse chapter list"
    }

    @Test
    fun `a long message is truncated to a bounded key`() {
        ExtensionErrorReason.fingerprint("x".repeat(500)).length shouldBe 100
    }
}
