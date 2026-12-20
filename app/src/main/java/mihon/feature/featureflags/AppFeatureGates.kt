package mihon.feature.featureflags

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import mihon.app.di.globalAppGraph
import tachiyomi.domain.feature.model.AppFeature
import tachiyomi.domain.feature.service.AppFeaturePolicy
import tachiyomi.presentation.core.util.collectAsState

/**
 * [AppFeature] active right now, recomposing when either the 18+ gate or the feature's own switch
 * changes. For one-shot reads outside composition use
 * [tachiyomi.domain.feature.service.AppFeaturePreferences.isActive] instead.
 */
@Composable
fun AppFeature.isActiveNow(): Boolean {
    val preferences = remember { globalAppGraph.appFeaturePreferences }
    val adultAllowed by preferences.adultContentAllowed().collectAsState()
    val available by preferences.available(this).collectAsState()
    return AppFeaturePolicy.isActive(
        feature = this,
        adultContentAllowed = adultAllowed,
        available = available,
    )
}
