package eu.kanade.tachiyomi.util

import android.content.Context
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.util.storage.getUriCompat
import eu.kanade.tachiyomi.util.system.createFileInCacheDir
import eu.kanade.tachiyomi.util.system.toShareIntent
import eu.kanade.tachiyomi.util.system.toast
import mihon.app.di.globalAppGraph
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.lang.withNonCancellableContext
import tachiyomi.core.common.util.lang.withUIContext

/**
 * Rich, one-tap log dump + share.
 *
 * [dumpLogs] captures everything a field report needs in a single file:
 *  - the debug-info header (device/build state, memory, storage, battery, WebView, locale)
 *  - extension health (problematic/outdated extensions)
 *  - the always-on [eu.kanade.tachiyomi.crash.LogcatCapture] ring (every level, not just ERROR)
 *  - a pointer to the previous crash report, if any
 *
 * This is the single entry point behind the crash screen's "Share crash logs" and the Advanced
 * settings "Share crash logs" row — no uncaught exception required.
 */
@Inject
@SingleIn(AppScope::class)
class CrashLogUtil(
    private val context: Context,
    private val extensionManager: ExtensionManager = globalAppGraph.extensionManager,
) {

    /**
     * Build a full dump file (debug info + extensions + logcat ring + previous crash) and open the
     * share sheet on it. If [exception] is non-null it is included as the crash body.
     */
    suspend fun dumpLogs(exception: Throwable? = null) = withNonCancellableContext {
        try {
            val timestamp = System.currentTimeMillis()
            // Build the full dump off the main thread (disk I/O + logcat exec).
            val file = withIOContext {
                val out = context.createFileInCacheDir("houri_dump_$timestamp.log")
                val report = eu.kanade.tachiyomi.crash.CrashReport.from(
                    throwable = exception ?: Throwable("Manual dump"),
                    thread = Thread.currentThread(),
                    debugInfo = eu.kanade.tachiyomi.crash.CrashDiagnostics.freshDebugInfo(context),
                    extensionsInfo = getExtensionsInfo(),
                )
                val previous = eu.kanade.tachiyomi.crash.CrashDiagnostics
                    .previousCrashPointer(context, timestamp)

                out.writeText(
                    buildString {
                        appendLine("=== HYOUKAN LOG DUMP ===")
                        appendLine("Timestamp: ${java.time.Instant.ofEpochMilli(timestamp)}")
                        appendLine("Process: ${android.os.Process.myPid()}")
                        appendLine()
                        appendLine(report.debugInfo)
                        appendLine()
                        report.extensionsInfo?.let {
                            appendLine(it)
                            appendLine()
                        }
                        previous?.let {
                            appendLine("Previous crash report: $it")
                            appendLine()
                        }
                        // KMK --> The one-tap dump must also answer a hang: the OS records the
                        // ANR reason and, when it took one, the main thread's trace here. It is
                        // the same permission-free read the dedicated system dump uses, so a
                        // TECNO-style "has stopped responding" report no longer needs a second
                        // dump variant the reporter may not have installed.
                        appendLine("=== PROCESS EXIT HISTORY (system records, newest first) ===")
                        appendLine(exitInfoSection())
                        appendLine()
                        // KMK <--
                        if (exception != null) {
                            appendLine("Thread: ${report.threadName}")
                            appendLine("Exception: ${report.type}: ${report.message ?: ""}")
                            appendLine(report.stackTrace)
                            appendLine()
                        }
                        val ring = eu.kanade.tachiyomi.crash.LogcatCapture.snapshot()
                        appendLine("=== LOG CAT (last ${minOf(ring.size, 1000)} lines of ring) ===")
                        ring.takeLast(1000).forEach { appendLine(it) }
                        // KMK --> The GPU libraries log through android.util.Log, not the app's
                        // logcat bus, so the ring above cannot carry a renderer/driver failure.
                        // Own-process logcat is readable without a permission; this is where a
                        // WebGPU adapter line, an uncaptured validation error or a swapchain
                        // error streak appears in a phone-only dump.
                        val system = eu.kanade.tachiyomi.crash.LogcatCapture.systemSnapshot()
                        if (system.isNotEmpty()) {
                            appendLine()
                            appendLine("=== SYSTEM LOGCAT (own process, last ${system.size} lines) ===")
                            system.forEach { appendLine(it) }
                        }
                        // KMK <--
                    },
                )
                out
            }
            val uri = file.getUriCompat(context)
            context.startActivity(uri.toShareIntent(context, "text/plain"))
        } catch (e: Throwable) {
            withUIContext { context.toast("Failed to get logs: ${e.message}") }
        }
    }

    /**
     * Build a system-side dump and open the share sheet on it.
     *
     * Unlike [dumpLogs] this asks the platform instead of our ring: the OS's own record of this
     * process's exits (ANRs above all, with their trace when the system attached one) and the
     * crash logcat buffer. A hang that never reached our logger can still leave a stack here.
     */
    suspend fun dumpSystemLogs() = withNonCancellableContext {
        try {
            val timestamp = System.currentTimeMillis()
            val file = withIOContext {
                val out = context.createFileInCacheDir("houri_system_$timestamp.log")
                out.writeText(
                    buildString {
                        appendLine("=== HYOUKAN SYSTEM LOG DUMP ===")
                        appendLine("Timestamp: ${java.time.Instant.ofEpochMilli(timestamp)}")
                        appendLine("Process: ${android.os.Process.myPid()}")
                        appendLine()
                        appendLine("=== PROCESS EXIT HISTORY (system records, newest first) ===")
                        appendLine(exitInfoSection())
                        appendLine()
                        val crash = eu.kanade.tachiyomi.crash.LogcatCapture.crashBufferSnapshot()
                        appendLine("=== CRASH LOGCAT BUFFER (${crash.size} lines) ===")
                        if (crash.isEmpty()) {
                            appendLine("(empty or unreadable)")
                        } else {
                            crash.forEach { appendLine(it) }
                        }
                        appendLine()
                        // Say what this dump cannot contain instead of leaving the absence
                        // unexplained: the ANR verdict is written by system_server, whose lines
                        // Android never hands to a non-root app.
                        appendLine(
                            "Note: Android only lets an app read logcat for its own process, so the " +
                                "system_server lines that carry the ANR verdict are not included.",
                        )
                    },
                )
                out
            }
            val uri = file.getUriCompat(context)
            context.startActivity(uri.toShareIntent(context, "text/plain"))
        } catch (e: Throwable) {
            withUIContext { context.toast("Failed to get system logs: ${e.message}") }
        }
    }

    /** The exit-history section, or a one-line explanation when the platform cannot provide it. */
    private fun exitInfoSection(): String {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) {
            return "(process exit history requires Android 11+)"
        }
        return try {
            eu.kanade.tachiyomi.crash.ExitInfoReport.format(readExitInfoRecords())
        } catch (e: Throwable) {
            "(could not read process exit history: ${e.message})"
        }
    }

    @androidx.annotation.RequiresApi(android.os.Build.VERSION_CODES.R)
    private fun readExitInfoRecords(): List<eu.kanade.tachiyomi.crash.ExitInfoRecord> {
        val activityManager =
            context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
                ?: return emptyList()
        return activityManager
            .getHistoricalProcessExitReasons(context.packageName, 0, MAX_EXIT_RECORDS)
            .map { info ->
                eu.kanade.tachiyomi.crash.ExitInfoRecord(
                    timestampMs = info.timestamp,
                    reason = exitReasonLabel(info.reason),
                    description = info.description,
                    status = info.status,
                    importance = info.importance,
                    pssKb = info.pss,
                    rssKb = info.rss,
                    trace = runCatching { readTrace(info.traceInputStream) }.getOrNull(),
                )
            }
    }

    /** The ANR/crash trace the system attached to an exit record, or null when it has none. */
    private fun readTrace(stream: java.io.InputStream?): String? =
        stream?.bufferedReader()?.use { it.readText() }

    /**
     * A readable label per [android.app.ApplicationExitInfo] reason. Constants newer than the
     * API 30 floor are inlined ints, so naming them is safe wherever the version check lets us in.
     */
    @android.annotation.SuppressLint("NewApi")
    @androidx.annotation.RequiresApi(android.os.Build.VERSION_CODES.R)
    private fun exitReasonLabel(reason: Int): String = when (reason) {
        android.app.ApplicationExitInfo.REASON_ANR -> "ANR"
        android.app.ApplicationExitInfo.REASON_CRASH -> "CRASH"
        android.app.ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
        android.app.ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
        android.app.ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE_USAGE"
        android.app.ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
        android.app.ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
        android.app.ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF"
        android.app.ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INITIALIZATION_FAILURE"
        android.app.ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "PERMISSION_CHANGE"
        android.app.ApplicationExitInfo.REASON_FREEZER -> "FREEZER"
        android.app.ApplicationExitInfo.REASON_PACKAGE_STATE_CHANGE -> "PACKAGE_STATE_CHANGE"
        android.app.ApplicationExitInfo.REASON_PACKAGE_UPDATED -> "PACKAGE_UPDATED"
        android.app.ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "DEPENDENCY_DIED"
        android.app.ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
        android.app.ApplicationExitInfo.REASON_OTHER -> "OTHER"
        else -> "UNKNOWN($reason)"
    }

    private companion object {
        /** The platform keeps a bounded history; ten entries is the ANR-relevant tail. */
        const val MAX_EXIT_RECORDS = 10
    }

    /** The debug-info header. Delegates to the cached [eu.kanade.tachiyomi.crash.CrashDiagnostics]. */
    fun getDebugInfo(): String = eu.kanade.tachiyomi.crash.CrashDiagnostics.debugInfo(context)

    /** The extension-health section, or null. Delegates to the cached diagnostics. */
    internal fun getExtensionsInfo(): String? = eu.kanade.tachiyomi.crash.CrashDiagnostics.extensionsInfo()

    /**
     * Delete every crash/dump file, clear the always-on logcat ring, and clear the system logcat
     * buffer. Returns a human-readable summary for the UI.
     */
    fun clearLogs(): String {
        return try {
            val deleted = eu.kanade.tachiyomi.crash.CrashLogWriter.deleteAll(context)
            val ringLines = eu.kanade.tachiyomi.crash.LogcatCapture.size()
            eu.kanade.tachiyomi.crash.LogcatCapture.clear(includeSystem = true)
            "Cleared $deleted crash/dump files and $ringLines ring lines"
        } catch (e: Exception) {
            "Failed to clear logs: ${e.message}"
        }
    }
}
