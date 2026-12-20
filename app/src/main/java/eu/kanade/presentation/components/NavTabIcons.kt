package eu.kanade.presentation.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.ui.graphics.vector.ImageVector
import eu.kanade.domain.ui.model.NavTabId

fun NavTabId.icon(): ImageVector = when (this) {
    NavTabId.LIBRARY -> Icons.Outlined.CollectionsBookmark
    NavTabId.UPDATES -> Icons.Outlined.NewReleases
    NavTabId.HISTORY -> Icons.Outlined.History
    NavTabId.DISCOVERY -> Icons.Outlined.Explore
    NavTabId.SOURCES -> Icons.Outlined.Extension
    NavTabId.MORE -> Icons.Outlined.MoreHoriz
}
