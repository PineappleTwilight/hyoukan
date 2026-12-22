package eu.kanade.presentation.manga.components

import tachiyomi.domain.chapter.model.ChapterThumbnail

/**
 * How a chapter thumbnail is presented, kept free of Android and Compose so the offline harness
 * can assert it.
 */
internal object ChapterThumbnailPolicy {
    /** Row height in dp; the width follows the aspect ratio the source sent. */
    const val HEIGHT_DP: Float = 56f

    /** Aspect ratio bounds (width / height) as tachiyomix documents. */
    private const val MIN_ASPECT_RATIO = 0.5
    private const val MAX_ASPECT_RATIO = 2.0

    /**
     * The width in dp for [aspectRatio]. A non-finite ratio falls back to a square and the bounds
     * match [ChapterThumbnail.of]'s clamp, so a corrupt stored entry cannot make one row huge.
     */
    fun widthDp(aspectRatio: Double): Float {
        val ratio = aspectRatio.takeIf { it.isFinite() } ?: 1.0
        return HEIGHT_DP * ratio.coerceIn(MIN_ASPECT_RATIO, MAX_ASPECT_RATIO).toFloat()
    }

    /** Draw the thumbnail only when the user's toggle is on and the source supplied one. */
    fun visible(showThumbnails: Boolean, thumbnail: ChapterThumbnail?): ChapterThumbnail? =
        thumbnail.takeIf { showThumbnails }
}
