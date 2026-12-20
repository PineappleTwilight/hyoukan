package eu.kanade.presentation.browse.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.data.track.discoveryLabel
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.ui.browse.discovery.DiscoveryPolicy
import eu.kanade.tachiyomi.ui.browse.discovery.DiscoveryViewModel
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.plus

/**
 * The Discovery tab: a tracker chip row, a search field, and either the selected tracker's
 * catalogue in the chosen order or the search results.
 */
@Composable
fun DiscoveryScreen(
    state: DiscoveryViewModel.State,
    sortTitleRes: StringResource?,
    onSelectTracker: (Long) -> Unit,
    onSearch: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onLoadMoreSearch: () -> Unit,
    onRetrySearch: () -> Unit,
    onEntryClick: (TrackSearch) -> Unit,
    hasFilters: Boolean,
    onOpenFilters: () -> Unit,
    contentPadding: PaddingValues,
) {
    // The header is part of the grid, so the search bar scrolls with the page instead of
    // staying pinned above it.
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = contentPadding + PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "discovery-search", span = { GridItemSpan(maxLineSpan) }) {
            DiscoverySearchBar(
                query = state.query,
                onSearch = onSearch,
                showFilters = hasFilters,
                onOpenFilters = onOpenFilters,
            )
        }

        if (state.trackers.isEmpty()) {
            item(key = "discovery-empty", span = { GridItemSpan(maxLineSpan) }) {
                DiscoveryEmptyState()
            }
        } else {
            if (state.trackers.size > 1) {
                item(key = "discovery-trackers", span = { GridItemSpan(maxLineSpan) }) {
                    TrackerChips(
                        trackers = state.trackers,
                        selectedId = state.selectedTrackerId,
                        onSelect = onSelectTracker,
                    )
                }
            }

            val search = state.search
            if (search == null) {
                if (sortTitleRes != null) {
                    item(key = "discovery-sort", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = stringResource(sortTitleRes),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
                items(state.list.entries, key = { "${it.tracker_id}-${it.remote_id}" }) { entry ->
                    DiscoveryEntryCard(
                        entry = entry,
                        inLibrary = DiscoveryPolicy.isInLibrary(entry.remote_id, state.trackedRemoteIds),
                        onClick = { onEntryClick(entry) },
                    )
                }
                item(key = "discovery-footer", span = { GridItemSpan(maxLineSpan) }) {
                    InfiniteFooter(list = state.list, onLoadMore = onLoadMore, onRetry = onRetry)
                }
            } else {
                item(key = "search-header", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = stringResource(KMR.strings.discovery_search_results),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                items(search.entries, key = { "${it.tracker_id}-${it.remote_id}" }) { entry ->
                    DiscoveryEntryCard(
                        entry = entry,
                        inLibrary = DiscoveryPolicy.isInLibrary(entry.remote_id, state.trackedRemoteIds),
                        onClick = { onEntryClick(entry) },
                    )
                }
                item(key = "search-footer", span = { GridItemSpan(maxLineSpan) }) {
                    InfiniteFooter(list = search, onLoadMore = onLoadMoreSearch, onRetry = onRetrySearch)
                }
            }
        }
    }
}

@Composable
private fun DiscoverySearchBar(
    query: String,
    onSearch: (String) -> Unit,
    showFilters: Boolean,
    onOpenFilters: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onSearch,
            modifier = Modifier.weight(1f),
            placeholder = { Text(stringResource(KMR.strings.discovery_search_hint)) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onSearch("") }) {
                        Icon(Icons.Outlined.Clear, contentDescription = null)
                    }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.large,
        )
        if (showFilters) {
            IconButton(onClick = onOpenFilters) {
                Icon(Icons.Outlined.FilterList, stringResource(KMR.strings.discovery_filters))
            }
        }
    }
}

@Composable
private fun TrackerChips(trackers: List<Tracker>, selectedId: Long?, onSelect: (Long) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState()),
    ) {
        trackers.forEach { tracker ->
            FilterChip(
                selected = tracker.id == selectedId,
                onClick = { onSelect(tracker.id) },
                label = { Text(tracker.name) },
            )
        }
    }
}

/**
 * The end of a paged list: a spinner while the page loads, a Retry after a failure, and otherwise
 * asks for the next page as soon as it is composed - the grid only composes it near the end, so
 * this is the infinite scroll.
 */
@Composable
private fun InfiniteFooter(
    list: DiscoveryViewModel.PagedEntries,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
) {
    when {
        list.loading -> Box(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        list.error -> TextButton(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(KMR.strings.discovery_error_retry))
        }
        list.hasNextPage && list.entries.isNotEmpty() ->
            LaunchedEffect(list.nextPage) { onLoadMore() }
    }
}

@Composable
private fun DiscoveryEntryCard(entry: TrackSearch, inLibrary: Boolean, onClick: () -> Unit) {
    Column(modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable(onClick = onClick)) {
        Box {
            AsyncImage(
                model = entry.cover_url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(MaterialTheme.shapes.medium),
            )
            if (inLibrary) {
                LibraryMarker(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                )
            }
        }
        Text(
            text = entry.title,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp),
        )
        val meta = listOfNotNull(
            entry.publishing_status.takeIf { it.isNotBlank() }?.discoveryLabel(),
            entry.start_date.takeIf { it.length >= 4 }?.take(4),
            entry.score.takeIf { it >= 0 }?.let { "★ %.1f".format(it) },
        ).joinToString(" · ")
        if (meta.isNotEmpty()) {
            Text(
                text = meta,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, start = 4.dp, end = 4.dp),
            )
        }
    }
}

/** Marks a browsed entry the user already has in the library under this tracker. */
@Composable
private fun LibraryMarker(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = stringResource(KMR.strings.discovery_in_library),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
private fun DiscoveryEmptyState() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
    ) {
        Text(
            text = stringResource(KMR.strings.discovery_no_trackers),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(KMR.strings.discovery_no_trackers_summary),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
