package eu.kanade.tachiyomi.data.track

import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.data.track.model.TrackSearch

/**
 * Optional capability of a [Tracker]: browse its catalogue.
 *
 * Only logged-in trackers that implement this and offer at least one [DiscoverySection] appear
 * in the Discovery tab (`TrackerManager.discoveryTrackers`). A tracker whose API can only search
 * may implement it with no sections and is then simply not offered - that is the capability
 * check working, not a special case.
 *
 * Implementations use the tracker's own client where the API needs it, so the existing auth
 * interceptors and rate limits apply.
 */
interface TrackerDiscovery {

    /** The sections this tracker can browse, in display order. */
    val discoverySections: List<DiscoverySection>

    /**
     * Filters this tracker applies to browsing and searching, in display order. Empty when the
     * tracker's API has none the app exposes.
     */
    val discoveryFilters: List<DiscoveryFilter>
        get() = emptyList()

    /**
     * The values [filter] accepts right now - a tag list can change server-side - or an empty
     * list when the tracker has none. [query] narrows a searchable filter's values.
     */
    suspend fun discoveryFilterOptions(filter: DiscoveryFilter, query: String? = null): List<DiscoveryFilterOption> = emptyList()

    /**
     * One page of a section, or of a search when [DiscoveryRequest.query] is not blank, with the
     * requested [DiscoveryRequest.filters] applied.
     *
     * Pages start at 1. An empty entry list, or [DiscoveryPage.hasNextPage] false, is the end.
     */
    suspend fun discoveryPage(request: DiscoveryRequest): DiscoveryPage

    /**
     * The options nested under [option] - a tag category's subtree, for instance - or an empty
     * list when the tracker has none. The filter sheet asks once, when a drawer first expands;
     * the returned options carry their own [DiscoveryFilterOption.parent].
     */
    suspend fun discoveryFilterChildren(
        filter: DiscoveryFilter,
        option: DiscoveryFilterOption,
    ): List<DiscoveryFilterOption> = emptyList()

    /**
     * Names for chosen [values] of [filter] that no loaded option list contained - a saved preset
     * restores values by id, and a tree filter's root list does not hold its nested ones, so the
     * sheet would otherwise show the raw id. Returns whatever it can resolve; the default is
     * nothing, for trackers whose values all come from one full list.
     */
    suspend fun discoveryFilterLabels(
        filter: DiscoveryFilter,
        values: List<String>,
    ): List<DiscoveryFilterOption> = emptyList()
}

/**
 * One ordering of a tracker's catalogue, e.g. Trending or Top rated.
 *
 * [key] is the tracker's own stable identifier for the list (an API sort value, a list id), so
 * it must not change between app versions.
 */
data class DiscoverySection(
    val key: String,
    val titleRes: StringResource,
    /** True for the ordering Discovery opens with; the first section is used when none is. */
    val isDefault: Boolean = false,
)

/**
 * A filter a tracker exposes for browsing and searching. The selected values are passed to
 * [DiscoveryRequest.filters] under [key].
 */
data class DiscoveryFilter(
    val key: String,
    val titleRes: StringResource,
    /** False for a pick-one filter, like the media format. */
    val multiple: Boolean = true,
    /** True when the values are many and the sheet should offer a search field over them. */
    val searchable: Boolean = false,
)

/**
 * One selectable value of a [DiscoveryFilter]. [label] is shown as the tracker gives it.
 *
 * Trackers whose values form a tree (tags under their categories) fill [parent] and
 * [hasChildren], and the filter sheet renders those as drawers.
 */
data class DiscoveryFilterOption(
    val value: String,
    val label: String,
    /** The [value] of the option this one is nested under; null for a top-level option. */
    val parent: String? = null,
    /** True when nested options can be expanded under this one. */
    val hasChildren: Boolean = false,
)

/** A tracker's own value shown readably: `NOT_YET_RELEASED` -> `Not yet released`. */
fun String.discoveryLabel(): String = replace('_', ' ')
    .lowercase()
    .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }

/** Exactly one of [section] (browse) or [query] (search) is meaningful; [page] starts at 1. */
data class DiscoveryRequest(
    val section: DiscoverySection? = null,
    val query: String? = null,
    val page: Int = 1,
    val filters: Map<String, DiscoveryFilterSelection> = emptyMap(),
)

data class DiscoveryPage(
    val entries: List<TrackSearch>,
    val hasNextPage: Boolean,
)
