<!--
Curated release notes for the NEXT version. Append user-facing bullets here as
work lands, grouped under the headings below, then bump versionName and push.
CI renders this into the release body, and `--cut` archives it into
CHANGELOG.md and clears it after the release.

Write for someone deciding whether to update: what changed for them, not which
files moved. See .github/scripts/release_notes.py.
-->

### New
- Advanced settings can share a **system log dump**: the device's process exit history (including ANR traces) and the crash log buffer, which the regular dump cannot see.
- Chapter thumbnails: chapter lists now show the image a source provides for a chapter, with a toggle in Settings → Library → Behavior (on by default).

### Improve
- The Discovery detail sheet's primary action is now labelled **Search Across Sources**: it opens a Global Search across your pinned sources instead of suggesting the entry is added directly.
- Extension error popups now queue instead of silently dropping a report while another popup is open, and the same failure no longer re-prompts just because its message contains a different URL, request id or timeout.
- "Don't show again" only marks a failure as seen once you confirm it, and one source recovering no longer hides a different broken source of the same extension.
- The Sources navigation icon now switches between an outline and a filled mark when selected, matching the other tabs.
- The achievements page lists cards from lowest to highest tier, with secret achievements always last; the live rotating draw still stays at the top.
- The regular log dump now also includes the device's process exit history, so a "stopped responding" report carries the ANR reason - and the main-thread trace when the system recorded one - without needing the separate system dump.

### Fix
- Recorded extension errors and pending error popups now survive an app restart, and state left over from a version you updated or uninstalled is dropped instead of lingering.
- The storage overview opens much faster: each source folder is indexed once instead of searched for every entry, and directory sizes are measured in parallel. The difference is largest with a big library or downloads on an SD card.
- Saved searches now restore the filters that still line up with the current source instead of losing a whole filter group when the source's filter list changed since the search was saved.
- Updating an entry whose chapter urls no longer match a duplicate no longer aborts the duplicate-chain check for that entry, and the check no longer runs on the main thread.
