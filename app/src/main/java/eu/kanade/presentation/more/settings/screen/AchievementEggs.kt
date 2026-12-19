package eu.kanade.presentation.more.settings.screen

/**
 * One gesture a touch surface can report. Directions are swipes, [TAP] is a tap; the Konami
 * code's B and A have no buttons on a phone, so the last two steps are taps.
 */
enum class EggGesture { UP, DOWN, LEFT, RIGHT, TAP }

/**
 * Recognises the Konami code in a stream of gestures: up up down down left right left right,
 * then two taps.
 *
 * Matching falls back to the longest prefix of the code that is also a suffix of what was read
 * so far (the standard KMP fallback). A plain "wrong gesture resets to zero" matcher made it
 * impossible to complete the code after a near miss: the extra gesture shifted the alignment
 * and replaying the code from the start could never line up again.
 *
 * Android-free and dependency-free on purpose: the gesture surface that feeds it cannot be
 * exercised off-device, but this rule can.
 */
class KonamiDetector(private val code: List<EggGesture> = KONAMI) {
    private var matched = 0

    /** Longest proper prefix of the code that is also a suffix ending at each index. */
    private val fallback: IntArray = IntArray(code.size).also { table ->
        var k = 0
        for (i in 1 until code.size) {
            while (k > 0 && code[i] != code[k]) k = table[k - 1]
            if (code[i] == code[k]) k++
            table[i] = k
        }
    }

    /** Feeds one gesture; true exactly when it completed the code. */
    fun input(gesture: EggGesture): Boolean {
        while (matched > 0 && code[matched] != gesture) matched = fallback[matched - 1]
        if (code[matched] == gesture) matched++
        if (matched == code.size) {
            matched = 0
            return true
        }
        return false
    }

    companion object {
        val KONAMI = listOf(
            EggGesture.UP,
            EggGesture.UP,
            EggGesture.DOWN,
            EggGesture.DOWN,
            EggGesture.LEFT,
            EggGesture.RIGHT,
            EggGesture.LEFT,
            EggGesture.RIGHT,
            EggGesture.TAP,
            EggGesture.TAP,
        )
    }
}

/**
 * Counts taps that arrive close together, for "spam tap a button until the UI flickers".
 *
 * Taps older than [windowMs] are forgotten, so a slow series of taps never completes it; a
 * completed burst clears the count, so the next one has to be earned again.
 */
class RapidTapDetector(
    private val required: Int = 7,
    private val windowMs: Long = 3_000L,
) {
    private val taps = ArrayDeque<Long>()

    /** Records a tap at [atMs] (monotonic); true exactly when this one completes a burst. */
    fun tap(atMs: Long): Boolean {
        taps.addLast(atMs)
        while (taps.isNotEmpty() && atMs - taps.first() > windowMs) {
            taps.removeFirst()
        }
        if (taps.size >= required) {
            taps.clear()
            return true
        }
        return false
    }
}
