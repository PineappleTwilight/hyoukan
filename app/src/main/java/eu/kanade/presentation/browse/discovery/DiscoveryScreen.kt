package eu.kanade.presentation.browse.discovery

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.ui.browse.discovery.DiscoveryViewModel
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * The Discovery tab: a tracker chip row, a search field, and either the selected tracker's
 * catalogue sections or the search results.
 */
@Composable
fun DiscoveryScreen(
    state: DiscoveryViewModel.State,
    onSelectTracker: (Long) -> Unit,
    onSearch: (String) -> Unit,
    onLoadMoreSection: (String) -> Unit,
    onRetrySection: (String) -> Unit,
    onLoadMoreSearch: () -> Unit,
    onRetrySearch: () -> Unit,
    onEntryClick: (TrackSearch) -> Unit,
    hasFilters: Boolean,
    onOpenFilters: () -> Unit,
    contentPadding: PaddingValues,
) {
    Column(modifier = Modifier.fillMaxSize().padding(contentPadding)) {
        DiscoverySearchBar(
            query = state.query,
            onSearch = onSearch,
            showFilters = hasFilters,
            onOpenFilters = onOpenFilters,
        )

        if (state.trackers.isEmpty()) {
            DiscoveryEmptyState()
        } else {
            if (state.trackers.size > 1) {
                TrackerChips(
                    trackers = state.trackers,
                    selectedId = state.selectedTrackerId,
                    onSelect = onSelectTracker,
                )
            }

            val search = state.search
            Box(modifier = Modifier.weight(1f)) {
                if (search == null) {
                    SectionGrid(
                        sections = state.sections,
                        onEntryClick = onEntryClick,
                        onLoadMore = onLoadMoreSection,
                        onRetry = onRetrySection,
                    )
                } else {
                    SearchGrid(
                        search = search,
                        onEntryClick = onEntryClick,
                        onLoadMore = onLoadMoreSearch,
                        onRetry = onRetrySearch,
                    )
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
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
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
        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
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

@Composable
private fun SectionGrid(
    sections: List<DiscoveryViewModel.SectionEntries>,
    onEntryClick: (TrackSearch) -> Unit,
    onLoadMore: (String) -> Unit,
    onRetry: (String) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        sections.forEach { section ->
            item(key = "header-${section.section.key}", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = stringResource(section.section.titleRes),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            items(section.list.entries, key = { "${section.section.key}-${it.tracker_id}-${it.remote_id}" }) { entry ->
                DiscoveryEntryCard(entry = entry, onClick = { onEntryClick(entry) })
            }
            item(key = "footer-${section.section.key}", span = { GridItemSpan(maxLineSpan) }) {
                PagedFooter(
                    list = section.list,
                    onLoadMore = { onLoadMore(section.section.key) },
                    onRetry = { onRetry(section.section.key) },
                )
            }
        }
    }
}

@Composable
private fun SearchGrid(
    search: DiscoveryViewModel.PagedEntries,
    onEntryClick: (TrackSearch) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "search-header", span = { GridItemSpan(maxLineSpan) }) {
            Text(
                text = stringResource(KMR.strings.discovery_search_results),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        items(search.entries, key = { "${it.tracker_id}-${it.remote_id}" }) { entry ->
            DiscoveryEntryCard(entry = entry, onClick = { onEntryClick(entry) })
        }
        item(key = "search-footer", span = { GridItemSpan(maxLineSpan) }) {
            PagedFooter(list = search, onLoadMore = onLoadMore, onRetry = onRetry)
        }
    }
}

@Composable
private fun PagedFooter(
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
        list.hasNextPage && list.entries.isNotEmpty() -> TextButton(
            onClick = onLoadMore,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(KMR.strings.discovery_more))
        }
    }
}

@Composable
private fun DiscoveryEntryCard(entry: TrackSearch, onClick: () -> Unit) {
    Column(modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable(onClick = onClick)) {
        AsyncImage(
            model = entry.cover_url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(MaterialTheme.shapes.medium),
        )
        Text(
            text = entry.title,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp),
        )
    }
}

@Composable
private fun DiscoveryEmptyState() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxSize().padding(32.dp),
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
