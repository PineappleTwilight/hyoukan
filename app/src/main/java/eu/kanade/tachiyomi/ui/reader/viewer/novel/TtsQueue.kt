package eu.kanade.tachiyomi.ui.reader.viewer.novel

/**
 * The read-aloud queue, as a pure state machine: which chunk to speak next, and whether the
 * reader has paused it.
 *
 * [NovelTts] owns the engine and the audio focus; this owns the *order*, so the awkward parts
 * (a late `onDone` arriving after a pause or a stop, a resume that must repeat the interrupted
 * chunk rather than skip it) are asserted in a unit test instead of on a device.
 *
 * Main-thread only, like the engine callbacks it is fed from.
 */
internal sealed interface TtsStep {
    /** Speak this chunk now. */
    data class Speak(val text: String) : TtsStep

    /** The document is spoken out; the reader decides what comes next. */
    data object DocumentEnd : TtsStep

    /** Nothing to do: a late callback for a queue that was paused or stopped. */
    data object None : TtsStep
}

internal class TtsQueue {
    private var chunks: List<String> = emptyList()
    private var cursor = 0

    /** True between [start] and the document's end or [stop]. */
    var active: Boolean = false
        private set

    var paused: Boolean = false
        private set

    /** Begins a document; the chunk to speak first, or [TtsStep.DocumentEnd] when it is empty. */
    fun start(chunks: List<String>): TtsStep {
        this.chunks = chunks
        cursor = 0
        paused = false
        if (chunks.isEmpty()) {
            active = false
            return TtsStep.DocumentEnd
        }
        active = true
        return TtsStep.Speak(chunks[0])
    }

    /**
     * One chunk finished: advance and answer the next.
     *
     * A completion that arrives while paused or stopped is [TtsStep.None]: the engine may still
     * deliver one after `stop()`, and speaking it would talk over the pause.
     */
    fun onDone(): TtsStep {
        if (!active || paused) return TtsStep.None
        cursor += 1
        if (cursor < chunks.size) return TtsStep.Speak(chunks[cursor])
        active = false
        return TtsStep.DocumentEnd
    }

    /** Pauses; true when something was actually speaking. */
    fun pause(): Boolean {
        if (!active || paused) return false
        paused = true
        return true
    }

    /**
     * Resumes; the chunk to speak again, or null when there is nothing paused.
     *
     * The interrupted chunk is repeated, not skipped: the engine was stopped mid-utterance, so
     * the reader has not heard all of it.
     */
    fun resume(): TtsStep.Speak? {
        if (!active || !paused) return null
        paused = false
        return TtsStep.Speak(chunks[cursor])
    }

    fun stop() {
        active = false
        paused = false
        chunks = emptyList()
        cursor = 0
    }
}
