package eu.kanade.presentation.more.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import mihon.app.di.globalAppGraph
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

/** The non-adult feature switches, grouped by area. */
internal class FeaturesStep : OnboardingStep {

    override val isComplete: Boolean = true

    @Composable
    override fun Content() {
        val preferences = remember { globalAppGraph.appFeaturePreferences }

        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(KMR.strings.onboarding_features_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(KMR.strings.onboarding_features_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FeatureCatalog.standardGroups.forEach { group ->
                Spacer(modifier = Modifier.height(16.dp))
                group.title?.let {
                    Text(
                        text = stringResource(it),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                group.choices.forEach { choice ->
                    val enabled by preferences.available(choice.feature).collectAsState()
                    FeatureSwitchRow(
                        choice = choice,
                        checked = enabled,
                        onCheckedChange = { preferences.available(choice.feature).set(it) },
                    )
                }
            }
        }
    }
}
