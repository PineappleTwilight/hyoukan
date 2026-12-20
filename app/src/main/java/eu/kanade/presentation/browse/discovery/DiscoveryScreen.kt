package eu.kanade.presentation.browse.discovery

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VerticalAlignTop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.data.track.DiscoveryFilterPreset
import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.data.track.discoveryLabel
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.ui.browse.discovery.DiscoveryPolicy
import eu.kanade.tachiyomi.ui.browse.discovery.DiscoveryViewModel
import kotlinx.coroutines.launch
import tachiyomi.i18n.MR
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
    onApplyPreset: (DiscoveryFilterPreset) -> Unit,
    onDeletePreset: (DiscoveryFilterPreset) -> Unit,
    onSavePreset: (String) -> Unit,
    contentPadding: PaddingValues,
) {
    // One scroll position per list: searching must not lose the catalogue's place, and clearing
    // the search must return to it.
    val searching = state.search != null
    val catalogueState = rememberLazyGridState()
    val searchState = rememberLazyGridState()
    val gridState = if (searching) searchState else catalogueState
    val scope = rememberCoroutineScope()

    // The in-library filter is applied to what is drawn, not to what is loaded: toggling it (or
    // adding an entry to the library) rewrites these lists in place without a request.
    val catalogueEntries = remember(state.list.entries, state.trackedRemoteIds, state.hideInLibrary) {
        state.list.entries.filter {
            DiscoveryPolicy.isShown(it.remote_id, state.trackedRemoteIds, state.hideInLibrary)
        }
    }
    val searchEntries = remember(state.search?.entries, state.trackedRemoteIds, state.hideInLibrary) {
        state.search?.entries.orEmpty().filter {
            DiscoveryPolicy.isShown(it.remote_id, state.trackedRemoteIds, state.hideInLibrary)
        }
    }

    // Only flips when the first item comes back into view, not on every scrolled pixel.
    val showBackToTop by remember(gridState) {
        derivedStateOf {
            gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0
        }
    }

    var showSavePreset by remember { mutableStateOf(false) }
    if (showSavePreset) {
        SavePresetDialog(
            onDismiss = { showSavePreset = false },
            onSave = onSavePreset,
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // The header is part of the grid, so the search bar scrolls with the page instead of
        // staying pinned above it.
        LazyVerticalGrid(
            state = gridState,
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

            if (state.presets.isNotEmpty() || state.filters.isNotEmpty()) {
                item(key = "discovery-presets", span = { GridItemSpan(maxLineSpan) }) {
                    DiscoveryPresetRow(
                        presets = state.presets,
                        activePresetName = state.presets.firstOrNull { it.filters == state.filters }?.name,
                        canSave = state.filters.isNotEmpty(),
                        onApply = onApplyPreset,
                        onDelete = onDeletePreset,
                        onSave = { showSavePreset = true },
                    )
                }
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
                    items(catalogueEntries, key = { "${it.tracker_id}-${it.remote_id}" }) { entry ->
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
                    items(searchEntries, key = { "${it.tracker_id}-${it.remote_id}" }) { entry ->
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

        // Only exists once the grid has scrolled: a long browse should not need a long scroll back.
        AnimatedVisibility(
            visible = showBackToTop,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp),
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
        ) {
            SmallFloatingActionButton(onClick = { scope.launch { gridState.animateScrollToItem(0) } }) {
                Icon(
                    imageVector = Icons.Outlined.VerticalAlignTop,
                    contentDescription = stringResource(KMR.strings.discovery_back_to_top),
                )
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

/**
 * Saved filter presets under the search field: a chip applies one, its x deletes it, and the
 * first chip saves the current filters under a new name.
 */
@Composable
private fun DiscoveryPresetRow(
    presets: List<DiscoveryFilterPreset>,
    activePresetName: String?,
    canSave: Boolean,
    onApply: (DiscoveryFilterPreset) -> Unit,
    onDelete: (DiscoveryFilterPreset) -> Unit,
    onSave: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    ) {
        if (canSave) {
            AssistChip(
                onClick = onSave,
                label = { Text(stringResource(KMR.strings.discovery_preset_save)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(AssistChipDefaults.IconSize),
                    )
                },
            )
        }
        presets.forEach { preset ->
            FilterChip(
                selected = preset.name == activePresetName,
                onClick = { onApply(preset) },
                label = { Text(preset.name) },
                trailingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(KMR.strings.discovery_preset_delete),
                        modifier = Modifier
                            .size(FilterChipDefaults.IconSize)
                            .clickable { onDelete(preset) },
                    )
                },
            )
        }
    }
}

@Composable
private fun SavePresetDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(KMR.strings.discovery_preset_save_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text(stringResource(KMR.strings.discovery_preset_name)) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(name.trim())
                    onDismiss()
                },
            ) {
                Text(stringResource(MR.strings.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(MR.strings.action_cancel))
            }
        },
    )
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
