package mihon.core.archive

import java.io.InputStream

/**
 * Reads `META-INF/container.xml` and returns the package documents it declares.
 *
 * Pure apart from the pull parser, so it can be asserted off-device - see `OpfMetadataHarness`.
 */
internal object EpubContainerParser {

    /**
     * Every `rootfile`'s `full-path`, in declaration order.
     *
     * A container may declare more than one rendition (an EPUB with both a reflowable and a
     * fixed-layout version of the same book), and the first entry is not guaranteed to be the one
     * this reader can open. Returning them all lets the caller pick the first that exists in the
     * archive instead of failing on a missing first rendition.
     */
    fun parseRootfilePaths(input: InputStream): List<String> {
        val paths = mutableListOf<String>()
        val xml = EpubXmlReader(input)
        while (xml.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (xml.matches(EpubXmlReader.NS_CONTAINER, "rootfile")) {
                xml.attr("full-path")?.takeIf { it.isNotBlank() }?.let { paths += it }
            }
        }
        return paths
    }

    /** The first declared rootfile, for callers that only need one. */
    fun parseRootfilePath(input: InputStream): String? = parseRootfilePaths(input).firstOrNull()
}
