import eu.kanade.tachiyomi.ui.browse.discovery.DiscoveryPolicy

// The Discovery tab's Android-free rules, linked from the real source (see run-harness.sh).

private data class Tracker(val id: Long, val loggedIn: Boolean, val sections: Int)

private var failures = 0

private fun check(name: String, actual: Any?, expected: Any?) {
    if (actual == expected) {
        println("ok: $name")
    } else {
        println("FAIL: $name (expected=$expected actual=$actual)")
        failures++
    }
}

fun main() {
    val trackers = listOf(
        Tracker(1, loggedIn = true, sections = 2),
        Tracker(2, loggedIn = true, sections = 0),
        Tracker(3, loggedIn = false, sections = 3),
        Tracker(4, loggedIn = true, sections = 1),
    )

    check(
        "only logged-in trackers with a section are offered, in order",
        DiscoveryPolicy.offeredTrackers(trackers, { it.loggedIn }, { it.sections }).map { it.id },
        listOf(1L, 4L),
    )

    val offered = DiscoveryPolicy.offeredTrackers(trackers, { it.loggedIn }, { it.sections })
    check(
        "the current tracker is kept while still offered",
        DiscoveryPolicy.selectedAfterChange(offered, 4L, Tracker::id)?.id,
        4L,
    )
    check(
        "a logged-out current tracker falls back to the first",
        DiscoveryPolicy.selectedAfterChange(offered, 3L, Tracker::id)?.id,
        1L,
    )
    check(
        "nothing offered selects nothing",
        DiscoveryPolicy.selectedAfterChange(emptyList<Tracker>(), 1L, Tracker::id),
        null,
    )

    check(
        "a pinned and enabled source allows the search",
        DiscoveryPolicy.canSearchPinned(setOf("10", "20"), setOf("20", "30")),
        true,
    )
    check(
        "pinned but disabled sources do not",
        DiscoveryPolicy.canSearchPinned(setOf("10"), setOf("20")),
        false,
    )
    check(
        "no pins do not",
        DiscoveryPolicy.canSearchPinned(emptySet(), setOf("20")),
        false,
    )

    check("the latest token is current", DiscoveryPolicy.isCurrent(7L, 7L), true)
    check("an older token is not", DiscoveryPolicy.isCurrent(6L, 7L), false)

    check("an id tracked in the library is marked", DiscoveryPolicy.isInLibrary(42L, setOf(42L)), true)
    check("an untracked id is not", DiscoveryPolicy.isInLibrary(42L, setOf(7L)), false)
    check("nothing tracked marks nothing", DiscoveryPolicy.isInLibrary(42L, emptySet()), false)
    check("an unset remote id is never marked", DiscoveryPolicy.isInLibrary(0L, setOf(0L)), false)

    // A small option tree: a -> (a1 -> (a1x, a1y), a2), b.
    val tree = mapOf(
        null to listOf("a", "b"),
        "a" to listOf("a1", "a2"),
        "a1" to listOf("a1x", "a1y"),
    )
    val hasChildren = { value: String -> value in tree }
    val childrenOf = { value: String -> tree[value].orEmpty() }
    fun rows(expanded: Set<String>, selected: Set<String> = emptySet()) =
        DiscoveryPolicy.optionRows(listOf("a", "b"), hasChildren, childrenOf, expanded, selected)

    check(
        "a collapsed tree shows drawers and top-level chips",
        rows(emptySet()),
        listOf(
            DiscoveryPolicy.OptionRow.Drawer("a", 0, expanded = false, selectedCount = 0),
            DiscoveryPolicy.OptionRow.Chips(listOf("b"), 0),
        ),
    )
    check(
        "an open drawer lists its children at the next depth",
        rows(setOf("a")),
        listOf(
            DiscoveryPolicy.OptionRow.Drawer("a", 0, expanded = true, selectedCount = 0),
            DiscoveryPolicy.OptionRow.Drawer("a1", 1, expanded = false, selectedCount = 0),
            DiscoveryPolicy.OptionRow.Chips(listOf("a2"), 1),
            DiscoveryPolicy.OptionRow.Chips(listOf("b"), 0),
        ),
    )
    check(
        "a drawer counts every selected descendant",
        rows(setOf("a"), selected = setOf("a1x", "a2")).first(),
        DiscoveryPolicy.OptionRow.Drawer("a", 0, expanded = true, selectedCount = 2),
    )

    if (failures > 0) {
        println("FAIL: DiscoveryPolicyHarness ($failures failed)")
        kotlin.system.exitProcess(1)
    }
    println("PASS: DiscoveryPolicyHarness")
}
