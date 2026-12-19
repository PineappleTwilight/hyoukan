// KMK -->
package eu.kanade.tachiyomi.ui.reader.viewer.webgpu

/**
 * Whether the continuous viewer may step one more page behind [anchorChapterId] while preloading.
 *
 * A behind-preload exists to make a short scroll back instant inside the chapter being read.
 * Across a chapter boundary it does the opposite: it re-creates, downloads and decodes the chapter
 * the reader just finished, keeps it in the page cache, and competes with the pages ahead for the
 * decode workers. Those pages only matter if the reader scrolls back, and the render walk asks for
 * them then, so the preload window stops at the chapter's first page.
 *
 * [candidateIndex] is null for chrome pages (a chapter transition), which never extend the behind
 * window either.
 */
internal fun continuousMayPreloadBehind(
    candidateChapterId: Long?,
    candidateIndex: Int?,
    anchorChapterId: Long?,
): Boolean {
    if (candidateIndex == null) return false
    if (candidateChapterId != anchorChapterId) return false
    return candidateIndex > 0
}

/**
 * Whether the reader may retire chapters it has left, given the last travel direction
 * (+1 forward, -1 back). Travelling back is reading the chapter behind, so it is kept until the
 * travel turns forward again.
 */
internal fun mayRetireDepartedChapters(scrollDirection: Int): Boolean = scrollDirection >= 0

/**
 * Whether a cached page belongs to a chapter the continuous reader has left and may be unloaded.
 *
 * The viewer keeps the chapter being read and the one ahead (the render walk preloads into it for a
 * seamless entry). Anything else is only kept while ordinary residency still protects it: on
 * screen, current, pinned by a running page turn, or in flight. Once such a page is off screen it
 * serves no purpose - it holds decoded pixels and GPU textures for content the reader can only
 * reach by scrolling back, and scrolling back asks for it again through the ordinary page walk.
 */
internal fun retiresAfterChapterChange(
    pageChapterId: Long?,
    currentChapterId: Long?,
    nextChapterId: Long?,
    isOnScreen: Boolean,
    isCurrent: Boolean,
    isPinned: Boolean,
    isInFlight: Boolean,
): Boolean {
    if (currentChapterId == null || pageChapterId == null) return false
    if (pageChapterId == currentChapterId || pageChapterId == nextChapterId) return false
    return !isOnScreen && !isCurrent && !isPinned && !isInFlight
}
// KMK <--
