package eu.kanade.tachiyomi

import eu.kanade.tachiyomi.source.model.SManga
import mihon.app.di.globalAppGraph
import mihon.domain.manga.model.toSManga
import mihon.feature.featureflags.allowedNow
import tachiyomi.core.common.util.system.ImageUtil

/**
 * Used by extensions.
 */
@Suppress("UNUSED")
object AppInfo {
    /**
     * Version code of the host application. May be useful for sharing as User-Agent information.
     * Note that this value differs between forks so logic should not rely on it.
     *
     * @since extension-lib 1.3
     */
    fun getVersionCode(): Int = BuildConfig.VERSION_CODE

    /**
     * Version name of the host application. May be useful for sharing as User-Agent information.
     * Note that this value differs between forks so logic should not rely on it.
     *
     * @since extension-lib 1.3
     */
    fun getVersionName(): String = BuildConfig.VERSION_NAME

    /**
     * A list of supported image MIME types by the reader.
     * e.g. ["image/jpeg", "image/png", ...]
     *
     * @since extension-lib 1.5
     */
    fun getSupportedImageMimeTypes(): List<String> = ImageUtil.ImageType.entries.map { it.mime }

    /**
     * Highest [SManga.ContentRating] the user allows in the app.
     *
     * @since tachiyomix 1.7
     */
    fun getMaxContentRating(): SManga.ContentRating =
        globalAppGraph.sourcePreferences.maxContentRating().get().allowedNow().toSManga()
}
