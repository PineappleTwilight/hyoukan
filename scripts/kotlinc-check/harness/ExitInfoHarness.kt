import eu.kanade.tachiyomi.crash.ExitInfoRecord
import eu.kanade.tachiyomi.crash.ExitInfoReport

private var failures = 0

private fun check(label: String, actual: Any?, expected: Any?) {
    val ok = actual == expected
    if (!ok) failures++
    println("${if (ok) "ok:" else "FAIL:"} $label (expected=$expected actual=$actual)")
}

fun main() {
    // --- an empty history is stated, not left blank -----------------------------------------
    check(
        "empty history",
        ExitInfoReport.format(emptyList()),
        "(no process exits recorded by the system)",
    )

    // --- newest first, every detail carried -------------------------------------------------
    val report = ExitInfoReport.format(
        listOf(
            ExitInfoRecord(timestampMs = 1_000, reason = "ANR", trace = "main thread"),
            ExitInfoRecord(
                timestampMs = 3_000,
                reason = "CRASH",
                description = "boom",
                status = 1,
                importance = 100,
                pssKb = 512,
                rssKb = 1024,
            ),
        ),
    )
    check("newest first", report.indexOf("CRASH") < report.indexOf("ANR"), true)
    check("description carried", report.contains("description: boom"), true)
    check("status line carried", report.contains("status=1 importance=100 pss=512KB rss=1024KB"), true)
    check("trace carried", report.contains("main thread"), true)

    // --- a missing trace is stated, an oversized one keeps its head ------------------------
    check(
        "no trace is stated",
        ExitInfoReport.format(listOf(ExitInfoRecord(timestampMs = 1_000, reason = "LOW_MEMORY")))
            .contains("(no trace attached)"),
        true,
    )
    val longTrace = "x".repeat(100)
    val clipped = ExitInfoReport.format(
        listOf(ExitInfoRecord(timestampMs = 1_000, reason = "ANR", trace = longTrace)),
        maxTraceChars = 10,
    )
    check("trace head kept", clipped.contains("xxxxxxxxxx"), true)
    check("cut reported", clipped.contains("(truncated 90 chars)"), true)
    check("trace tail dropped", clipped.contains(longTrace), false)

    if (failures == 0) {
        println("ALL PASS")
    } else {
        println("$failures FAILURES")
        kotlin.system.exitProcess(1)
    }
}
