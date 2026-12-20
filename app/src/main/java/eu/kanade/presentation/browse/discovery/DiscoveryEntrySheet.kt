package eu.kanade.presentation.browse.discovery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.kanade.tachiyomi.data.track.discoveryLabel
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * The detail sheet of one discovery entry: what the tracker knows about it, and the two actions
 * that lead out of Discovery.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DiscoveryEntrySheet(
    entry: TrackSearch,
    canSearchPinned: Boolean,
    onDismissRequest: () -> Unit,
    onAddToLibrary: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenTracker: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Row {
                AsyncImage(
                    model = entry.cover_url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(96.dp)
                        .aspectRatio(2f / 3f)
                        .clip(MaterialTheme.shapes.medium),
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(start = 16.dp),
                ) {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                    entry.authors.takeIf { it.isNotEmpty() }?.let {
                        Text(
                            text = it.joinToString(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    entry.artists.takeIf { it.isNotEmpty() && it != entry.authors }?.let {
                        Text(
                            text = stringResource(KMR.strings.discovery_artists, it.joinToString()),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    entry.publishing_status.discoveryLabel().takeIf { it.isNotEmpty() }?.let {
                        Text(text = it, style = MaterialTheme.typography.bodySmall)
                    }
                    val facts = listOfNotNull(
                        entry.publishing_type.takeIf { it.isNotBlank() }?.discoveryLabel(),
                        entry.total_chapters.takeIf { it > 0 }
                            ?.let { stringResource(KMR.strings.discovery_chapters, it) },
                    ).joinToString(" · ")
                    if (facts.isNotEmpty()) {
                        Text(text = facts, style = MaterialTheme.typography.bodySmall)
                    }
                    entry.start_date.takeIf { it.isNotBlank() }?.let {
                        Text(text = it, style = MaterialTheme.typography.bodySmall)
                    }
                    entry.score.takeIf { it >= 0 }?.let {
                        Text(text = "★ ${"%.2f".format(it)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            // The sheet's column scrolls, so the full description is reachable instead of cut at
            // a fixed line count.
            entry.summary.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }

            if (entry.tags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                ) {
                    entry.tags.forEach { tag ->
                        Text(
                            text = tag,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Button(
                onClick = onAddToLibrary,
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            ) {
                Text(stringResource(KMR.strings.discovery_add_to_library))
            }

            if (!canSearchPinned) {
                Text(
                    text = stringResource(KMR.strings.discovery_pin_sources_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                TextButton(onClick = onOpenSources) {
                    Text(stringResource(KMR.strings.discovery_go_to_sources))
                }
            }

            OutlinedButton(
                onClick = onOpenTracker,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Text(stringResource(KMR.strings.discovery_open_on_tracker))
            }
        }
    }
}
