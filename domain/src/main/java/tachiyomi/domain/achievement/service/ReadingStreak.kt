package tachiyomi.domain.achievement.service

/** A single missed day does not end a streak, so "read N days in a row" tolerates one gap. */
const val STREAK_GRACE_DAYS = 1L

/**
 * Consecutive reading days ending at [today], tolerating [graceDays] missed days between two
 * reading days.
 *
 * Each day is compared against the one *before it*, not against today: comparing every entry to
 * today breaks at the third day of any perfect run - `days = [1,2,3]`, today = 3, and the entry
 * two days back is 2 away - so "three days in a row" and every longer tier would be unreachable
 * no matter how consistent the reader was.
 *
 * The gap is measured in *missed* days (`previous - day - 1`), not in calendar distance: with
 * a grace of one, reading on Monday and Wednesday still continues the streak, while a
 * three-day hole ends it. Comparing the raw distance against the grace was the earlier
 * version of this rule and it tolerated nothing - consecutive days differ by one, which was
 * already the limit - despite its comment claiming a missed day was fine.
 *
 * Pure on purpose: the unlock check in [AchievementManager] and the progress bar in
 * [tachiyomi.domain.achievement.model.AchievementProgress] must agree, and this is the single
 * definition both read.
 */
fun readingStreak(days: List<Long>, today: Long, graceDays: Long = STREAK_GRACE_DAYS): Int {
    var streak = 0
    var previous = today
    for (day in days.filter { it <= today }.sortedDescending().distinct()) {
        val missed = previous - day - 1
        if (missed > graceDays) break
        streak++
        previous = day
    }
    return streak
}
