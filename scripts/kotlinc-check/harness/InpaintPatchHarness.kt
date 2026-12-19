// Runs the REAL AOT patch planner, compiled straight from
// external/yakuyomi-engine/.../InpaintPatchPlanner.kt.
//
// Why this is worth a harness: the planner decides, per page, whether inpainting runs over the
// whole page or per bubble. Getting the merge wrong splits one bubble's mask across two network
// runs (a seam through the erased text); getting the context wrong leaves the network no
// surrounding artwork to reconstruct from; and a missing whole-page fallback turns a dense page
// into a swarm of tiny forwards. Every one of those is silent on device - the output just looks
// worse - so the geometry is pinned here.

import li.joye.yakuyomi.engine.InpaintPatchPlanner
import li.joye.yakuyomi.engine.InpaintPatchPlanner.Box

private var failures = 0

private fun check(label: String, cond: Boolean) {
    if (!cond) {
        failures++
        println("FAIL: $label")
    } else {
        println("ok: $label")
    }
}

private fun box(x0: Float, y0: Float, x1: Float, y1: Float) = Box(x0, y0, x1, y1)

fun main() {
    // --- nothing to plan ----------------------------------------------------------------
    run {
        val plan = InpaintPatchPlanner.plan(emptyList(), 1080, 1600)
        check("no boxes plans no patches", plan.patches.isEmpty())
        check("no boxes does not fall back to the whole page", !plan.wholePage)
    }

    // --- one bubble gets one patch with context around it --------------------------------
    run {
        val plan = InpaintPatchPlanner.plan(listOf(box(400f, 600f, 600f, 800f)), 1080, 1600)
        check("one box is one patch", plan.patches.size == 1)
        check("one box does not fall back to the whole page", !plan.wholePage)
        val p = plan.patches[0]
        check("patch contains the box", p.contains(400, 600) && p.contains(599, 799))
        check("patch grew by context on every side", p.x0 < 400 && p.y0 < 600 && p.x1 > 600 && p.y1 > 800)
        check("patch is aligned to 8", p.x0 % 8 == 0 && p.y0 % 8 == 0 && p.x1 % 8 == 0 && p.y1 % 8 == 0)
        check("patch stays inside the page", p.x0 >= 0 && p.y0 >= 0 && p.x1 <= 1080 && p.y1 <= 1600)
    }

    // --- neighbours merge; distant bubbles do not ----------------------------------------
    run {
        val near = InpaintPatchPlanner.plan(
            listOf(box(100f, 100f, 200f, 200f), box(210f, 100f, 300f, 200f)),
            1080,
            1600,
        )
        check("nearby boxes merge into one patch", near.patches.size == 1)

        val far = InpaintPatchPlanner.plan(
            listOf(box(50f, 50f, 150f, 150f), box(800f, 1300f, 900f, 1400f)),
            1080,
            1600,
        )
        check("distant boxes keep separate patches", far.patches.size == 2)
    }

    // --- page edges: the patch never leaves the page -------------------------------------
    run {
        val plan = InpaintPatchPlanner.plan(listOf(box(0f, 0f, 40f, 40f)), 1080, 1600)
        val p = plan.patches[0]
        check("corner patch starts at the origin", p.x0 == 0 && p.y0 == 0)
        check("corner patch still has the minimum side", p.width >= InpaintPatchPlanner.MIN_SIDE && p.height >= InpaintPatchPlanner.MIN_SIDE)
    }
    run {
        val plan = InpaintPatchPlanner.plan(listOf(box(1040f, 1560f, 1080f, 1600f)), 1080, 1600)
        val p = plan.patches[0]
        check("bottom-right patch ends at the page edge", p.x1 == 1080 && p.y1 == 1600)
    }

    // --- a tiny box is grown to a runnable patch ------------------------------------------
    run {
        val plan = InpaintPatchPlanner.plan(listOf(box(500f, 500f, 504f, 504f)), 1080, 1600)
        val p = plan.patches[0]
        check("tiny box grows to the minimum side", p.width >= InpaintPatchPlanner.MIN_SIDE && p.height >= InpaintPatchPlanner.MIN_SIDE)
    }

    // --- dense pages and scattered bubbles fall back to the whole page -------------------
    run {
        val plan = InpaintPatchPlanner.plan(listOf(box(0f, 0f, 1000f, 1500f)), 1080, 1600)
        check("one page-covering box falls back to the whole page", plan.wholePage)
    }
    run {
        val scattered = (0 until 8).map { i -> box(50f + i * 120, 50f + i * 180, 120f + i * 120, 120f + i * 180) }
        val plan = InpaintPatchPlanner.plan(scattered, 1080, 1600)
        check("many scattered boxes fall back to the whole page", plan.wholePage)
    }

    // --- deterministic order and degenerate input ---------------------------------------
    run {
        val plan = InpaintPatchPlanner.plan(
            listOf(box(500f, 900f, 600f, 1000f), box(100f, 100f, 200f, 200f)),
            1080,
            1600,
        )
        check("patches are ordered top to bottom", plan.patches.first().y0 < plan.patches.last().y0)
        val again = InpaintPatchPlanner.plan(
            listOf(box(100f, 100f, 200f, 200f), box(500f, 900f, 600f, 1000f)),
            1080,
            1600,
        )
        check("order does not depend on input order", plan.patches == again.patches)
    }
    run {
        val plan = InpaintPatchPlanner.plan(listOf(box(10f, 10f, 10f, 50f), box(20f, 20f, 60f, 60f)), 1080, 1600)
        check("zero-area box is ignored", plan.patches.size == 1)
    }

    if (failures > 0) {
        println("FAILED: $failures case(s)")
        kotlin.system.exitProcess(1)
    }
    println("OK - all InpaintPatch cases passed")
}
