package tachiyomi.domain.achievement.model

/**
 * The achievements that only make sense for adult content.
 *
 * They are hidden and cannot unlock while the onboarding adult-achievements gate is off. Kept as
 * ids rather than a flag on [Achievement] because the catalogue is data, and an id that a future
 * entry reuses must keep its meaning.
 */
object AdultAchievements {

    val ids: Set<String> = setOf(
        "moan_enabled",
        "moan_legendary",
        "secret_pillow",
    )

    fun isAdult(id: String): Boolean = id in ids
}
