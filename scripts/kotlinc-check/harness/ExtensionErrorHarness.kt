import eu.kanade.tachiyomi.extension.ExtensionErrorReason

// The prompt dedupe fingerprint, linked from the real source (see run-harness.sh).
// Keyed on the raw message, one broken scraper re-prompts for every page it tries;
// keyed too loosely, two different failures share one prompt.

private var failures = 0

private fun check(name: String, actual: Any?, expected: Any?) {
    if (actual == expected) {
        println("ok: $name")
    } else {
        println("FAIL: $name (expected=$expected actual=$actual)")
        failures++
    }
}

fun main() {
    val fingerprint = ExtensionErrorReason::fingerprint

    check(
        "the fetched url does not make a new failure",
        fingerprint("Failed to fetch https://example.org/a"),
        fingerprint("Failed to fetch https://example.org/b"),
    )
    check(
        "long numbers do not make a new failure",
        fingerprint("timeout after 30000ms"),
        fingerprint("timeout after 45000ms"),
    )
    check(
        "hex identifiers do not make a new failure",
        fingerprint("request 8f14e45fceea167a failed"),
        fingerprint("request 1c383cd30b7c298a failed"),
    )
    check(
        "http status codes stay distinct",
        fingerprint("HTTP error 404") != fingerprint("HTTP error 500"),
        true,
    )
    check(
        "case and whitespace are collapsed",
        fingerprint("  Unable\tTO Parse \n chapter list "),
        "unable to parse chapter list",
    )
    check(
        "a long message is truncated to a bounded key",
        fingerprint("x".repeat(500)).length,
        100,
    )
    check(
        "a real extension failure keeps its shape",
        fingerprint("java.lang.IllegalStateException: Unable to parse chapter list at https://site.example/manga/123"),
        "java.lang.illegalstateexception: unable to parse chapter list at <url>",
    )

    if (failures > 0) {
        println("FAIL: ExtensionErrorHarness ($failures failed)")
        kotlin.system.exitProcess(1)
    }
    println("PASS: ExtensionErrorHarness")
}
