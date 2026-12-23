package eu.kanade.presentation.track.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import eu.kanade.tachiyomi.data.track.Tracker
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun TrackLogoIcon(
    tracker: Tracker,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    size: Dp = 48.dp,
    // KMK -->
    outlineColor: Color? = null,
    outlineWidth: Dp = 2.dp,
    // KMK <--
) {
    // KMK --> combinedClickable keeps tap-hold while restoring ripple/hover indication
    val modifier = if (onClick != null) {
        Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
    } else {
        Modifier
    }
    // KMK <--

    val shape = MaterialTheme.shapes.medium
    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(tracker.getLogo()),
            contentDescription = tracker.name,
            modifier = modifier
                .matchParentSize()
                .clip(shape),
        )
        // KMK --> Applied-tracker ring, drawn on the logo's edge so the artwork keeps its size.
        if (outlineColor != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(width = outlineWidth, color = outlineColor, shape = shape),
            )
        }
        // KMK <--
    }
}

// KMK -->
/**
 * Outline for a tracker that is already applied to the manga: green in both themes but
 * dark enough to read on light surfaces and light enough on dark ones. Follows the app's
 * actual surface rather than the system setting, since the theme can be forced.
 */
@Composable
fun trackedTrackerOutlineColor(): Color = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) {
    Color(0xFF81C784) // Green 300
} else {
    Color(0xFF2E7D32) // Green 800
}

/** Small "+" badge marking a tracker that is not applied to this manga yet. */
@Composable
fun TrackAddBadge(modifier: Modifier = Modifier) {
    Badge(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) {
        Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = stringResource(MR.strings.add_tracking),
            modifier = Modifier.size(12.dp),
        )
    }
}
// KMK <--

@PreviewLightDark
@Composable
private fun TrackLogoIconPreviews(
    @PreviewParameter(TrackLogoIconPreviewProvider::class)
    tracker: Tracker,
) {
    TachiyomiPreviewTheme {
        TrackLogoIcon(
            tracker = tracker,
            onClick = null,
            onLongClick = null,
        )
    }
}
