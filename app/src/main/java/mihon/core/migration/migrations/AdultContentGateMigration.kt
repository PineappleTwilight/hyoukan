package mihon.core.migration.migrations

import mihon.core.migration.Migration
import mihon.core.migration.MigrationContext
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.feature.service.AppFeaturePreferences

/**
 * Turns the new 18+ gate on for people who were already using the app, so the update does not
 * hide adult features they had.
 *
 * A fresh install has not completed onboarding yet, so it stays off and is asked in the flow.
 * The answer is app state (never restored from a backup), so it is written straight through the
 * preference store rather than through the Metro graph, which a migration cannot reach.
 */
class AdultContentGateMigration : Migration {

    override val version: Float = 229f

    override suspend fun invoke(migrationContext: MigrationContext): Boolean = withIOContext {
        val preferenceStore = migrationContext.get<PreferenceStore>() ?: return@withIOContext false
        val onboardingComplete = preferenceStore
            .getBoolean(Preference.appStateKey("onboarding_complete"), false)
            .get()
        if (onboardingComplete) {
            preferenceStore
                .getBoolean(Preference.appStateKey(AppFeaturePreferences.KEY_ADULT_CONTENT_ALLOWED), false)
                .set(true)
        }
        true
    }
}
