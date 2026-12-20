package eu.kanade.domain.ui.model

import dev.icerock.moko.resources.StringResource
import tachiyomi.i18n.MR
import tachiyomi.i18n.kmk.KMR

enum class NavBarStyle(val titleRes: StringResource) {
    DOCKED(KMR.strings.pref_navbar_style_docked),
    FLOATING(KMR.strings.pref_navbar_style_floating),
}

enum class NavLabelMode(val titleRes: StringResource) {
    ALWAYS(KMR.strings.pref_navbar_labels_always),
    SELECTED_ONLY(KMR.strings.pref_navbar_labels_selected),
    NEVER(KMR.strings.pref_navbar_labels_never),
}

enum class NavTabId(
    val storageKey: String,
    val titleRes: StringResource,
) {
    LIBRARY("library", MR.strings.label_library),
    UPDATES("updates", MR.strings.label_recent_updates),

    /** A bar entry, or a row in More when Discovery has its own entry. */
    HISTORY("history", MR.strings.label_recent_manga),

    /**
     * Tracker content discovery: its own bar entry, or a tab of the Sources page. It keeps the
     * old Browse slot, label and icon, which is why its storage key is still `browse`.
     */
    DISCOVERY("browse", MR.strings.browse),

    /** The tabbed catalogue page: sources, feed, extensions and migration. */
    SOURCES("sources", MR.strings.label_sources),
    MORE("more", MR.strings.label_more),
    ;

    companion object {
        val defaultOrder: List<NavTabId> = entries.toList()

        fun fromStorageKey(key: String): NavTabId? =
            entries.firstOrNull { it.storageKey == key.trim() }
    }
}

/**
 * How Discovery and History share the navigation bar.
 *
 * [CLASSIC] is the layout before Discovery got a page of its own: Discovery is a tab of the
 * Sources page and History has a bar entry. [SEPARATE] is the current one: Discovery has its
 * own entry and History is reached from More.
 */
enum class DiscoveryNavMode {
    CLASSIC,
    SEPARATE,
}
