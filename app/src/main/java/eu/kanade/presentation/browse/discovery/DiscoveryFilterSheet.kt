package eu.kanade.presentation.browse.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.data.track.DiscoveryFilter
import eu.kanade.tachiyomi.data.track.DiscoveryFilterOption
import eu.kanade.tachiyomi.ui.browse.discovery.DiscoveryPolicy
import tachiyomi.presentation.core.i18n.stringResource

/**
 * The filters of the selected tracker. Values load when the sheet opens, so a filter can render
 * empty for a moment; a searchable one offers a field because a tag list can hold thousands.
 *
 * A filter whose values form a tree (MangaBaka's tags) renders as drawers: a category row that
 * expands into its nested tags, loaded the first time it opens. Typing a query switches the
 * filter back to one flat ranked list.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DiscoveryFilterSheet(
    filters: List<DiscoveryFilter>,
    selected: Map<String, List<String>>,
    options: Map<String, List<DiscoveryFilterOption>>,
    onFilterChange: (String, List<String>) -> Unit,
    onFilterSearch: (String, String) -> Unit,
    onFilterExpand: (String, DiscoveryFilterOption) -> Unit,
    onClear: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val searches = remember { mutableStateMapOf<String, String>() }

    /** Filter key and option value -> the drawer is open. */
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
            filters.forEach { filter ->
                item(key = "header-${filter.key}") {
                    Text(
                        text = stringResource(filter.titleRes),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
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
                val chosen = selected[filter.key].orEmpty()
                val query = searches[filter.key].orEmpty()
                val toggle = { option: DiscoveryFilterOption ->
                    onFilterChange(filter.key, toggleOption(chosen, option.value, filter.multiple))
                }

                if (query.isBlank() && all.any { it.hasChildren }) {
                    val byValue = all.associateBy { it.value }
                    val byParent = all.groupBy { it.parent }
                    val open = expanded
                        .filterKeys { it.startsWith("${filter.key}/") }
                        .filterValues { it }
                        .keys
                        .map { it.substringAfter('/') }
                        .toSet()

                    if (chosen.isNotEmpty()) {
                        item(key = "chosen-${filter.key}") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                chosen.forEach { value ->
                                    FilterChip(
                                        selected = true,
                                        onClick = { onFilterChange(filter.key, chosen - value) },
                                        label = { Text(byValue[value]?.label ?: value) },
                                    )
                                }
                            }
                        }
                    }

                    DiscoveryPolicy.optionRows(
                        roots = byParent[null].orEmpty().map { it.value },
                        hasChildren = { byValue[it]?.hasChildren == true },
                        childrenOf = { byParent[it].orEmpty().map { option -> option.value } },
                        expanded = open,
                        selected = chosen.toSet(),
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
                                FilterChipRow(
                                    options = row.values.mapNotNull(byValue::get),
                                    chosen = chosen,
                                    depth = row.depth,
                                    onToggle = toggle,
                                )
                            }
                        }
                    }
                } else {
                    item(key = "options-${filter.key}") {
                        val visible = all
                            .filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }
                            .take(MAX_VISIBLE_OPTIONS)
                        FilterChipRow(
                            options = visible,
                            chosen = chosen,
                            depth = 0,
                            onToggle = toggle,
                        )
                    }
                }
            }
        }
    }
}

/** Selected state of one option after a tap: add, remove, or replace in a pick-one filter. */
private fun toggleOption(chosen: List<String>, value: String, multiple: Boolean): List<String> = when {
    value !in chosen -> if (multiple) chosen + value else listOf(value)
    multiple -> chosen - value
    else -> emptyList()
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun FilterChipRow(
    options: List<DiscoveryFilterOption>,
    chosen: List<String>,
    depth: Int,
    onToggle: (DiscoveryFilterOption) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (depth * 16).dp),
    ) {
        options.forEach { option ->
            FilterChip(
                selected = option.value in chosen,
                onClick = { onToggle(option) },
                label = { Text(option.label) },
            )
        }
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
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = selectedCount.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

/** A tag list can hold thousands; the search field is what reaches the rest. */
private const val MAX_VISIBLE_OPTIONS = 60
