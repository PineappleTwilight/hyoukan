package tachiyomi.domain.chapter.model

import kotlinx.serialization.Serializable

@Serializable
data class ChapterThumbnail(val url: String, val aspectRatio: Double = 1.0) {

    companion object {
        /** Clamps the aspect ratio as tachiyomix documents. */
        fun of(url: String?, aspectRatio: Double): ChapterThumbnail? = url?.takeIf { it.isNotBlank() }?.let {
            val validRatio = aspectRatio.takeIf { ratio -> ratio.isFinite() } ?: 1.0
            ChapterThumbnail(it, validRatio.coerceIn(0.5, 2.0))
        }
    }
}

// KMK --> One key for both the preference accessor and the settings row. Kept beside the model,
// like SequelPrequelSettingKeys, because the display rule belongs to the thumbnail itself.
object ChapterThumbnailSettingKeys {
    const val SHOW_THUMBNAILS = "pref_show_chapter_thumbnails"
    const val SHOW_THUMBNAILS_DEFAULT = true
}
