package mihon.feature.featureflags

import mihon.app.di.globalAppGraph
import mihon.domain.extension.model.ContentWarning
import tachiyomi.domain.feature.model.AppFeature
import tachiyomi.domain.manga.model.ContentRating

/*
 * The NSFW-content feature gate applied to the values extensions and the UI already store.
 *
 * These are read-side caps: the stored content warnings and rating are never overwritten, so
 * turning the feature back on restores exactly what the reader had chosen.
 */

/** Content warnings extensions may declare right now. */
fun Set<ContentWarning>.allowedNow(): Set<ContentWarning> =
    if (globalAppGraph.appFeaturePreferences.isActive(AppFeature.NSFW_EXTENSION_CONTENT)) {
        this
    } else {
        this - ContentWarning.NSFW
    }

/** Highest content rating the app exposes right now. */
fun ContentRating.allowedNow(): ContentRating =
    if (globalAppGraph.appFeaturePreferences.isActive(AppFeature.NSFW_EXTENSION_CONTENT)) {
        this
    } else {
        minOf(this, ContentRating.Teen)
    }
