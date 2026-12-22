package eu.kanade.tachiyomi.crash

import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

@Execution(ExecutionMode.CONCURRENT)
class ExitInfoReportTest {
    @Test
    fun `no recorded exits is stated, not left blank`() {
        ExitInfoReport.format(emptyList()) shouldBe "(no process exits recorded by the system)"
    }

    @Test
    fun `records are newest first with their details`() {
        val report = ExitInfoReport.format(
            listOf(
                ExitInfoRecord(timestampMs = 1_000, reason = "ANR", trace = "main thread"),
                ExitInfoRecord(
                    timestampMs = 3_000,
                    reason = "CRASH",
                    description = "java.lang.IllegalStateException",
                    status = 1,
                    importance = 100,
                    pssKb = 512,
                    rssKb = 1024,
                ),
            ),
        )

        report.indexOf("CRASH") shouldBeLessThan report.indexOf("ANR")
        report shouldContain "description: java.lang.IllegalStateException"
        report shouldContain "status=1 importance=100 pss=512KB rss=1024KB"
        report shouldContain "main thread"
    }

    @Test
    fun `a record without a trace says so`() {
        val report = ExitInfoReport.format(listOf(ExitInfoRecord(timestampMs = 1_000, reason = "LOW_MEMORY")))

        report shouldContain "(no trace attached)"
    }

    @Test
    fun `an oversized trace keeps its head and reports what was cut`() {
        val trace = "x".repeat(100)

        val report = ExitInfoReport.format(
            listOf(ExitInfoRecord(timestampMs = 1_000, reason = "ANR", trace = trace)),
            maxTraceChars = 10,
        )

        report shouldContain "xxxxxxxxxx"
        report shouldContain "(truncated 90 chars)"
        report.contains(trace) shouldBe false
    }

    private infix fun Int.shouldBeLessThan(other: Int) {
        assert(this < other) { "$this should be less than $other" }
    }
}
