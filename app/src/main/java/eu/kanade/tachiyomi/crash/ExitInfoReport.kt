package eu.kanade.tachiyomi.crash

import java.time.Instant

/** One recorded process exit, decoupled from [android.app.ApplicationExitInfo] for offline tests. */
data class ExitInfoRecord(
    val timestampMs: Long,
    val reason: String,
    val description: String? = null,
    val status: Int = 0,
    val importance: Int = 0,
    val pssKb: Long = 0,
    val rssKb: Long = 0,
    val trace: String? = null,
)

/**
 * Renders the system's process-exit history into the text a log dump carries. Kept free of
 * Android so [ExitInfoReportTest] can assert ordering and trace truncation.
 */
object ExitInfoReport {
    /** A trace longer than this is cut: the ANR trace of every thread can run to megabytes. */
    const val MAX_TRACE_CHARS = 200_000

    fun format(records: List<ExitInfoRecord>, maxTraceChars: Int = MAX_TRACE_CHARS): String {
        if (records.isEmpty()) return "(no process exits recorded by the system)"
        return records.sortedByDescending { it.timestampMs }.joinToString("\n\n") { record ->
            buildString {
                appendLine("--- ${record.reason} at ${Instant.ofEpochMilli(record.timestampMs)} ---")
                appendLine(
                    "status=${record.status} importance=${record.importance} " +
                        "pss=${record.pssKb}KB rss=${record.rssKb}KB",
                )
                record.description?.takeIf { it.isNotBlank() }?.let { appendLine("description: $it") }
                val trace = record.trace?.takeIf { it.isNotBlank() }
                if (trace == null) {
                    appendLine("(no trace attached)")
                } else {
                    appendLine("trace:")
                    if (trace.length <= maxTraceChars) {
                        append(trace)
                    } else {
                        append(trace.take(maxTraceChars))
                        appendLine()
                        append("... (truncated ${trace.length - maxTraceChars} chars)")
                    }
                }
            }.trimEnd()
        }
    }
}
