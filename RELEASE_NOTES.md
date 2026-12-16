<!--
Curated release notes for the NEXT version. Append user-facing bullets here as
work lands, grouped under the headings below, then bump versionName and push.
CI renders this into the release body, and `--cut` archives it into
CHANGELOG.md and clears it after the release.

Write for someone deciding whether to update: what changed for them, not which
files moved. See .github/scripts/release_notes.py.
-->

### New
- Added **Custom Series Folders (Franchise Grouping)** in Library: multi-select related titles (e.g. sequels and spin-offs) to group them into named folder cards with auto 2×2 collage, member cover, gallery image, or image URL options (respecting NSFW cover blur), custom drag-and-drop reading order, in-folder `+ Add titles`, folder unread/download/count badges, quick resume, `series:` search filtering, scoped `"Updating series…"` progress, and `.tachibk` backup/restore support

### Improve

### Fix

- EH favorites sync now leaves custom subcategories and their contents intact. Remote favorite slots map only to top-level categories instead of renaming or reassigning nested categories by position.
- The Cloudflare popup now shows only the verification captcha once it appears, rather than displaying a manga page, cover, or other website content while verification is still loading. Expanding the popup remains available as an explicit full-page fallback.
- Automatic downloaded-chapter upscaling no longer stops at reader-cache hits or gets cancelled with reader work. Every page now runs independently, and the reader cache is left untouched.
