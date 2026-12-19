import eu.kanade.tachiyomi.ui.reader.viewer.webgpu.continuousMayPreloadBehind
import eu.kanade.tachiyomi.ui.reader.viewer.webgpu.mayRetireDepartedChapters
import eu.kanade.tachiyomi.ui.reader.viewer.webgpu.retiresAfterChapterChange

private var failures = 0

private fun check(label: String, condition: Boolean) {
    if (condition) {
        println("ok: $label")
    } else {
        failures++
        println("FAIL: $label")
    }
}

private fun mayPreloadBehind(
    candidateChapterId: Long?,
    candidateIndex: Int?,
    anchorChapterId: Long? = 7L,
) = continuousMayPreloadBehind(candidateChapterId, candidateIndex, anchorChapterId)

private fun retires(
    pageChapterId: Long?,
    currentChapterId: Long? = 7L,
    nextChapterId: Long? = 8L,
    onScreen: Boolean = false,
    current: Boolean = false,
    pinned: Boolean = false,
    inFlight: Boolean = false,
) = retiresAfterChapterChange(
    pageChapterId = pageChapterId,
    currentChapterId = currentChapterId,
    nextChapterId = nextChapterId,
    isOnScreen = onScreen,
    isCurrent = current,
    isPinned = pinned,
    isInFlight = inFlight,
)

fun main() {
    // The behind-preload window stops at the chapter's first page.
    check("an earlier page of the anchor's chapter may preload", mayPreloadBehind(7L, 2))
    check("the chapter's first page stops the behind window", !mayPreloadBehind(7L, 0))
    check("the previous chapter is never preloaded behind", !mayPreloadBehind(6L, 4))
    check("a transition page does not extend the behind window", !mayPreloadBehind(7L, null))
    check(
        "untagged chapters still stop at index zero",
        !mayPreloadBehind(null, 0, anchorChapterId = null),
    )
    check(
        "untagged chapters preload within themselves",
        mayPreloadBehind(null, 3, anchorChapterId = null),
    )

    // Residency: current and next stay, everything else goes once unprotected.
    check("the current chapter stays", !retires(7L))
    check("the next chapter stays", !retires(8L))
    check("a chapter left behind retires", retires(6L))
    check("a chapter two behind retires", retires(5L))
    check("an unrelated chapter retires", retires(99L))
    check("an on-screen page of the old chapter stays", !retires(6L, onScreen = true))
    check("the current page stays", !retires(6L, current = true))
    check("a pinned page-turn image stays", !retires(6L, pinned = true))
    check("an in-flight page stays", !retires(6L, inFlight = true))
    check("the last chapter keeps no next slot", retires(6L, nextChapterId = null))
    check("an unknown page chapter is kept", !retires(null))
    check("an unknown current chapter disables retirement", !retires(6L, currentChapterId = null))

    // Direction: scrolling back is reading the chapter behind, so nothing retires under it.
    check("forward travel may retire", mayRetireDepartedChapters(1))
    check("idle travel may retire", mayRetireDepartedChapters(0))
    check("backward travel keeps the chapter behind", !mayRetireDepartedChapters(-1))

    if (failures > 0) {
        println("FAILURES: $failures")
        kotlin.system.exitProcess(1)
    }
    println("ALL PASS")
}
