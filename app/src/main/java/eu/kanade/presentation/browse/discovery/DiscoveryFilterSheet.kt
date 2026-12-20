package eu.kanade.presentation.browse.discovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.data.track.DiscoveryFilter
import eu.kanade.tachiyomi.data.track.DiscoveryFilterOption
import tachiyomi.presentation.core.i18n.stringResource

/**
 * The filters of the selected tracker. Values load when the sheet opens, so a filter can render
 * empty for a moment; a searchable one offers a field because a tag list can hold thousands.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DiscoveryFilterSheet(
    filters: List<DiscoveryFilter>,
    selected: Map<String, List<String>>,
    options: Map<String, List<DiscoveryFilterOption>>,
    onFilterChange: (String, List<String>) -> Unit,
    onFilterSearch: (String, String) -> Unit,
    onClear: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val searches = remember { mutableStateMapOf<String, String>() }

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
                item(key = "options-${filter.key}") {
                    val chosen = selected[filter.key].orEmpty()
                    val query = searches[filter.key].orEmpty()
                    val visible = options[filter.key].orEmpty()
                        .filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }
                        .take(MAX_VISIBLE_OPTIONS)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        visible.forEach { option ->
                            FilterChip(
                                selected = option.value in chosen,
                                onClick = {
                                    val next = when {
                                        option.value !in chosen ->
                                            if (filter.multiple) chosen + option.value else listOf(option.value)
                                        filter.multiple -> chosen - option.value
                                        else -> emptyList()
                                    }
                                    onFilterChange(filter.key, next)
                                },
                                label = { Text(option.label) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A tag list can hold thousands; the search field is what reaches the rest. */
private const val MAX_VISIBLE_OPTIONS = 60
