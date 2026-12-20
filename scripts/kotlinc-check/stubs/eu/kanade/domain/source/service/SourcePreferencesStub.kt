package eu.kanade.domain.source.service

import eu.kanade.tachiyomi.extension.ExtensionErrorReport
import mihon.domain.extension.model.ContentWarning
import tachiyomi.core.common.preference.Preference

/** Offline stub for check.sh: only the members compiled files touch. Never compiled into the app. */
class SourcePreferences {
    fun enabledContentWarnings(): Preference<Set<ContentWarning>> = error("stub")

    fun extensionErrorPromptsShown(): Preference<Set<String>> = error("stub")
    fun extensionErrorPromptsSuppressed(): Preference<Set<String>> = error("stub")
    fun extensionWatchdogEnabled(): Preference<Boolean> = error("stub")
    fun extensionErrorEntries(): Preference<List<ExtensionErrorReport>> = error("stub")
    fun extensionErrorPromptQueue(): Preference<List<ExtensionErrorReport>> = error("stub")
}
