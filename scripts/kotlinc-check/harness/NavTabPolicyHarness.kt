import eu.kanade.domain.ui.model.NavTabId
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

    // History lives in More: no stored preference can pull it back into the bar.
    check(
        "an unset hidden preference still hides History",
        NavTabPolicy.parseHidden(""),
        setOf(NavTabId.HISTORY),
    )
    check(
        "the default bar has no History",
        NavTabPolicy.visibleTabs(NavTabId.defaultOrder, emptySet()).map { it.storageKey },
        listOf("library", "updates", "browse", "sources", "more"),
    )
    check(
        "a stored request to show History is ignored",
        NavTabPolicy.visibleTabs(NavTabId.defaultOrder, emptySet()).contains(NavTabId.HISTORY),
        false,
    )
    check(
        "History cannot be toggled visible",
        NavTabPolicy.canSetVisible(NavTabId.HISTORY, visible = true, currentHidden = emptySet()),
        false,
    )
    check(
        "unhiding History leaves the hidden set alone",
        NavTabPolicy.withVisibility(emptySet(), NavTabId.HISTORY, visible = true),
        setOf(NavTabId.HISTORY),
    )
    check(
        "More can never be hidden",
        NavTabPolicy.canSetVisible(NavTabId.MORE, visible = false, currentHidden = emptySet()),
        false,
    )

    val threeHidden = setOf(NavTabId.UPDATES, NavTabId.DISCOVERY, NavTabId.SOURCES)
    check(
        "three hidden plus History still leaves two visible",
        NavTabPolicy.visibleTabs(NavTabId.defaultOrder, threeHidden).map { it.storageKey },
        listOf("library", "more"),
    )
    check(
        "hiding one more would drop below the minimum",
        NavTabPolicy.canSetVisible(NavTabId.LIBRARY, visible = false, currentHidden = threeHidden),
        false,
    )
    check(
        "a hidden tab can be shown again",
        NavTabPolicy.canSetVisible(NavTabId.UPDATES, visible = true, currentHidden = threeHidden),
        true,
    )
    check(
        "excess hidden flags are clamped, History stays hidden",
        NavTabPolicy.visibleTabs(
            NavTabId.defaultOrder,
            setOf(NavTabId.LIBRARY, NavTabId.UPDATES, NavTabId.DISCOVERY, NavTabId.SOURCES, NavTabId.HISTORY),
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
