package eu.kanade.tachiyomi.data.personalization

import androidx.annotation.DrawableRes
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.R
import tachiyomi.i18n.kmk.KMR

/** Resource-only launcher icon definition, kept separate from Android's [android.content.ComponentName]. */
internal data class AppIconDefinition(
    val id: String,
    val componentSuffix: String,
    val mipmapName: String,
    @DrawableRes val preview: Int,
    /** ARGB seed for the optional app theme that follows the launcher icon. */
    val themeSeed: Int,
    val labelRes: StringResource,
    val defaultEnabled: Boolean = false,
)

internal val appIconDefinitions = listOf(
    AppIconDefinition(
        id = AppIconManager.DEFAULT_ICON_ID,
        componentSuffix = "MainActivityDefault",
        mipmapName = "ic_launcher",
        preview = R.mipmap.ic_launcher,
        themeSeed = 0xFF72DDF7.toInt(),
        labelRes = KMR.strings.pref_app_icon_default,
        defaultEnabled = true,
    ),
    AppIconDefinition(
        id = "midnight",
        componentSuffix = "MainActivityMidnight",
        mipmapName = "ic_launcher_midnight",
        preview = R.mipmap.ic_launcher_midnight,
        themeSeed = 0xFF8193C0.toInt(),
        labelRes = KMR.strings.pref_app_icon_midnight,
    ),
    AppIconDefinition(
        id = "sakura",
        componentSuffix = "MainActivitySakura",
        mipmapName = "ic_launcher_sakura",
        preview = R.mipmap.ic_launcher_sakura,
        themeSeed = 0xFFE86A92.toInt(),
        labelRes = KMR.strings.pref_app_icon_sakura,
    ),
    AppIconDefinition(
        id = "ocean",
        componentSuffix = "MainActivityOcean",
        mipmapName = "ic_launcher_ocean",
        preview = R.mipmap.ic_launcher_ocean,
        themeSeed = 0xFF4FB6CB.toInt(),
        labelRes = KMR.strings.pref_app_icon_ocean,
    ),
    AppIconDefinition(
        id = "ember",
        componentSuffix = "MainActivityEmber",
        mipmapName = "ic_launcher_ember",
        preview = R.mipmap.ic_launcher_ember,
        themeSeed = 0xFFFF8A3D.toInt(),
        labelRes = KMR.strings.pref_app_icon_ember,
    ),
    AppIconDefinition(
        id = "paper",
        componentSuffix = "MainActivityPaper",
        mipmapName = "ic_launcher_paper",
        preview = R.mipmap.ic_launcher_paper,
        themeSeed = 0xFF9C9788.toInt(),
        labelRes = KMR.strings.pref_app_icon_paper,
    ),
    AppIconDefinition(
        id = "paper_blue",
        componentSuffix = "MainActivityPaperBlue",
        mipmapName = "ic_launcher_paper_blue",
        preview = R.mipmap.ic_launcher_paper_blue,
        themeSeed = 0xFF16748E.toInt(),
        labelRes = KMR.strings.pref_app_icon_paper_blue,
    ),
    AppIconDefinition(
        id = "nebula",
        componentSuffix = "MainActivityNebula",
        mipmapName = "ic_launcher_nebula",
        preview = R.mipmap.ic_launcher_nebula,
        themeSeed = 0xFFB7A4F2.toInt(),
        labelRes = KMR.strings.pref_app_icon_nebula,
    ),
    AppIconDefinition(
        id = "matcha",
        componentSuffix = "MainActivityMatcha",
        mipmapName = "ic_launcher_matcha",
        preview = R.mipmap.ic_launcher_matcha,
        themeSeed = 0xFF8FBF7F.toInt(),
        labelRes = KMR.strings.pref_app_icon_matcha,
    ),
    AppIconDefinition(
        id = "sunset",
        componentSuffix = "MainActivitySunset",
        mipmapName = "ic_launcher_sunset",
        preview = R.mipmap.ic_launcher_sunset,
        themeSeed = 0xFFF2795B.toInt(),
        labelRes = KMR.strings.pref_app_icon_sunset,
    ),
    AppIconDefinition(
        id = "legacy_houri",
        componentSuffix = "MainActivityLegacy",
        mipmapName = "ic_launcher_legacy",
        preview = R.mipmap.ic_launcher_legacy,
        themeSeed = 0xFFF6B93B.toInt(),
        labelRes = KMR.strings.pref_app_icon_legacy,
    ),
)

/**
 * ARGB seed for the optional app theme that follows the launcher icon.
 *
 * Unknown ids are the custom-shortcut artwork, which never replaces the installed alias: the
 * theme then keeps the default icon's colours instead of falling back to black.
 */
internal fun appIconThemeSeed(iconId: String): Int =
    appIconDefinitions.firstOrNull { it.id == iconId }?.themeSeed ?: appIconDefinitions.first().themeSeed
