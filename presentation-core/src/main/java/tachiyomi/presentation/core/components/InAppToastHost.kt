package tachiyomi.presentation.core.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.util.system.InAppToastEvent
import eu.kanade.tachiyomi.util.system.InAppToastManager
import eu.kanade.tachiyomi.util.system.InAppToastMessage
import kotlinx.coroutines.delay

private const val MAX_VISIBLE_TOASTS = 3
private const val EXIT_ANIMATION_MILLIS = 250L

/**
 * Renders the app's custom toasts as a stack of rounded cards that slide and scale in and out.
 *
 * Place one per activity Compose root (the main scaffold, the reader). While it is composed,
 * [Context.toast] routes messages here instead of to the platform Toast; without it they fall
 * back to the platform one. Toasts shown from inside a Compose dialog can be covered by the
 * dialog window - that is a platform window-order limit, not something this host can fix.
 */
@Composable
fun InAppToastHost(modifier: Modifier = Modifier) {
    val toasts = remember { mutableStateListOf<InAppToastMessage>() }

    DisposableEffect(Unit) {
        InAppToastManager.registerHost()
        onDispose { InAppToastManager.unregisterHost() }
    }

    LaunchedEffect(Unit) {
        InAppToastManager.events.collect { event ->
            when (event) {
                is InAppToastEvent.Show -> {
                    event.message.replaceKey?.let { replaceKey ->
                        toasts.removeAll { it.replaceKey == replaceKey }
                    }
                    toasts.add(event.message)
                    while (toasts.size > MAX_VISIBLE_TOASTS) {
                        toasts.removeAt(0)
                    }
                }
                is InAppToastEvent.Cancel -> toasts.removeAll { it.id == event.id }
            }
        }
    }

    Column(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        toasts.forEach { message ->
            key(message.id) {
                ToastCard(
                    message = message,
                    onTimeout = { toasts.remove(message) },
                )
            }
        }
    }
}

@Composable
private fun ToastCard(
    message: InAppToastMessage,
    onTimeout: () -> Unit,
) {
    var visible by remember(message.id) { mutableStateOf(true) }
    LaunchedEffect(message.id) {
        delay(message.duration.millis)
        visible = false
        delay(EXIT_ANIMATION_MILLIS)
        onTimeout()
    }

    val springSpec = spring<Float>(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) +
            scaleIn(initialScale = 0.9f, animationSpec = springSpec) +
            slideInVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ) { it / 2 },
        exit = fadeOut(tween(EXIT_ANIMATION_MILLIS.toInt())) +
            slideOutVertically(tween(EXIT_ANIMATION_MILLIS.toInt())) { it / 3 },
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.inversePrimary,
                )
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.widthIn(max = 480.dp),
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
