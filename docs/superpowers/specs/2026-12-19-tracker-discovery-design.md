# Tracker-powered discovery

Date: 2026-12-19
Status: approved design, not implemented
Area: `app` (`ui/browse/discovery`, `data/track`), `domain` (tracker models), `i18n-kmk`

Implements issue #191: a discovery area that browses the catalogues of the user's logged-in
trackers, where an entry is a shell that leads into Global Search over pinned sources.

## Context

The app already knows how to talk to 13 trackers (`TrackerManager`), each of which can `search()`
and return `TrackSearch` entries (title, cover, authors, artists, summary, tags, status, dates,
`tracking_url`). Nothing in the app browses a tracker's catalogue, though: the Feed is source
driven, Global Search searches sources, and the recommendations area is built from E-Hentai
metadata.

Global Search already has everything the "add to library" half needs: `GlobalSearchRoute(query)`,
a pinned-only filter (`SourceFilter.PinnedOnly`, persisted by
`SourcePreferences.globalSearchPinnedState()`), and `SearchViewModel.hasPinnedSources()`.

## Goals

- A Discovery tab in Browse that lists what logged-in trackers have to offer, with a chip row
  choosing the tracker and sections such as Trending / Popular / Top rated below it.
- A search field on top: typing switches from the sections to that tracker's search results.
- Tapping an entry opens a detail sheet with the tracker's metadata.
- Add to library opens Global Search for the title, restricted to pinned sources; with no pinned
  sources the sheet explains how to pin some instead of silently searching everything.
- A tracker without a browse API is simply not offered; nothing is forced on any tracker.

## Non-goals

- Writing anything to the library from Discovery. The user chooses the real source entry in
  Global Search, which already knows how to favourite, migrate and deduplicate.
- Cross-tracker deduplication of the same series.
- Marking entries that are already in the library (possible later by title match).
- Browsing a tracker's *user* lists (reading list, plan to read). This is discovery, not tracking.
- A new bottom-navigation destination. Discovery is a Browse tab.

## Design

### Placement

`BrowseTab` gains `discoveryTab()` in its list of tabs (after the sources tab; before the feed).
The tab's content follows the existing `TabContent` shape (`titleRes`, `searchEnabled`,
`actions`, `content`), so the Browse search field drives it exactly as it drives Extensions.

New strings are Komikku-only and go to `i18n-kmk` with `KMR`, per the repo's i18n rules.

### Tracker capability

A new optional interface beside `Tracker`:

```kotlin
// data/track/TrackerDiscovery.kt
interface TrackerDiscovery {
    /** The sections this tracker can browse, in display order. Empty when none are available. */
    val discoverySections: List<DiscoverySection>

    /**
     * One page of a section, or of a search when [DiscoveryRequest.query] is not blank.
     * 1-based pages; an empty list is the end.
     */
    suspend fun discoveryPage(request: DiscoveryRequest): DiscoveryPage
}

data class DiscoverySection(val key: String, val titleRes: StringResource)
data class DiscoveryRequest(val section: DiscoverySection?, val query: String?, val page: Int)
data class DiscoveryPage(val entries: List<TrackSearch>, val hasNextPage: Boolean)
```

`TrackerManager.discoveryTrackers(): List<Tracker>` returns the logged-in trackers that
implement `TrackerDiscovery` and have at least one section, so both the ViewModel and the UI
read one answer. (Logging out removes a tracker from the list; the ViewModel falls back to the
first remaining one.)

Implementations are per tracker, because every API differs. AniList comes first (its GraphQL
`Page` query already has `media` with `sort: [TRENDING_DESC]`, `[POPULARITY_DESC]`,
`[SCORE_DESC]`, plus `search`), then other trackers where their API offers a listing. A tracker
that can only search can still implement the interface with `discoverySections = emptyList()`
and is then not offered - that is the capability check working, not a special case.

Tracker entries are converted to `TrackSearch` by each tracker's existing mapper so the sheet
and the list have one entry model.

### The tab's UI

```
+--------------------------------------------------+
| Search                                             |
| [ AniList ] [ MangaBaka ] [ Kitsu ]                |  chip row, logged-in discoverers
+--------------------------------------------------+
| Trending                                           |
|  [cover] Title        [cover] Title                 |
| Popular                                            |
|  [cover] Title        [cover] Title                 |
+--------------------------------------------------+
```

- The list is a `LazyVerticalGrid` of covers grouped by section headers (two columns, like the
  library's grid). Each section shows its first page; a "more" row at the end of a section pages
  the rest in. Alternative display modes are out of scope for v1.
- A non-blank search query replaces the sections with a single result group, paged as the user
  scrolls. Clearing the query returns to the sections.
- The chip row is omitted when only one tracker is available.

### The detail sheet

`ModalBottomSheet` with the entry's cover, title, authors/artists, status and start date, tags,
summary (scroll-bounded), the tracker's badge, and two actions:

- **Add to library** - the primary action (see below).
- **Open on tracker** - the entry's `tracking_url` in the browser.

### Add to library

1. Read `sourcePreferences.pinnedSources().get()` and the visible sources.
2. If no pinned source is enabled, the sheet shows an inline hint ("Pin some sources first")
   with a button that switches Browse to the Sources tab. No search is started.
3. Otherwise set `globalSearchPinnedState()` to `SourceFilter.PinnedOnly` and
   `backStack.add(GlobalSearchRoute(query = entry.title))`.

The Discovery screen does not favourite anything itself; the existing Global Search result flow
does, with its usual duplicate and migration handling.

### State

`DiscoveryViewModel : StateViewModel<State>` holds:

```kotlin
data class State(
    val trackerId: Long? = null,
    val query: String = "",
    val sections: List<DiscoverySectionUi> = emptyList(),   // each with its paging state
    val search: PagingState = PagingState.Idle,
)
```

- Selected tracker and expanded sections survive configuration changes through the ViewModel;
  the selected tracker id is remembered in a `__APP_STATE_` preference so the tab reopens where
  it was left.
- Loading is per section and per search, on `Dispatchers.IO`; results are keyed by
  (tracker, section, page) so a late answer for a deselected tracker is dropped (a request
  token, the same guard the novel reader uses).

### Errors and content

- A failed section shows an error row with **Retry**; other sections keep loading (one
  tracker's failure is not the tab's).
- Not logged in to any tracker: an empty state with a button to the tracker settings.
- Adult entries are hidden while the user's content-warning setting excludes NSFW, matching how
  extensions are filtered. What marks an entry adult is the tracker's own signal (AniList's
  `isAdult`, an adult tag elsewhere), decided in each implementation.
- `TrackerDiscovery` calls use the tracker's own client, so the existing auth interceptors and
  rate limits apply.

## Files

| File | Change |
|------|--------|
| `app/.../ui/browse/discovery/DiscoveryTab.kt` | new: TabContent, screen |
| `app/.../ui/browse/discovery/DiscoveryViewModel.kt` | new: state, paging, tracker selection |
| `app/.../ui/browse/discovery/DiscoveryEntrySheet.kt` | new: detail sheet + add flow |
| `app/.../presentation/browse/discovery/` | new: grid, section header, chip row components |
| `app/.../data/track/TrackerDiscovery.kt` | new: capability interface + request/page models |
| `app/.../data/track/anilist/Anilist.kt` (+ api) | implement discovery for AniList |
| `app/.../data/track/TrackerManager.kt` | `discoveryTrackers()` |
| `app/.../ui/browse/BrowseTab.kt` | add the tab |
| `app/.../domain/source/service/SourcePreferences.kt` | last-selected discovery tracker key |
| `i18n-kmk/.../base/strings.xml` | KMR strings |

## Testing

- Pure policy in an Android-free file, asserted by a harness: which trackers qualify, chip
  selection falling back after logout, section request keys, pinned-source resolution for the
  add flow (pinned present / none), entry filtering by adult flag.
- Unit tests in `app/src/test` for the ViewModel: a late page for a deselected tracker is
  dropped, a failed section does not cancel others, clearing the query restores sections.
- Tracker HTTP clients are not unit-tested here (they need live accounts), matching the rest of
  `data/track`.

## Open questions

- Which trackers besides AniList have a usable public listing endpoint - resolved per tracker
  during implementation; the capability interface makes each one additive.
