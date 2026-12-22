package eu.kanade.presentation.more.settings.screen

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Execution
import org.junit.jupiter.api.parallel.ExecutionMode
import tachiyomi.domain.achievement.model.AchievementTier

@Execution(ExecutionMode.CONCURRENT)
class AchievementGridPolicyTest {
    @Test
    fun `cards are split into independent two-card lazy rows`() {
        achievementGridRows(listOf("a", "b", "c", "d", "e")) shouldBe
            listOf(listOf("a", "b"), listOf("c", "d"), listOf("e"))
        achievementGridRows(emptyList<String>()) shouldBe emptyList()
    }

    @Test
    fun `an invalid column count is rejected`() {
        runCatching { achievementGridRows(listOf("a"), columns = 0) }
            .exceptionOrNull()
            ?.let { it is IllegalArgumentException } shouldBe true
    }

    @Test
    fun `the active rotation is first and catalogue order is otherwise retained`() {
        val all = listOf("daily-a", "other-a", "weekly-a", "other-b", "daily-b")

        orderActiveAchievementsFirst(all, setOf("weekly-a", "daily-b")) { it } shouldBe
            listOf("weekly-a", "daily-b", "daily-a", "other-a", "other-b")
    }

    @Test
    fun `a new active draw changes the visible leading rows`() {
        val all = listOf("a", "b", "c", "d")

        orderActiveAchievementsFirst(all, setOf("a")) { it }.first() shouldBe "a"
        orderActiveAchievementsFirst(all, setOf("d")) { it }.first() shouldBe "d"
    }

    @Test
    fun `cards are ordered by ascending tier with secrets last`() {
        val cards = listOf(
            Card("secret-bronze", AchievementTier.BRONZE, secret = true),
            Card("gold", AchievementTier.GOLD),
            Card("bronze", AchievementTier.BRONZE),
            Card("ultimate", AchievementTier.ULTIMATE),
            Card("silver", AchievementTier.SILVER),
        )

        ordered(cards) shouldBe listOf("bronze", "silver", "gold", "ultimate", "secret-bronze")
    }

    @Test
    fun `the active draw leads while each group stays tier ordered`() {
        val cards = listOf(
            Card("gold", AchievementTier.GOLD),
            Card("active-ultimate", AchievementTier.ULTIMATE),
            Card("bronze", AchievementTier.BRONZE),
            Card("active-silver", AchievementTier.SILVER),
        )

        ordered(cards, active = setOf("active-ultimate", "active-silver")) shouldBe
            listOf("active-silver", "active-ultimate", "bronze", "gold")
    }

    @Test
    fun `cards of the same tier keep their catalogue order`() {
        val cards = listOf(
            Card("bronze-a", AchievementTier.BRONZE),
            Card("gold-a", AchievementTier.GOLD),
            Card("bronze-b", AchievementTier.BRONZE),
        )

        ordered(cards) shouldBe listOf("bronze-a", "bronze-b", "gold-a")
    }

    private data class Card(
        val id: String,
        val tier: AchievementTier,
        val secret: Boolean = false,
    )

    private fun ordered(
        cards: List<Card>,
        active: Set<String> = emptySet(),
    ): List<String> = orderAchievementCards(cards, active, Card::id, { it.tier.ordinal }, Card::secret)
        .map(Card::id)
}
