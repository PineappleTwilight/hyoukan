package eu.kanade.domain.ui.model

/** Why a navigation tab's visibility switch is locked, if it is. */
enum class NavTabLock {
    NONE,

    /** Always in the bar in the current layout. */
    REQUIRED,

    /** Never in the bar; its screen is reached from More. */
    IN_MORE,

    /** Never in the bar; its screen is a tab of the Sources page. */
    IN_SOURCES,
}

/**
 * Pure policy for navigation bar tab ordering, visibility, and startup resolution.
 *
 * Kept free of UI and framework dependencies so callers in preferences, HomeScreen,
 * MoreScreen, and unit tests share one authoritative invariant set:
 * - Tab order always contains every [NavTabId] exactly once.
 * - The current [DiscoveryNavMode] decides which tabs are pinned visible or hidden.
 * - At least [MIN_VISIBLE_TABS] tabs remain visible so navigation can never become stranded.
 */
object NavTabPolicy {

    const val MIN_VISIBLE_TABS = 2

    /** Tabs the bar keeps in every layout. */
    private val ALWAYS_VISIBLE = setOf(NavTabId.MORE)

    /**
     * Tabs the layout always keeps in the bar. The classic layout also pins History (its entry
     * replaces Discovery's) and Sources (Discovery lives inside it, so it must stay reachable);
     * the separate layout pins only More.
     */
    fun forcedVisible(mode: DiscoveryNavMode): Set<NavTabId> =
        ALWAYS_VISIBLE + when (mode) {
            DiscoveryNavMode.CLASSIC -> setOf(NavTabId.HISTORY, NavTabId.SOURCES)
            DiscoveryNavMode.SEPARATE -> emptySet()
        }

    /**
     * Tabs the layout never shows in the bar. The classic layout folds Discovery into Sources;
     * the separate layout lists History in More.
     */
    fun forcedHidden(mode: DiscoveryNavMode): Set<NavTabId> = when (mode) {
        DiscoveryNavMode.CLASSIC -> setOf(NavTabId.DISCOVERY)
        DiscoveryNavMode.SEPARATE -> setOf(NavTabId.HISTORY)
    }

    /** The lock shown beside [tab] in the tabs editor, if any. */
    fun lockOf(tab: NavTabId, mode: DiscoveryNavMode): NavTabLock = when {
        tab in forcedVisible(mode) -> NavTabLock.REQUIRED
        tab in forcedHidden(mode) && tab == NavTabId.HISTORY -> NavTabLock.IN_MORE
        tab in forcedHidden(mode) -> NavTabLock.IN_SOURCES
        else -> NavTabLock.NONE
    }

    /**
     * Whether a hidden tab is still offered as a row in More. Discovery in the classic layout is
     * not: its page is a tab of the Sources page, so a More row would only duplicate the way there.
     */
    fun isListedInMore(tab: NavTabId, mode: DiscoveryNavMode): Boolean =
        lockOf(tab, mode) != NavTabLock.IN_SOURCES

    fun parseOrder(raw: String): List<NavTabId> {
        if (raw.isBlank()) return NavTabId.defaultOrder
        val seen = LinkedHashSet<NavTabId>(NavTabId.entries.size)
        raw.splitToSequence(',')
            .mapNotNull { NavTabId.fromStorageKey(it) }
            .forEach { seen.add(it) }
        NavTabId.defaultOrder.forEach { seen.add(it) }
        return seen.toList()
    }

    fun serializeOrder(order: List<NavTabId>): String =
        normalizeOrder(order).joinToString(",") { it.storageKey }

    fun normalizeOrder(order: List<NavTabId>): List<NavTabId> {
        val seen = LinkedHashSet<NavTabId>(NavTabId.entries.size)
        seen.addAll(order)
        NavTabId.defaultOrder.forEach { seen.add(it) }
        return seen.toList()
    }

    fun parseHidden(raw: String, mode: DiscoveryNavMode): Set<NavTabId> {
        // Still clamped when nothing is stored: the layout's own rules always apply.
        if (raw.isBlank()) return clampHiddenSet(emptySet(), mode)
        return clampHiddenSet(parseStoredHidden(raw), mode)
    }

    /**
     * The stored hidden set as written, before the layout's forced tabs are applied. Mutations
     * start from this so a switch between layouts never rewrites the user's own choices.
     */
    fun parseStoredHidden(raw: String): Set<NavTabId> =
        if (raw.isBlank()) {
            emptySet()
        } else {
            raw.splitToSequence(',')
                .mapNotNull { NavTabId.fromStorageKey(it) }
                .toSet()
        }

    fun serializeStoredHidden(hidden: Set<NavTabId>): String =
        NavTabId.defaultOrder
            .filter { it in hidden }
            .joinToString(",") { it.storageKey }

    fun visibleTabs(orderRaw: String, hiddenRaw: String, mode: DiscoveryNavMode): List<NavTabId> =
        visibleTabs(parseOrder(orderRaw), parseHidden(hiddenRaw, mode), mode)

    fun visibleTabs(order: List<NavTabId>, hidden: Set<NavTabId>, mode: DiscoveryNavMode): List<NavTabId> {
        val clampedHidden = clampHiddenSet(hidden, mode)
        return normalizeOrder(order).filterNot { it in clampedHidden }
    }

    fun canSetVisible(
        tab: NavTabId,
        visible: Boolean,
        currentHidden: Set<NavTabId>,
        mode: DiscoveryNavMode,
    ): Boolean {
        if (visible) return tab !in forcedHidden(mode)
        if (tab in forcedVisible(mode)) return false
        val after = clampHiddenSet(currentHidden, mode) + tab
        return (NavTabId.entries.size - after.size) >= MIN_VISIBLE_TABS
    }

    fun withVisibility(
        currentHidden: Set<NavTabId>,
        tab: NavTabId,
        visible: Boolean,
        mode: DiscoveryNavMode,
    ): Set<NavTabId> {
        val base = clampHiddenSet(currentHidden, mode)
        if (visible) return if (tab in forcedHidden(mode)) base else base - tab
        if (!canSetVisible(tab, visible = false, currentHidden = base, mode = mode)) return base
        return base + tab
    }

    fun moveTab(order: List<NavTabId>, fromIndex: Int, toIndex: Int): List<NavTabId> {
        val normalized = normalizeOrder(order).toMutableList()
        if (fromIndex !in normalized.indices || toIndex !in normalized.indices || fromIndex == toIndex) {
            return normalized
        }
        val moved = normalized.removeAt(fromIndex)
        normalized.add(toIndex, moved)
        return normalized
    }

    fun resolveStartTab(configured: NavTabId, visibleTabs: List<NavTabId>): NavTabId {
        if (configured in visibleTabs) return configured
        return visibleTabs.firstOrNull { it != NavTabId.MORE }
            ?: visibleTabs.firstOrNull()
            ?: NavTabId.LIBRARY
    }

    private fun clampHiddenSet(candidates: Set<NavTabId>, mode: DiscoveryNavMode): Set<NavTabId> {
        val forcedHidden = forcedHidden(mode)
        val forcedVisible = forcedVisible(mode)
        val maxHidden = (NavTabId.entries.size - MIN_VISIBLE_TABS).coerceAtLeast(0)
        val filtered = (candidates + forcedHidden) - forcedVisible
        if (filtered.size <= maxHidden) return filtered.toSet()
        // Drop excess hidden flags starting from the highest-priority default tabs so core
        // navigation (e.g., Library/Browse) recovers first. Forced tabs always stay.
        val kept = forcedHidden.toMutableSet()
        for (tab in NavTabId.defaultOrder.asReversed()) {
            if (tab in filtered && kept.size < maxHidden) {
                kept.add(tab)
            }
        }
        return kept
    }
}
