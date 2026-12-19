// Runs the REAL text colour policy, compiled straight from
// external/yakuyomi-engine/.../TextColorPolicy.kt.
//
// This decides what the reader actually sees on every translated bubble: the fill colour of
// the translated text and the outline around it. The failure mode is not a crash - it is text
// that disappears into the artwork it was drawn over - so each branch is asserted here.

import li.joye.yakuyomi.engine.TextColorPolicy
import li.joye.yakuyomi.engine.TextColorPolicy.Rgb

private var failures = 0

private fun check(label: String, cond: Boolean) {
    if (!cond) {
        failures++
        println("FAIL: $label")
    } else {
        println("ok: $label")
    }
}

private val white = Rgb(250, 250, 250)
private val black = Rgb(20, 20, 20)

fun main() {
    // --- achromatic ink: plain contrast ------------------------------------------------
    run {
        val c = TextColorPolicy.decide(black, white)
        check("black ink on white paper stays dark", c.text.luminance < 64)
        check("black ink on white paper gets a light outline", c.outline.luminance > 200)
    }
    run {
        val c = TextColorPolicy.decide(white, black)
        check("white ink on black paper stays light", c.text.luminance > 200)
        check("white ink on black paper gets a dark outline", c.outline.luminance < 64)
    }

    // --- chromatic ink keeps its colour -------------------------------------------------
    run {
        val red = Rgb(200, 30, 30)
        val c = TextColorPolicy.decide(red, white)
        check("red ink keeps its colour", c.text == red)
        check("red ink on white paper gets a visible outline", c.outline != red)
    }
    run {
        val yellow = Rgb(255, 230, 0)
        val c = TextColorPolicy.decide(yellow, black)
        check("yellow ink keeps its colour", c.text == yellow)
        check("bright ink on a dark background gets a dark outline", c.outline.luminance < 64)
    }

    // --- the chroma threshold is a boundary, not a vibe ---------------------------------
    run {
        val almostGrey = Rgb(120, 120, 147) // chroma 27
        check("chroma 27 is achromatic", almostGrey.chroma == 27)
        val c = TextColorPolicy.decide(almostGrey, white)
        check("near-grey ink goes down the achromatic path", c.text != almostGrey)
        val grey = Rgb(120, 120, 148) // chroma 28
        check("chroma 28 is chromatic", grey.chroma == 28)
        check("chroma 28 keeps its colour", TextColorPolicy.decide(grey, white).text == grey)
    }

    // --- luminance is Rec.601, not the average ------------------------------------------
    run {
        check("pure green is lighter than pure blue", Rgb(0, 255, 0).luminance > Rgb(0, 0, 255).luminance)
        check("white is the maximum", Rgb(255, 255, 255).luminance == 255)
        check("black is zero", Rgb(0, 0, 0).luminance == 0)
    }

    // --- fallback when no ink was sampled ------------------------------------------------
    run {
        check("light background falls back to dark text", TextColorPolicy.decideByBackground(white).text.luminance < 64)
        check("dark background falls back to light text", TextColorPolicy.decideByBackground(black).text.luminance > 200)
    }

    // --- the value type refuses nonsense ------------------------------------------------
    run {
        var threw = false
        try {
            Rgb(256, 0, 0)
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        check("out-of-range channels are rejected", threw)
    }

    if (failures > 0) {
        println("FAILED: $failures case(s)")
        kotlin.system.exitProcess(1)
    }
    println("OK - all TextColorPolicy cases passed")
}
