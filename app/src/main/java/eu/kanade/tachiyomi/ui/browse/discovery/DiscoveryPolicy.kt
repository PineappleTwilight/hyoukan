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

    /**
     * Whether a browsed entry is already a tracked library entry of the open tracker.
     * [trackedRemoteIds] holds that tracker's remote ids read from the library's track rows, so
     * membership is the whole rule; an unset (0) remote id is never an entry.
     */
    fun isInLibrary(remoteId: Long, trackedRemoteIds: Set<Long>): Boolean =
        remoteId != 0L && remoteId in trackedRemoteIds

    /** One row of the filter sheet's option tree. */
    sealed interface OptionRow {
        val depth: Int

        /** An option with nested options; its children follow it when [expanded]. */
        data class Drawer(
            val value: String,
            override val depth: Int,
            val expanded: Boolean,
            /** How many of this drawer's descendants are selected. */
            val selectedCount: Int,
        ) : OptionRow

        /** Consecutive leaf options of one parent, shown as chips side by side. */
        data class Chips(val values: List<String>, override val depth: Int) : OptionRow
    }

    /**
     * Flattens an option tree into the filter sheet's rows: a [OptionRow.Drawer] for every value
     * with children (its children follow, recursively, when expanded), and the leaves grouped
     * into [OptionRow.Chips] per parent. [hasChildren] and [childrenOf] describe the tree and
     * [selected] is what counts towards a drawer's badge.
     */
    fun optionRows(
        roots: List<String>,
        hasChildren: (String) -> Boolean,
        childrenOf: (String) -> List<String>,
        expanded: Set<String>,
        selected: Set<String>,
    ): List<OptionRow> {
        val rows = mutableListOf<OptionRow>()

        fun selectedUnder(value: String): Int {
            var count = 0
            val pending = ArrayDeque(childrenOf(value))
            while (pending.isNotEmpty()) {
                val child = pending.removeFirst()
                if (child in selected) count++
                pending.addAll(childrenOf(child))
            }
            return count
        }

        fun addLevel(values: List<String>, depth: Int) {
            var chips = mutableListOf<String>()
            fun flushChips() {
                if (chips.isNotEmpty()) {
                    rows += OptionRow.Chips(chips, depth)
                    chips = mutableListOf()
                }
            }
            values.forEach { value ->
                if (hasChildren(value)) {
                    flushChips()
                    val isExpanded = value in expanded
                    rows += OptionRow.Drawer(value, depth, isExpanded, selectedUnder(value))
                    if (isExpanded) addLevel(childrenOf(value), depth + 1)
                } else {
                    chips += value
                }
            }
            flushChips()
        }

        addLevel(roots, 0)
        return rows
    }
}
