package mihon.core.archive

import org.xmlpull.v1.XmlPullParser
import java.io.InputStream

/**
 * Parser for `META-INF/encryption.xml`.
 *
 * Its presence is the only thing that distinguishes a font-obfuscated book from a DRM-protected
 * one, and the two need opposite handling:
 *
 * - **Font obfuscation** XORs the head of an embedded font with a key derived from the package's
 *   unique identifier. The text is untouched and the book reads normally; only the publisher's font
 *   anti-scraping is in play. Two algorithms occur - IDPF (`http://www.idpf.org/2007/embed`) and
 *   Adobe (`http://ns.adobe.com/pdf/enc#RC`) - and both are reversible, so both are recorded as
 *   obfuscation and undone when the font is served (see [EpubFontObfuscation]). The Adobe spelling
 *   used to be misclassified as DRM, which refused perfectly readable books.
 * - **Real DRM** (`rsa-1.5`, `aes256-cbc`, …) encrypts the content documents themselves with a key
 *   the reader is not given. Those chapters are unreadable, so the host must refuse the book with a
 *   clear message rather than opening it and showing a run of blank pages.
 *
 * A book that declares encryption but is missing `META-INF/encryption.xml` is not reported as DRM:
 * a missing declaration means no key was distributed, so the files are plain.
 */
internal object EpubEncryptionParser {

    fun parse(input: InputStream): EpubEncryption {
        val obfuscated = mutableMapOf<String, EpubFontObfuscation.Algorithm>()
        val drm = mutableListOf<String>()
        val xml = EpubXmlReader(input)
        var currentAlgorithm: String? = null
        var currentUri: String? = null
        var event = xml.next()

        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when {
                    xml.matches(EpubXmlReader.NS_ENCRYPTION, "EncryptionMethod") ->
                        currentAlgorithm = xml.attrOrEmpty("Algorithm")

                    xml.matches(EpubXmlReader.NS_ENCRYPTION, "CipherReference") ->
                        currentUri = xml.attrOrEmpty("URI").ifEmpty { null }
                }
            } else if (event == XmlPullParser.END_TAG &&
                xml.matches(EpubXmlReader.NS_ENCRYPTION, "EncryptedData")
            ) {
                // Recorded at the end of the whole entry, not of any child tag. EncryptionMethod is
                // normally self-closing (`<EncryptionMethod …/>`), which delivers its END_TAG
                // immediately; resetting the algorithm there lost it before CipherReference was
                // ever seen, and every obfuscated font then fell into the DRM list.
                val uri = currentUri
                if (uri != null) {
                    // Both reversible font-obfuscation spellings are classified here and nowhere
                    // else. Anything else - rsa-1.5, aes256-cbc - is real DRM.
                    val fontAlgorithm = EpubFontObfuscation.algorithmOf(currentAlgorithm)
                    if (fontAlgorithm != null) {
                        obfuscated[EpubPaths.normalize(uri)] = fontAlgorithm
                    } else {
                        drm += uri
                    }
                }
                currentAlgorithm = null
                currentUri = null
            }
            event = xml.next()
        }

        return EpubEncryption(obfuscatedFonts = obfuscated, drmProtected = drm)
    }

    /**
     * True when [encryption] locks any document in [paths].
     *
     * DRM entries are stored as URIs relative to the archive root and sometimes as a prefix with a
     * trailing wildcard — `OEBPS/text/` plus an asterisk — so a plain equality check is not enough.
     * Font obfuscation is never reported here: an obfuscated font does not stop a chapter opening.
     */
    fun affects(encryption: EpubEncryption, paths: Collection<String>): Boolean =
        encryption.drmProtected.any { protectedUri ->
            val cleaned = protectedUri.substringBefore('#').trimEnd('/')
            if (cleaned.endsWith("*")) {
                paths.any { EpubPaths.isUnder(cleaned.trimEnd('*'), it) }
            } else {
                paths.any { EpubPaths.isUnder(EpubPaths.normalize(cleaned), it) }
            }
        }
}
