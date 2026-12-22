import eu.kanade.presentation.manga.components.ChapterThumbnailPolicy
import tachiyomi.domain.chapter.model.ChapterThumbnail
import tachiyomi.domain.chapter.model.ChapterThumbnailSettingKeys

private var failures = 0

private fun check(label: String, actual: Any?, expected: Any?) {
    val ok = actual == expected
    if (!ok) failures++
    println("${if (ok) "ok:" else "FAIL:"} $label (expected=$expected actual=$actual)")
}

fun main() {
    // --- width: the aspect ratio the source sent, bounded so a corrupt row stays a row ------
    check("square", ChapterThumbnailPolicy.widthDp(1.0), ChapterThumbnailPolicy.HEIGHT_DP)
    check("portrait", ChapterThumbnailPolicy.widthDp(0.5), ChapterThumbnailPolicy.HEIGHT_DP * 0.5f)
    check("landscape", ChapterThumbnailPolicy.widthDp(2.0), ChapterThumbnailPolicy.HEIGHT_DP * 2f)
    check("too narrow is clamped", ChapterThumbnailPolicy.widthDp(0.1), ChapterThumbnailPolicy.HEIGHT_DP * 0.5f)
    check("too wide is clamped", ChapterThumbnailPolicy.widthDp(9.0), ChapterThumbnailPolicy.HEIGHT_DP * 2f)
    check("NaN falls back to square", ChapterThumbnailPolicy.widthDp(Double.NaN), ChapterThumbnailPolicy.HEIGHT_DP)
    check(
        "infinity falls back to square",
        ChapterThumbnailPolicy.widthDp(Double.POSITIVE_INFINITY),
        ChapterThumbnailPolicy.HEIGHT_DP,
    )

    // --- visibility: the toggle can only hide, never invent a thumbnail ---------------------
    val thumbnail = ChapterThumbnail("https://example.org/chapter.jpg", 0.75)
    check("shown when enabled", ChapterThumbnailPolicy.visible(true, thumbnail), thumbnail)
    check("hidden when disabled", ChapterThumbnailPolicy.visible(false, thumbnail), null)
    check("nothing to show", ChapterThumbnailPolicy.visible(true, null), null)

    // --- the toggle ships on, as the feature request specified ------------------------------
    check("thumbnails are on by default", ChapterThumbnailSettingKeys.SHOW_THUMBNAILS_DEFAULT, true)

    if (failures == 0) {
        println("ALL PASS")
    } else {
        println("$failures FAILURES")
        kotlin.system.exitProcess(1)
    }
}
