package tachiyomi.domain.feature.service

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.feature.model.AppFeature
import java.util.concurrent.ConcurrentHashMap

/**
 * The persisted answers from onboarding: the 18+ master gate and one availability switch per
 * [AppFeature].
 *
 * Availability is a normal (backed-up) preference; the 18+ answer is app state, because it is a
 * local privacy choice that a restored backup should not silently switch on. Nothing here ever
 * clears a feature's own settings or data - [AppFeaturePolicy] only decides whether it is active.
 */
@SingleIn(AppScope::class)
@Inject
class AppFeaturePreferences(
    private val preferenceStore: PreferenceStore,
) {

    fun adultContentAllowed(): Preference<Boolean> =
        preferenceStore.getBoolean(Preference.appStateKey(KEY_ADULT_CONTENT_ALLOWED), false)

    fun available(feature: AppFeature): Preference<Boolean> =
        preferenceStore.getBoolean(KEY_FEATURE_AVAILABLE + feature.key, true)

    fun isActive(feature: AppFeature): Boolean = AppFeaturePolicy.isActive(
        feature = feature,
        adultContentAllowed = adultContentAllowed().get(),
        available = available(feature).get(),
    )

    /**
     * [isActive] as one read-only preference, so settings rows can gate on it with the existing
     * `PreferenceDependency` instead of every row re-deriving adult + availability.
     */
    fun gate(feature: AppFeature): Preference<Boolean> =
        // Cached so a composable that reads the gate in every recomposition keeps one stable
        // preference (and therefore one collector) instead of a new combining flow each frame.
        gateCache.getOrPut(feature) { FeatureGatePreference(feature) }

    /**
     * [base] read through [feature]'s gate.
     *
     * Reads answer false while the feature is off, but writes still land in [base]: the switch
     * keeps the reader's own value, which is what makes turning the feature back on restore it
     * instead of resetting it.
     */
    fun gated(base: Preference<Boolean>, feature: AppFeature): Preference<Boolean> =
        GatedPreference(base, feature)

    private val gateCache = ConcurrentHashMap<AppFeature, Preference<Boolean>>()

    private inner class GatedPreference(
        private val base: Preference<Boolean>,
        private val feature: AppFeature,
    ) : Preference<Boolean> by base {
        override fun get(): Boolean = base.get() && isActive(feature)

        override fun changes(): Flow<Boolean> = combine(
            base.changes(),
            gate(feature).changes(),
        ) { value, featureActive -> value && featureActive }

        override fun stateIn(scope: CoroutineScope): StateFlow<Boolean> =
            changes().stateIn(scope, SharingStarted.Eagerly, get())
    }

    private inner class FeatureGatePreference(private val feature: AppFeature) : Preference<Boolean> {
        override fun key(): String = KEY_FEATURE_GATE + feature.key

        override fun get(): Boolean = isActive(feature)

        override fun set(value: Boolean) = available(feature).set(value)

        override fun isSet(): Boolean = available(feature).isSet() || adultContentAllowed().isSet()

        override fun delete() {
            available(feature).delete()
            adultContentAllowed().delete()
        }

        override fun defaultValue(): Boolean = true

        override fun changes(): Flow<Boolean> = combine(
            adultContentAllowed().changes(),
            available(feature).changes(),
        ) { adultAllowed, available ->
            AppFeaturePolicy.isActive(feature, adultContentAllowed = adultAllowed, available = available)
        }

        override fun stateIn(scope: CoroutineScope): StateFlow<Boolean> =
            changes().stateIn(scope, SharingStarted.Eagerly, get())
    }

    companion object {
        const val KEY_ADULT_CONTENT_ALLOWED = "pref_adult_content_allowed"
        const val KEY_FEATURE_AVAILABLE = "pref_feature_available_"
        const val KEY_FEATURE_GATE = "pref_feature_gate_"
    }
}
