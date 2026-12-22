// Harness for the library-update notification's release rule (issue #205):
// one notification per chapter number, and no decimal releases.
// Run with scripts/kotlinc-check/run-harness.sh LibraryUpdateNotification.
import eu.kanade.tachiyomi.data.library.notifiableReleases

private data class Release(val id: Long, val number: Double, val recognized: Boolean)

private var failures = 0

private fun check(name: String, actual: Any?, expected: Any?) {
    val ok = actual == expected
    println("${if (ok) "PASS" else "FAIL"}  $name: expected=$expected actual=$actual")
    if (!ok) failures++
}

private fun List<Release>.notifiable(): List<Long> =
    notifiableReleases({ it.number }, { it.recognized }).map { it.id }

fun main() {
    check(
        "same number from two scanlators is one release",
        listOf(Release(1, 5.0, true), Release(2, 5.0, true)).notifiable(),
        listOf(1L),
    )
    check(
        "decimal releases are hidden",
        listOf(Release(1, 10.0, true), Release(2, 10.5, true), Release(3, 0.5, true)).notifiable(),
        listOf(1L),
    )
    check(
        "unrecognized numbers are kept",
        listOf(Release(1, -1.0, false), Release(2, -1.0, false)).notifiable(),
        listOf(1L, 2L),
    )
    check(
        "order is preserved",
        listOf(Release(1, 7.0, true), Release(2, 6.5, true), Release(3, 7.0, true), Release(4, 6.0, true))
            .notifiable(),
        listOf(1L, 4L),
    )
    check("empty stays empty", emptyList<Release>().notifiable(), emptyList<Long>())

    println(if (failures == 0) "\nALL PASS" else "\n$failures FAILURES")
    if (failures > 0) kotlin.system.exitProcess(1)
}
