package eu.kanade.presentation.more.onboarding

import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.BuildConfig
import tachiyomi.domain.feature.model.AppFeature
import tachiyomi.i18n.kmk.KMR

/** One switch in the onboarding feature steps: the gate plus the copy shown beside it. */
internal data class FeatureChoice(
    val feature: AppFeature,
    val title: StringResource,
    val summary: StringResource,
)

/** A titled section of feature switches. A null title renders the switches without a header. */
internal data class FeatureChoiceGroup(
    val title: StringResource?,
    val choices: List<FeatureChoice>,
)

/**
 * The onboarding order and copy for every [AppFeature].
 *
 * Kept apart from the steps so the adult step and the general step agree on one list, and so a new
 * feature is one entry here plus its gating points.
 */
internal object FeatureCatalog {

    val adult: List<FeatureChoice> = listOf(
        FeatureChoice(
            AppFeature.EHENTAI,
            KMR.strings.onboarding_feature_ehentai_title,
            KMR.strings.onboarding_feature_ehentai_summary,
        ),
        FeatureChoice(
            AppFeature.CHAPTER_COMPLETION_SOUNDS,
            KMR.strings.onboarding_feature_chapter_sounds_title,
            KMR.strings.onboarding_feature_chapter_sounds_summary,
        ),
        FeatureChoice(
            AppFeature.NSFW_EXTENSION_CONTENT,
            KMR.strings.onboarding_feature_nsfw_content_title,
            KMR.strings.onboarding_feature_nsfw_content_summary,
        ),
        FeatureChoice(
            AppFeature.ADULT_DISCOVERY,
            KMR.strings.onboarding_feature_adult_discovery_title,
            KMR.strings.onboarding_feature_adult_discovery_summary,
        ),
        FeatureChoice(
            AppFeature.ADULT_ACHIEVEMENTS,
            KMR.strings.onboarding_feature_adult_achievements_title,
            KMR.strings.onboarding_feature_adult_achievements_summary,
        ),
    )

    /** The non-adult switches, grouped as the features step renders them. */
    val standardGroups: List<FeatureChoiceGroup> = listOf(
        FeatureChoiceGroup(
            KMR.strings.onboarding_features_group_ai,
            listOf(
                FeatureChoice(
                    AppFeature.MTL,
                    KMR.strings.onboarding_feature_mtl_title,
                    KMR.strings.onboarding_feature_mtl_summary,
                ),
                FeatureChoice(
                    AppFeature.UPSCALING,
                    KMR.strings.onboarding_feature_upscaling_title,
                    KMR.strings.onboarding_feature_upscaling_summary,
                ),
                FeatureChoice(
                    AppFeature.WEBGPU_READER,
                    KMR.strings.onboarding_feature_webgpu_title,
                    KMR.strings.onboarding_feature_webgpu_summary,
                ),
                FeatureChoice(
                    AppFeature.BOOK_READER,
                    KMR.strings.onboarding_feature_book_reader_title,
                    KMR.strings.onboarding_feature_book_reader_summary,
                ),
            ),
        ),
        FeatureChoiceGroup(
            KMR.strings.onboarding_features_group_experience,
            listOf(
                FeatureChoice(
                    AppFeature.ACHIEVEMENTS,
                    KMR.strings.onboarding_feature_achievements_title,
                    KMR.strings.onboarding_feature_achievements_summary,
                ),
                FeatureChoice(
                    AppFeature.DISCOVERY,
                    KMR.strings.onboarding_feature_discovery_title,
                    KMR.strings.onboarding_feature_discovery_summary,
                ),
                FeatureChoice(
                    AppFeature.SEQUEL_PREQUEL,
                    KMR.strings.onboarding_feature_sequel_prequel_title,
                    KMR.strings.onboarding_feature_sequel_prequel_summary,
                ),
            ),
        ),
        FeatureChoiceGroup(
            KMR.strings.onboarding_features_group_integrations,
            listOf(
                FeatureChoice(
                    AppFeature.DISCORD_RPC,
                    KMR.strings.onboarding_feature_discord_title,
                    KMR.strings.onboarding_feature_discord_summary,
                ),
                FeatureChoice(
                    AppFeature.CLOUD_SYNC,
                    KMR.strings.onboarding_feature_cloud_sync_title,
                    KMR.strings.onboarding_feature_cloud_sync_summary,
                ),
                FeatureChoice(
                    AppFeature.KOMGA,
                    KMR.strings.onboarding_feature_komga_title,
                    KMR.strings.onboarding_feature_komga_summary,
                ),
                FeatureChoice(
                    AppFeature.EXTENSION_ERROR_REPORTING,
                    KMR.strings.onboarding_feature_extension_errors_title,
                    KMR.strings.onboarding_feature_extension_errors_summary,
                ),
            ),
        ),
    )
        // The no-MTL flavor ships without the engine behind this feature, so it is never offered.
        .map { group ->
            group.copy(choices = group.choices.filterNot { it.feature == AppFeature.MTL && BuildConfig.IS_NOMTL })
        }
        .filter { it.choices.isNotEmpty() }
}
