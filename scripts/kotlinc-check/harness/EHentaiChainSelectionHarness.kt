import exh.eh.acceptedMangaId

private var failures = 0

private fun check(label: String, actual: Any?, expected: Any?) {
    val ok = actual == expected
    if (!ok) failures++
    println("${if (ok) "ok:" else "FAIL:"} $label (expected=$expected actual=$actual)")
}

fun main() {
    // The oldest entry wins, regardless of the order the chains were discovered in.
    check("oldest chain wins", acceptedMangaId(listOf(7L, 3L, 5L), currentMangaId = 9L), 3L)
    check("single chain", acceptedMangaId(listOf(4L), currentMangaId = 9L), 4L)

    // None of the urls is shared with another entry: the caller's own manga is the only
    // candidate. This is the case that used to throw NoSuchElementException from minBy.
    check("empty chain list falls back to the current entry", acceptedMangaId(emptyList(), 9L), 9L)

    // The entry no longer exists: there is nothing to accept.
    check("nothing to accept when the entry is gone too", acceptedMangaId(emptyList(), null), null)

    if (failures == 0) {
        println("ALL PASS")
    } else {
        println("$failures FAILURES")
        kotlin.system.exitProcess(1)
    }
}
