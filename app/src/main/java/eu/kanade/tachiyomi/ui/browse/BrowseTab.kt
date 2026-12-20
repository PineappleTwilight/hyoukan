package eu.kanade.tachiyomi.ui.browse

import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.navigation3.runtime.result.ResultEffect
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.core.preference.asState
import eu.kanade.presentation.components.TabbedScreen
import eu.kanade.tachiyomi.data.connections.discord.DiscordRPCService
import eu.kanade.tachiyomi.data.connections.discord.DiscordScreen
import eu.kanade.tachiyomi.ui.browse.discovery.discoveryTab
import eu.kanade.tachiyomi.ui.browse.extension.ExtensionsViewModel
import eu.kanade.tachiyomi.ui.browse.extension.extensionsTab
import eu.kanade.tachiyomi.ui.browse.feed.AnizenMultiFeedViewModel
import eu.kanade.tachiyomi.ui.browse.feed.FeedViewModel
import eu.kanade.tachiyomi.ui.browse.feed.feedTab
import eu.kanade.tachiyomi.ui.browse.migration.sources.migrateSourceTab
import eu.kanade.tachiyomi.ui.browse.source.sourcesTab
import eu.kanade.tachiyomi.ui.home.TabReselectEventKey
import eu.kanade.tachiyomi.ui.main.MainActivity
import kotlinx.collections.immutable.toPersistentList
import mihon.app.di.globalAppGraph
import mihon.core.navigation.GlobalSearchRoute
import mihon.core.navigation.util.LocalBackStack
import mihon.feature.featureflags.isActiveNow
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.domain.feature.model.AppFeature
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun BrowseTab() {
    val context = LocalContext.current
    val backStack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    // SY -->
    val hideFeedTab by remember { globalAppGraph.uiPreferences.hideFeedTab().asState(scope) }
    val feedTabInFront by remember { globalAppGraph.uiPreferences.feedTabInFront().asState(scope) }
    // SY <--

    // KMK --> Discovery lives in this pager unless it has its own navigation entry.
    val discoveryOwnEntry by remember {
        globalAppGraph.uiPreferences.discoveryOwnNavEntry().asState(scope)
    }
    // KMK <--

    // Hoisted for extensions tab's search bar
    val extensionsViewModel = metroViewModel<ExtensionsViewModel>()
    val extensionsState by extensionsViewModel.state.collectAsState()

    // KMK -->
    val feedViewModel = metroViewModel<FeedViewModel>()
    val bulkFavoriteViewModel = metroViewModel<BulkFavoriteViewModel>()
    val anizenMultiFeedViewModel = metroViewModel<AnizenMultiFeedViewModel>()
    // KMK <--

    // SY -->
    val discovery = if (discoveryOwnEntry || !AppFeature.DISCOVERY.isActiveNow()) null else discoveryTab()
    val tabs = when {
        hideFeedTab ->
            listOf(
                sourcesTab(),
                discovery,
                extensionsTab(extensionsViewModel),
                migrateSourceTab(),
            )

        feedTabInFront ->
            listOf(
                feedTab(
                    // KMK -->
                    feedViewModel,
                    bulkFavoriteViewModel,
                    anizenMultiFeedViewModel,
                    // KMK <--
                ),
                sourcesTab(),
                discovery,
                extensionsTab(extensionsViewModel),
                migrateSourceTab(),
            )

        else ->
            listOf(
                sourcesTab(),
                discovery,
                feedTab(
                    // KMK -->
                    feedViewModel,
                    bulkFavoriteViewModel,
                    anizenMultiFeedViewModel,
                    // KMK <--
                ),
                extensionsTab(extensionsViewModel),
                migrateSourceTab(),
            )
    }.filterNotNull().toPersistentList()
    // SY <--

    val state = rememberPagerState { tabs.size }

    // KMK --> Multi-feed merged into the feed tab: header is shorter, so the
    // extensions index depends on the visible tabs.
    val extensionsIndex = (if (hideFeedTab) 1 else 2) + if (discoveryOwnEntry) 0 else 1
    val sourcesIndex = if (!hideFeedTab && feedTabInFront) 1 else 0
    // KMK <--

    TabbedScreen(
        titleRes = MR.strings.label_sources,
        tabs = tabs,
        state = state,
        searchQuery = extensionsState.searchQuery,
        onChangeSearchQuery = extensionsViewModel::search,
        // KMK -->
        feedScreenModel = feedViewModel,
        bulkFavoriteScreenModel = bulkFavoriteViewModel,
        // KMK <--
    )

    // Replaces the Voyager-era switchToExtensionTab channel; HomeScreen sends this event when
    // the Browse tab is opened with the extensions shortcut.
    ResultEffect<Unit>(resultKey = BrowseSwitchToExtensionEventKey) {
        state.scrollToPage(extensionsIndex)
    }

    // KMK --> The Discovery page asks for the sources tab when nothing is pinned.
    ResultEffect<Unit>(resultKey = BrowseSwitchToSourcesEventKey) {
        state.scrollToPage(sourcesIndex)
    }
    // KMK <--

    // Voyager reselect (BrowseTab.onReselect) opened the global search screen
    ResultEffect<Unit>(resultKey = TabReselectEventKey) {
        backStack.add(GlobalSearchRoute())
    }

    LaunchedEffect(Unit) {
        (context as? MainActivity)?.ready = true

        // AM (DISCORD) -->
        with(DiscordRPCService) {
            discordScope.launchIO { setScreen(context, DiscordScreen.BROWSE) }
        }
        // <-- AM (DISCORD)
    }
}

@Suppress("ConstPropertyName")
const val BrowseSwitchToExtensionEventKey = "BrowseSwitchToExtensionEventKey"

// KMK -->
@Suppress("ConstPropertyName")
const val BrowseSwitchToSourcesEventKey = "BrowseSwitchToSourcesEventKey"
// KMK <--
