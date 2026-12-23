package eu.kanade.tachiyomi.util.system

import android.content.Context
import android.widget.Toast
import dev.icerock.moko.resources.StringResource
import tachiyomi.core.common.i18n.stringResource

/**
 * Display a toast in this context.
 *
 * When an in-app toast host is attached the message goes to the app's own animated overlay;
 * otherwise it falls back to the platform Toast (background work, login activities, other
 * processes) so the message is never lost.
 *
 * @param resource the text resource.
 * @param duration the duration of the toast. Defaults to short.
 */
fun Context.toast(
    resource: StringResource,
    duration: Int = Toast.LENGTH_SHORT,
    block: (Toast) -> Unit = {},
): Toast? {
    return toast(stringResource(resource), duration, block)
}

/**
 * Display a toast in this context.
 *
 * @param text the text to display.
 * @param duration the duration of the toast. Defaults to short.
 */
fun Context.toast(
    text: String?,
    duration: Int = Toast.LENGTH_SHORT,
    block: (Toast) -> Unit = {},
): Toast? {
    val message = text.orEmpty()
    if (message.isBlank()) return null
    if (InAppToastManager.hasHost) {
        InAppToastManager.show(message, duration.toInAppToastDuration())
        return null
    }
    // KMK --> use the receiver context (not applicationContext) so callers passing a
    // themed wrapper keep whatever theme the platform toast can use.
    return Toast.makeText(this, message, duration).also {
        block(it)
        it.show()
    }
    // KMK <--
}

// KMK -->
/**
 * Like [toast], but a later call with the same [replaceKey] replaces the earlier message
 * instead of stacking on it - the reader's On/Off toggles used to cancel the previous Toast.
 */
fun Context.toastReplacing(
    replaceKey: String,
    resource: StringResource,
    duration: Int = Toast.LENGTH_SHORT,
): InAppToastHandle {
    val message = stringResource(resource)
    if (InAppToastManager.hasHost) {
        return InAppToastHandle(
            InAppToastManager.show(message, duration.toInAppToastDuration(), replaceKey = replaceKey),
        )
    }
    Toast.makeText(this, message, duration).show()
    return InAppToastHandle(-1)
}

private fun Int.toInAppToastDuration(): InAppToastDuration =
    if (this == Toast.LENGTH_LONG) InAppToastDuration.Long else InAppToastDuration.Short
// KMK <--
