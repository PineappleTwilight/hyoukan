package eu.kanade.presentation.more.settings.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import androidx.navigation3.runtime.NavKey
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.browse.components.labelRes
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.PreferenceDependency
import eu.kanade.presentation.more.settings.screen.browse.ExtensionStoresScreen
import eu.kanade.tachiyomi.ui.category.sources.SourceCategoryScreen
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.authenticate
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.serialization.Serializable
import mihon.app.di.globalAppGraph
import mihon.core.navigation.ExtensionStoresRoute
import mihon.core.navigation.SourceCategoryRoute
import mihon.core.navigation.util.LocalBackStack
import mihon.domain.extension.interactor.GetExtensionStoreCountAsFlow
import mihon.domain.extension.model.ContentWarning
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.domain.feature.model.AppFeature
import tachiyomi.domain.manga.model.ContentRating
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.i18n.sy.SYMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

@Serializable
data object SettingsBrowseRoute : NavKey, SearchableRoute {
    @Suppress("unused")
    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.browse

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val backStack = LocalBackStack.current

        val sourcePreferences = remember { globalAppGraph.sourcePreferences }
        val appFeaturePreferences = remember { globalAppGraph.appFeaturePreferences }
        val getExtensionStoreCountAsFlow = remember { globalAppGraph.getExtensionStoreCountAsFlow }

        val reposCount by getExtensionStoreCountAsFlow().collectAsState(0)

        // SY -->
        val uiPreferences = remember { globalAppGraph.uiPreferences }
        // SY <--
        return listOf(
            // SY -->
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.label_sources),
                preferenceItems = persistentListOf(
                    // KMK -->
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.relatedMangas(),
                        title = stringResource(KMR.strings.pref_source_related_mangas),
                        subtitle = stringResource(KMR.strings.pref_source_related_mangas_summary),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.expandRelatedMangas(),
                        title = stringResource(KMR.strings.pref_expand_related_mangas),
                        subtitle = stringResource(KMR.strings.pref_expand_related_mangas_summary),
                        dependsOn = PreferenceDependency(sourcePreferences.relatedMangas()),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.relatedMangasInOverflow(),
                        dependsOn = PreferenceDependency(uiPreferences.expandRelatedMangas(), invert = true),
                        title = stringResource(KMR.strings.put_related_mangas_in_overflow),
                        subtitle = stringResource(KMR.strings.put_related_mangas_in_overflow_summary),
                    ),
                    // KMK --> The scanlator-priority entry, beside the Suggestions switch it is
                    // modelled on: both move a details-page entry into the toolbar overflow, and
                    // the first one also hides it entirely.
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.showScanlatorPriority(),
                        title = stringResource(KMR.strings.pref_show_scanlator_priority),
                        subtitle = stringResource(KMR.strings.pref_show_scanlator_priority_summary),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.scanlatorPriorityInOverflow(),
                        dependsOn = PreferenceDependency(uiPreferences.showScanlatorPriority()),
                        title = stringResource(KMR.strings.put_scanlator_priority_in_overflow),
                        subtitle = stringResource(KMR.strings.put_scanlator_priority_in_overflow_summary),
                    ),
                    // KMK <--
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.showHomeOnRelatedMangas(),
                        title = stringResource(KMR.strings.pref_show_home_on_related_mangas),
                        subtitle = stringResource(KMR.strings.pref_show_home_on_related_mangas_summary),
                        dependsOn = PreferenceDependency(sourcePreferences.relatedMangas()),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.showSequelPrequel(),
                        title = stringResource(KMR.strings.pref_sequel_prequel),
                        subtitle = stringResource(KMR.strings.pref_sequel_prequel_summary),
                        dependsOn = PreferenceDependency(appFeaturePreferences.gate(AppFeature.SEQUEL_PREQUEL)),
                    ),
                    // KMK <--
                    run {
                        val count by sourcePreferences.sourcesTabCategories().collectAsState()
                        Preference.PreferenceItem.TextPreference(
                            title = stringResource(MR.strings.action_edit_categories),
                            subtitle = pluralStringResource(MR.plurals.num_categories, count.size, count.size),
                            onClick = {
                                backStack.add(SourceCategoryRoute)
                            },
                        )
                    },
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.sourcesTabCategoriesFilter(),
                        title = stringResource(SYMR.strings.pref_source_source_filtering),
                        subtitle = stringResource(SYMR.strings.pref_source_source_filtering_summery),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.useNewSourceNavigation(),
                        title = stringResource(SYMR.strings.pref_source_navigation),
                        subtitle = stringResource(SYMR.strings.pref_source_navigation_summery),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.allowLocalSourceHiddenFolders(),
                        title = stringResource(SYMR.strings.pref_local_source_hidden_folders),
                        subtitle = stringResource(SYMR.strings.pref_local_source_hidden_folders_summery),
                    ),
                ),
            ),
            Preference.PreferenceGroup(
                title = stringResource(SYMR.strings.feed),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.hideFeedTab(),
                        title = stringResource(SYMR.strings.pref_hide_feed),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = uiPreferences.feedTabInFront(),
                        title = stringResource(SYMR.strings.pref_feed_position),
                        subtitle = stringResource(SYMR.strings.pref_feed_position_summery),
                        dependsOn = PreferenceDependency(uiPreferences.hideFeedTab(), invert = true),
                    ),
                    // KMK -->
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.hideInLibraryFeedItems(),
                        title = stringResource(MR.strings.pref_hide_in_library_items),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.feedEnhancements(),
                        title = stringResource(KMR.strings.feed_enhancements),
                        subtitle = stringResource(KMR.strings.feed_enhancements_summary),
                    ),
                    // KMK <--
                ),
            ),
            // SY <--
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.label_sources),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.hideInLibraryItems(),
                        title = stringResource(MR.strings.pref_hide_in_library_items),
                    ),
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(MR.strings.extensionStores),
                        subtitle = pluralStringResource(MR.plurals.num_repos, reposCount.toInt(), reposCount),
                        onClick = {
                            backStack.add(ExtensionStoresRoute())
                        },
                    ),
                ),
            ),
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.pref_category_extensions),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.MultiSelectListPreference(
                        preference = sourcePreferences.enabledContentWarnings(),
                        entries = ContentWarning.entries
                            .associate { it to stringResource(it.labelRes) }
                            .toImmutableMap(),
                        title = stringResource(MR.strings.pref_allowed_content_warnings),
                        dependsOn = PreferenceDependency(appFeaturePreferences.gate(AppFeature.NSFW_EXTENSION_CONTENT)),
                        onValueChanged = { newValue ->
                            // KMK -->
                            val added = newValue - sourcePreferences.enabledContentWarnings().get()
                            if (added.any { it != ContentWarning.SAFE }) {
                                (context as FragmentActivity).authenticate(
                                    title = context.stringResource(MR.strings.pref_allowed_content_warnings),
                                )
                            } else {
                                true
                            }
                            // KMK <--
                        },
                    ),
                    Preference.PreferenceItem.InfoPreference(stringResource(MR.strings.content_warnings_info)),
                    // KMK --> tachiyomix 1.7: read by extensions through AppInfo.getMaxContentRating()
                    Preference.PreferenceItem.ListPreference(
                        preference = sourcePreferences.maxContentRating(),
                        entries = mapOf(
                            ContentRating.Everyone to stringResource(MR.strings.content_rating_everyone),
                            ContentRating.Teen to stringResource(MR.strings.content_rating_teen),
                            ContentRating.Mature to stringResource(MR.strings.content_rating_mature),
                            ContentRating.Adults to stringResource(MR.strings.content_rating_adults),
                        ).toImmutableMap(),
                        title = stringResource(MR.strings.pref_max_content_rating),
                        dependsOn = PreferenceDependency(appFeaturePreferences.gate(AppFeature.NSFW_EXTENSION_CONTENT)),
                        onValueChanged = { newValue ->
                            if (newValue > sourcePreferences.maxContentRating().get()) {
                                (context as FragmentActivity).authenticate(
                                    title = context.stringResource(MR.strings.pref_max_content_rating),
                                )
                            } else {
                                true
                            }
                        },
                    ),
                    // KMK <--
                ),
            ),
        )
    }
}
