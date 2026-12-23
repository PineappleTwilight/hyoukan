<!--
Curated release notes for the NEXT version. Append user-facing bullets here as
work lands, grouped under the headings below, then bump versionName and push.
CI renders this into the release body, and `--cut` archives it into
CHANGELOG.md and clears it after the release.

Write for someone deciding whether to update: what changed for them, not which
files moved. See .github/scripts/release_notes.py.
-->

### New
- Chapters can be exported to PDF: a new reader bottom-bar button (off by default) writes every image page of the open chapter into one PDF you save wherever you like, with a progress dialog and a cancel button.

### Improve
- Read-aloud gets transport controls: a new reader bottom-bar button starts, pauses and resumes speaking. Speech now takes the audio focus and gives it back, so it pauses when another app plays audio and resumes when the focus returns; turning the setting off stops a document that is already being read.
- Library update notifications list each chapter number once and stay quiet for decimal releases like 10.5: two scanlators uploading the same chapter no longer double the alert, and split or extra uploads no longer notify.
- EPUB books open more reliably: pages whose manifest entry forgot its file type are no longer dropped, SVG pages follow their declared XHTML fallback, and a container that declares several renditions opens the first one that actually exists.
- EPUB text documents encoded as UTF-16 (or UTF-32) now decode correctly instead of showing mojibake, and a book whose only "encryption" is an obfuscated font is no longer refused as DRM.
- Books now start with their own styling and their own embedded fonts: the reader respects the publisher's stylesheet and font by default (the font picker offers "Book's font"), and every reader override is still one setting away.
- In-book search now matches what the page actually shows for text with HTML entities, and turning images off removes every image reference - including `<picture>` sources and SVG plates - instead of only `<img>` tags.
- The tracker sheet now shows at a glance what is tracked: an applied tracker has a green ring, and one you can still add carries a "+" badge.
- Toasts are drawn by the app itself now - rounded cards that slide and scale into place - instead of the platform's square toast.
- Less repeated work when the library or a chapter list redraws: per-category lists are cached between redraws, and per-row progress updates only redraw the row they belong to.
- The APK is roughly half its previous size: dex and native libraries ship compressed (arm64 nomtl 98.8 MB → 46.9 MB, arm64 MTL 151.9 MB → 64.7 MB). The installer extracts them once on install.

### Fix
- Settings no longer crashes on a subtitle containing a literal percent sign - the Spanish data-saver summary's "80% es…" was read as a `%e` number format. A malformed subtitle is now shown as-is instead of being passed to `String.format`.
- EPUB embedded fonts that publishers obfuscated now render, instead of being silently discarded - the reader undoes both the IDPF and Adobe obfuscation.
- A malformed EPUB package, navigation document or encryption file no longer stops the book from opening; a book with no usable spine is salvaged from its own XHTML files.
- HEIC illustrations are now recognised as images instead of being rejected as video, and links written with Windows path separators resolve instead of 404ing.
- Endnotes and appendices listed in a book's contents are now readable: a non-linear document the contents points at is appended after the main text instead of leaving a dead entry.
