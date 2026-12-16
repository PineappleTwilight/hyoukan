<!--
Curated release notes for the NEXT version. Append user-facing bullets here as
work lands, grouped under the headings below, then bump versionName and push.
CI renders this into the release body, and `--cut` archives it into
CHANGELOG.md and clears it after the release.

Write for someone deciding whether to update: what changed for them, not which
files moved. See .github/scripts/release_notes.py.
-->

### New
- Added multi-account support for **AniList** (Settings → Tracking → AniList): sign into multiple AniList accounts, set a default account, sync profiles, and bind/sync a series to multiple AniList accounts at once

### Improve
- Added per-account controls inside the unified tracking card, readable AniList score scale labels, account summary in Tracking settings, and delete confirmation in AniList Accounts

### Fix
- Scoped tracking refresh errors, mismatch badges, and expired-session handling per AniList account instead of logging out or badging all AniList accounts together

- EH favorites sync now leaves custom subcategories and their contents intact. Remote favorite slots map only to top-level categories instead of renaming or reassigning nested categories by position.
- The Cloudflare popup now shows only the verification captcha once it appears, rather than displaying a manga page, cover, or other website content while verification is still loading. Expanding the popup remains available as an explicit full-page fallback.
- Automatic downloaded-chapter upscaling no longer stops at reader-cache hits or gets cancelled with reader work. Every page now runs independently, and the reader cache is left untouched.
