import eu.kanade.domain.ui.model.DiscoveryNavMode
import eu.kanade.domain.ui.model.NavTabId
import eu.kanade.domain.ui.model.NavTabLock
import eu.kanade.domain.ui.model.NavTabPolicy

// The navigation bar's ordering, visibility and startup policy, linked from the real source
// with only the generated string resources stubbed (see run-harness.sh).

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
    val classic = DiscoveryNavMode.CLASSIC
    val separate = DiscoveryNavMode.SEPARATE

    check(
        "a stored order keeps its sequence, drops unknown keys and appends missing tabs",
        NavTabPolicy.parseOrder("more, unknown, browse, library").map { it.storageKey },
        listOf("more", "browse", "library", "updates", "history", "sources"),
    )
    check(
        "the Discovery entry keeps the old browse key",
        NavTabId.fromStorageKey("browse"),
        NavTabId.DISCOVERY,
    )
    check(
        "Sources has its own key",
        NavTabId.fromStorageKey("sources"),
        NavTabId.SOURCES,
    )

    // The layout toggle swaps the two entries: Discovery has its own tab, or History does
    // while Discovery lives inside the Sources page.
    check(
        "the separate layout's default bar has Discovery and no History",
        NavTabPolicy.visibleTabs(NavTabId.defaultOrder, emptySet(), separate).map { it.storageKey },
        listOf("library", "updates", "browse", "sources", "more"),
    )
    check(
        "the classic layout's default bar has History and no Discovery",
        NavTabPolicy.visibleTabs(NavTabId.defaultOrder, emptySet(), classic).map { it.storageKey },
        listOf("library", "updates", "history", "sources", "more"),
    )
    check(
        "an unset hidden preference still hides History in the separate layout",
        NavTabPolicy.parseHidden("", separate),
        setOf(NavTabId.HISTORY),
    )
    check(
        "a stored request to show History is ignored in the separate layout",
        NavTabPolicy.parseHidden("", separate).contains(NavTabId.HISTORY),
        true,
    )
    check(
        "a stored request to hide History is ignored in the classic layout",
        NavTabPolicy.parseHidden("history", classic),
        setOf(NavTabId.DISCOVERY),
    )
    check(
        "Discovery is hidden whatever is stored in the classic layout",
        NavTabPolicy.parseHidden("", classic),
        setOf(NavTabId.DISCOVERY),
    )
    check(
        "the classic layout keeps Sources visible even when it is stored hidden",
        NavTabPolicy.visibleTabs(NavTabId.defaultOrder, setOf(NavTabId.SOURCES), classic).contains(NavTabId.SOURCES),
        true,
    )
    // A layout switch applies its rules on read; it must not rewrite the stored choices, or
    // Discovery would stay hidden after switching the separate entry back on.
    check(
        "the stored set keeps a choice the classic layout ignores",
        NavTabPolicy.parseStoredHidden("sources"),
        setOf(NavTabId.SOURCES),
    )
    check(
        "the classic layout ignores that choice without losing it",
        NavTabPolicy.parseHidden("sources", classic),
        setOf(NavTabId.DISCOVERY),
    )
    check(
        "serializing the stored set writes it back unchanged",
        NavTabPolicy.serializeStoredHidden(NavTabId.defaultOrder.reversed().toSet()),
        NavTabId.defaultOrder.joinToString(",") { it.storageKey },
    )
    check(
        "History cannot be toggled visible in the separate layout",
        NavTabPolicy.canSetVisible(NavTabId.HISTORY, visible = true, currentHidden = emptySet(), mode = separate),
        false,
    )
    check(
        "Discovery cannot be toggled visible in the classic layout",
        NavTabPolicy.canSetVisible(NavTabId.DISCOVERY, visible = true, currentHidden = emptySet(), mode = classic),
        false,
    )
    check(
        "unhiding History leaves the separate layout alone",
        NavTabPolicy.withVisibility(emptySet(), NavTabId.HISTORY, visible = true, mode = separate),
        setOf(NavTabId.HISTORY),
    )
    check(
        "More can never be hidden",
        NavTabPolicy.canSetVisible(NavTabId.MORE, visible = false, currentHidden = emptySet(), mode = separate),
        false,
    )

    // What the tabs editor says about each entry.
    check("History is a More row in the separate layout", NavTabPolicy.lockOf(NavTabId.HISTORY, separate), NavTabLock.IN_MORE)
    check("History is required in the classic layout", NavTabPolicy.lockOf(NavTabId.HISTORY, classic), NavTabLock.REQUIRED)
    check("Discovery is inside Sources in the classic layout", NavTabPolicy.lockOf(NavTabId.DISCOVERY, classic), NavTabLock.IN_SOURCES)
    check("Discovery is free in the separate layout", NavTabPolicy.lockOf(NavTabId.DISCOVERY, separate), NavTabLock.NONE)
    check("More is required in both layouts", NavTabPolicy.lockOf(NavTabId.MORE, classic), NavTabLock.REQUIRED)
    check(
        "Discovery is not offered in More in the classic layout",
        NavTabPolicy.isListedInMore(NavTabId.DISCOVERY, classic),
        false,
    )
    check(
        "History is offered in More in the separate layout",
        NavTabPolicy.isListedInMore(NavTabId.HISTORY, separate),
        true,
    )

    val threeHidden = setOf(NavTabId.UPDATES, NavTabId.DISCOVERY, NavTabId.SOURCES)
    check(
        "three hidden plus History still leaves two visible",
        NavTabPolicy.visibleTabs(NavTabId.defaultOrder, threeHidden, separate).map { it.storageKey },
        listOf("library", "more"),
    )
    check(
        "hiding one more would drop below the minimum",
        NavTabPolicy.canSetVisible(NavTabId.LIBRARY, visible = false, currentHidden = threeHidden, mode = separate),
        false,
    )
    check(
        "a hidden tab can be shown again",
        NavTabPolicy.canSetVisible(NavTabId.UPDATES, visible = true, currentHidden = threeHidden, mode = separate),
        true,
    )
    check(
        "excess hidden flags are clamped, History stays hidden",
        NavTabPolicy.visibleTabs(
            NavTabId.defaultOrder,
            setOf(NavTabId.LIBRARY, NavTabId.UPDATES, NavTabId.DISCOVERY, NavTabId.SOURCES, NavTabId.HISTORY),
            separate,
        ).map { it.storageKey },
        listOf("library", "more"),
    )

    val visible = listOf(NavTabId.DISCOVERY, NavTabId.MORE)
    check(
        "a hidden startup tab falls back to the first visible one",
        NavTabPolicy.resolveStartTab(NavTabId.LIBRARY, visible),
        NavTabId.DISCOVERY,
    )
    check(
        "a visible startup tab is kept",
        NavTabPolicy.resolveStartTab(NavTabId.MORE, visible),
        NavTabId.MORE,
    )
    check(
        "no visible tabs fall back to Library",
        NavTabPolicy.resolveStartTab(NavTabId.MORE, emptyList()),
        NavTabId.LIBRARY,
    )

    if (failures > 0) {
        println("FAIL: NavTabPolicyHarness ($failures failed)")
        kotlin.system.exitProcess(1)
    }
    println("PASS: NavTabPolicyHarness")
}
