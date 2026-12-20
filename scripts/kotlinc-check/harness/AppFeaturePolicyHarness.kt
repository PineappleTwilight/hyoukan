import tachiyomi.domain.feature.model.AppFeature
import tachiyomi.domain.feature.service.AppFeaturePolicy

// The one rule behind onboarding's feature gates, linked from the real source: a feature is active
// when its own switch is on, and an adult one also needs the 18+ master gate.

private var failures = 0

private fun check(name: String, actual: Any?, expected: Any?) {
    if (actual == expected) {
        println("ok: $name")
    } else {
        println("FAIL: $name (expected=$expected actual=$actual)")
        failures++
    }
}

fun main() {
    check(
        "an adult feature is off while the 18+ gate is off",
        AppFeaturePolicy.isActive(AppFeature.EHENTAI, adultContentAllowed = false, available = true),
        false,
    )
    check(
        "an adult feature follows its own switch when the gate is on",
        AppFeaturePolicy.isActive(AppFeature.EHENTAI, adultContentAllowed = true, available = false),
        false,
    )
    check(
        "an adult feature is on only with both gates",
        AppFeaturePolicy.isActive(AppFeature.EHENTAI, adultContentAllowed = true, available = true),
        true,
    )
    check(
        "a standard feature ignores the 18+ gate",
        AppFeaturePolicy.isActive(AppFeature.MTL, adultContentAllowed = false, available = true),
        true,
    )
    check(
        "a standard feature still follows its own switch",
        AppFeaturePolicy.isActive(AppFeature.MTL, adultContentAllowed = false, available = false),
        false,
    )
    check(
        "activeFeatures keeps order and drops gated entries",
        AppFeaturePolicy.activeFeatures(
            features = listOf(AppFeature.MTL, AppFeature.EHENTAI, AppFeature.UPSCALING),
            adultContentAllowed = false,
            isAvailable = { it != AppFeature.UPSCALING },
        ),
        listOf(AppFeature.MTL),
    )
    check(
        "chapter completion sounds are an adult feature",
        AppFeature.CHAPTER_COMPLETION_SOUNDS.adult,
        true,
    )
    check(
        "the two feature lists partition the catalogue",
        (AppFeature.adultFeatures + AppFeature.standardFeatures).size,
        AppFeature.entries.size,
    )

    if (failures > 0) {
        println("FAIL: AppFeaturePolicyHarness ($failures failed)")
        kotlin.system.exitProcess(1)
    }
    println("PASS: AppFeaturePolicyHarness")
}
