package eu.kanade.tachiyomi.data.download.preprocess

import kotlinx.serialization.Serializable

/** What a queued chapter is preprocessed with. One queue holds both; one worker drains each. */
@Serializable
enum class PreprocessKind {
    TRANSLATE,
    UPSCALE,
}

@Serializable
enum class PreprocessStatus {
    QUEUED,
    RUNNING,
    DONE,
    FAILED,
}

/**
 * One chapter waiting to be (or being, or having been) preprocessed.
 *
 * [chapterId] and [kind] identify it: at most one task per pair is in the queue at a time, so
 * re-enqueueing a chapter that is already waiting changes nothing.
 */
@Serializable
data class PreprocessTask(
    val mangaId: Long,
    val chapterId: Long,
    val kind: PreprocessKind,
    val status: PreprocessStatus = PreprocessStatus.QUEUED,
    val attempts: Int = 0,
    val error: String? = null,
    val addedAt: Long = 0L,
) {
    val key: String get() = keyOf(kind, chapterId)

    companion object {
        /** Identifies a task without building one, e.g. to cancel by chapter. */
        fun keyOf(kind: PreprocessKind, chapterId: Long): String = "${kind.name}-$chapterId"
    }
}
