import eu.kanade.presentation.more.settings.screen.orderAchievementCards
import tachiyomi.domain.achievement.service.RotatingAchievementTargets
import tachiyomi.domain.achievement.service.readingStreak

private data class Card(val id: String, val tier: Int, val secret: Boolean = false)

private var failures = 0

private fun check(label: String, actual: Any?, expected: Any?) {
    val ok = actual == expected
    if (!ok) failures++
    println("${if (ok) "ok:" else "FAIL:"} $label (expected=$expected actual=$actual)")
}

fun main() {
    // --- reading streak: the third consecutive day used to be unreachable -----------------
    check("three consecutive days ending today", readingStreak(listOf(1L, 2L, 3L), today = 3L), 3)
    check("unsorted input is sorted", readingStreak(listOf(3L, 1L, 2L), today = 3L), 3)
    check("one missed day is tolerated", readingStreak(listOf(1L, 3L, 4L), today = 4L), 3)
    check("two missed days end the streak", readingStreak(listOf(1L, 4L), today = 4L), 1)
    check("future days do not count", readingStreak(listOf(5L, 6L), today = 4L), 0)
    check("duplicate days count once", readingStreak(listOf(2L, 2L, 3L), today = 3L), 2)
    check("a tolerated gap before today still continues", readingStreak(listOf(1L, 2L), today = 4L), 2)
    check("a long hole stops at the hole", readingStreak(listOf(1L, 2L, 10L), today = 10L), 1)
    check("empty history", readingStreak(emptyList(), today = 10L), 0)

    // --- rotating targets: the number the unlock is judged against ------------------------
    check("named target", RotatingAchievementTargets.thresholdFor("rotating_daily_read_5"), 5)
    check("unknown id is one-shot", RotatingAchievementTargets.thresholdFor("rotating_daily_extra_1"), 1)
    check(
        "perfect day completes at the tenth chapter, not after ten marks",
        RotatingAchievementTargets.thresholdFor("rotating_daily_extra_10"),
        1,
    )
    check("night owl counts three nights", RotatingAchievementTargets.thresholdFor("rotating_weekly_night_owl"), 3)
    check("streak bonus is two days", RotatingAchievementTargets.thresholdFor("rotating_daily_streak_bonus"), 2)
    check("suffix table covers an unnamed id", RotatingAchievementTargets.thresholdFor("rotating_daily_category_2"), 2)
    check(
        "suffix table covers tracker updates",
        RotatingAchievementTargets.thresholdFor("rotating_daily_tracker_update_3"),
        3,
    )

    // --- achievement grid order: tier ascending, secrets last, live draw first -------------
    val cards = listOf(
        Card("secret-bronze", 0, secret = true),
        Card("gold", 2),
        Card("bronze", 0),
        Card("ultimate", 6),
        Card("silver", 1),
    )
    check(
        "tier order with secrets last",
        orderAchievementCards(cards, emptySet(), Card::id, Card::tier, Card::secret).map(Card::id),
        listOf("bronze", "silver", "gold", "ultimate", "secret-bronze"),
    )
    val activeCards = listOf(
        Card("gold", 2),
        Card("active-ultimate", 6),
        Card("bronze", 0),
        Card("active-silver", 1),
    )
    check(
        "the active draw leads while each group stays tier ordered",
        orderAchievementCards(
            activeCards,
            setOf("active-ultimate", "active-silver"),
            Card::id,
            Card::tier,
            Card::secret,
        ).map(Card::id),
        listOf("active-silver", "active-ultimate", "bronze", "gold"),
    )

    if (failures == 0) {
        println("ALL PASS")
    } else {
        println("$failures FAILURES")
        kotlin.system.exitProcess(1)
    }
}
