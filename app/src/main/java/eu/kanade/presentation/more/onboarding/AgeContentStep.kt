package eu.kanade.presentation.more.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import mihon.app.di.globalAppGraph
import tachiyomi.i18n.kmk.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

/**
 * The 18+ answer and, while it is on, the individual adult features it unlocks.
 *
 * Turning the master off never writes the sub-feature switches: their values stay stored and come
 * back when it is turned on again.
 */
internal class AgeContentStep : OnboardingStep {

    override val isComplete: Boolean = true

    @Composable
    override fun Content() {
        val preferences = remember { globalAppGraph.appFeaturePreferences }
        val adultAllowed by preferences.adultContentAllowed().collectAsState()

        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(KMR.strings.onboarding_age_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(KMR.strings.onboarding_age_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(KMR.strings.onboarding_age_switch),
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = adultAllowed,
                    onCheckedChange = { preferences.adultContentAllowed().set(it) },
                )
            }

            if (!adultAllowed) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(KMR.strings.onboarding_age_hidden_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            Text(
                text = stringResource(KMR.strings.onboarding_age_subfeatures_title),
                style = MaterialTheme.typography.titleSmall,
            )
            FeatureCatalog.adult.forEach { choice ->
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
