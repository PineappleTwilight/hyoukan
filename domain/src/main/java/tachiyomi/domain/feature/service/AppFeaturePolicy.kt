package tachiyomi.domain.feature.service

import tachiyomi.domain.feature.model.AppFeature

/**
 * The pure rule that decides whether a feature is active.
 *
 * Kept Android-free (and dependency-free) so the offline harness can assert it: a feature is active
 * when the reader left it available, and an adult feature additionally needs the 18+ master gate.
 * Off never deletes anything - callers hide and disable, they do not clear the feature's data.
 */
object AppFeaturePolicy {

    fun isActive(
        feature: AppFeature,
        adultContentAllowed: Boolean,
        available: Boolean,
    ): Boolean = available && (!feature.adult || adultContentAllowed)

    /** The features in [features] that are active under the current gates, in their own order. */
    fun activeFeatures(
        features: List<AppFeature>,
        adultContentAllowed: Boolean,
        isAvailable: (AppFeature) -> Boolean,
    ): List<AppFeature> = features.filter { isActive(it, adultContentAllowed, isAvailable(it)) }
}
