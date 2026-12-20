package eu.kanade.tachiyomi.extension

/**
 * Collapses an extension failure message onto the part that identifies the failure.
 *
 * The message is what a prompt's dedupe key is built from, and extension exceptions routinely
 * embed values that change on every attempt while the failure stays the same: the URL that was
 * fetched, a request id, a timeout in milliseconds, an epoch timestamp. Keyed on the raw message,
 * one broken scraper re-prompts the user for every page it tries.
 *
 * Three-digit numbers are deliberately kept. HTTP status codes are the one short number that
 * carries meaning - a 404 and a 500 are different failures - while ports, counts and timings are
 * at least four digits and collapse to `#`.
 *
 * Kept Android-free and dependency-free so the offline harness and the JVM unit tests can pin it.
 */
internal object ExtensionErrorReason {

    private val URL = Regex("""\b[a-z][a-z0-9+.-]*://\S+""", RegexOption.IGNORE_CASE)
    private val HEX = Regex("""\b[0-9a-f]{8,}\b""", RegexOption.IGNORE_CASE)
    private val LONG_NUMBER = Regex("""\d{4,}""")
    private val WHITESPACE = Regex("""\s+""")

    /** Long enough to keep the shape of a message, short enough to stay a readable pref key. */
    private const val MAX_LENGTH = 100

    fun fingerprint(reason: String): String {
        var text = reason.lowercase()
        text = URL.replace(text, "<url>")
        text = HEX.replace(text, "<hex>")
        text = LONG_NUMBER.replace(text, "#")
        text = WHITESPACE.replace(text, " ").trim()
        return text.take(MAX_LENGTH)
    }
}
