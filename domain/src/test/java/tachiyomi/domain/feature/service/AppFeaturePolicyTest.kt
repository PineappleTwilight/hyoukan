package tachiyomi.domain.feature.service

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import tachiyomi.domain.feature.model.AppFeature

@Execution(ExecutionMode.CONCURRENT)
class AppFeaturePolicyTest {

    @Test
    fun `an adult feature needs both the master gate and its own switch`() {
        AppFeaturePolicy.isActive(AppFeature.EHENTAI, adultContentAllowed = false, available = true) shouldBe false
        AppFeaturePolicy.isActive(AppFeature.EHENTAI, adultContentAllowed = true, available = false) shouldBe false
        AppFeaturePolicy.isActive(AppFeature.EHENTAI, adultContentAllowed = true, available = true) shouldBe true
    }

    @Test
    fun `a standard feature ignores the adult gate`() {
        AppFeaturePolicy.isActive(AppFeature.MTL, adultContentAllowed = false, available = true) shouldBe true
        AppFeaturePolicy.isActive(AppFeature.MTL, adultContentAllowed = false, available = false) shouldBe false
    }

    @Test
    fun `activeFeatures keeps order and drops gated entries`() {
        AppFeaturePolicy.activeFeatures(
            features = listOf(AppFeature.MTL, AppFeature.EHENTAI, AppFeature.UPSCALING, AppFeature.DISCORD_RPC),
            adultContentAllowed = false,
            isAvailable = { it != AppFeature.UPSCALING },
        ) shouldBe listOf(AppFeature.MTL, AppFeature.DISCORD_RPC)
    }

    @Test
    fun `every feature is in exactly one of the adult and standard lists`() {
        (AppFeature.adultFeatures + AppFeature.standardFeatures).toSet() shouldBe AppFeature.entries.toSet()
        AppFeature.adultFeatures.size + AppFeature.standardFeatures.size shouldBe AppFeature.entries.size
    }
}
