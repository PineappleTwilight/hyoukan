<!--
Curated release notes for the NEXT version. Append user-facing bullets here as
work lands, grouped under the headings below, then bump versionName and push.
CI renders this into the release body, and `--cut` archives it into
CHANGELOG.md and clears it after the release.

Write for someone deciding whether to update: what changed for them, not which
files moved. See .github/scripts/release_notes.py.
-->

### New

### Improve

### Fix
- The WebGPU continuous reader now unloads the chapter you have left once its pages scroll off screen, instead of keeping it preloaded behind you. Scrolling back keeps (or reloads) those pages on demand, and chapter transitions no longer stutter while the old chapter competes with the new one for decoding.
