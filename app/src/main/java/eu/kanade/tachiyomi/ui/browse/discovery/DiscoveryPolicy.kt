package eu.kanade.tachiyomi.ui.browse.discovery

import eu.kanade.tachiyomi.data.track.DiscoveryFilterSelection

/**
 * The rules of the Discovery tab that have no Android dependency, so they can be asserted offline
 * (`DiscoveryPolicyHarness`).
 */
object DiscoveryPolicy {

    /** One filter option's state: not chosen, included, or excluded. */
    enum class FilterState { OFF, INCLUDE, EXCLUDE }

    /**
     * The ordering Discovery opens with: the section the tracker marked as its default, else the
     * first one. Null when the tracker has no sections.
     */
    fun <T> defaultSection(sections: List<T>, isDefault: (T) -> Boolean): T? =
        sections.firstOrNull(isDefault) ?: sections.firstOrNull()

    /** The state of [value] in [selection]. */
    fun stateOf(selection: DiscoveryFilterSelection?, value: String): FilterState = when {
        selection == null -> FilterState.OFF
        value in selection.included -> FilterState.INCLUDE
        value in selection.excluded -> FilterState.EXCLUDE
        else -> FilterState.OFF
    }

    /**
     * The selection after tapping one option's checkbox: off -> include -> exclude -> off.
     *
     * In a pick-one filter ([multiple] false) either state holds a single value, so switching to
     * include or exclude clears the other list. In a multi-value filter the lists are independent
     * and a value simply moves between them.
     */
    fun cycleFilter(
        selection: DiscoveryFilterSelection?,
        value: String,
        multiple: Boolean,
    ): DiscoveryFilterSelection {
        val current = selection ?: DiscoveryFilterSelection()
        return when (stateOf(current, value)) {
            FilterState.OFF -> DiscoveryFilterSelection(
                included = if (multiple) current.included + value else listOf(value),
                excluded = if (multiple) current.excluded else emptyList(),
            )
            FilterState.INCLUDE -> DiscoveryFilterSelection(
                included = current.included - value,
                excluded = if (multiple) current.excluded + value else listOf(value),
            )
            FilterState.EXCLUDE -> current.copy(excluded = current.excluded - value)
        }
    }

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
     * The chosen values of [selection] that [labels] cannot name, in selection order and without
     * duplicates. A restored preset brings values whose option list was never loaded (a nested
     * tag under its category), so these are the ones worth resolving by id.
     */
    fun unnamedValues(selection: DiscoveryFilterSelection?, labels: Map<String, String>): List<String> =
        selection?.let { (it.included + it.excluded).distinct().filterNot(labels::containsKey) }.orEmpty()

    /**
     * Whether a browsed entry is already a tracked library entry of the open tracker.
     * [trackedRemoteIds] holds that tracker's remote ids read from the library's track rows, so
     * membership is the whole rule; an unset (0) remote id is never an entry.
     */
    fun isInLibrary(remoteId: Long, trackedRemoteIds: Set<Long>): Boolean =
        remoteId != 0L && remoteId in trackedRemoteIds

    /**
     * Whether a browsed entry is drawn: everything unless the in-library filter is on, in which
     * case the entries the open tracker already has in the library are hidden. It filters what is
     * shown, not what is loaded, so toggling it never costs a request; the default shows all.
     */
    fun isShown(remoteId: Long, trackedRemoteIds: Set<Long>, hideInLibrary: Boolean): Boolean =
        !hideInLibrary || !isInLibrary(remoteId, trackedRemoteIds)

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
