package exh.pref

import exh.source.ExhPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import mihon.app.di.globalAppGraph
import tachiyomi.domain.feature.model.AppFeature

/**
 * E-Hentai/ExHentai availability with the onboarding 18+ gate applied on top of the feature's own
 * switch.
 *
 * The gate is a layer: [ExhPreferences.isHentaiEnabled] is never overwritten, so turning the gate
 * back on restores whatever the reader had chosen before.
 */
fun ExhPreferences.isHentaiActive(): Boolean =
    isHentaiEnabled().get() && isHentaiFeatureAvailable()

/** The onboarding gate alone, for surfaces that have a second condition besides the hentai switch. */
fun ExhPreferences.isHentaiFeatureAvailable(): Boolean =
    globalAppGraph.appFeaturePreferences.isActive(AppFeature.EHENTAI)

/**
 * Whether the separate E-Hentai extension should be kept out of the app.
 *
 * It is hidden whenever the built-in sources are active (the extension would duplicate them), and
 * always while the onboarding gate is off - otherwise turning the gate off would merely hand
 * E-Hentai over to the extension.
 */
fun ExhPreferences.shouldHideEhExtension(): Boolean =
    isHentaiActive() || !isHentaiFeatureAvailable()

/** Reactive form of [isHentaiActive], for the source map and other collectors. */
fun ExhPreferences.isHentaiActiveFlow(): Flow<Boolean> = combine(
    isHentaiEnabled().changes(),
    globalAppGraph.appFeaturePreferences.gate(AppFeature.EHENTAI).changes(),
) { hentaiEnabled, featureActive -> hentaiEnabled && featureActive }
