package eu.kanade.presentation.more.settings

import java.util.IllegalFormatException

/**
 * Fills a preference subtitle template with [value] without letting a stray `%` crash the
 * settings screen.
 *
 * The template is usually just `%s`, but some rows build it from runtime data (a plugin
 * descriptor, a source name) or from a translation, so it can legitimately contain a literal
 * `%` that [String.format] reads as a conversion. A subtitle like `"…%e…"` then throws
 * `IllegalFormatConversionException` while the row is composed, taking the whole screen down
 * (issue #206). A malformed template is shown verbatim instead: the text is still readable and
 * the screen keeps working.
 */
internal fun formatPreferenceSubtitle(subtitle: String?, value: String?): String? {
    subtitle ?: return null
    return try {
        subtitle.format(value)
    } catch (_: IllegalFormatException) {
        subtitle
    }
}
