# app/ Module

The monolithic application module containing UI, domain, data services, and DI wiring. Organized by fork origin (5 package roots), not architectural layer.

## Package roots

| Root | Origin | Content |
|---|---|---|
| `eu.kanade.tachiyomi.*` | Original Tachiyomi | Activities, screens, widgets, DI, data services |
| `eu.kanade.domain.*` | Tachiyomi refactor | App-level domain interactors |
| `eu.kanade.presentation.*` | Compose migration | Compose screens, components, theme |
| `exh.*` | TachiyomiSY/ExHentai | E-Hentai, MangaDex, recommendations |
| `mihon.*` | Mihon upstream | Migration, upcoming, Shizuku |

## App identity: launcher icons and custom names (KMK)

`AppIconManager` (`data/personalization/`) owns the **exactly-one-enabled launcher alias**
invariant and runs `sync()` from `App.onCreate`. Android cannot change an installed app's icon or
label at runtime: the launcher reads both from the component it starts. Built-in icons are
therefore `<activity-alias>` entries in `AndroidManifest.xml`, all targeting `MainActivity`;
`MainActivity` itself carries no `MAIN`/`LAUNCHER` filter.

Adding a built-in icon means three edits, no behaviour code:

1. an `<activity-alias>` named `.ui.main.MainActivity<Name>` with its own `android:icon` and
   `android:roundIcon`, `android:enabled="false"`;
2. a mipmap resource for it (an `adaptive-icon` reusing `@drawable/ic_launcher_foreground`);
3. one `AppIconDefinition` entry in `AppIconCatalog.kt`, carrying its mipmap name, preview, theme seed and KMR label.

**Icon-matched theme (KMK).** Each catalog entry's `themeSeed` feeds the `Match app theme to icon` switch (`UiPreferences.matchThemeToIcon()`): `TachiyomiTheme` then generates the app scheme from the selected icon instead of the chosen theme. It deliberately does not use the system dynamic palette even on Android 12+, because that palette follows the wallpaper rather than the app icon; materialkolor generates it on every API level, so Android 10 (and the app's lower minSdk) is covered. The seed is read through `Preference.collectAsState`, so picking another icon or flipping the switch re-themes immediately, while an explicitly passed `appTheme` (the theme picker's previews) bypasses the override.

`AppIconManager` maps that resource-only catalog to `ComponentName`s; `AppIconCatalogTest` and
`AppIconResourceTest` keep the catalog, aliases, adaptive icons, and labels in sync. The default
Hyoukan artwork is **Frozen Book**. The themed alternates (Midnight, Sakura, Ocean, Ember, Paper,
Nebula, Matcha, Sunset) are full artwork variations: each keeps the open book but replaces the
crystal with a glyph that matches its name (crescent, blossom, droplet, flame, paper plane, ringed
planet, tea leaf, sun) and gives the background matching scenery and a matching palette. They must
stay distinct artwork, never palette-only variants that reuse the Frozen Book foreground with a
different background colour. `paper_blue` restores the pre-redesign blue Paper artwork as its own
choice beside `paper`. `legacy_houri` deliberately
retains the old pineapple through dedicated `*_legacy` foreground/background/monochrome resources —
do not replace those when updating the default branding. The debug/beta build variants use darker
foregrounds for their light backgrounds. The complete Frozen Book mark uses a shared **0.82 scale**
and **1.5-unit downward optical offset** in every vector and exported raster; preserve that sizing and
visual centering rather than bounding-box centering its individual shapes. An emblem that does not
fill the same optical box as its siblings gets a nested `<group>` around the emblem paths only -
never around the book - bringing it to roughly 24.4 viewport units tall (at most 31.7 wide) with its
bottom near y=34.5, so every alternate reads with the same weight above the shared book.

Arbitrary user images cannot replace the installed launcher icon — resources are immutable. The
custom path therefore pins a `ShortcutInfoCompat` launcher shortcut carrying the image and the
custom name (`pinCustomShortcut`), and the UI says so. Any built-in icon can instead be selected as
a direct-resource shortcut preset. Its stable catalog id lives in `pref_app_custom_icon_preset`;
preset selection never calls `apply()` or changes the enabled launcher alias. Shortcut artwork
precedence is valid preset → retained imported image → Glacier, and picking a new image clears the
preset. `customAppName` is also shown in `LogoHeader`.

**Never derive the alias package with `Class.getPackageName()`.** That is a Java 9 API Android's
runtime does not implement on some releases — on API 30 it throws `NoSuchMethodError: No virtual
method getPackageName() ... in class java.lang.Class`, and because `LogoHeader` resolves
`AppIconManager` during composition, it takes the More tab down with it. Use the class's own name
instead: `MainActivity::class.java.name.substringBeforeLast('.')` is available on every API level
and is exactly the package the manifest aliases sit in.

**The custom name is in-app only.** Android has no runtime API to rename an installed app's launcher
entry, and nothing in this code tries to: `customName` is a SharedPreferences string shown by
`LogoHeader` and used as the pinned shortcut's label. Never wire it into a future "rename the app"
attempt — the only supported path is another activity alias with its own fixed label. The picked
custom image is stored twice: `launcher_icon_source.png` (bounded to 1024 px, full aspect) and the
square `launcher_icon.png` derived from it, so the Crop/Fit choice can be reapplied without asking
for the image again.

## Discord RPC artwork (KMK)

`DiscordExternalAssetConverter` converts public cover/icon URLs through Discord's
`applications/{id}/external-assets` endpoint and supplies the returned `mp:external/…` path to
**both** `large_image` and `small_image`. Although Discord's generic activity docs describe raw URL
support, raw URLs are not reliable on this user-gateway RPC path. Do not pass them through as a
fallback, and do not treat the converter's returned `mp:` string as a JSON response: the old parser
did exactly that and discarded every successful conversion (issue #71).

The endpoint accepts the same raw user token used for the gateway. Cache successful conversions,
leave failures retryable, close responses, and never log tokens, cover URLs, or response bodies.
Incognito cover stripping must remain upstream of conversion so private artwork URLs are never
sent to Discord. The static Hyoukan artwork lives at
`.github/readme-images/app-icon.png` (1024 px) in `PineappleTwilight/hyoukan`.

## Baked-in Komga source (KMK)

`app/src/main/java/eu/kanade/tachiyomi/source/online/all/komga/` — a self-hosted Komga server
(https://komga.org) as a built-in source, registered in `AndroidSourceManager`'s builtins map under
`exh.source.KOMGA_SOURCE_ID` (no catalog extension needed; the Keiyoushi Komga extension
coexists — the app's Komga enhanced tracker accepts both FQCNs, so either source binds to it).

| File | Concern |
|------|---------|
| `Komga.kt` | The `HttpSource` + `TextSource` + `MixedContentSource`/`EntryTypeSource` + `EpubArchiveSource` + text capability interfaces; browse/chapters/pages REST; epub chapter routing |
| `KomgaClient.kt` | One OkHttp client: per-request `X-API-Key` interceptor + Basic `Authenticator` (never re-authenticates, never answers a foreign host's challenge), `Dns.SYSTEM` (Komga servers are often IP-addressed; DoH would break that) |
| `KomgaDto.kt` | kotlinx-serialization DTOs (server sends more; unknown keys are ignored) |
| `KomgaPreferences.kt` | Keys on the standard `source_$id` file; `serverBase()`/`displayName()` |
| `KomgaEpubAdapter.kt` | Downloads the EPUB to `cacheDir/komga/<bookId>.epub.cache` (keyed on the server's `fileHash`), then serves it through `EpubTextSource`/`EpubResourceServer` — the same stack as the local source's epub half |
| `DownloadableTextSource` (in `data/download/`) | The optional seam that lets a book chapter be **downloaded** as its source file instead of pages. Komga implements it; the downloader writes `<chapter dir>/book.epub`, and `DownloadedBookPageLoaderProvider` opens that file through `DownloadedEpubTextSource` so a downloaded book reads offline. Never wrap the result in CBZ — an EPUB in a CBZ is not a book |

**URLs are stored absolute** (`$server/api/v1/series/<id>`), matching the Keiyoushi extension's
storage format: the enhanced tracker GETs `manga.url` directly, and this source's library entries
interoperate with the extension's. Chapter urls carry the book id; `KomgaEpubAdapter.bookIdOf`
parses it out wherever it is needed.

**Delegated Komga (issue #69)**: when the Keiyoushi Komga extension is installed *and* the
"delegated sources" preference (`DelegateSourcePreferences.delegateSources()`, Settings → Advanced →
Developer tools) is on, `AndroidSourceManager.toInternalSource` substitutes `Komga(context, id, lang)`
under the extension's own source id — same id, same `source_<id>` prefs, same absolute urls, so
settings, library entries and the tracker carry over and EPUB books open in the book reader. Matched
on the extension's *package* (`KOMGA_EXTENSION_PACKAGE`). The switch is read at source-map build
time, so flipping it needs a restart.

**Entry typing**: `entryTypeOf` deliberately answers null (a series may mix books and comics);
`detectBookEntry` probes the book's `mediaProfile` — `EPUB` and *not* Divina-compatible means the
book reader claims the chapter, everything else goes to image pages. The host's explicit-user-first
precedence (`PageLoaderFactory.isBookEntry`) sits above both.

**Ported extension options (KMK).** The source's settings screen carries the Keiyoushi Komga
extension's options under the extension's own keys — `KomgaSettingKeys` in
`KomgaPreferences.kt` — because delegation substitutes this source under the extension's id and
reads the same `source_<id>` file: a value set in the extension applies here unchanged.
`Chapter name template` (`KomgaChapterNameTemplate`, pure) renders `{title}`, `{seriesTitle}`,
`{number}`, `{createdDate}`, `{releaseDate}`, `{size}`, `{sizeBytes}` with the extension's grammar
(`$` escapes a brace; an unknown placeholder is refused by the dialog). Its default is this
source's historical `{number} - {title}`, **not** the extension's `{number} - {title} ({size})`,
so an update does not append a file size to every existing chapter name; `{title}` alone is the
"remove the number prefix" setting. `Scanlator seperator` (the extension's spelling) joins
translator credits, `,` as `", "`. `Default libraries` narrows `getSeriesPage` with repeated
`library_id` parameters; its choices come from the `library_list` cache, filled by the screen's
"Reload libraries" row (or once on first open), never by a fetch during screen construction.

## Key directories

| Path | Purpose |
|------|---------|
| `eu.kanade.tachiyomi.ui.*` | Nav3 routes + screen composables; ViewModels in `ui/` |
| `eu.kanade.presentation.*` | Compose UI (screens, components, theme) |
| `eu.kanade.tachiyomi.di/` | AppModule, PreferenceModule |
| `eu.kanade.domain/` | DomainModule, KMKDomainModule, SYDomainModule |
| `eu.kanade.tachiyomi.data.*` | Infrastructure: backup, download, sync, track, coil |
| `exh/` | E-Hentai/ExHentai features (see exh/AGENTS.md) |
| `mihon/feature/` | Self-contained feature modules (migration, upcoming) |

## Library updates

`LibraryUpdateJob` delegates entry scheduling to the Android-free `LibraryUpdateScheduler`. Entries
are visited round-robin across sources, five at once overall and two per source in the update job
(the scheduler defaults to one per source, which keeps a source's entries strictly in queue order).
Do not flatten the source groups into independently scheduled entries without a per-source
allowance: overlapping challenges clear or replace one another's `cf_clearance`, reopening the
visible Cloudflare popup for every entry (issue #121). `LibraryUpdateHarness` pins the scheduling
contract without Gradle, and `LibraryUpdateSchedulerTest` covers it in the unit-test suite.

The update notification is a release summary, not a chapter dump:
`LibraryUpdateNotificationPolicy.notifiableReleases` keeps one entry per chapter number and drops
decimal releases (issue #205). Two scanlators uploading the same number raise one alert, and a 10.5
split or extra still lands in the library and the updates list without a notification. The rule is
generic over the item (the notifier passes `Chapter::chapterNumber` / `Chapter::isRecognizedNumber`)
so `LibraryUpdateNotificationHarness` asserts it offline; `LibraryUpdateNotificationPolicyTest`
covers the Chapter call site.

The end-of-run timing report (`UpdateTimings`) splits each source's total into the source round trip
and the local sync, so a multi-hour update can be attributed from logcat (issue #181). Keep the
split when changing the update path: without it the report only says which source was slow, not
whether the network or the database was.

## Global search and achievements

- Global search gives each source request a 30-second deadline through `requestGlobalSearchPage`.
  A timed-out or broken extension becomes an error row instead of remaining `Loading` forever;
  successful sources still publish independently. `GlobalSearchRequestTest` pins the deadline.
- A top-bar filter row must bound anything that fills its height. `VerticalDivider` fills its
  max height, and Scaffold measures the top bar with a bounded height (since #190), so a bare
  divider stretched the Global Search toolbar to the whole screen and hid every source row
  (issue #193). Give it an explicit height, e.g. `FilterChipDefaults.Height`.
- The Settings achievements catalogue splits cards into independent two-card `CustomPreference`
  rows. `PreferenceScreen`'s outer `LazyColumn` then composes only visible rows; never replace this
  with one `FlowRow` containing the whole catalogue, which also starts every off-screen animation.
  The active daily/weekly draw is ordered first with `orderActiveAchievementsFirst`, and
  `RotatingAchievementPoolTest` verifies epoch redraws and same-period stability.
- Achievement policy that decides something a user sees lives in Android-free files so the offline
  harness can assert it: `ReadingStreak.kt` (the streak rule shared by the unlock check and the
  progress bar), `RotatingAchievementTargets.kt` (rotating targets shared by the unlock and the UI)
  and `presentation/.../AchievementEggs.kt` (Konami and rapid-tap matchers). Run them with
  `scripts/kotlinc-check/run-harness.sh AchievementPolicy` and `AchievementEgg`.

## Dependency injection

Primary: **Metro** (`dev.zacsweers.metro`). `AppGraph` (`mihon/app/di/AppGraph.kt`) exposes typed accessors; resolve via `context.appGraph.x`, `globalAppGraph.x` (non-Context classes), or constructor `@Inject`. ViewModels: `@AssistedInject` + nested `@AssistedFactory` (`@ContributesIntoMap(AppScope)`), resolved with `viewModels<T> { graph.viewModelFactory }`. New bindings go through `@Inject` constructors / `AppBindings` — **not** Injekt.

Legacy Injekt modules (still loaded in `App.onCreate`, kept only for remaining keep-sites + the extension bridge — do not extend):
1. `PreferenceModule` – preference stores
2. `AppModule` – infrastructure singletons (DB, network, downloads)
3. `DomainModule` – core domain interactors + repos
4. `KMKDomainModule` – Komikku-only (library update errors)
5. `SYPreferenceModule` – SY/ExH preferences
6. `SYDomainModule` – SY domain (metadata, merge, feed)

## Screen pattern

Nav3 route + screen composable in `ui/`, Metro `ViewModel` in `ui/`, content composable in `presentation/`:
- `LibraryTab.kt` → `LibraryViewModel.kt` → `presentation/library/`
- `MangaScreen.kt` → `MangaViewModel.kt` → `presentation/manga/`
- `ReaderActivity` uses `ReaderViewModel` (AndroidX ViewModel)

**Browse is Discovery; Sources is the old catalogue page.** `TopLevelRoute.Discovery` (nav label
Browse, icon `anim_browse_enter`) renders `DiscoveryPage`; the tabbed
sources/feed/extensions/migration page is `TopLevelRoute.Sources`, whose `TabbedScreen` lays its tabs
in one scrollable row that hides on scroll. Which of the two owns the bar entry, and where History
sits, follows `DiscoveryNavMode` (`NavTabPolicy`), switched by
`UiPreferences.discoveryOwnNavEntry()` (Appearance → Navigation bar, default off = classic):
`SEPARATE` (on) puts History `IN_MORE` and gives Discovery its own entry; `CLASSIC` (off) makes
History `REQUIRED`, folds Discovery `IN_SOURCES` (a tab of `BrowseTab` again) and pins Sources
visible. Keep both storage keys (`browse` = Discovery, `sources` = the catalogue page) when talking
to nav preferences, and never persist the mode's forced tabs into the stored hidden set (mutations
go through `parseStoredHidden`/`serializeStoredHidden`), or a layout switch would rewrite the user's choices.

## Controller delegation (2026-11 structural rewrite)

State-heavy ViewModels hold state, thin intent methods, and wire **controllers**; business logic
lives in the controller, which takes scope + dependencies + accessor lambdas and never an Android
Context of its own beyond what the concern needs. Conventions the splits established:

- Controllers sit beside their VM (`ui/library/controller/`, or flat in the same package:
  `ui/manga/ChapterActionsController.kt`, `ui/reader/ReaderImageActions.kt`,
  `data/download/DownloadFileOps.kt`); class + moved top-level helpers are `internal`.
- The VM constructs the controller once with `provide* = { … }` accessors for its own state,
  an `updateState`/`sendEvent` lambda for writes, and keeps public intent methods as one-line
  delegations so the screen-facing API never changes.
- Result types moved out of a VM become top-level in the controller's file and keep the old
  public visibility (interface members cannot be `internal`): `ReaderSetAsCoverResult`,
  `ReaderSaveImageResult`.
- Large composables split the same way by concern into co-located section files
  (`TrackInfoDialogHomeItems.kt`, `MangaScreenActions.kt`, `SettingsEhDialogs.kt`,
  `NovelFontPickerDialog.kt`): helpers become `internal`, marker islands (`// KMK`, `// SY`)
  move WHOLE — never cut an island open.
- Files assessed-and-left deliberately: `ReaderActivity`/`NovelWebViewer` (already
  concern-separated per their AGENTS.md, private-member coupling), `App.kt` (bootstrap
  linearity is the structure), DI assembly (`AppGraph`).


## Settings framework

Modular preferences with automatic UI wiring — full guide:
`app/src/main/java/eu/kanade/presentation/more/settings/framework/AGENTS.md`.

- Store base: `SettingKey`/`SettingsRegistry` (`core:common`); UI: `SettingDefinition`,
  `SettingRow`/`toItems`, `GenericSettingsScreen`; screen registry: `SettingsCatalog`.
- A preference subtitle is a `String.format` template. Build it through
  `formatPreferenceSubtitle` (`presentation/more/settings/PreferenceSubtitle.kt`), never with a
  direct `format`: a literal `%` in a translation or a plugin name is read as a conversion and
  crashed the settings screen (issue #206).
- New setting = key in `*SettingKeys` + definition in `*SettingsHost` + host list entry.
- New screen = register in `SettingsCatalog.searchableScreens` AND `SettingsMainScreen.items`.
- Pilot: webhooks (`WebhookSettingKeys`, `WebhookSettingsHost`).

## Backup & restore

Code in `eu.kanade.tachiyomi.data.backup.{create,restore}`:
- Creation **streams too** (issue #129): `BackupStreamWrite` frames one field-1 entry at a time and
  `streamInInputOrder` bounds production to eight entries, so custom covers never accumulate into a
  library-sized `Backup` or encoded byte array. `BackupFileValidator.validate` is suspend and uses
  `decodeMetadata` plus `decodeEntries(...).collectTrackerSyncIds()` rather than `decode(uri)`;
  otherwise validation recreates the same OOM after the write. `BackupCreator` catches OOM separately,
  removes incomplete output on creation or validation failure, and reports it as an `IOException` with
  the original cause. Restore validation runs through `launchIO` and rethrows `CancellationException`.
- A restore **streams the file**: `BackupDecoder.decodeMetadata` walks the entries by length to
  count them and hands back everything else, and `decodeEntries(uri, include)` yields one
  `BackupManga` at a time, skipping rejected ones by length (`BackupReader.kt` walks the protobuf
  by hand; the wire format is unchanged, so old and new backups are both readable). Never call
  `decode(uri)` on a restore path — it materialises the whole library, which is the thing the
  streaming pass exists to avoid. `decode(uri)` is for the integrity check, which needs every
  entry's trackers.
- Entry order is a **classification**, not a sort: `restorePhaseOf` returns NEW / EXISTING / MERGED
  and `BackupRestorer` walks the file twice to realise it. Sorting would mean holding every entry
  to order it.
- `MangaRestorer.restore` takes a **list** and opens **one transaction for the chunk**, falling
  back to entry-by-entry in `BackupRestorer` if the batch throws. One transaction per entry was
  ~15 000 commits on a large library; see `restore`'s own comment.
- The per-entry fetch-interval recompute (schedule-less backups: every Mihon-format one) reads the
  **backup's own chapter list**, not the table — `FetchInterval.toMangaUpdate` takes the chapters
  as a parameter for exactly this caller; reading them back re-fetched every row just written.
- `PreferenceBackupCreator` snapshots `preferenceStore.getAll()` → typed `BackupPreference`
  list; always drops `__APP_STATE_`, drops `__PRIVATE_` unless user opts in.
- `PreferenceRestorer` type-switches values back; remaps category IDs; special-cases
  `LibraryPreferences`/`DownloadPreferences` category key sets + `SourcePreferences.PINNED_SOURCES_PREF_KEY`.
- Key renames require a `mihon.core.migration.Migration` (`MigrateUtils.replacePreferences`);
  backup files match on raw key strings, so framework `SettingKey` values must stay stable.
- Per-manga MTL/upscale toggles are the nullable `BackupManga` fields 619/620, not raw
  `…_$mangaId` preferences: a fresh restore assigns new ids. `restorePerMangaSettings` rebinds
  them to that id, and a missing legacy field must not clear an existing choice. Generic preference
  backup/restore excludes both relocated key families so an old id cannot land on an unrelated entry.
- Post-restore bookkeeping: `LibraryUpdateJob.startNow` is gated on `RestoreOptions.updateLibrary`
  (default **on**; UI row is `RestoreOptions.updateLibraryEntry`, rendered in its own section
  because it is a follow-up, not backup content — it never counts towards `canRestore()`).
  `restore()` folds the WAL in a `finally` (`DatabaseHandler.checkpoint()` — outside any
  transaction), `fromBooleanArray` reads WorkManager input with `getOrNull` fallbacks so stale
  input from an older build resumes instead of crashing, and the restore screen validates on
  `screenModelScope.launchIO` because the validation decodes the whole file.
- `restoreManga` flushes the partial `pendingEntries` chunk **after the second pass, before the
  merged entries**: `restoreEntries` clears the buffer in its `finally`, so a merged chunk
  written with a partial buffer still pending used to silently drop the tail of the library
  (everything when `entries.size % 250 != 0`) and stop the progress bar short of 100%.
- Cross-app export (issue #194): the backup schema has diverged from Mihon's - its 114/115 and
  the chapter's 14 are alt titles, banner and volume, which this fork writes as next update,
  fetch interval and bookmark colour, so a Hyoukan backup fails Mihon's decode ("backup is
  corrupted"). `data/export/LibraryBackupFormat` writes only the field numbers both apps agree
  on, plus the target's own extras (106/109 for Komikku, 113 for Mihon), and
  `LibraryInteropExporter.exportBackup` streams it. Do not "fix" the native backup by
  renumbering our fields: that breaks every existing Hyoukan and Komikku backup.
- The same divergence breaks the other direction, so `BackupReader.readEntry` runs
  `removeForeignFieldShapes` (`BackupEntryCompat.kt`) before decoding: it drops only the foreign
  wire shapes at the shared numbers (114/115, chapter 14) and returns the entry bytes unchanged
  when there are none. The foreign values have no column here and are deliberately not
  remapped; Mihon's 113 (next update) still reads as this fork's last update.

## Database maintenance and recovery

- `DatabaseMaintenanceManager` never restores, renames, deletes or raw-copies the live database.
  A corrupt startup check opens `DatabaseRecoveryActivity`; accepting writes a pending marker and
  quits, and `App.onCreate` calls `restoreRequestedDatabase` before the graph can open SQLDelight.
  Do not move that restore behind a live driver or delete `-wal`/`-shm` while it is open.
- Rolling backups and `prepareSnapshot` use `VACUUM INTO` on the app's existing driver. SQLite
  produces the consistent snapshot; a WAL checkpoint followed by `File.copyTo` is not equivalent
  because later commits can race the copy. `DatabaseExporter` deletes the private snapshot afterward.

## Local download deletion (KMK)

`DownloadProvider.findChapterDirs` must resolve a local chapter's stored `manga/folder` URL even
when the title-derived manga directory is absent. That directory is only the preferred lookup;
falling back to the local-source root is what lets delete actually remove non-custom-root files.
Do not restore an early return before the local fallback.

## Preprocessing queue (KMK)

Downloaded chapters are translated and/or upscaled in the background through one persisted queue
(`data/download/preprocess/PreprocessQueueStore`, a JSON file), drained by two WorkManager queue
workers: `TranslationWork` and `DownloadUpscaleWork`, one task per run, rescheduling themselves
while their kind has work. The enqueue points are in `Downloader`; the rules (FIFO per kind, one
task per chapter+kind, retry budget, pause, Wi-Fi/charging gate) are in
`PreprocessQueuePolicy`, asserted by `PreprocessQueueHarness`. Wi-Fi and charging are WorkManager
constraints on the workers, set by `PreprocessScheduler`. The queue UI lives in the Downloads
toolbar (`PreprocessQueueAction`) and its toggles in Settings → Downloads.

The chapter's cached preprocessing is shared with the reader, and both caches keep their own limits (the upscale cache's size cap and TTL, the chapter cache's retention). No queue-specific eviction policy was added: a task must never make the reader's open chapter the eviction victim, so any future eviction work has to keep the reader's chapter pinned.

## Library imports (KMK)

Resumable imports of another service's library export — MangaBaka by default, plus
Kototoro/Usagi/Aniyomi behind the `libraryInterop` opt-in; any service through one
adapter. Code in `mihon/feature/libraryimport/` (app) + `tachiyomi/domain/importer/` (models,
repository interface, interactors); Settings → Data and storage → **Library imports**.

- **An import entry is a shell, never a manga row.** `ImportEntry` lives in the import session's
  JSON, not in `mangas`, so nothing can open it in the reader or list chapters for it. It becomes
  real only when the reader matches it to a source (`MigrateImportEntryUseCase`).
- **Generic by adapter.** `LibraryImportAdapter` (`data/`) parses one export format;
  `LibraryImportAdapters` is the registry. Adding a service = one adapter + a line in the registry.
  Parsed entries carry `trackingLinks` (`ImportTrackingLink`: app tracker id + remote id + state),
  so auto-tracking is not MangaBaka-specific.
- **MangaBaka ships two title shapes and both must parse.** The library API has a `series` object
  with `titles` as an array of `{title, language, traits}`; the site download (`schema_version: 2`)
  has no `series` at all, moves the series id to `source.mangabaka`, and writes `titles` as one
  `{primary, native, romanized}` object. `MangabakaExportTitles` (custom serializer) accepts both,
  and the importer resolves the id from either `series.id` / `entry.series_id` / `source.mangabaka`.
  The export is huge but every row is one of those two shapes; a new key there is ignored, not a
  reason to loosen the DTOs. The site export also omits covers: opening its session runs
  `ImportCoverEnrichment`, which looks up only missing covers through MangaBaka's public series
  endpoint and persists each through `SetImportEntryCover` / the repository's atomic entry update.
  Existing covers cost no request, failures leave the shell usable, and no whole-session save can
  overwrite a concurrent skip/import decision.
- **Persistence is one JSON file** (`ImportSessionStore`, `filesDir/library_imports/sessions.json`)
  behind `ImportSessionRepository`, written through a temp file + rename and mutated under one
  mutex. Resumability is the `importedEntryIds` / `skippedEntryIds` sets; re-importing the same
  export (same adapter + same entry-id list) continues the existing session instead of duplicating.
- **The migration flow is the import screens themselves**: session list → session
  (`ImportSessionScreen`, the "fake entries") → `ImportEntrySearchScreen` (a `SearchViewModel`
  subclass reusing `MigrateSearchScreen`) → `MigrateImportEntryDialog` → `MigrateImportEntryUseCase`,
  which fetches the target from its source, favorites it, marks chapters read up to the export's
  progress (recognized numbers only), copies the note, and inserts the tracking row **locally**
  (no upload — the next tracker refresh adopts the service's values). An existing track for that
  tracker is never replaced, and an entry already in the library keeps its `dateAdded`.

## Theme system

19 named color schemes extending `BaseColorScheme`. KMK adds cover-based dynamic theming via `DynamicMaterialExpressiveTheme`.

## Fork markers

All Komikku additions wrapped in `// KMK -->` ... `// KMK <--`. SY additions in `// SY -->` ... `// SY <--`.

## Onboarding feature gates (KMK)

`AppFeature` (`domain/.../feature/model/`) is the one catalogue of optional capabilities.
`AppFeaturePreferences` stores the 18+ master gate (app state, never restored from a backup) and one
availability switch per feature (a normal preference, so it is backed up), and
`AppFeaturePolicy.isActive` is the only rule combining them. Off means **disabled and hidden,
never deleted**: the feature's own switches and data stay, and callers read an effective value
(`ExhPreferences.isHentaiActive()`, `AppFeaturePreferences.gated(...)`, `AppFeature.isActiveNow()`)
instead of overwriting the feature's preference.

Adding a feature: one `AppFeature` entry, its copy in
`presentation/more/onboarding/FeatureCatalog.kt`, and a gate at every surface. Settings screens
implement `SearchableSettings.isEnabled()` (the hub and settings search both filter on it);
individual rows use `PreferenceDependency(appFeaturePreferences.gate(feature))`; services check
`appFeaturePreferences.isActive(feature)` before starting work.
`scripts/kotlinc-check/harness/AppFeaturePolicyHarness.kt` pins the policy.

The choices are edited only by re-running onboarding (Settings → Advanced → Onboarding) - there is
deliberately no separate settings screen. `AdultContentGateMigration` turns the 18+ gate on for
existing installs so an update never takes adult features away.

## Crash diagnostics

- An ANR verdict is not in logcat or the in-app ring: system_server writes the reason and the
  main-thread trace into ActivityManager's process exit history
  (`getHistoricalProcessExitReasons`) and the crash buffer. `CrashLogUtil.dumpSystemLogs` reads
  them, and the regular dump now appends the exit history too. Do not diagnose a "stopped
  responding" report from a dump that has no exit-history section - an empty log ring is not
  evidence of anything.
- The "has stopped responding" reports (#195, #201) are main-thread stalls, so any DB,
  chain-merge or extension work launched from a screen's `viewModelScope` must move to
  `launchIO`/`withIOContext`. The EH duplicate-chain resolution was running on the looper.
- The 2026-12-23 ANR trace caught `FeedViewModel.recomputeEnhancementLists` on the looper inside
  `FeedEnhancements.normalize` → `Regex.compile` (a fresh ICU pattern per title comparison in
  `Suggestions.build`, quadratic in feed results × library/history seeds). Feed enhancements keep
  one compiled pattern, precompute the seeds, and run the snapshot DB read plus scoring on IO;
  `FeedEnhancementsHarness` asserts the cost so the regex-per-call regression cannot return.

## Conventions

- Logging: `xLogE()` / `xLog()` from `exh.log` for KMK code; `logcat {}` for Mihon code
- Preferences: `eu.kanade.domain.*.service.*Preferences`, keys centralized in co-located
  `*SettingKeys` (see `settings/framework/AGENTS.md`); new UI rows via `*SettingsHost` definitions
- Strings: `KMR` + `i18n-kmk/` for Komikku-only features
