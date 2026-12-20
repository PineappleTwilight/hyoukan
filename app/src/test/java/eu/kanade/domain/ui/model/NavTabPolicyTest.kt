package eu.kanade.domain.ui.model

import eu.kanade.domain.ui.UiPreferences
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import tachiyomi.core.common.preference.InMemoryPreferenceStore

@Execution(ExecutionMode.CONCURRENT)
class NavTabPolicyTest {

    @Test
    fun `parseOrder keeps custom sequence, deduplicates, strips unknown, and appends missing tabs`() {
        val parsed = NavTabPolicy.parseOrder("more, unknown, browse, browse, library")
        parsed shouldBe listOf(
            NavTabId.MORE,
            NavTabId.DISCOVERY,
            NavTabId.LIBRARY,
            NavTabId.UPDATES,
            NavTabId.HISTORY,
            NavTabId.SOURCES,
        )
    }

    @Test
    fun `parseHidden ignores locked tabs and clamps to minimum visible tabs`() {
        val parsed = NavTabPolicy.parseHidden("more, library, updates, history, browse")
        val visible = NavTabPolicy.visibleTabs(NavTabId.defaultOrder, parsed)
        visible.contains(NavTabId.MORE) shouldBe true
        visible.size shouldBe NavTabPolicy.MIN_VISIBLE_TABS
    }

    @Test
    fun `canSetVisible refuses hiding More or dropping below minimum visible tabs`() {
        NavTabPolicy.canSetVisible(NavTabId.MORE, visible = false, currentHidden = emptySet()) shouldBe false

        val fourHidden = setOf(NavTabId.UPDATES, NavTabId.HISTORY, NavTabId.DISCOVERY, NavTabId.SOURCES)
        NavTabPolicy.canSetVisible(NavTabId.LIBRARY, visible = false, currentHidden = fourHidden) shouldBe false
        NavTabPolicy.canSetVisible(NavTabId.UPDATES, visible = true, currentHidden = fourHidden) shouldBe true
        // History lives in More now: it can never be pulled back into the bar.
        NavTabPolicy.canSetVisible(NavTabId.HISTORY, visible = true, currentHidden = emptySet()) shouldBe false
    }

    @Test
    fun `resolveStartTab falls back when configured tab is hidden`() {
        val visible = listOf(NavTabId.DISCOVERY, NavTabId.MORE)
        NavTabPolicy.resolveStartTab(NavTabId.LIBRARY, visible) shouldBe NavTabId.DISCOVERY
        NavTabPolicy.resolveStartTab(NavTabId.MORE, visible) shouldBe NavTabId.MORE
    }

    @Test
    fun `UiPreferences migrates legacy toggles once and keeps show flags in sync`() {
        val store = InMemoryPreferenceStore()
        val prefs = UiPreferences(store)
        prefs.showNavUpdates().set(false)
        prefs.showNavHistory().set(false)
        prefs.bottomBarLabels().set(false)

        prefs.ensureNavBarMigrated()

        prefs.getHiddenNavTabs() shouldBe setOf(NavTabId.UPDATES, NavTabId.HISTORY)
        prefs.navBarLabelMode().get() shouldBe NavLabelMode.SELECTED_ONLY

        prefs.setNavTabVisible(NavTabId.UPDATES, true) shouldBe true
        prefs.showNavUpdates().get() shouldBe true

        prefs.setNavTabVisible(NavTabId.MORE, false) shouldBe false
        prefs.getVisibleNavTabs().contains(NavTabId.MORE) shouldBe true

        val reordered = listOf(
            NavTabId.DISCOVERY,
            NavTabId.SOURCES,
            NavTabId.LIBRARY,
            NavTabId.MORE,
            NavTabId.UPDATES,
            NavTabId.HISTORY,
        )
        prefs.setNavTabOrder(reordered)
        prefs.getOrderedNavTabs() shouldBe reordered

        prefs.resetNavTabsCustomization()
        prefs.getOrderedNavTabs() shouldBe NavTabId.defaultOrder
        // History is locked hidden, so it is in the hidden set even after a reset.
        prefs.getHiddenNavTabs() shouldBe setOf(NavTabId.HISTORY)
        prefs.navBarStartTab().get() shouldBe NavTabId.LIBRARY
    }
}
