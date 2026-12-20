# Extension error handling hardening

Date: 2026-12-20
Status: approved

## Context

The extension error watchdog collects failures from extensions (load failures and
runtime failures of a source), decides when to interrupt the user with a report
prompt, and keeps a short reason under the failing row on the extensions page.

Today `ExtensionErrorReporter` keeps everything in memory and uses one prompt slot:

- `errorsByPkg` is keyed by package alone, so a success from one source clears a
  failure recorded for a different source of the same extension.
- While a prompt is pending, further failures are dropped from the prompt slot and
  are never re-raised after the pending one is dismissed.
- A failure is marked as "already shown" when it is queued, not when it is
  displayed, so a process death in between suppresses it forever.
- The dedupe key embeds the raw error message, so the same failure re-prompts when
  a URL, status code or timeout number in the message changes.
- Entries, the pending prompt, and the shown/suppressed bookkeeping do not survive
  process death, and the bookkeeping grows with every distinct failure.
- `suppressCurrentVersion` and `forget` write preference sets outside the
  reporter's lock, so concurrent writers can lose updates.

## Goals

1. Correct prompt lifecycle: queue instead of drop, mark shown at dismissal, and
   survive process death.
2. Stable dedupe: normalize volatile error text; bound the persisted bookkeeping.
3. Persist recorded failures and pending prompts across restarts.
4. Attribute runtime failures per source so clearing one does not hide another.
5. Make every state mutation thread-safe.
6. Cover the policy with JVM unit tests.

## Non-goals

- No UI redesign: dialog wording, layout, and the extensions-list subtext stay as
  they are.
- No new user-facing settings.
- The install-failure path in `ExtensionInstaller` is unchanged; its reasons keep
  being merged into the row subtext by `ExtensionsViewModel`.
- The source-health diagnostics store (`SourceHealthStore`) is unchanged.

## Design

### 1. Report identity and dedupe key

`ExtensionErrorReport` becomes `@Serializable` and gains `sourceId: Long? = null`
(the failing source, when the failure came from one). It is identity, not display:
the dialog and the clipboard report keep showing `sourceName`.

`dedupeKey` becomes `"$pkgName:$versionCode:${ExtensionErrorReason.fingerprint(reason)}"`.

`ExtensionErrorReason.fingerprint` is a pure function:

- lowercase;
- URLs (`scheme://…` up to whitespace) become `<url>`;
- hex runs of 8+ characters become `<hex>`;
- digit runs of 4+ characters become `#` (so `HTTP 404` and `HTTP 500` stay
  distinct while ports, timeouts, counts and epoch values collapse);
- whitespace collapsed, trimmed, truncated to 100 characters.

`versionKey` stays `"$pkgName:$versionCode"`.

### 2. Canonical entries and the per-package view

Storage becomes an insertion-ordered map of tracked reports:

- key `s:<sourceId>` for a runtime source failure;
- key `p:<pkgName>` for a load or install-related failure.

Re-recording a key removes and re-inserts it, so iteration order is recency.
`errorsByPkg`, which the extensions list reads, is derived: for each package, the
last entry in iteration order. The list of entries is capped at 50; the oldest is
dropped on overflow.

`clearSourceError(source)` removes only `s:<sourceId>` and re-derives. A sibling
source's failure, or a load error for the same package, stays visible. `clear(pkg)`
removes every entry and queued prompt for the package; `forget(pkg)` does the same
and also drops the persisted prompt keys, as today.

### 3. Prompt queue

- A deduped `ArrayDeque<ExtensionErrorReport>` (max 8) backs `pendingPrompt`,
  which is always the head.
- `report()` enqueues when the watchdog is on, the key is not suppressed, and the
  key is not in the shown set or already queued. A failure arriving while another
  prompt is up waits in the queue instead of being dropped.
- Dismissing a prompt removes the head, adds its `dedupeKey` to the shown set, and
  promotes the next entry.
- Either opt-out ("don't show again", "disable all these popups") calls `beginSuppress(report)`
  instead: the entry is removed **without** being marked shown, because the outcome is still
  undecided. Confirming suppression calls `suppressCurrentVersion(report)`, which removes every
  queued entry with the same `versionKey`, adds the version to the suppressed set, and promotes the
  next. Confirming the global opt-out calls `disableSystem()`. Cancelling either confirmation
  leaves the failure unseen, so a recurrence can prompt again.
- `disableSystem()` clears the queue and turns the watchdog off.
- Entries and the queue are persisted as JSON app-state preferences and restored
  in the constructor. Persisted entries omit the stack trace; queued prompts keep
  it, truncated to 8 KB each.

### 4. Reconciliation

`reconcile(installedVersions: Map<String, Long>, dropMissing: Boolean)` prunes
recorded entries, queued prompts, and shown/suppressed keys:

- a package missing from the map is pruned only when `dropMissing` (startup);
- a version is pruned only when both the stored and the installed version code are
  known (> 0) and differ, so unknown-version load errors are never dropped;
- keys are parsed as `pkg:versionCode…`; package names cannot contain `:`.

Call sites: after the extension load with the full map built from every
`LoadResult` (`dropMissing = true`), and on install/update with the single changed
extension (`dropMissing = false`). Uninstall keeps calling `forget`.

### 5. Thread safety

One lock guards every read-modify-write of the queue, the entries, and the
shown/suppressed sets, including `forget` and `suppressCurrentVersion`. `StateFlow`
values are published inside the lock. The flows themselves remain safe to read
from any thread.

### 6. Persistence keys

New app-state keys in `SourcePreferences`: `extension_error_entries` and
`extension_error_prompt_queue`, both `getObjectFromString` JSON preferences with
fail-safe deserialization (a malformed value decodes to empty). Existing keys
`extension_error_prompts_shown` and `extension_error_prompts_suppressed` keep
their format and contents.

## Testing

`ExtensionErrorReporterTest` (JVM, `InMemoryPreferenceStore`, mocked
`BasePreferences`):

- volatile variants of one message dedupe to one prompt;
- a genuinely different failure still prompts;
- a failure while a prompt is pending is promoted after dismissal;
- a dismissed failure does not prompt again;
- suppression removes queued prompts of the same version;
- clearing one source leaves a sibling source's error;
- `forget` removes entries and persisted keys;
- entries and the queue restore into a new reporter on the same store;
- reconcile prunes a newer installed version and keeps unknown versions;
- concurrent reports produce exactly one pending prompt.

`ExtensionErrorReasonTest` covers the fingerprint rules. The clipboard formatter
stays untested: it reads `android.os.Build` and the repo has no Robolectric.

## Verification

- `scripts/kotlinc-check/check.sh` on every changed Kotlin file.
- Gradle unit tests only on request (builds are opt-in in this repo):
  `scripts/bugsanitizer/run.sh` with the app unit-test task.
- `RELEASE_NOTES.md` gets user-facing entries for the fixes.
