package eu.kanade.presentation.more.settings.screen

/** One preference-list row per pair, so off-screen achievements are not composed or animated. */
internal fun <T> achievementGridRows(items: List<T>, columns: Int = 2): List<List<T>> {
    require(columns > 0) { "columns must be positive" }
    return items.chunked(columns)
}

/** Keep the current daily/weekly draw visible first without disturbing either group's order. */
internal fun <T> orderActiveAchievementsFirst(
    items: List<T>,
    activeIds: Set<String>,
    id: (T) -> String,
): List<T> {
    val (active, inactive) = items.partition { id(it) in activeIds }
    return active + inactive
}

/**
 * The achievements page order: ascending tier, secrets always last, and then the live
 * daily/weekly draw moved to the front. The tier sort runs before the active partition, so each
 * group keeps its tier order while the rotating draw stays visible.
 */
internal fun <T> orderAchievementCards(
    items: List<T>,
    activeIds: Set<String>,
    id: (T) -> String,
    tierRank: (T) -> Int,
    secret: (T) -> Boolean,
): List<T> = orderActiveAchievementsFirst(
    items = items.sortedWith(compareBy<T> { secret(it) }.thenBy { tierRank(it) }),
    activeIds = activeIds,
    id = id,
)
