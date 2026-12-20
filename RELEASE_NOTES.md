<!--
Curated release notes for the NEXT version. Append user-facing bullets here as
work lands, grouped under the headings below, then bump versionName and push.
CI renders this into the release body, and `--cut` archives it into
CHANGELOG.md and clears it after the release.

Write for someone deciding whether to update: what changed for them, not which
files moved. See .github/scripts/release_notes.py.
-->

### New

- A **Discovery** tab in Browse browses your logged-in trackers' catalogues - AniList and MangaBaka first - with their own Trending/Popular/Top lists, a search, and each tracker's filters (genre, tag, format, status, type). Tapping a series shows what the tracker knows about it, and **Add to library** runs a Global Search for it across your pinned sources.
- Extensions built for the **TachiyomiX 1.7** API now load. Chapter details they provide - text chapter and volume numbers, several scanlators, language, content access, notes, thumbnails and counts - are stored with the chapter, and Settings → Browse has a new **Highest content rating for extensions** option that extensions can read.
- The library can now be exported as a `.tachibk` backup that **Mihon** or **Komikku** restores (Settings → Data and storage → Library interoperability). This is the way to move the library into those apps: the native backup is not readable there because both apps gave the same field numbers to different data.
- Three more launcher icons join the set: **Nebula** (a ringed planet over a starfield), **Matcha** (a tea leaf over bamboo), and **Sunset** (a sun over dusk waves). Pick one in Settings → Appearance → App icon & name.
- A new **Match app theme to icon** switch (same screen) tints the app with the colours of the selected launcher icon. The palette is generated from the icon itself, so it works on Android 10 and later (and below) instead of only where the system's wallpaper-based dynamic colour exists.

### Improve
- Downloads preprocess chapters through a visible queue: translation and upscaling run in order after a download, with pause/resume, per-chapter retry and cancel, and optional Wi-Fi-only or charging-only limits. The queue is in the Downloads toolbar, its options in Settings → Downloads.
- The Frozen Book mark sits a little smaller inside the launcher icon, leaving more breathing room around it. The same size is used by the splash screen, the reader loading screen and the notification artwork.
- The launcher icon choices are now distinct artwork instead of recolours: **Midnight** puts a crescent moon over a starry book, **Sakura** a blossom over a branch-and-petal background, **Ocean** a water droplet above waves, **Ember** a flame among rising sparks, and **Paper** an origami plane over ruled paper. Each keeps the open-book mark and has its own colour palette; the legacy pineapple is still available. The emblem above the book is now sized consistently across the set, so none of them crowds the book or hangs off the edge of the icon.
- Library updates do less work per entry on large libraries: the fetch-interval calculation reuses the chapter list the sync already loaded instead of querying it again, and source chapters are matched against the local ones by URL in one pass instead of a scan per chapter.
- AI translation now lays translated text out with Android's own text engine, so wrapping, centering, kerning and mixed Japanese/Latin or right-to-left lines behave like every other text surface instead of being placed character by character.
- AI translation has an **Auto** text-colour option that matches the original lettering's colour (including coloured shouting and white-on-black bubbles) and picks an outline that stays readable on the paper behind it.
- AI translation now reconstructs each cleaned area at the page's own resolution instead of squeezing the whole page into one model pass, so erased text leaves sharper artwork behind it. Dense pages keep the whole-page pass.
- AI translation retries a text line that came back empty or low-confidence with a wider crop, an inverted copy of dark text and the other warp interpolation, keeping the most confident read - a clipped box or a dark bubble no longer silently drops a line.
- When upscaling is enabled for an entry, AI translation now works on the upscaled page instead of the original, so its OCR and typesetting match the image on screen.
- Translating from Japanese now tells the model that furigana beside a kanji is the same word's reading, so it is translated once instead of twice, and stuttered OCR fragments collapse into one sentence.
- Reading a local manga takes the volume, language, reading direction and translator credits from its `ComicInfo.xml`, and downloading a chapter writes them back into the file.
- Discovery marks the entries you already have in your library under the open tracker, so a series you have already added is recognizable at a glance.
- MangaBaka's tag filter opens drawers per category with the full tag tree instead of offering only the categories, and a chosen tag now actually narrows the results: the values are sent as tag ids, which the API matches (a tag name was silently ignored).
- The Discovery search bar scrolls with the page, and an entry's description scrolls in full instead of being cut off after a few lines.

### Fix
- Restoring a backup made by **Mihon** no longer fails with "backup is corrupted": the fields Mihon added at numbers this app uses for other data (alt titles, banner, a chapter's volume) are skipped instead of aborting the decode. Hyoukan backups are unaffected and keep their exact bytes.
- AI translation now actually removes the original text before typesetting: the engine reconstructed a clean background and the result was discarded, so the source text stayed visible underneath the translation.
- Translated text is now sized to the original glyphs again. It was measured from the detector's shrunken text kernel (3–4× thinner than the real glyphs), which capped every translation at the smallest font size.
- Tilted speech bubbles no longer get their translation squeezed into a zero-size box at the page corner; the typesetter derives the rotated box when the caller only supplies text lines.
- The WebGPU continuous reader now unloads the chapter you have left once its pages scroll off screen, instead of keeping it preloaded behind you. Scrolling back keeps (or reloads) those pages on demand, and chapter transitions no longer stutter while the old chapter competes with the new one for decoding.
- Chapter transitions in the WebGPU continuous reader are smooth now: the strip no longer keeps walking a whole screenful of not-yet-measured pages of the next chapter on every frame, creating and discarding them faster than they could decode (the same pages were decoded dozens of times). It stops at the first unsized page - exactly where scrolling stops - so the pages ahead load instead of being recycled, and the roughness that lasted into the new chapter ends as soon as its pages are measured.
- The WebGPU continuous reader no longer re-creates the same pages dozens of times just to place a Compose page on screen. When a page had only just appeared, the placement search walked the entire 24-page window forward and back, evicting and re-decoding every page it passed; it now stays inside the viewport (plus the prefetch margin) and gives up on anything further away, which is off screen anyway.
- **Achievements now count what their descriptions say.** RTL counts as pager reading, so "finish a manga in both pager and webtoon mode" is earnable in the default mode; the night-owl tier counts every read after midnight, not only the 00:xx hour; the two library-shame tiers are judged from the library size and finished count instead of the backlog; and the bars for streaks, trackers and the weekend tier show real progress instead of a lifetime total or a permanent zero.
- **Re-opening a finished series no longer re-earns completion achievements.** The reader redraws the last page on every visit, which used to mark a finish day and a rotating finish tier each time - seven revisits across seven days earned "complete 7 manga in 7 days". Only the first completion counts; a deliberate reread still counts again.
- **Several achievements that could never be earned now can.** The data-saver tiers count chapters instead of compressed pages, "browse 3 different sources" counts distinct sources, "open Feed" fires when the feed opens, the 200-achievement ultimate is reachable on no-MTL builds, and the GPU-recovery, WASM-keygen, ignored-update, preferred-tracker, vision-model, hidden-gesture and "look for Lovense support" secrets have triggers. Two joke entries that measured nothing were retired from the catalogue.
- **Tracker-connect achievements count logged-in accounts**, not only trackers that already have a saved entry, so connecting a service counts before any manga is tracked from it.
- **"Smart filter" no longer unlocks at startup** for anyone who never touched the setting, and a rare freeze when an achievement unlock and its webhook landed at the same time is gone.
