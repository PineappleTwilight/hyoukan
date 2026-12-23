// Assertions for the pure EPUB engine rules over bytes: embedded-font deobfuscation (IDPF and
// Adobe key derivation, prefix-only XOR, lazy stream wrapper) and text-encoding detection (BOM
// before XML prolog, UTF-32 before UTF-16). Both are pure JVM files linked as real project sources.
// Run via scripts/kotlinc-check/run-harness.sh EpubEngine

import java.io.ByteArrayInputStream
import java.nio.charset.Charset
import java.security.MessageDigest
import mihon.core.archive.EpubBook
import mihon.core.archive.EpubEncryption
import mihon.core.archive.EpubEncoding
import mihon.core.archive.EpubFontObfuscation
import mihon.core.archive.EpubFontObfuscation.Algorithm
import mihon.core.archive.EpubMetadata
import mihon.core.archive.EpubSpineItem
import mihon.core.archive.EpubTocNode
import mihon.core.archive.plainTextOf
import mihon.core.archive.srcsetCandidateOf
import mihon.core.archive.stripImages

private var failures = 0

private fun check(name: String, actual: Any?, expected: Any?) {
    val ok = actual == expected
    if (!ok) failures++
    println("${if (ok) "PASS" else "FAIL"}  $name: expected=$expected actual=$actual")
}

private fun ByteArray.hex(): String = joinToString("") { "%02x".format(it) }

fun main() {
    val identifier = " urn:uuid:1a2b3c4d-0000-4000-8000-0123456789ab "
    val bareIdentifier = "urn:uuid:1a2b3c4d-0000-4000-8000-0123456789ab"

    // 1) IDPF: SHA-1 of the identifier with *every* whitespace character removed, not merely the
    //    ends - a producer that wrapped a long URN across lines is ordinary.
    val idpf = EpubFontObfuscation.key(Algorithm.IDPF, identifier)!!
    val expectedIdpf = MessageDigest.getInstance("SHA-1").digest(bareIdentifier.toByteArray(Charsets.UTF_8))
    check("idpf key is a SHA-1 digest", idpf.size, 20)
    check("idpf key strips all whitespace", idpf.hex(), expectedIdpf.hex())

    // 2) Adobe: the 16 bytes of the UUID, whatever prefix, braces or hyphens the identifier used.
    val adobe = EpubFontObfuscation.key(Algorithm.ADOBE, "urn:uuid:{1A2B3C4D-0000-4000-8000-0123456789AB}")!!
    check("adobe key is the uuid", adobe.hex(), "1a2b3c4d0000400080000123456789ab")
    check("adobe rejects a non-uuid identifier", EpubFontObfuscation.key(Algorithm.ADOBE, "isbn:9781234567890"), null)

    // 3) No identifier: nothing can be derived, and the caller must get its bytes back untouched
    //    rather than a corrupt font XORed with a made-up key.
    val original = ByteArray(1500) { (it % 251).toByte() }
    check(
        "no identifier leaves bytes identical",
        EpubFontObfuscation.deobfuscate(original, Algorithm.IDPF, null) === original,
        true,
    )

    // 4) XOR covers exactly the obfuscated prefix and is its own inverse.
    val obfuscated = EpubFontObfuscation.deobfuscate(original, Algorithm.IDPF, identifier)
    check("prefix changed", obfuscated.copyOfRange(0, 1040).contentEquals(original.copyOfRange(0, 1040)), false)
    check("tail untouched", obfuscated.copyOfRange(1040, 1500).toList(), original.copyOfRange(1040, 1500).toList())
    check(
        "round trip restores the font",
        EpubFontObfuscation.deobfuscate(obfuscated, Algorithm.IDPF, identifier).toList(),
        original.toList(),
    )

    // 5) A font shorter than the prefix is decoded whole instead of failing.
    val short = ByteArray(100) { it.toByte() }
    val shortObfuscated = EpubFontObfuscation.deobfuscate(short, Algorithm.ADOBE, bareIdentifier)
    check(
        "short font round trips",
        EpubFontObfuscation.deobfuscate(shortObfuscated, Algorithm.ADOBE, bareIdentifier).toList(),
        short.toList(),
    )

    // 6) The stream wrapper decodes the prefix and passes the rest through unchanged.
    val wrapped = EpubFontObfuscation.wrap(ByteArrayInputStream(obfuscated), Algorithm.IDPF, identifier)
    check("wrapped stream decodes the whole file", wrapped.readBytes().toList(), original.toList())

    // 7) Algorithm URIs: both real spellings are obfuscation, a DRM scheme is not.
    check("idpf algorithm recognised", EpubFontObfuscation.algorithmOf("http://www.idpf.org/2007/embed"), Algorithm.IDPF)
    check("adobe algorithm recognised", EpubFontObfuscation.algorithmOf("http://ns.adobe.com/pdf/enc#RC"), Algorithm.ADOBE)
    check("drm algorithm is not obfuscation", EpubFontObfuscation.algorithmOf("http://www.w3.org/2001/04/xmlenc#aes256-cbc"), null)
    check("unknown algorithm is not obfuscation", EpubFontObfuscation.algorithmOf(null), null)

    // ---- markup transforms ----

    // 8) Search runs over the text a reader can see: a tag strip that leaves `&amp;` in place
    //    makes a search for "AT&T" miss, and measures offsets in units the page never shows.
    check("plain text strips tags", plainTextOf("<p>Hello <b>world</b></p>"), " Hello world ")
    check("plain text decodes entities", plainTextOf("<p>AT&amp;T &mdash; ok</p>"), " AT&T \u2014 ok ")
    check("plain text drops styles", plainTextOf("<style>p { color: red }</style><p>Kept</p>"), " Kept ")

    // 9) Show-images-off must remove every reference the engine can load through, not only <img>:
    //    a <picture>'s <source> candidates are tried first, and SVG plates are <image>.
    val illustrated = """<p>Before</p><picture><source srcset="a.webp"/><img src="a.png"/></picture>""" +
        """<svg><image xlink:href="b.png"/></svg><p>After</p>"""
    check("strip images removes picture sources", stripImages(illustrated).contains("source"), false)
    check("strip images removes svg plates", stripImages(illustrated).contains("<image"), false)
    check("strip images keeps prose", stripImages(illustrated).contains("Before") && stripImages(illustrated).contains("After"), true)

    // 10) A srcset-only <img> still names a picture; its first candidate is the one to show.
    check("srcset first candidate", srcsetCandidateOf("a.jpg 1x, b.jpg 2x"), "a.jpg")
    check("srcset without descriptor", srcsetCandidateOf("only.png"), "only.png")
    check("srcset empty", srcsetCandidateOf("  "), "")

    // ---- encoding detection ----

    fun charset(bytes: ByteArray): Charset = EpubEncoding.charsetOf(bytes)

    check("utf-8 prolog", charset("""<?xml version="1.0" encoding="utf-8"?><a/>""".toByteArray()), Charsets.UTF_8)
    check(
        "legacy prolog honoured",
        charset("""<?xml version="1.0" encoding="windows-1252"?><a/>""".toByteArray()),
        Charset.forName("windows-1252"),
    )
    check("unknown encoding falls back", charset("""<?xml version="1.0" encoding="nope-9"?><a/>""".toByteArray()), Charsets.UTF_8)
    check("no prolog falls back", charset("<html/>".toByteArray()), Charsets.UTF_8)

    // 8) A BOM outranks the prolog. UTF-16 text spells `<?xml` with NULs between the characters, so
    //    the prolog regex cannot read it at all - the BOM is the only usable evidence.
    val utf16Le = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + """<?xml version="1.0"?><a/>""".toByteArray(Charsets.UTF_16LE)
    check("utf-16le bom", charset(utf16Le), Charsets.UTF_16LE)
    val utf16Be = byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + """<?xml version="1.0"?><a/>""".toByteArray(Charsets.UTF_16BE)
    check("utf-16be bom", charset(utf16Be), Charsets.UTF_16BE)

    // 9) UTF-32 LE's mark begins with UTF-16 LE's: the longer marker has to be tested first, or a
    //    UTF-32 document is read as UTF-16 and every character after the first is garbage.
    val utf32Le = byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0, 0) + "hello".toByteArray(Charset.forName("UTF-32LE"))
    check("utf-32le bom beats utf-16le", charset(utf32Le), Charset.forName("UTF-32LE"))
    val utf32Be = byteArrayOf(0, 0, 0xFE.toByte(), 0xFF.toByte()) + "hello".toByteArray(Charset.forName("UTF-32BE"))
    check("utf-32be bom", charset(utf32Be), Charset.forName("UTF-32BE"))

    // 10) A UTF-8 BOM is still UTF-8 - the decoded mark is stripped by the reader, not here.
    val utf8Bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "<html/>".toByteArray()
    check("utf-8 bom", charset(utf8Bom), Charsets.UTF_8)

    // ---- non-linear documents the TOC names ----

    // 11) A `linear="no"` document is auxiliary by declaration, but a contents entry naming it
    //     is a link the reader will tap: it is offered as an auxiliary page, while non-linear
    //     items nothing points at stay out. The primary reading order is untouched.
    val book = EpubBook(
        metadata = EpubMetadata(),
        manifest = emptyMap(),
        spine = listOf(
            EpubSpineItem(id = "ch1", href = "OEBPS/ch1.xhtml", mediaType = "application/xhtml+xml"),
            EpubSpineItem(id = "notes", href = "OEBPS/notes.xhtml", mediaType = "application/xhtml+xml", linear = false),
            EpubSpineItem(id = "ad", href = "OEBPS/ad.xhtml", mediaType = "application/xhtml+xml", linear = false),
        ),
        toc = listOf(EpubTocNode(label = "Notes", href = "OEBPS/notes.xhtml")),
        encryption = EpubEncryption.NONE,
    )
    check("primary reading order excludes non-linear items", book.readableSpine.map { it.href }, listOf("OEBPS/ch1.xhtml"))
    check("toc-referenced non-linear document is offered", book.tocAuxiliarySpine.map { it.href }, listOf("OEBPS/notes.xhtml"))
    // The TOC speaks hrefs and the spine speaks archive paths; a percent-encoding disagreement
    // between the two is the same file.
    val encoded = book.copy(
        spine = book.spine.map { if (it.id == "notes") it.copy(href = "OEBPS/note%20s.xhtml") else it },
        toc = listOf(EpubTocNode(label = "Notes", href = "OEBPS/note s.xhtml")),
    )
    check("encoded spelling still matches", encoded.tocAuxiliarySpine.map { it.id }, listOf("notes"))

    println(if (failures == 0) "\nALL PASS" else "\n$failures FAILURES")
    if (failures > 0) kotlin.system.exitProcess(1)
}
