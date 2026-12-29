<!--
Curated release notes for the NEXT version. Append user-facing bullets here as
work lands, grouped under the headings below, then bump versionName and push.
CI renders this into the release body, and `--cut` archives it into
CHANGELOG.md and clears it after the release.

Write for someone deciding whether to update: what changed for them, not which
files moved. See .github/scripts/release_notes.py.
-->

### New
- The old blue Paper launcher icon is available again as a separate choice alongside the current Paper icon.
- Chapters with background music from their source now play it while you read, crossfading between tracks. It works online, in downloads and in the local source; a button in the reader stops it, and Settings → Reader has **Play chapter music** to turn it off.

### Improve
- When both OCR models are installed, the second model now double-checks low-confidence or blank OCR reads and keeps the more confident result, improving recognition of difficult text.
- Smooth scrolling in the WebGPU reader: frames are paced to the display, page uploads and tile generation yield to the render thread, moving pages use the GPU's texture filter, animations prepare frames ahead, and continuous pages snap to whole pixels.
- Long strip pages are laid out further ahead, and downloading ahead now happens once per chapter instead of on every page.

### Fix
- The page loading spinner stops animating once the page has finished loading.
- Predictive back animation now works on devices with ColorOS 17.
- Fixed very slow title adding and title opening on large libraries (10,000+ titles): achievement tallies no longer rescan the whole library per added title, chapter syncs no longer re-read every chapter row to dedupe or recompute the schedule, and the details screen loads its snapshot reads concurrently.
- Fixed changing categories for many titles at once being slow on large libraries: the whole batch now applies in a single database transaction.
- Fixed very slow library loading on large libraries (10,000+ titles): chapter counts are cached and maintained incrementally instead of re-aggregating every chapter on each load, and the library reads only the columns it uses.
