package tachiyomi.presentation.core.components.material

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * M3 Navbar with no horizontal spacer
 *
 * @see [androidx.compose.material3.NavigationBar]
 */
@Composable
fun NavigationBar(
    modifier: Modifier = Modifier,
    containerColor: Color = NavigationBarDefaults.containerColor,
    contentColor: Color = MaterialTheme.colorScheme.contentColorFor(containerColor),
    tonalElevation: Dp = NavigationBarDefaults.Elevation,
    windowInsets: WindowInsets = NavigationBarDefaults.windowInsets,
    content: @Composable RowScope.() -> Unit,
) {
    androidx.compose.material3.Surface(
        color = containerColor,
        contentColor = contentColor,
        tonalElevation = tonalElevation,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(windowInsets)
                .height(80.dp)
                .selectableGroup(),
            content = content,
        )
    }
}

/**
 * Floating pill navigation bar suspended above the bottom edge.
 *
 * The outer container intentionally carries no background or pointer consumer so underlying
 * lists remain visible and scrollable around the pill's rounded edges. The selected item's pill
 * is drawn behind the row so it can slide between items with a springy, squash-and-stretch move.
 */
@Composable
fun FloatingNavigationBar(
    modifier: Modifier = Modifier,
    outerModifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.contentColorFor(containerColor),
    tonalElevation: Dp = 6.dp,
    shadowElevation: Dp = 8.dp,
    windowInsets: WindowInsets = NavigationBarDefaults.windowInsets,
    hasLabels: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val selectedBounds = remember { mutableStateOf<Rect?>(null) }
    Box(
        modifier = outerModifier
            .fillMaxWidth()
            .windowInsetsPadding(windowInsets)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Surface(
            shape = CircleShape,
            color = containerColor,
            contentColor = contentColor,
            tonalElevation = tonalElevation,
            shadowElevation = shadowElevation,
            border = BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
            ),
            modifier = modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp),
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                selectedBounds.value?.let { bounds ->
                    FloatingNavigationBarIndicator(bounds)
                }
                CompositionLocalProvider(LocalFloatingNavSelection provides selectedBounds) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (hasLabels) 66.dp else 56.dp)
                            .padding(horizontal = 6.dp)
                            .selectableGroup(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                        content = content,
                    )
                }
            }
        }
    }
}

private val LocalFloatingNavSelection = staticCompositionLocalOf<MutableState<Rect?>?> { null }

/**
 * Selected-item pill for [FloatingNavigationBar]. The leading and trailing edges spring to their
 * new bounds at different rates so the pill stretches while travelling and settles with a bounce.
 */
@Composable
private fun FloatingNavigationBarIndicator(bounds: Rect) {
    val density = LocalDensity.current
    val targetLeft = with(density) { bounds.left.toDp() } + 2.dp
    val targetRight = with(density) { bounds.right.toDp() } - 2.dp
    val targetTop = with(density) { bounds.top.toDp() } + 5.dp
    val targetBottom = with(density) { bounds.bottom.toDp() } - 5.dp

    val left by animateDpAsState(
        targetValue = targetLeft,
        animationSpec = spring(
            dampingRatio = 0.55f,
            stiffness = 600f,
        ),
        label = "floatingNavIndicatorLeft",
    )
    val right by animateDpAsState(
        targetValue = targetRight,
        animationSpec = spring(
            dampingRatio = 0.55f,
            stiffness = 260f,
        ),
        label = "floatingNavIndicatorRight",
    )
    val top by animateDpAsState(
        targetValue = targetTop,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "floatingNavIndicatorTop",
    )
    val bottom by animateDpAsState(
        targetValue = targetBottom,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "floatingNavIndicatorBottom",
    )

    Box(
        modifier = Modifier
            .offset(x = left, y = top)
            .size(
                width = (right - left).coerceAtLeast(0.dp),
                height = (bottom - top).coerceAtLeast(0.dp),
            )
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer),
    )
}

@Composable
fun RowScope.FloatingNavigationBarItem(
    selected: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    label: (@Composable () -> Unit)? = null,
    showLabel: Boolean = true,
) {
    val selection = LocalFloatingNavSelection.current
    val pillColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            Color.Transparent
        },
        label = "floatingNavPill",
    )
    val itemContentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "floatingNavContent",
    )

    Box(
        modifier = modifier
            .weight(1f)
            .fillMaxHeight()
            .then(
                if (selection == null) {
                    Modifier
                } else {
                    Modifier.onGloballyPositioned { coordinates ->
                        if (selected) {
                            val bounds = coordinates.boundsInParent()
                            if (selection.value != bounds) {
                                selection.value = bounds
                            }
                        }
                    }
                },
            )
            .padding(horizontal = 2.dp, vertical = 5.dp)
            .clip(CircleShape)
            .background(if (selection == null) pillColor else Color.Transparent)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.Tab,
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides itemContentColor) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp),
            ) {
                icon()
                if (label != null) {
                    AnimatedVisibility(
                        visible = showLabel,
                        enter = expandHorizontally(expandFrom = Alignment.Start) + fadeIn(),
                        exit = shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut(),
                    ) {
                        Box(modifier = Modifier.padding(start = 4.dp)) {
                            label()
                        }
                    }
                }
            }
        }
    }
}
