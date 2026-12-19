package tachiyomi.domain.achievement.service

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode

@Execution(ExecutionMode.CONCURRENT)
class RotatingAchievementTargetsTest {

    @Test
    fun `explicit targets win over the default`() {
        RotatingAchievementTargets.thresholdFor("rotating_daily_read_5") shouldBe 5
    }

    @Test
    fun `suffix targets cover ids that state their own number`() {
        RotatingAchievementTargets.thresholdFor("rotating_daily_category_2") shouldBe 2
    }

    @Test
    fun `unknown ids are one-shot`() {
        RotatingAchievementTargets.thresholdFor("rotating_daily_extra_1") shouldBe 1
    }

    @Test
    fun `perfect day is judged once at the tenth chapter`() {
        RotatingAchievementTargets.thresholdFor("rotating_daily_extra_10") shouldBe 1
    }

    @Test
    fun `night owl counts nights`() {
        RotatingAchievementTargets.thresholdFor("rotating_weekly_night_owl") shouldBe 3
    }
}
