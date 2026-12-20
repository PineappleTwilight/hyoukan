package eu.kanade.tachiyomi.data.track

/**
 * The values chosen for one [DiscoveryFilter], split by what they mean: [included] values must
 * match, [excluded] ones must not. A value is in at most one of the lists.
 *
 * A filter option is therefore three-state (off, included, excluded); the filter sheet's
 * checkbox cycles through them.
 */
data class DiscoveryFilterSelection(
    val included: List<String> = emptyList(),
    val excluded: List<String> = emptyList(),
) {
    val isEmpty: Boolean get() = included.isEmpty() && excluded.isEmpty()

    /** Every chosen value, whichever state it is in. */
    val active: List<String> get() = included + excluded
}
