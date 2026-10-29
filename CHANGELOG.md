# Update log

Every version bump gets an entry here, a git tag `vX.XXX` and a GitHub release with the APK.

## 1.002 — 2026-10-29

Global Tags: group keywords by speciality (Pedia, ENT, Cardiology, …).

### Added
- **Tag row on every keyword**, under the Direct heading: shows the keyword's tags as small green pills, plus a **+ Tag** button.
- **Tag picker** (+ Tag): tap any existing tag to add or remove it; type a new name and tap Create (or press Enter) to make a new tag and add it at once. A keyword can have several tags. Tag names are not case-sensitive, so "ENT" and "ent" are the same tag (the first spelling is kept).
- **Global tags window** (new tag button in the top bar, next to the red All button):
  - All tags shown as small tabs across the top, each with its keyword count; scroll sideways when there are many.
  - Tapping a tab lists that tag's keywords A–Z with link counts and photo marks.
  - **Search inside the tag**: the search box only looks inside the selected tag, with the same ranking as the main search.
  - Tapping a keyword closes the window and opens it in the normal Direct/Indirect view.
  - ⋮ menu: **rename** a tag (updates every keyword that has it) or **delete** a tag (removes it from its keywords; keywords and links stay).
  - The last tab you used is remembered.
- Tapping a tag pill on a keyword opens the Global tags window on that tag.
- Settings now shows the number of tags.

### Changed
- Renaming a keyword into an existing one (merge) now also merges their tags.
- Phone back button closes the Global tags window before stepping back through searches.

### Data format
- `data.json` is now version 2: adds `tags` (list of tag names, in creation order) and `g` (tags) on each keyword.
- Version 1 files and Quick/Full backups from 1.001 still load and restore without changes; they simply have no tags.
- A backup made in 1.002 restored on 1.001 loses the tags but keeps keywords, links and photos.

### How to test
1. Install `opd-drugs-1.002-debug.apk` over 1.001 (data is kept).
2. Open a keyword, tap **+ Tag**, create "Pedia" and "ENT", tap Done.
3. Open another keyword, tap **+ Tag**, pick "Pedia".
4. Tap the tag button in the top bar: check the tabs and counts, switch tabs, search inside a tag, tap a result.
5. Use ⋮ in the tags window to rename a tag and check the keywords show the new name.

## 1.001 — 2026-10-29

First release.

### Added
- **Search box with live suggestions** like a modern search engine: exact match first, then names starting with what you type, then word starts, then anywhere in the name. Each suggestion shows how many links it has.
- **Add new keyword** straight from the suggestions ("Add “xyz”") or by pressing Enter when nothing matches.
- **Direct box**: every keyword linked to the one searched, A–Z. Links work both ways (linking Heart Burn → Sucral O also shows Heart Burn when you search Sucral O).
- **Indirect box**: for each direct keyword, the other keywords it is linked to, grouped as "via …".
- **Link more** box: type several names separated by commas; new names are created automatically. Suggestions appear for the name being typed.
- **Long-press** a Direct word to open it or unlink it.
- **⋮ menu** on a keyword: rename (renaming to an existing name merges the two) or delete.
- **All** button (red): the full keyword list A–Z with letter headers, link counts and a filter box.
- **Recent** searches on the home screen.
- **Drug photos**: camera or gallery. After taking/choosing, the app asks which keyword the photo belongs to. Photos are shrunk to about 1000 px JPEG (~80–150 KB) and stored privately in the app. Tap a thumbnail to view it full size or delete it.
- **Backup to Google Drive** through the Android save screen (no Google Cloud setup, free):
  - Quick backup: keywords and links only, `.json`.
  - Full backup: keywords, links and photos, `.zip`.
  - Restore from file: `.json` keeps current photos; `.zip` also replaces photos.
- Android's own Google backup includes the keyword data (photos only via Full backup).
- **Theme**: Dark (default, blue text), Light, or Follow phone, under Settings.
- Phone back button closes panels, then steps back through earlier searches.

### Technical
- UI is a single HTML file (`app/src/main/assets/index.html`) inside a thin Kotlin WebView shell, so it can later be reused for a Windows app.
- No third-party libraries; APK about 0.9 MB. minSdk 26 (Android 8), targetSdk 37.
- Data file: `data.json` in app storage, format `{app, v: 1, terms: [{n, p?}], links: [[a, b]]}`.

### How to test
1. Install `opd-drugs-1.001-debug.apk`.
2. Search a new word, tap Add, link a few words with commas, open one of them and check the Direct/Indirect boxes.
3. Add a photo with the camera, then run a Quick backup to Drive and restore it.
