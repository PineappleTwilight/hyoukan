import eu.kanade.presentation.more.settings.screen.EggGesture
import eu.kanade.presentation.more.settings.screen.KonamiDetector
import eu.kanade.presentation.more.settings.screen.RapidTapDetector

private var failures = 0

private fun check(label: String, actual: Any?, expected: Any?) {
    val ok = actual == expected
    if (!ok) failures++
    println("${if (ok) "ok:" else "FAIL:"} $label (expected=$expected actual=$actual)")
}

fun main() {
    // --- Konami code ----------------------------------------------------------------------
    run {
        val detector = KonamiDetector()
        val results = KonamiDetector.KONAMI.map { detector.input(it) }
        check("only the last gesture completes the code", results.dropLast(1).none { it }, true)
        check("the final gesture completes the code", results.last(), true)
    }
    run {
        val detector = KonamiDetector()
        // A wrong gesture in the middle resets the match...
        KonamiDetector.KONAMI.take(5).forEach { detector.input(it) }
        detector.input(EggGesture.UP) // not the next code step, not the first
        val afterReset = KonamiDetector.KONAMI.map { detector.input(it) }
        check("a full code after a reset still completes", afterReset.last(), true)
        check("the reset code completes only at the end", afterReset.dropLast(1).none { it }, true)
    }
    run {
        val detector = KonamiDetector()
        check("one up is not the code", detector.input(EggGesture.UP), false)
        // The second up must advance, not reset: the code starts with two.
        check("the second up advances", detector.input(EggGesture.UP), false)
        check("a wrong gesture after a prefix is not the code", detector.input(EggGesture.TAP), false)
    }
    run {
        // An extra UP at the start is a near miss, not a dead end: the KMP fallback keeps the
        // two-ups prefix, so the rest of the code still lines up.
        val detector = KonamiDetector()
        val noisy = listOf(EggGesture.UP, EggGesture.UP, EggGesture.UP) + KonamiDetector.KONAMI.drop(2)
        val results = noisy.map { detector.input(it) }
        check("an extra gesture does not break the code", results.last(), true)
    }

    // --- rapid taps -----------------------------------------------------------------------
    run {
        val detector = RapidTapDetector(required = 5, windowMs = 1_000)
        check("five quick taps complete", (1..5).map { detector.tap(it * 100L) }.last(), true)
        check("a completed burst clears", detector.tap(600L), false)
    }
    run {
        val detector = RapidTapDetector(required = 5, windowMs = 1_000)
        // One tap per second: each new tap evicts the old ones, so it never reaches five.
        val slow = (1..10).map { detector.tap(it * 1_000L) }
        check("slow taps never complete", slow.any { it }, false)
    }

    if (failures == 0) {
        println("ALL PASS")
    } else {
        println("$failures FAILURES")
        kotlin.system.exitProcess(1)
    }
}
