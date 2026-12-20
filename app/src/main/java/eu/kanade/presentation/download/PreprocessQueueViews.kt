package eu.kanade.presentation.download

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.data.download.preprocess.PreprocessKind
import eu.kanade.tachiyomi.data.download.preprocess.PreprocessStatus
import eu.kanade.tachiyomi.data.download.preprocess.PreprocessTask
import eu.kanade.tachiyomi.data.download.preprocess.isActive
import eu.kanade.tachiyomi.ui.download.preprocess.PreprocessQueueViewModel
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * The preprocessing queue's toolbar action: a badge with the active count, and a dialog with
 * the full list and its controls.
 */
@Composable
fun PreprocessQueueAction(viewModel: PreprocessQueueViewModel) {
    val state by viewModel.state.collectAsState()
    var showDialog by rememberSaveable { mutableStateOf(false) }

    if (state.items.isNotEmpty()) {
        IconButton(onClick = { showDialog = true }) {
            BadgedBox(badge = { Badge { Text(state.activeCount.toString()) } }) {
                Icon(Icons.Outlined.Refresh, contentDescription = stringResource(KMR.strings.preprocess_queue))
            }
        }
    }

    if (showDialog) {
        PreprocessQueueDialog(
            state = state,
            onDismissRequest = { showDialog = false },
            onPauseToggle = viewModel::setPaused,
            onRetry = viewModel::retry,
            onCancel = viewModel::cancel,
            onClearFinished = viewModel::clearFinished,
        )
    }
}

@Composable
fun PreprocessQueueDialog(
    state: PreprocessQueueViewModel.State,
    onDismissRequest: () -> Unit,
    onPauseToggle: (Boolean) -> Unit,
    onRetry: (PreprocessTask) -> Unit,
    onCancel: (PreprocessTask) -> Unit,
    onClearFinished: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = stringResource(KMR.strings.preprocess_queue), modifier = Modifier.weight(1f))
                IconButton(onClick = { onPauseToggle(!state.paused) }) {
                    Icon(
                        imageVector = if (state.paused) Icons.Filled.PlayArrow else Icons.Outlined.Pause,
                        contentDescription = stringResource(KMR.strings.preprocess_pause),
                    )
                }
            }
        },
        text = {
            if (state.items.isEmpty()) {
                Text(text = stringResource(KMR.strings.preprocess_queue_empty))
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.heightIn(max = 420.dp),
                ) {
                    items(state.items, key = { it.task.key }) { item ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.mangaTitle.ifBlank { "#${item.task.mangaId}" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                )
                                Text(
                                    text = listOf(item.chapterName.ifBlank { "#${item.task.chapterId}" }, kindLabel(item.task.kind), statusLabel(item.task.status))
                                        .joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                                item.task.error?.let {
                                    Text(
                                        text = it,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        maxLines = 2,
                                    )
                                }
                            }
                            when {
                                item.task.status == PreprocessStatus.FAILED ->
                                    TextButton(onClick = { onRetry(item.task) }) { Text(stringResource(KMR.strings.preprocess_retry)) }
                                item.task.status != PreprocessStatus.DONE ->
                                    TextButton(onClick = { onCancel(item.task) }) { Text(stringResource(KMR.strings.preprocess_cancel)) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(MR.strings.action_close)) }
        },
        dismissButton = {
            state.items.firstOrNull { !it.task.status.isActive }?.let {
                TextButton(onClick = onClearFinished) { Text(stringResource(KMR.strings.preprocess_clear_finished)) }
            }
        },
    )
}

@Composable
private fun kindLabel(kind: PreprocessKind): String = stringResource(
    when (kind) {
        PreprocessKind.TRANSLATE -> KMR.strings.preprocess_kind_translate
        PreprocessKind.UPSCALE -> KMR.strings.preprocess_kind_upscale
    },
)

@Composable
private fun statusLabel(status: PreprocessStatus): String = stringResource(
    when (status) {
        PreprocessStatus.QUEUED -> KMR.strings.preprocess_status_queued
        PreprocessStatus.RUNNING -> KMR.strings.preprocess_status_running
        PreprocessStatus.DONE -> KMR.strings.preprocess_status_done
        PreprocessStatus.FAILED -> KMR.strings.preprocess_status_failed
    },
)
