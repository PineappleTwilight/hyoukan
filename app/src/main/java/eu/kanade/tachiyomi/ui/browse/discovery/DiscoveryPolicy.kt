package eu.kanade.tachiyomi.ui.browse.discovery

/**
 * The rules of the Discovery tab that have no Android dependency, so they can be asserted offline
 * (`DiscoveryPolicyHarness`).
 */
object DiscoveryPolicy {

    /**
     * The trackers to offer: logged in, discovery-capable and with at least one section, in the
     * manager's order.
     */
    fun <T> offeredTrackers(all: List<T>, isLoggedIn: (T) -> Boolean, sectionCount: (T) -> Int): List<T> =
        all.filter { isLoggedIn(it) && sectionCount(it) > 0 }

    /**
     * The tracker to show after the offered list changed: the current one when it is still
     * offered, else the first. Null when nothing is offered.
     */
    fun <T> selectedAfterChange(offered: List<T>, currentId: Long?, idOf: (T) -> Long): T? =
        offered.firstOrNull { idOf(it) == currentId } ?: offered.firstOrNull()

    /**
     * Whether Add to library can search at all: at least one pinned source is also enabled.
     */
    fun canSearchPinned(pinnedSourceIds: Set<String>, enabledSourceIds: Set<String>): Boolean =
        pinnedSourceIds.any { it in enabledSourceIds }

    /**
     * Whether an answer still belongs to the current selection. Requests are tagged with the token
     * of the selection they were started for, and only the latest token's answers are applied.
     */
    fun isCurrent(token: Long, current: Long): Boolean = token == current
}
