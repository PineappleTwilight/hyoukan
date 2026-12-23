package mihon.core.archive

import java.nio.charset.Charset

/**
 * Decides how an EPUB's text document is encoded.
 *
 * ### Why the prolog alone is not enough
 *
 * The XML declaration names the encoding, and for most books that is the whole answer. But a
 * document that carries a byte-order mark is telling the truth about itself in its first bytes, and
 * the prolog may then be unreadable as ASCII: UTF-16 text spells `<?xml` with a NUL between every
 * character, so a regex over the raw bytes finds nothing, the fallback assumes UTF-8, and the whole
 * chapter decodes as mojibake. Producers that emit UTF-16 do exactly this.
 *
 * So the BOM is checked first - longest marker first, because the UTF-32 LE mark begins with the
 * UTF-16 LE one - and the prolog is only consulted when there is none. UTF-8 needs no special case
 * beyond that: it is also the fallback, and a UTF-8 BOM decodes to a character [EpubReader.readText]
 * already strips.
 *
 * Pure and Android-free, asserted by `EpubEngineHarness`.
 */
object EpubEncoding {

    /** How many leading bytes the prolog is read from. An XML declaration is far shorter. */
    private const val PROLOG_BYTES = 1024

    /** `encoding="…"` or `encoding='…'`, case-insensitively, as the declaration spells it. */
    private val ENCODING_PATTERN = Regex("encoding\\s*=\\s*[\"']([A-Za-z0-9_.:-]+)[\"']", RegexOption.IGNORE_CASE)

    /**
     * The charset [bytes] is encoded in, decided from its BOM or its XML prolog, UTF-8 by default.
     *
     * A prolog naming an encoding the JVM does not know falls back to UTF-8 rather than throwing:
     * one malformed declaration must cost the document its exact encoding, never the book.
     */
    fun charsetOf(bytes: ByteArray): Charset {
        bomCharsetOf(bytes)?.let { return it }
        val prolog = String(bytes, 0, minOf(bytes.size, PROLOG_BYTES), Charsets.ISO_8859_1)
        val match = ENCODING_PATTERN.find(prolog) ?: return Charsets.UTF_8
        return runCatching { Charset.forName(match.groupValues[1]) }.getOrDefault(Charsets.UTF_8)
    }

    /**
     * The charset a leading byte-order mark names, or null when there is none.
     *
     * UTF-32 is tested before UTF-16 because its little-endian mark (`FF FE 00 00`) starts with
     * UTF-16 LE's (`FF FE`); the reverse order would read a UTF-32 LE document as UTF-16 LE.
     */
    fun bomCharsetOf(bytes: ByteArray): Charset? = when {
        bytes.startsWith(0x00, 0x00, 0xFE, 0xFF) -> Charset.forName("UTF-32BE")
        bytes.startsWith(0xFF, 0xFE, 0x00, 0x00) -> Charset.forName("UTF-32LE")
        bytes.startsWith(0xFE, 0xFF) -> Charsets.UTF_16BE
        bytes.startsWith(0xFF, 0xFE) -> Charsets.UTF_16LE
        bytes.startsWith(0xEF, 0xBB, 0xBF) -> Charsets.UTF_8
        else -> null
    }

    private fun ByteArray.startsWith(vararg expected: Int): Boolean {
        if (size < expected.size) return false
        for (i in expected.indices) {
            if (this[i].toInt() and 0xFF != expected[i]) return false
        }
        return true
    }
}
