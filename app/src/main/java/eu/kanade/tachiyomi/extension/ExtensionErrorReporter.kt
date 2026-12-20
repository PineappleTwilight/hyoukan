package eu.kanade.tachiyomi.extension

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.source.service.SourcePreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import tachiyomi.domain.feature.model.AppFeature
import tachiyomi.domain.feature.service.AppFeaturePreferences

/**
 * Collects extension failures and decides which one the user should be asked to report.
 *
 * A failing extension keeps failing, so every rule here exists to stop the prompt from repeating:
 * a shown-prompt set keyed by the exact failure, a suppression set keyed by package and version
 * code, and the user's own switch for the whole system. A new version of the same extension is a
 * new thing that can break a new way, so it clears neither set implicitly.
 *
 * Three pieces of state back that:
 *
 * - [entries], one report per failing source (or per package for a load failure), which survives a
 *   source recovering and is what the extensions list reads through [errorsByPkg].
 * - [promptQueue], the failures that may be shown, oldest first. [pendingPrompt] is its head. A
 *   failure arriving while another prompt is up waits here instead of being dropped.
 * - the persisted shown/suppressed sets in [SourcePreferences], which are the user's answers and
 *   outlive a process death.
 *
 * Entries and the queue are persisted too, so a restart does not erase what the app already knew.
 * Every mutation of any of it happens under [lock]: failures arrive from paging workers, download
 * threads and reader coroutines at once, and a read-modify-write on a preference set would
 * otherwise lose one of two simultaneous updates.
 */
@Inject
@SingleIn(AppScope::class)
class ExtensionErrorReporter(
    private val sourcePreferences: SourcePreferences,
    private val appFeaturePreferences: AppFeaturePreferences,
) {

    private val lock = Any()

    /**
     * Latest report per failing thing, most recent last. Keyed `s:<sourceId>` for a runtime source
     * failure and `p:<pkgName>` for a load failure, which has no source: a success from one source
     * must not clear another source's failure or the extension's own load error.
     */
    private val entries = LinkedHashMap<String, ExtensionErrorReport>()

    /** Failures waiting to be shown, deduped by [ExtensionErrorReport.dedupeKey]. */
    private val promptQueue = ArrayDeque<ExtensionErrorReport>()

    private val _pendingPrompt = MutableStateFlow<ExtensionErrorReport?>(null)
    val pendingPrompt: StateFlow<ExtensionErrorReport?> = _pendingPrompt.asStateFlow()

    /**
     * Latest failure per package, for subtext on the extensions list. Keyed by package name alone
     * because that is what the list row knows; install and load errors both land here.
     */
    private val _errorsByPkg = MutableStateFlow<Map<String, ExtensionErrorReport>>(emptyMap())
    val errorsByPkg: StateFlow<Map<String, ExtensionErrorReport>> = _errorsByPkg.asStateFlow()

    init {
        synchronized(lock) {
            restoreLocked()
            publishErrorsLocked()
            // The prompt is deliberately not published yet: a restored prompt may be for a version
            // that was updated or uninstalled while the app was dead, and showing it for a moment
            // only to tear it down on the first reconcile is worse than showing it a second later.
            // The first [reconcile] or [report] publishes it.
        }
    }

    /**
     * Records a failure. Safe to call from any thread and for the same failure repeatedly: only a
     * failure that has not been prompted for yet can raise a prompt.
     *
     * The failure is always recorded even when no prompt may follow, so the extensions list keeps
     * explaining why a source returns nothing. Turning the watchdog off, or [prompt] being false,
     * is about interrupting the user - not about hiding the evidence.
     *
     * @param prompt false to record the failure without interrupting. For the multi-source
     * fan-outs - the global search and the source feed - which hit several sources at once and
     * would otherwise raise a burst of popups over the results.
     */
    fun report(report: ExtensionErrorReport, prompt: Boolean = true) {
        // Off in onboarding means the whole reporting system is gone: no prompt, and no error
        // subtext either - the extensions list is not supposed to explain a feature that does
        // not exist. Recorded answers are kept for when it is turned back on.
        if (!appFeaturePreferences.isActive(AppFeature.EXTENSION_ERROR_REPORTING)) return

        synchronized(lock) {
            trackLocked(report)

            if (!prompt) return
            if (!sourcePreferences.extensionWatchdogEnabled().get()) return
            if (isSuppressedLocked(report)) return
            if (hasPromptedLocked(report)) return
            if (promptQueue.any { it.dedupeKey == report.dedupeKey }) return
            // Refuse rather than evict: the oldest queued prompt has waited longest and a failure
            // that keeps failing reports itself again, so the newest is the cheapest one to lose.
            if (promptQueue.size >= MAX_PROMPT_QUEUE) return

            promptQueue.addLast(report)
            persistQueueLocked()
            publishPromptLocked()
        }
    }

    /**
     * The user acknowledged the prompt.
     *
     * Only now is the failure marked as shown. Marking it when it was queued meant a process death
     * between queueing and display suppressed it forever; here the worst case is that it is shown
     * once more.
     */
    fun dismissPrompt() {
        synchronized(lock) {
            val head = promptQueue.removeFirstOrNull() ?: return
            markPromptedLocked(head)
            persistQueueLocked()
            publishPromptLocked()
        }
    }

    /**
     * The user asked not to be told about this version again and the confirmation is now open.
     *
     * The prompt leaves the queue but is deliberately not marked as shown: the answer is still
     * pending. Confirming calls [suppressCurrentVersion]; cancelling leaves the failure unseen, so
     * a recurrence can prompt again instead of being silently swallowed.
     */
    fun beginSuppress(report: ExtensionErrorReport) {
        synchronized(lock) {
            if (!promptQueue.removeAll { it.dedupeKey == report.dedupeKey }) return
            persistQueueLocked()
            publishPromptLocked()
        }
    }

    /**
     * The user confirmed they do not want to be told about this version again.
     *
     * Takes the report rather than reading it off [pendingPrompt], because the popup that offered
     * this is dismissed before the confirmation is answered - the report has to survive that.
     */
    fun suppressCurrentVersion(report: ExtensionErrorReport) {
        synchronized(lock) {
            promptQueue.removeAll { it.versionKey == report.versionKey }
            val suppressed = sourcePreferences.extensionErrorPromptsSuppressed()
            suppressed.set(suppressed.get() + report.versionKey)
            persistQueueLocked()
            publishPromptLocked()
        }
    }

    /**
     * The user turned the watchdog off for good, not just for this extension.
     *
     * Covers every extension rather than one, because the thing prompting is the system as a whole:
     * an extension that fails silently is normal, and a user who has seen three of these popups in
     * a row wants them to stop, not to keep being told about each source separately. Re-enabling
     * lives in settings.
     */
    fun disableSystem() {
        synchronized(lock) {
            promptQueue.clear()
            persistQueueLocked()
            publishPromptLocked()
            sourcePreferences.extensionWatchdogEnabled().set(false)
        }
    }

    fun errorFor(pkgName: String): ExtensionErrorReport? = _errorsByPkg.value[pkgName]

    /**
     * Drops every recorded failure and queued prompt for [pkgName].
     *
     * Called when the extension is gone or the user dismisses its retained install error. The
     * user's own answers are kept: [dismissPrompt] and [suppressCurrentVersion] are about being
     * interrupted, and a repeat of a failure the user acknowledged should not start popping up
     * again just because the source answered once. [forget] is the one that drops those.
     */
    fun clear(pkgName: String) {
        synchronized(lock) {
            val entriesChanged = entries.entries.removeAll { it.value.pkgName == pkgName }
            val queueChanged = promptQueue.removeAll { it.pkgName == pkgName }
            if (entriesChanged) {
                persistEntriesLocked()
                publishErrorsLocked()
            }
            if (queueChanged) {
                persistQueueLocked()
                publishPromptLocked()
            }
        }
    }

    /**
     * Drops the recorded failure of one source, leaving its siblings and the extension's own load
     * error alone.
     *
     * Called when a source call succeeds: whatever was recorded for that source no longer holds.
     * Most failures that reach here are the site being briefly unavailable rather than the scraper
     * being broken - a 500, a 421, a rate limit or a dropped connection all recover on their own -
     * and an extension that keeps its error badge after it is plainly working again reads as still
     * broken on the extensions page. Package-wide [clear] would hide a second source that is still
     * failing.
     */
    fun clearForSource(sourceId: Long) {
        synchronized(lock) {
            val entryChanged = entries.remove("s:$sourceId") != null
            val queueChanged = promptQueue.removeAll { it.sourceId == sourceId }
            if (entryChanged) {
                persistEntriesLocked()
                publishErrorsLocked()
            }
            if (queueChanged) {
                persistQueueLocked()
                publishPromptLocked()
            }
        }
    }

    /**
     * Forgets an extension entirely: the recorded failures, queued prompts, and the persisted
     * shown/suppressed bookkeeping for it.
     *
     * Called on uninstall, the one moment those persisted keys are known dead. They would
     * otherwise only ever grow - every distinct failure adds one, and nothing else removes any -
     * and each key outlives the extension that earned it. A reinstall of the same version starts
     * with a clean sheet, which is the right reading: whatever the user answered before, they
     * answered about a copy they chose to remove.
     */
    fun forget(pkgName: String) {
        synchronized(lock) {
            entries.entries.removeAll { it.value.pkgName == pkgName }
            promptQueue.removeAll { it.pkgName == pkgName }
            // Both key shapes - versionKey and dedupeKey - start with "pkgName:", and the trailing
            // colon is what keeps one package name from matching another that shares a prefix.
            val prefix = "$pkgName:"
            val shown = sourcePreferences.extensionErrorPromptsShown()
            shown.set(shown.get().filterNot { it.startsWith(prefix) }.toSet())
            val suppressed = sourcePreferences.extensionErrorPromptsSuppressed()
            suppressed.set(suppressed.get().filterNot { it.startsWith(prefix) }.toSet())
            persistEntriesLocked()
            persistQueueLocked()
            publishErrorsLocked()
            publishPromptLocked()
        }
    }

    /**
     * Drops what an extension change made obsolete: a report or prompt for a version that is no
     * longer installed, and the shown/suppressed keys that belong to it.
     *
     * [installedVersions] is package name to version code. At startup it is the complete set built
     * from every load result, so [dropMissing] also removes extensions that were uninstalled while
     * the app was dead; at install/update time it holds just the changed extension, and a package
     * absent from it must be left alone. A version code of 0 means the loader could not read it,
     * and an unknown version is never treated as a mismatch.
     *
     * Also the point where a restored prompt is first published, after this pruning.
     */
    fun reconcile(installedVersions: Map<String, Long>, dropMissing: Boolean = false) {
        synchronized(lock) {
            var entriesChanged = false
            val iterator = entries.entries.iterator()
            while (iterator.hasNext()) {
                if (isStale(iterator.next().value, installedVersions, dropMissing)) {
                    iterator.remove()
                    entriesChanged = true
                }
            }

            val queueChanged = promptQueue.removeAll { isStale(it, installedVersions, dropMissing) }

            for (preference in listOf(
                sourcePreferences.extensionErrorPromptsShown(),
                sourcePreferences.extensionErrorPromptsSuppressed(),
            )) {
                val keys = preference.get()
                val kept = keys.filterNot { isKeyStale(it, installedVersions, dropMissing) }.toSet()
                if (kept.size != keys.size) preference.set(kept)
            }

            if (entriesChanged) {
                persistEntriesLocked()
                publishErrorsLocked()
            }
            if (queueChanged) persistQueueLocked()
            publishPromptLocked()
        }
    }

    private fun isStale(
        report: ExtensionErrorReport,
        installedVersions: Map<String, Long>,
        dropMissing: Boolean,
    ): Boolean {
        val installed = installedVersions[report.pkgName]
        if (installed == null) return dropMissing
        if (installed <= 0L || report.versionCode <= 0L) return false
        return installed != report.versionCode
    }

    private fun isKeyStale(
        key: String,
        installedVersions: Map<String, Long>,
        dropMissing: Boolean,
    ): Boolean {
        // Package names cannot contain a colon, so the first two fields are unambiguous even
        // though the trailing part of a dedupe key is a free-form message.
        val pkgName = key.substringBefore(':')
        val versionCode = key.substringAfter(':', "").substringBefore(':').toLongOrNull()
            ?: return false
        val installed = installedVersions[pkgName]
        if (installed == null) return dropMissing
        if (installed <= 0L || versionCode <= 0L) return false
        return installed != versionCode
    }

    private fun trackLocked(report: ExtensionErrorReport) {
        val key = entryKey(report)
        // Re-inserting keeps the map in recency order, which is how errorsByPkg picks a winner.
        entries.remove(key)
        entries[key] = report
        while (entries.size > MAX_TRACKED_ENTRIES) {
            entries.remove(entries.keys.first())
        }
        persistEntriesLocked()
        publishErrorsLocked()
    }

    private fun entryKey(report: ExtensionErrorReport): String =
        report.sourceId?.let { "s:$it" } ?: "p:${report.pkgName}"

    private fun hasPromptedLocked(report: ExtensionErrorReport): Boolean =
        report.dedupeKey in sourcePreferences.extensionErrorPromptsShown().get()

    private fun markPromptedLocked(report: ExtensionErrorReport) {
        val shown = sourcePreferences.extensionErrorPromptsShown()
        shown.set(shown.get() + report.dedupeKey)
    }

    private fun isSuppressedLocked(report: ExtensionErrorReport): Boolean =
        report.versionKey in sourcePreferences.extensionErrorPromptsSuppressed().get()

    private fun restoreLocked() {
        sourcePreferences.extensionErrorEntries().get()
            .takeLast(MAX_TRACKED_ENTRIES)
            .forEach { entries[entryKey(it)] = it }

        sourcePreferences.extensionErrorPromptQueue().get().forEach { report ->
            if (promptQueue.size >= MAX_PROMPT_QUEUE) return@forEach
            if (promptQueue.none { it.dedupeKey == report.dedupeKey }) {
                promptQueue.addLast(report)
            }
        }
    }

    private fun persistEntriesLocked() {
        // No stack trace: the entries only feed the row subtext, and a trace per entry would make
        // the preference dozens of kilobytes for text nothing reads.
        sourcePreferences.extensionErrorEntries().set(entries.values.map { it.copy(stackTrace = null) })
    }

    private fun persistQueueLocked() {
        // The queue's reports are what "copy error details" prints, so the trace is kept - bounded,
        // since an extension trace can be arbitrarily long and this is a preference write per prompt.
        sourcePreferences.extensionErrorPromptQueue().set(
            promptQueue.map { it.copy(stackTrace = it.stackTrace?.take(MAX_PERSISTED_STACK_TRACE)) },
        )
    }

    private fun publishErrorsLocked() {
        val byPkg = LinkedHashMap<String, ExtensionErrorReport>()
        entries.values.forEach { byPkg[it.pkgName] = it }
        _errorsByPkg.value = byPkg
    }

    private fun publishPromptLocked() {
        _pendingPrompt.value = promptQueue.firstOrNull()
    }

    private companion object {
        /** Enough to keep every installed extension's latest failure without growing forever. */
        const val MAX_TRACKED_ENTRIES = 50

        /** A burst of failures must not turn into a burst of dialogs, but it must not be lost either. */
        const val MAX_PROMPT_QUEUE = 8

        const val MAX_PERSISTED_STACK_TRACE = 8_000
    }
}

/**
 * A single extension failure, with enough identity to name the repository it came from so the user
 * reports it to that repository rather than to the app's own support channels.
 */
@Serializable
data class ExtensionErrorReport(
    val pkgName: String,
    val extensionName: String,
    val versionName: String,
    val versionCode: Long,
    val reason: String,
    val repoName: String? = null,
    val repoWebsiteUrl: String? = null,
    val sourceName: String? = null,
    /** The failing source, when the failure belongs to one. Identity only; never displayed. */
    val sourceId: Long? = null,
    /** Full trace, kept out of the prompt text but included in a copied report. */
    val stackTrace: String? = null,
    /** Issue search scoped to the repository that ships this extension, not to this app. */
    val searchUrl: String,
) {
    /** Suppression granularity: one version of one extension. */
    val versionKey: String get() = "$pkgName:$versionCode"

    /**
     * Prompt granularity: one version failing one particular way.
     *
     * The reason goes through [ExtensionErrorReason.fingerprint] so the same failure with a
     * different URL, request id or timeout in its message is still the same failure.
     */
    val dedupeKey: String get() = "$pkgName:$versionCode:${ExtensionErrorReason.fingerprint(reason)}"
}
