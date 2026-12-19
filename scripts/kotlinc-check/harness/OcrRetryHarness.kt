// Runs the REAL OCR retry policy, compiled straight from
// external/yakuyomi-engine/.../OcrRetryPolicy.kt.
//
// The rule this pins: a wider crop is only ever spent on a line that already failed, and it
// never replaces a read that succeeded. Getting it backwards is invisible on device - it just
// quietly degrades lines that used to read fine - so both directions are asserted here.

import li.joye.yakuyomi.engine.OcrRetryPolicy

private var failures = 0

private fun check(label: String, cond: Boolean) {
    if (!cond) {
        failures++
        println("FAIL: $label")
    } else {
        println("ok: $label")
    }
}

fun main() {
    // --- when to retry -------------------------------------------------------------------
    check("an empty read retries", OcrRetryPolicy.shouldRetry("", 0f, 0.5f))
    check("a read under the floor retries", OcrRetryPolicy.shouldRetry("text", 0.4f, 0.5f))
    check("a read at the floor does not retry", !OcrRetryPolicy.shouldRetry("text", 0.5f, 0.5f))
    check("a confident read does not retry", !OcrRetryPolicy.shouldRetry("text", 0.9f, 0.5f))
    check("blank text retries even with high prob", OcrRetryPolicy.shouldRetry(" ", 0.95f, 0.5f))

    // --- how much wider ------------------------------------------------------------------
    check("a small box gets more than the base pad", OcrRetryPolicy.retryPad(4, 30f) > 4)
    check("the retry pad is capped", OcrRetryPolicy.retryPad(4, 4000f) == OcrRetryPolicy.RETRY_CAP)
    check("a large box is capped, not proportional", OcrRetryPolicy.retryPad(8, 500f) == OcrRetryPolicy.RETRY_CAP)
    check("the retry pad is never below the base", OcrRetryPolicy.retryPad(12, 10f) == 12)
    check("a retry is always a different crop when room remains", OcrRetryPolicy.retryPad(4, 10f) >= 6)
    check("zero base still gets a rescue crop", OcrRetryPolicy.retryPad(0, 20f) > 0)

    // --- which read wins -----------------------------------------------------------------
    check("a more confident retry replaces the first read", OcrRetryPolicy.better(0.3f, 0.6f))
    check("a less confident retry is dropped", !OcrRetryPolicy.better(0.6f, 0.3f))
    check("a tie keeps the first read", !OcrRetryPolicy.better(0.5f, 0.5f))

    // --- inverted retry for white-on-black text ------------------------------------------
    check("a dark strip is retried inverted", OcrRetryPolicy.shouldTryInverted(40f))
    check("a paper-white strip is not inverted", !OcrRetryPolicy.shouldTryInverted(200f))
    check("the dark threshold sits at the documented value", OcrRetryPolicy.DARK_LUMINANCE == 90f)

    if (failures > 0) {
        println("FAILED: $failures case(s)")
        kotlin.system.exitProcess(1)
    }
    println("OK - all OcrRetry cases passed")
}
