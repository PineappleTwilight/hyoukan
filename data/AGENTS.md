# data/ Module

SQLDelight database layer: 24 tables across 23 `.sq` files, 4 views, 75 migrations, 21 repository implementations. Package root: `tachiyomi.data.*`.

## Schema organization

**SQL files** in `src/main/sqldelight/tachiyomi/data/` (23 files, 24 tables):
- Core: `manga.sq`, `chapter.sq`, `history.sq`, `category.sq`, `manga_category.sq`, `manga_track.sq`, `source.sq`, `merged.sq`
- Search, feeds and stores: `saved_search.sq`, `feed_saved_search.sq`, `excluded_scanlator.sq`, `extension_store.sq`, `manga_recommendations.sq`, `series_group.sq`, `page_bookmark.sq`
- Error reporting: `libraryUpdateError.sq`, `libraryUpdateErrorMessage.sq`
- EH-specific: `eh.sq`, `eh_favorites.sq`, `search_titles.sq`, `search_tags.sq`, `search_metadata.sq`
- Fork (KMK/SY): `custom_manga_info.sq`

**Views** in `src/main/sqldelight/tachiyomi/view/`:
- `libraryView` – Manga + aggregated chapter stats + categories (UNION for merged source 6969)
- `updatesView` – Chapter updates with excluded scanlator awareness
- `historyView` – History + max read tracking + chapter count stats
- `libraryUpdateErrorView` – Error details with manga metadata

**Migrations** in `src/main/sqldelight/tachiyomi/migrations/`: `1.sqm` through `75.sqm`

## Repository implementations (21)

All in `tachiyomi.data.*`:
- `MangaRepositoryImpl`, `ChapterRepositoryImpl`, `CategoryRepositoryImpl`, `HistoryRepositoryImpl`
- `TrackRepositoryImpl`, `SourceRepositoryImpl`, `SavedSearchRepositoryImpl`, `FeedSavedSearchRepositoryImpl`
- `MangaMergeRepositoryImpl`, `UpdatesRepositoryImpl`, `ExtensionStoreRepositoryImpl`
- `LibraryUpdateErrorRepositoryImpl`, `LibraryUpdateErrorWithRelationsRepositoryImpl`, `LibraryUpdateErrorMessageRepositoryImpl`
- `MangaMetadataRepositoryImpl`, `FavoritesEntryRepositoryImpl`, `PageBookmarkRepositoryImpl`
- `RecommendationCacheRepositoryImpl`, `SeriesGroupRepositoryImpl`, `StubSourceRepositoryImpl`
- `CustomMangaRepositoryImpl` – user-edited manga metadata in `custom_manga_info` (KMK/SY table, migration 58); process-wide cache in front of the table because `Manga` snapshots edits in a `@Transient` initialiser

**Common patterns:**
```kotlin
// Simple query with mapper
handler.awaitOne { mangaQueries.getMangaById(id, MangaMapper::mapManga) }

// Reactive query (Flow)
handler.subscribeToOne { mangaQueries.getMangaById(id, MangaMapper::mapManga) }

// Transaction with partial update
handler.await(inTransaction = true) { updates.forEach { mangaQueries.update(...) } }
```

## Mappers (13)

Objects: `MangaMapper`, `ChapterMapper`, `CategoryMapper`, `HistoryMapper`, `TrackMapper`, `MergedMangaMapper`, `SavedSearchMapper`, `FeedSavedSearchMapper`, `SeriesGroupMapper`, `CachedRecommendationMapper`

Lambdas (KMK): `LibraryUpdateErrorMapper`, `LibraryUpdateErrorWithRelationsMapper`, `LibraryUpdateErrorMessageMapper`

## Column adapters

`DateColumnAdapter` (Long↔Date), `StringListColumnAdapter` (String↔List<String>), `UpdateStrategyColumnAdapter` (Long↔UpdateStrategy), `MemoColumnAdapter` (ByteArray↔JsonObject), `BlacklistColumnAdapter` (String↔List<String>, JSON — lossless; the shared ", "-joined adapter corrupts any key carrying a comma-space, which is how blacklisted chapters came back, issue #68; decode still reads legacy rows)

**tachiyomix 1.7 columns are additive (KMK).** The `chapter` and `manga` tables carry the 1.7 source fields beside the legacy columns (migration 75): chapters get `remote_scanlators`, `remote_volume`, `remote_number`, `remote_language`, `remote_content_access`, `remote_unlock_at`, `remote_note`, `remote_thumbnail`, `remote_stats`, `remote_has_music` beside `remote_scanlator` / `remote_chapter_number`; manga gets `remote_alt_titles`, `remote_banner`, `remote_language`, `remote_original_language`, `remote_content_rating`, `remote_rating`, `remote_reading_mode`, `remote_external_links`, `remote_extra_info`, `remote_trackers`, `remote_stats`. The legacy chapter pair is what every pre-existing query and view reads, so neither may be dropped without porting them all: `ChapterRepositoryImpl` writes both from the same domain `Chapter`, and derives the legacy values when only the 1.7 ones are supplied. `remote_scanlators` is JSON through `StringListJsonColumnAdapter` (a scanlator name may contain ", "). Manga `remote_status` stays the fork's `Long` (the 1.7 `MangaStatus` enum is an upstream-internal refactor with no extension-facing effect), so `Manga.status` remains a `Long` and `MangaStatus` only exists as a mapping helper.

**A JSON-encoded column cannot be matched by SQL text comparisons that assume the old encoding.** `libraryView` and `historyView` keep blacklisted chapters out of the badge and the History totals with `instr()` against `blacklisted_chapters`; after the blacklist moved to JSON those predicates matched nothing and every blacklisted chapter was counted again. Both views now test both encodings — `instr(col, '"key"')` for the JSON array and the old `', '||col||', '` form for legacy rows — in all three arms (non-merged, merged, history). Any future change to a column's encoding needs the views and migrations revisited in the same change, and `migrations/NN.sqm` must carry the recreated view body verbatim (no schema bump recreates a view by itself).

## SQL patterns

- **Coalesce updates:** `SET col = coalesce(:param, col)` for partial updates
- **UPSERT:** `INSERT ... ON CONFLICT DO UPDATE`
- **Sync-aware versioning:** Triggers increment `version` only when `is_syncing = 0`
- **Merged source handling:** All views use `UNION` for source ID 6969

## Key file

`DatabaseHandler.kt` / `AndroidDatabaseHandler.kt` – Core DB handler with coroutine dispatching

## Conventions

- After schema changes: create new `.sqm`, often add `// KMK` blocks in `.sq` / mappers
- Regenerate: `./gradlew :data:generateSqlDelightInterface`
- SQLDelight preserves filename underscores in generated query accessors: `extension_store.sq` → `extension_storeQueries`, `page_bookmark.sq` → `page_bookmarkQueries` (not `pageBookmarkQueries`).
- Views require full `DROP + CREATE` (SQLDelight limitation)
