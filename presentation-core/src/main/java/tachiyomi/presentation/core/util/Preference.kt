package tachiyomi.presentation.core.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import tachiyomi.core.common.preference.Preference

@Composable
fun <T> Preference<T>.collectAsState(): State<T> {
    // KMK --> key on the stable preference key, not the instance: preferences are cheap
    // accessor objects recreated on every call, so `remember(this)` missed on every
    // recomposition and restarted the SharedPreferences collector each time.
    val flow = remember(key()) { changes() }
    // KMK <--
    return flow.collectAsState(initial = get())
}
