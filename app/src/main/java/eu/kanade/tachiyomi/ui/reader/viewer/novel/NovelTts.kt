package eu.kanade.tachiyomi.ui.reader.viewer.novel

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import exh.log.xLogE

/**
 * The read-aloud controller on the system TTS engine.
 *
 * The queue is the document's own text, chunked by [NovelPlainText.chunkForSpeech] and ordered by
 * [TtsQueue]; when the last chunk of a document finishes, [onDocumentEnd] fires and the *viewer*
 * decides what "next" means (the next section of the continuous window, the next document of a
 * paged book) and hands the following document's text back in. The controller holds no reader
 * state — the reader does.
 *
 * It is the one owner of the audio focus: speaking requests it, pausing or stopping abandons it,
 * and a transient loss pauses the queue while keeping the request so the gain can resume it. That
 * is what keeps the voice on top of the app's own chimes and of any other app's audio.
 *
 * Threading: `UtteranceProgressListener` arrives on a binder thread; everything it touches hops
 * to [main] first. `stop()` is the only method safe from any thread, because the engine demands
 * it be callable while a callback is in flight.
 */
class NovelTts(
    context: Context,
    private val main: (Runnable) -> Unit,
    private val onDocumentEnd: () -> Unit,
) {
    private var engine: TextToSpeech? = null

    /** Set once the engine reports ready; every public method is inert until then. */
    private var ready = false

    private val queue = TtsQueue()

    private var rate: Float = 1.0f

    private val audioManager = context.applicationContext.getSystemService(AudioManager::class.java)
    private var focusRequest: AudioFocusRequest? = null

    /** True while the pause came from a transient focus loss, so a gain may resume it. */
    private var focusPaused = false

    /** Id of the utterance the engine should currently be speaking; late callbacks are dropped. */
    private var currentUtterance: String? = null
    private var utteranceGeneration = 0

    /** True between [start] and [stop] (a pause keeps it true). */
    val active: Boolean get() = queue.active
    val paused: Boolean get() = queue.paused

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        main {
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS -> {
                    focusPaused = false
                    stop()
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK,
                -> {
                    // Keep the request: the gain callback is how the queue comes back.
                    if (queue.pause()) {
                        focusPaused = true
                        currentUtterance = null
                        runCatching { engine?.stop() }
                    }
                }
                AudioManager.AUDIOFOCUS_GAIN -> {
                    if (focusPaused) {
                        focusPaused = false
                        queue.resume()?.let { speak(it.text) }
                    }
                }
            }
        }
    }

    private val listener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit

        override fun onDone(utteranceId: String?) {
            main {
                // A stopped utterance still reports its completion; only the live one advances
                // the queue, or a pause-then-resume would skip the chunk it just restarted.
                if (utteranceId == null || utteranceId != currentUtterance) return@main
                currentUtterance = null
                when (val step = queue.onDone()) {
                    is TtsStep.Speak -> speak(step.text)
                    TtsStep.DocumentEnd -> {
                        abandonFocus()
                        onDocumentEnd()
                    }
                    TtsStep.None -> Unit
                }
            }
        }

        @Deprecated("Kept for API parity; errors arrive via onError(String, int) on newer engines.")
        override fun onError(utteranceId: String?) {
            xLogE("TTS utterance failed")
            // A failed utterance must not hang the queue: skip it as if it had finished.
            onDone(utteranceId)
        }
    }

    init {
        runCatching {
            engine = TextToSpeech(context.applicationContext) { status ->
                main {
                    ready = status == TextToSpeech.SUCCESS
                    if (!ready) {
                        xLogE("TTS engine init failed (status $status)")
                        queue.stop()
                    }
                }
            }.also { it.setOnUtteranceProgressListener(listener) }
        }.onFailure { xLogE("TTS engine unavailable", it) }
    }

    /** Begins speaking [text] from its first chunk, at the engine's [rate]. */
    fun start(text: String, rate: Float) {
        this.rate = rate
        if (!ready) return
        engine?.stop()
        if (!requestFocus()) {
            xLogE("TTS audio focus denied; not speaking")
            queue.stop()
            return
        }
        when (val step = queue.start(NovelPlainText.chunkForSpeech(text))) {
            is TtsStep.Speak -> speak(step.text)
            TtsStep.DocumentEnd -> {
                abandonFocus()
                onDocumentEnd()
            }
            TtsStep.None -> Unit
        }
    }

    /** Pauses the queue and releases the focus, so another app may play. */
    fun pause() {
        focusPaused = false
        if (queue.pause()) {
            currentUtterance = null
            runCatching { engine?.stop() }
            abandonFocus()
        }
    }

    /** Resumes a paused queue at the interrupted chunk. */
    fun resume() {
        if (!queue.paused) return
        if (!requestFocus()) return
        queue.resume()?.let { speak(it.text) }
    }

    /** Applies a new speech rate; takes effect with the next utterance. */
    fun setRate(rate: Float) {
        this.rate = rate
    }

    /** Stops and clears the queue. Safe from any thread, and idempotent. */
    fun stop() {
        queue.stop()
        focusPaused = false
        currentUtterance = null
        abandonFocus()
        runCatching { engine?.stop() }
    }

    /** Releases the engine. The reader calls this when it is destroyed. */
    fun shutdown() {
        stop()
        runCatching { engine?.shutdown() }
        engine = null
        ready = false
    }

    private fun speak(text: String) {
        val engine = engine ?: return
        val utteranceId = "kmk-tts-${++utteranceGeneration}"
        currentUtterance = utteranceId
        runCatching {
            engine.setSpeechRate(rate)
            engine.speak(text, TextToSpeech.QUEUE_ADD, null, utteranceId)
        }.onFailure { xLogE("TTS speak failed", it) }
    }

    private fun requestFocus(): Boolean {
        val manager = audioManager ?: return true
        val request = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .setOnAudioFocusChangeListener(focusListener)
            .build()
            .also { focusRequest = it }
        return manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonFocus() {
        focusRequest?.let { audioManager?.abandonAudioFocusRequest(it) }
    }
}
