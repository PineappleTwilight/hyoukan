package eu.kanade.tachiyomi.ui.browse.discovery

import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.navigation3.runtime.result.LocalResultEventBus
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.browse.discovery.DiscoveryEntrySheet
import eu.kanade.presentation.browse.discovery.DiscoveryFilterSheet
import eu.kanade.presentation.browse.discovery.DiscoveryScreen
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarTitle
import eu.kanade.presentation.components.TabContent
import eu.kanade.tachiyomi.data.connections.discord.DiscordRPCService
import eu.kanade.tachiyomi.data.connections.discord.DiscordScreen
import eu.kanade.tachiyomi.data.track.TrackerDiscovery
import eu.kanade.tachiyomi.ui.browse.BrowseSwitchToSourcesEventKey
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.SourceFilter
import eu.kanade.tachiyomi.ui.home.TopLevelRoute
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.util.system.openInBrowser
import mihon.app.di.globalAppGraph
import mihon.core.navigation.GlobalSearchRoute
import mihon.core.navigation.util.LocalBackStack
import mihon.core.navigation.util.LocalTopLevelBackStack
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource

/**
 * The Discovery page in the navigation bar: the tab's content under its own app bar, since it
 * no longer sits inside the Browse pager.
 */
@Composable
fun DiscoveryPage() {
    val context = LocalContext.current
    val tab = discoveryTab()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        (context as? MainActivity)?.ready = true
        with(DiscordRPCService) {
            discordScope.launchIO { setScreen(context, DiscordScreen.BROWSE) }
        }
    }

    Scaffold(
        topBar = { scrollBehavior ->
            AppBar(
                titleContent = { AppBarTitle(stringResource(MR.strings.browse)) },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { contentPadding ->
        tab.content(contentPadding, snackbarHostState)
    }
}

/**
 * The Discovery tab.
 */
@Composable
fun discoveryTab(): TabContent {
    val backStack = LocalBackStack.current
    val resultEventBus = LocalResultEventBus.current
    val topLevelBackStack = LocalTopLevelBackStack.current
    val context = LocalContext.current
    val sourcePreferences = remember { globalAppGraph.sourcePreferences }
    val viewModel = metroViewModel<DiscoveryViewModel>()
    val state by viewModel.state.collectAsState()

    val tracker = state.trackers.firstOrNull { it.id == state.selectedTrackerId } as? TrackerDiscovery
    if (state.filtersOpen) {
        DiscoveryFilterSheet(
            sorts = tracker?.discoverySections.orEmpty(),
            selectedSort = state.sortKey,
            onSelectSort = viewModel::selectSort,
            hideInLibrary = state.hideInLibrary,
            onHideInLibraryChange = viewModel::setHideInLibrary,
            filters = tracker?.discoveryFilters.orEmpty(),
            selected = state.filters,
            labels = state.filterLabels,
            options = state.filterOptions,
            onFilterChange = viewModel::setFilter,
            onFilterSearch = viewModel::searchFilterOptions,
            onFilterExpand = viewModel::expandFilterOption,
            onClear = viewModel::clearFilters,
            onDismissRequest = viewModel::dismissFilters,
        )
    }

    state.selectedEntry?.let { entry ->
        DiscoveryEntrySheet(
            entry = entry,
            canSearchPinned = viewModel.canSearchPinnedSources(),
            onDismissRequest = viewModel::dismissEntry,
            onAddToLibrary = {
                if (viewModel.canSearchPinnedSources()) {
                    sourcePreferences.globalSearchPinnedState().set(SourceFilter.PinnedOnly)
                    viewModel.dismissEntry()
                    backStack.add(GlobalSearchRoute(entry.title))
                }
            },
            onOpenSources = {
                viewModel.dismissEntry()
                // The Discovery page is its own top-level entry now, so the Sources page has to
                // be opened first; the event then picks the Sources tab inside it.
                if (topLevelBackStack.topLevelKey != TopLevelRoute.Sources) {
                    topLevelBackStack.setTopLevel(TopLevelRoute.Sources)
                }
                resultEventBus.sendResult(resultKey = BrowseSwitchToSourcesEventKey, result = Unit)
            },
            onOpenTracker = { context.openInBrowser(entry.tracking_url) },
        )
    }

    return TabContent(
        titleRes = KMR.strings.discovery,
        content = { contentPadding, _ ->
            DiscoveryScreen(
                state = state,
                sortTitleRes = tracker?.discoverySections?.firstOrNull { it.key == state.sortKey }?.titleRes,
                onSelectTracker = viewModel::selectTracker,
                onSearch = viewModel::search,
                onLoadMore = viewModel::loadMore,
                onRetry = viewModel::retry,
                onLoadMoreSearch = viewModel::loadMoreSearch,
                onRetrySearch = viewModel::retrySearch,
                onEntryClick = viewModel::selectEntry,
                // The sheet always holds the in-library filter once a tracker is open.
                hasFilters = tracker != null,
                onOpenFilters = viewModel::openFilters,
                onApplyPreset = viewModel::applyPreset,
                onDeletePreset = viewModel::deletePreset,
                onSavePreset = viewModel::savePreset,
                contentPadding = contentPadding,
            )
        },
    )
}
