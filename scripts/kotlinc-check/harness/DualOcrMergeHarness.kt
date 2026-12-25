import exh.yakuyomi.DualOcrMerge

/** Pure-JVM assertions over the second-OCR verification policy. */
fun main() {
    var passed = 0
    fun check(name: String, condition: Boolean) {
        if (!condition) {
            System.err.println("FAIL: $name")
            kotlin.system.exitProcess(1)
        }
        passed++
    }

    fun read(text: String, confidence: Float) = DualOcrMerge.Read(text, confidence)

    check("a blank primary read needs verification", DualOcrMerge.needsVerification(read("", 0.99f)))
    check("a low-confidence primary read needs verification", DualOcrMerge.needsVerification(read("hello", 0.5f)))
    check("a confident primary read is trusted", !DualOcrMerge.needsVerification(read("hello", 0.9f)))

    val confidentPrimary = read("hello", 0.95f)
    check(
        "a confident primary read beats a weaker secondary read",
        DualOcrMerge.pick(confidentPrimary, read("hell0", 0.8f)) === confidentPrimary,
    )
    val lowPrimary = read("hell0", 0.6f)
    check(
        "a stronger secondary read replaces a weak primary read",
        DualOcrMerge.pick(lowPrimary, read("hello", 0.9f)) == read("hello", 0.9f),
    )
    val blankPrimary = read("", 0.0f)
    check(
        "a blank primary read accepts a non-blank secondary read",
        DualOcrMerge.pick(blankPrimary, read("hello", 0.6f)) == read("hello", 0.6f),
    )
    check(
        "a blank secondary read never replaces a non-blank primary read",
        DualOcrMerge.pick(read("hello", 0.4f), read("", 0.99f)) == read("hello", 0.4f),
    )

    println("ok: $passed dual-OCR merge cases")
}
