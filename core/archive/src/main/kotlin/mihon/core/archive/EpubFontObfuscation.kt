package mihon.core.archive

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.SequenceInputStream
import java.security.MessageDigest

/**
 * Undoes the embedded-font obfuscation an EPUB may declare in `META-INF/encryption.xml`.
 *
 * ### Why this is not DRM
 *
 * Font obfuscation is copy protection for the publisher's typefaces only: the text documents are
 * untouched and the book is perfectly readable without the fonts. Two algorithms occur in real
 * books, both reversible by any reader:
 *
 * - **IDPF** (`http://www.idpf.org/2007/embed`): XOR the first 1040 bytes with the SHA-1 digest of
 *   the package unique identifier, whitespace removed, repeated.
 * - **Adobe** (`http://ns.adobe.com/pdf/enc#RC`): XOR the first 1024 bytes with the 16-byte UUID
 *   from `dc:identifier`, repeated.
 *
 * The Adobe spelling used to be classified as real DRM by [EpubEncryptionParser], so a book whose
 * only "encryption" was an obfuscated font was refused with "DRM-protected and cannot be read" even
 * though every word of it was readable. And the IDPF spelling was merely ignored, so the font
 * arrived as garbage and the renderer discarded it.
 *
 * ### Why the prefix is XORed lazily
 *
 * A font is served as a stream to the renderer. Only the first kilobyte is transformed, so the
 * stream reads that prefix once and passes everything after it straight through — no whole font is
 * ever buffered here.
 *
 * Pure and Android-free, so the key derivation is asserted off-device by `EpubEngineHarness`.
 */
object EpubFontObfuscation {

    /** How a book's embedded fonts were obfuscated. */
    enum class Algorithm {
        /** IDPF/EPUB 3: SHA-1 of the unique identifier, first [IDPF_PREFIX] bytes. */
        IDPF,

        /** Adobe: the UUID from `dc:identifier`, first [ADOBE_PREFIX] bytes. */
        ADOBE,
    }

    /** IDPF font-obfuscation algorithm URI. */
    const val IDPF_ALGORITHM = "http://www.idpf.org/2007/embed"

    /** Adobe font-obfuscation algorithm URI. */
    const val ADOBE_ALGORITHM = "http://ns.adobe.com/pdf/enc#RC"

    /** Bytes the IDPF algorithm obfuscates: 52 repetitions of a 20-byte SHA-1 digest. */
    const val IDPF_PREFIX = 1040

    /** Bytes the Adobe algorithm obfuscates: 64 repetitions of a 16-byte UUID. */
    const val ADOBE_PREFIX = 1024

    /**
     * The algorithm [uri] names, or null for anything else.
     *
     * Null means "not font obfuscation" to the caller, which is what keeps a real DRM scheme out of
     * this path. Matched case-insensitively and by prefix: producers have been seen appending
     * their own version suffix to the IDPF URI.
     */
    fun algorithmOf(uri: String?): Algorithm? {
        val value = uri?.trim().orEmpty()
        return when {
            value.startsWith(IDPF_ALGORITHM, ignoreCase = true) -> Algorithm.IDPF
            value.startsWith(ADOBE_ALGORITHM, ignoreCase = true) -> Algorithm.ADOBE
            else -> null
        }
    }

    /** Bytes [algorithm] obfuscates at the head of each font. */
    fun prefixLength(algorithm: Algorithm): Int = when (algorithm) {
        Algorithm.IDPF -> IDPF_PREFIX
        Algorithm.ADOBE -> ADOBE_PREFIX
    }

    /**
     * The XOR key for [algorithm], derived from the package's unique identifier.
     *
     * Null when the book supplies no identifier the algorithm can use: the obfuscation is then
     * irreversible, and the caller serves the file as it found it rather than corrupting it with a
     * wrong key.
     */
    fun key(algorithm: Algorithm, uniqueIdentifier: String?): ByteArray? {
        val identifier = uniqueIdentifier?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return when (algorithm) {
            // The spec removes every whitespace character from the identifier before hashing -
            // not merely the ends: a producer that wrapped a long URN across lines is common.
            Algorithm.IDPF -> MessageDigest.getInstance("SHA-1")
                .digest(identifier.filterNot { it.isWhitespace() }.toByteArray(Charsets.UTF_8))

            Algorithm.ADOBE -> adobeKey(identifier)
        }
    }

    /**
     * The 16-byte UUID embedded in a `dc:identifier`.
     *
     * Accepts the spellings books use: `urn:uuid:`-prefixed or bare, hyphenated or not, and with
     * braces. Null when the identifier does not carry a UUID at all - Adobe's algorithm is defined
     * only over one, and a made-up key would turn a readable font into a corrupt one.
     */
    private fun adobeKey(identifier: String): ByteArray? {
        val candidate = identifier.substringAfterLast(':')
            .trim()
            .removeSurrounding("{", "}")
            .replace("-", "")
        if (candidate.length != 32) return null
        if (candidate.any { it.digitToIntOrNull(16) == null }) return null
        return ByteArray(16) { i -> candidate.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
    }

    /**
     * [bytes] with the obfuscation removed, or the same array when no key can be derived.
     *
     * XOR is its own inverse, so this is also the obfuscation; the tests assert the round trip.
     */
    fun deobfuscate(bytes: ByteArray, algorithm: Algorithm, uniqueIdentifier: String?): ByteArray {
        val key = key(algorithm, uniqueIdentifier) ?: return bytes
        val length = minOf(bytes.size, prefixLength(algorithm))
        if (length <= 0) return bytes
        val out = bytes.copyOf()
        for (i in 0 until length) {
            out[i] = (out[i].toInt() xor key[i % key.size].toInt()).toByte()
        }
        return out
    }

    /**
     * [stream] with its obfuscated prefix decoded, or [stream] itself when no key can be derived.
     *
     * Only the prefix is read eagerly, and only when a key exists: the rest of the font keeps
     * streaming from the archive.
     */
    fun wrap(stream: InputStream, algorithm: Algorithm, uniqueIdentifier: String?): InputStream {
        val key = key(algorithm, uniqueIdentifier) ?: return stream
        val length = prefixLength(algorithm)
        val prefix = ByteArray(length)
        var read = 0
        while (read < length) {
            val count = stream.read(prefix, read, length - read)
            if (count < 0) break
            read += count
        }
        if (read <= 0) return stream
        for (i in 0 until read) {
            prefix[i] = (prefix[i].toInt() xor key[i % key.size].toInt()).toByte()
        }
        return SequenceInputStream(ByteArrayInputStream(prefix, 0, read), stream)
    }
}
