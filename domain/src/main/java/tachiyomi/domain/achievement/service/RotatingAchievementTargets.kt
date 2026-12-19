package tachiyomi.domain.achievement.service

/**
 * Target counts for rotating achievements, keyed by id.
 *
 * These have to agree with the catalogue's own descriptions, and they drifted: two ids sat in
 * the threshold-1 list while their descriptions said "2 days in a row" and "10 chapters", so
 * both unlocked on the first qualifying read. Anything not named here is a one-shot
 * achievement and unlocks on its first mark.
 *
 * Kept in its own file, with no dependencies, because the UI needs the same number to draw a
 * progress bar - two tables that have to agree should not be two tables - and because a pure
 * rule like this can be asserted by the offline harness.
 */
object RotatingAchievementTargets {

    private val THRESHOLDS: Map<String, Int> = buildMap {
        // Explicit where the target is not 1.
        //
        // Every count in the id belongs here. The suffix table below only carries ids whose
        // target is *not* the number in the id (`_tracker_5` covers the weekly tracker tier
        // and would also match a hypothetical `_tracker_5` daily), so relying on it for
        // `_read_5`, `_library_add_3`, `_search_5`, `_genre_explore`, `_webtoon_5` and
        // `_data_saver_5` left all six at the default of 1: the first chapter, the first
        // search, the first browse of the day unlocked a tier described as five or three.
        put("rotating_daily_read_5", 5)
        put("rotating_daily_read_15", 15)
        put("rotating_daily_library_add_3", 3)
        put("rotating_daily_search_5", 5)
        put("rotating_daily_genre_explore", 3)
        put("rotating_daily_webtoon_5", 5)
        put("rotating_daily_data_saver_5", 5)
        put("rotating_weekly_read_30", 30)
        put("rotating_weekly_read_75", 75)
        put("rotating_weekly_library_10", 10)
        put("rotating_weekly_finish_3", 3)
        put("rotating_weekly_translate_10", 10)
        put("rotating_weekly_upscale_20", 20)
        put("rotating_weekly_data_saver_20", 20)
        put("rotating_daily_tracker_update_3", 3)
        put("rotating_weekly_tracker_5", 5)
        put("rotating_weekly_night_owl", 3)
        put("rotating_weekly_reread_2", 2)
        put("rotating_weekly_ltr_3", 3)
        put("rotating_weekly_category_2", 2)
        put("rotating_weekly_upload_cover_3", 3)
        put("rotating_weekly_backup", 1)
        put("rotating_daily_extra_4", 2)
        // "Read 10 chapters without skipping" is judged once, at the tenth chapter of the
        // day, by the reader - it is a one-shot daily condition, not a ten-step counter.
        // With a threshold of 10 that single mark could never complete it.
        put("rotating_daily_extra_10", 1)
        put("rotating_weekly_extra_4", 5)
        put("rotating_weekly_extra_5", 7)
        put("rotating_weekly_extra_6", 2)
        put("rotating_weekly_extra_7", 300)
        put("rotating_weekly_extra_8", 15)
        put("rotating_weekly_extra_3", 1)
        put("rotating_weekly_extra_9", 1)
        // "Read 2 days in a row this week" - the description, not the old threshold of 1.
        put("rotating_daily_streak_bonus", 2)
    }

    /** Tiers whose id states the target; keeps the named list above short. */
    private val SUFFIX_TARGETS = listOf(
        "_read_5" to 5,
        "_read_15" to 15,
        "_read_30" to 30,
        "_read_75" to 75,
        "_translate_2" to 2,
        "_translate_10" to 10,
        "_library_10" to 10,
        "_finish_3" to 3,
        "_reread_2" to 2,
        "_ltr_3" to 3,
        "_category_2" to 2,
        "_upload_cover_3" to 3,
        "_tracker_5" to 5,
        "_tracker_update_3" to 3,
    )

    /** Target for [id]; 1 for the one-shot majority of the catalogue. */
    fun thresholdFor(id: String): Int {
        THRESHOLDS[id]?.let { return it }
        for ((suffix, target) in SUFFIX_TARGETS) {
            if (id.endsWith(suffix)) return target
        }
        return 1
    }
}
