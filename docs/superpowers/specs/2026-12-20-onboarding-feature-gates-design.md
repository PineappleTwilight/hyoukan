# Onboarding expansion: 18+ gate and feature toggles

Date: 2026-12-20
Status: implemented (pending a Gradle build and on-device verification)
Area: `app` (`presentation/more/onboarding`, `mihon/feature/featureflags`, settings screens), `domain` (preference keys), `i18n-kmk`

## Context

Onboarding today is five steps: theme, storage, achievements, permissions and guides
(`OnboardingScreen` in `eu.kanade.presentation.more.onboarding`). It configures the app but never
asks what the person wants the app to *be*: there is no age gate for the adult surfaces (E-Hentai /
ExHentai, the chapter-completion "moan" sounds, NSFW extension warnings, adult Discovery entries,
moan-themed achievements), and every Hyoukan-only feature is always present in the UI.

The app already has the pieces this needs: `SearchableSettings.isEnabled()` is filtered by both the
settings hub and the settings search index; `Preference.dependsOn` / `filterVisible()` hide rows;
and onboarding can be re-run from Settings → Advanced → Onboarding.

## Goals

- Onboarding asks "are you 18 or older?" (a switch, off by default on a fresh install).
- With the gate off, every adult surface is disabled and hidden.
- The NSFW category has individual sub-toggles (E-Hentai/ExHentai, chapter completion sounds,
  NSFW extension content, adult Discovery entries, adult achievements) that only appear when the
  master gate is on.
- Onboarding also offers per-feature toggles for the major Hyoukan-only features.
- Off means **disabled and hidden, with data and settings kept**. Turning it back on restores the
  feature and everything it had.
- The choices are changed later by re-running onboarding; no new settings screen.

## Non-goals

- Parental controls, PINs or device authentication on the age gate.
- Deleting any data when a feature is turned off.
- Build-time removal of features (flavors already do that for MTL).
- New features beyond gating what exists.

## Feature list

| Group | Feature | Adult |
|---|---|---|
| Content | E-Hentai / ExHentai | yes |
| Content | Chapter completion sounds | yes |
| Content | NSFW extension content (warnings + max content rating) | yes |
| Content | Adult entries in Discovery | yes |
| Content | Adult achievements (moan-themed) | yes |
| AI & reading | AI translation (MTL) | no |
| AI & reading | Image upscaling | no |
| AI & reading | WebGPU reader | no |
| AI & reading | Book reader (EPUB/novels) | no |
| Experience | Achievements | no |
| Experience | Discovery / tracker browsing | no |
| Experience | Prequel/sequel cards | no |
| Integrations | Discord Rich Presence | no |
| Integrations | Cloud sync (WebDAV / Google Drive / SyncYomi) | no |
| Integrations | Komga source | no |
| Integrations | Extension error reporting | no |

Adding a feature later is one enum entry plus its gating points.

## Design

### Data model

`mihon/feature/featureflags/`:

```kotlin
enum class AppFeature(val key: String, val category: AppFeatureCategory, val adult: Boolean = false)

enum class AppFeatureCategory { Content, AiReading, Experience, Integrations }

object AppFeaturePolicy {
    fun isActive(feature: AppFeature, adultAllowed: Boolean, available: Boolean): Boolean =
        available && (!feature.adult || adultAllowed)
}
```

`AppFeaturePreferences` (Metro `@Inject`, `@SingleIn(AppScope)`), exposed on `AppGraph`:

- `adultContentAllowed()` – `Preference.appStateKey("pref_adult_content_allowed")`, default false.
- `available(feature)` – `Preference.appStateKey("pref_feature_${feature.key}")`, default true.
- `isActive(feature)` – combines the two through `AppFeaturePolicy`.

`AppFeaturePolicy` is Android-free so the offline harness can assert it.

### Adult gate

The gate is a layer, never an overwrite. An effective check is always
`adult master AND NSFW sub-toggle AND the feature's own existing preference`:

- E-Hentai: `isHentaiEnabled` still applies; the gate only hides/disables further.
- Chapter sounds: `chapterCompletionSound` still applies.
- NSFW extension content: when off, the effective max content rating is capped at Teen and the
  content-warning rows are hidden; the stored values are untouched.
- Adult Discovery: `showAdult` is forced off; the filter is hidden.
- Adult achievements: moan-themed achievements are filtered from lists and cannot unlock.

Defaults: off. A migration sets it on for existing installs (`onboarding_complete` was already
true) so an update never takes away what someone had. Fresh installs answer it in onboarding.

### Onboarding flow

1. **Age & content** (new) – master 18+ switch; NSFW sub-toggles appear only while it is on.
2. **Theme** (existing)
3. **Storage** (existing)
4. **Achievements** (existing; skipped when achievements are unavailable at entry)
5. **Features** (new) – grouped switches for the non-adult features.
6. **Permissions** (existing)
7. **Guides** (existing)

The age step comes first because it decides what the rest shows. The feature step comes after the
achievements step so a toggle cannot make an already-visited step inconsistent mid-run.

### Enforcement

| Feature | Gated at |
|---|---|
| MTL / upscaling | Settings hub item and `isEnabled()`, reader/manga actions, download-time processing, preprocess queue |
| WebGPU reader | Reader settings group; effective `highQualityRenderer=false`, standard viewers remain |
| Achievements | Settings item, library achievements category, popups/sounds, unlock hooks |
| Discord RPC | Connections → Discord item; service start/restart |
| Book reader | Settings item; opening a book chapter shows a "turned off" message |
| Cloud sync | Data & storage rows; sync worker scheduling |
| Komga | Built-in source registration; delegated-source row |
| Discovery | Discovery nav entry/tab/page |
| Prequel/sequel | Browse setting row; manga details cards |
| Extension error reporting | Advanced setting row; error dialog and report pipeline |
| E-Hentai / sounds / NSFW content / adult Discovery / adult achievements | As described above |

Settings screens implement `isEnabled()` so the hub and the search index drop them together.
Rows use `PreferenceDependency` (or a new feature gate in `Preference.gatesPassed()`).

### Testing

- `AppFeaturePolicyHarness` under `scripts/kotlinc-check/harness/` for the pure policy (passes).
- JUnit tests in `domain/src/test`: `AppFeaturePolicyTest` for the rule and
  `AppFeaturePreferencesTest` for the "gated read keeps the stored switch" contract.
- Offline syntax check first; a real Gradle build and an on-device pass happen when the programmer
  asks for a build.

All new strings are Komikku-only: `KMR` in `i18n-kmk/.../base/strings.xml`. User-facing changes go
to `RELEASE_NOTES.md`.

## Risks

- Book reader and Komga are content capabilities: hiding them can strand existing entries. The
  design keeps their data, and re-enabling onboarding restores them.
- WebGPU off must fall back cleanly for every reading mode; verify on a device.
- The feature gate touches many files, so the policy has to be one helper rather than ad-hoc
  preference reads at each site.
