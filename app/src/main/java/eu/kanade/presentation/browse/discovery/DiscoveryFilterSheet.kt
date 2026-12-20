package eu.kanade.presentation.browse.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.data.track.DiscoveryFilter
import eu.kanade.tachiyomi.data.track.DiscoveryFilterOption
import eu.kanade.tachiyomi.data.track.DiscoveryFilterSelection
import eu.kanade.tachiyomi.data.track.DiscoverySection
import eu.kanade.tachiyomi.ui.browse.discovery.DiscoveryPolicy
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * The filters of the selected tracker, as collapsible groups (all closed at first). Values load
 * when the sheet opens, so a filter can render empty for a moment; a searchable one offers a
 * field because a tag list can hold thousands.
 *
 * Each option is a three-state checkbox: off, included, excluded. A filter whose values form a
 * tree (MangaBaka's tags) renders as drawers inside its group: a category row that expands into
 * its nested tags, loaded the first time it opens. Typing a query switches the filter back to
 * one flat ranked list.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DiscoveryFilterSheet(
    sorts: List<DiscoverySection>,
    selectedSort: String?,
    onSelectSort: (String) -> Unit,
    hideInLibrary: Boolean,
    onHideInLibraryChange: (Boolean) -> Unit,
    filters: List<DiscoveryFilter>,
    selected: Map<String, DiscoveryFilterSelection>,
    labels: Map<String, Map<String, String>>,
    options: Map<String, List<DiscoveryFilterOption>>,
    onFilterChange: (String, DiscoveryFilterSelection) -> Unit,
    onFilterSearch: (String, String) -> Unit,
    onFilterExpand: (String, DiscoveryFilterOption) -> Unit,
    onClear: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val searches = remember { mutableStateMapOf<String, String>() }

    /** Filter group key -> the group is open. Everything starts collapsed. */
    val expandedGroups = remember { mutableStateMapOf<String, Boolean>() }

    /** Filter key and option value -> the tag drawer is open. */
    val expanded = remember { mutableStateMapOf<String, Boolean>() }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            item(key = "clear") {
                TextButton(onClick = onClear, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(tachiyomi.i18n.MR.strings.action_reset))
                }
            }
            item(key = "hint") {
                Text(
                    text = stringResource(KMR.strings.discovery_filter_state_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (sorts.isNotEmpty()) {
                val open = expandedGroups[SORT_GROUP] == true
                item(key = "sort-header") {
                    FilterGroupHeader(
                        title = stringResource(KMR.strings.discovery_sort),
                        detail = sorts.firstOrNull { it.key == selectedSort }?.let { stringResource(it.titleRes) },
                        expanded = open,
                        onClick = { expandedGroups[SORT_GROUP] = !open },
                    )
                }
                if (open) {
                    item(key = "sort-options") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            sorts.forEach { section ->
                                FilterChip(
                                    selected = section.key == selectedSort,
                                    onClick = { onSelectSort(section.key) },
                                    label = { Text(stringResource(section.titleRes)) },
                                )
                            }
                        }
                    }
                }
            }

            // A local filter, not one of the tracker's: it decides what the loaded lists draw,
            // so it needs no request and is not part of the saved presets.
            val libraryOpen = expandedGroups[LIBRARY_GROUP] == true
            item(key = "library-header") {
                FilterGroupHeader(
                    title = stringResource(KMR.strings.discovery_filter_library),
                    detail = stringResource(
                        if (hideInLibrary) KMR.strings.discovery_filter_hide else KMR.strings.discovery_filter_show,
                    ),
                    expanded = libraryOpen,
                    onClick = { expandedGroups[LIBRARY_GROUP] = !libraryOpen },
                )
            }
            if (libraryOpen) {
                item(key = "library-options") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        FilterChip(
                            selected = !hideInLibrary,
                            onClick = { onHideInLibraryChange(false) },
                            label = { Text(stringResource(KMR.strings.discovery_filter_show)) },
                        )
                        FilterChip(
                            selected = hideInLibrary,
                            onClick = { onHideInLibraryChange(true) },
                            label = { Text(stringResource(KMR.strings.discovery_filter_hide)) },
                        )
                    }
                }
            }

            filters.forEach { filter ->
                val selection = selected[filter.key] ?: DiscoveryFilterSelection()
                val open = expandedGroups[filter.key] == true

                item(key = "header-${filter.key}") {
                    FilterGroupHeader(
                        title = stringResource(filter.titleRes),
                        count = selection.active.size,
                        expanded = open,
                        onClick = { expandedGroups[filter.key] = !open },
                    )
                }
                if (!selection.isEmpty) {
                    item(key = "chosen-${filter.key}") {
                        ActiveFilterChips(
                            selection = selection,
                            labelOf = { labels[filter.key]?.get(it) ?: it },
                            onChange = { onFilterChange(filter.key, it) },
                        )
                    }
                }
                if (!open) return@forEach

                if (filter.searchable) {
                    item(key = "search-${filter.key}") {
                        val query = searches[filter.key].orEmpty()
                        OutlinedTextField(
                            value = query,
                            onValueChange = {
                                searches[filter.key] = it
                                onFilterSearch(filter.key, it)
                            },
                            placeholder = { Text(stringResource(filter.titleRes)) },
                            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                val all = options[filter.key].orEmpty()
                val query = searches[filter.key].orEmpty()
                val toggle = { option: DiscoveryFilterOption ->
                    onFilterChange(
                        filter.key,
                        DiscoveryPolicy.cycleFilter(selection, option.value, filter.multiple),
                    )
                }

                if (query.isBlank() && all.any { it.hasChildren }) {
                    val byValue = all.associateBy { it.value }
                    val byParent = all.groupBy { it.parent }
                    val openDrawers = expanded
                        .filterKeys { it.startsWith("${filter.key}/") }
                        .filterValues { it }
                        .keys
                        .map { it.substringAfter('/') }
                        .toSet()

                    DiscoveryPolicy.optionRows(
                        roots = byParent[null].orEmpty().map { it.value },
                        hasChildren = { byValue[it]?.hasChildren == true },
                        childrenOf = { byParent[it].orEmpty().map { option -> option.value } },
                        expanded = openDrawers,
                        selected = selection.active.toSet(),
                    ).forEach { row ->
                        when (row) {
                            is DiscoveryPolicy.OptionRow.Drawer -> item(key = "drawer-${filter.key}-${row.value}") {
                                val option = byValue[row.value] ?: return@item
                                // Lazy children: an open drawer with nothing loaded yet asks for
                                // its subtree once. It also covers a drawer reopened after a
                                // search replaced the options.
                                LaunchedEffect(row.value, row.expanded) {
                                    if (row.expanded && byParent[row.value].isNullOrEmpty()) {
                                        onFilterExpand(filter.key, option)
                                    }
                                }
                                FilterDrawerRow(
                                    label = option.label,
                                    depth = row.depth,
                                    expanded = row.expanded,
                                    selectedCount = row.selectedCount,
                                    onClick = {
                                        val key = "${filter.key}/${row.value}"
                                        expanded[key] = expanded[key] != true
                                    },
                                )
                            }
                            is DiscoveryPolicy.OptionRow.Chips -> item(key = "chips-${filter.key}-${row.values.first()}") {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    row.values.mapNotNull(byValue::get).forEach { option ->
                                        FilterOptionRow(
                                            option = option,
                                            state = DiscoveryPolicy.stateOf(selection, option.value),
                                            depth = row.depth,
                                            onToggle = toggle,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    item(key = "options-${filter.key}") {
                        val visible = all
                            .filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }
                            .take(MAX_VISIBLE_OPTIONS)
                        Column(modifier = Modifier.fillMaxWidth()) {
                            visible.forEach { option ->
                                FilterOptionRow(
                                    option = option,
                                    state = DiscoveryPolicy.stateOf(selection, option.value),
                                    depth = 0,
                                    onToggle = toggle,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A collapsible filter group: its title, an optional current value, and how many are chosen. */
@Composable
private fun FilterGroupHeader(
    title: String,
    expanded: Boolean,
    onClick: () -> Unit,
    count: Int = 0,
    detail: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            contentDescription = null,
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(start = 8.dp)
                .weight(1f),
        )
        if (detail != null) {
            Text(
                text = detail,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (count > 0) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

/** The chosen values of one filter, by name, each removable; a dash marks an excluded one. */
@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun ActiveFilterChips(
    selection: DiscoveryFilterSelection,
    labelOf: (String) -> String,
    onChange: (DiscoveryFilterSelection) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 32.dp),
    ) {
        selection.included.forEach { value ->
            FilterChip(
                selected = true,
                onClick = { onChange(selection.copy(included = selection.included - value)) },
                label = { Text(labelOf(value)) },
            )
        }
        selection.excluded.forEach { value ->
            FilterChip(
                selected = true,
                onClick = { onChange(selection.copy(excluded = selection.excluded - value)) },
                label = { Text("− ${labelOf(value)}") },
            )
        }
    }
}

/** One option as a three-state checkbox row: unchecked, included, or excluded. */
@Composable
private fun FilterOptionRow(
    option: DiscoveryFilterOption,
    state: DiscoveryPolicy.FilterState,
    depth: Int,
    onToggle: (DiscoveryFilterOption) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable { onToggle(option) }
            .padding(start = (depth * 16).dp, end = 16.dp),
    ) {
        TriStateCheckbox(
            state = when (state) {
                DiscoveryPolicy.FilterState.OFF -> ToggleableState.Off
                DiscoveryPolicy.FilterState.INCLUDE -> ToggleableState.On
                DiscoveryPolicy.FilterState.EXCLUDE -> ToggleableState.Indeterminate
            },
            onClick = null,
        )
        Text(
            text = option.label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 10.dp),
        )
    }
}

@Composable
private fun FilterDrawerRow(
    label: String,
    depth: Int,
    expanded: Boolean,
    selectedCount: Int,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = 48.dp)
            .padding(start = (depth * 16).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            contentDescription = null,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(start = 8.dp),
        )
        if (selectedCount > 0) {
            Text(
                text = selectedCount.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

/** A tag list can hold thousands; the search field is what reaches the rest. */
private const val MAX_VISIBLE_OPTIONS = 60

/** Key of the sort group in the expansion map; filter groups use their own key. */
private const val SORT_GROUP = "sort"

/** Key of the in-library group in the expansion map. */
private const val LIBRARY_GROUP = "in-library"
