package tachiyomi.domain.feature.model

/**
 * One optional, user-visible capability that onboarding can turn off.
 *
 * The choice is stored per feature by
 * [tachiyomi.domain.feature.service.AppFeaturePreferences]; off means the feature is disabled and
 * hidden, while its own settings and data stay untouched so turning it back on restores it.
 *
 * [key] is persisted, so it must never change once shipped. [adult] features additionally require
 * the 18+ master gate; they are the only ones that can be shown or hidden by it.
 */
enum class AppFeature(
    val key: String,
    val category: AppFeatureCategory,
    val adult: Boolean = false,
) {
    // Content - adult, each one individually switchable behind the 18+ gate.
    EHENTAI("ehentai", AppFeatureCategory.Content, adult = true),
    CHAPTER_COMPLETION_SOUNDS("chapter_completion_sounds", AppFeatureCategory.Content, adult = true),
    NSFW_EXTENSION_CONTENT("nsfw_extension_content", AppFeatureCategory.Content, adult = true),
    ADULT_DISCOVERY("adult_discovery", AppFeatureCategory.Content, adult = true),
    ADULT_ACHIEVEMENTS("adult_achievements", AppFeatureCategory.Content, adult = true),

    // AI and reading.
    MTL("mtl", AppFeatureCategory.AiReading),
    UPSCALING("upscaling", AppFeatureCategory.AiReading),
    WEBGPU_READER("webgpu_reader", AppFeatureCategory.AiReading),
    BOOK_READER("book_reader", AppFeatureCategory.AiReading),

    // Experience.
    ACHIEVEMENTS("achievements", AppFeatureCategory.Experience),
    DISCOVERY("discovery", AppFeatureCategory.Experience),
    SEQUEL_PREQUEL("sequel_prequel", AppFeatureCategory.Experience),

    // Integrations.
    DISCORD_RPC("discord_rpc", AppFeatureCategory.Integrations),
    CLOUD_SYNC("cloud_sync", AppFeatureCategory.Integrations),
    KOMGA("komga", AppFeatureCategory.Integrations),
    EXTENSION_ERROR_REPORTING("extension_error_reporting", AppFeatureCategory.Integrations),
    ;

    companion object {
        /** Everything behind the 18+ gate, in display order. */
        val adultFeatures: List<AppFeature> = entries.filter { it.adult }

        /** Everything outside the 18+ gate, in display order. */
        val standardFeatures: List<AppFeature> = entries.filterNot { it.adult }
    }
}

enum class AppFeatureCategory {
    Content,
    AiReading,
    Experience,
    Integrations,
}
