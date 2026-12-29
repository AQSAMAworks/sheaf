# Sheaf

**A local-first, open-source notes app.** Google Keep's zero-friction capture, Apple Notes' depth, and a clean,
thumb-first interface — without anyone's walled garden.

> *sheaf* (n.) — a bundle of pages gathered together.

Sheaf is Android-first and built to grow to desktop (Linux, Windows, macOS) and iOS from the same codebase.

## Principles

- **Fast.** Cold start and typing latency are features. Everything works offline; the network is optional.
- **Clean.** One calm visual language, one-handed control, the important actions under your thumb.
- **Yours.** Your notes live on your device in an open format. Export everything, any time.
- **Rich, not Markdown-bound.** Notes are documents made of blocks — text with real formatting, checklists,
  headings, toggles, code, tables, images. Markdown is a typing shortcut and an export format, not the backbone.

## Architecture

| Layer | Technology |
|---|---|
| UI | Compose Multiplatform (native Jetpack Compose on Android) |
| App logic | Kotlin Multiplatform, unidirectional data flow with Kotlin Flow |
| Document model | One [Loro](https://loro.dev) CRDT document per note: blocks in a movable tree with stable ids, rich text as text plus style marks, and undo and redo of each session's own edits (typing undoes in word-sized steps; changes from other devices are never undone). A Rust core bound to Kotlin with UniFFI |
| Storage | SQLite inside the Rust core: an append-only update log per note folded into snapshots, small rows for the lists with each note's text kept apart, a trigram FTS5 index that ignores case, accents and Arabic diacritics and spelling variants, content-addressed attachments, and a key/value table for this device's settings (theme, language, sort, text size, trash retention and the like), which don't sync |
| Attachments | Content-addressed files on disk |
| Sync | Optional, and off until you choose a place you already have: a WebDAV server (Nextcloud, ownCloud, a NAS), Google Drive (a hidden folder of Sheaf's own; [needs client ids at build time](docs/google-drive.md)), or a folder another program such as Syncthing keeps in step. There is no Sheaf server. The place only stores files: each device writes its own copy of a note it changed and reads everyone's, and the Rust core merges them, so edits made on two devices at once are both kept and nothing needs a lock. Folders, trash and deletions travel in one file per device, pictures once by their hash. Turn on encryption and every file is sealed with a password only you have (`SealedStorage.kt`); without it, whoever runs the server can read them. A sync that breaks off anywhere is finished by the next one (`:core:sync`) |
| Organizing | Pins and nested folders kept inside each note (so they sync with it), hashtags read from the text in any script (`#ideas`, `#أفكار`), and to-do counts. Each note's word count and first picture are kept beside it for the list, which sorts by date edited, date created, title (ignoring case, accents and Arabic spelling variants) or an order of your own, arranged by hand and kept on the device. Smart views (all notes, pinned, to-dos, not in a folder) are counted in one query; select notes with a long press, more of them by holding another and sliding on, to pin, move, drag, duplicate or trash them together; the trash empties itself after a chosen number of days, or never |
| Screens | Material 3 throughout, drawn and named as Sheaf's own: dynamic colour on Android 12 and later, a seed scheme with six accents elsewhere, an optional pure black dark theme, Material icons, and the system's font or one of eighteen that come with the app (nine Arabic, nine Latin, all OFL). The layout follows the window: on a phone the note list then the note, with a dock under the thumb (notes, to-dos, search, create: tap to go, or hold, slide and let go to pick up a note, tick the next to-do or start from a template) and a drawer that pushes the page aside; from 600dp a navigation rail beside the list and the open note; from 1200dp a permanent drawer, the list and the note side by side. White cards lie on a tinted ground (a raised tone in dark) and an open note is a page of its own. The list is a large title on a phone or a search bar in wider windows, a pinned section (a carousel from three cards) and date groups (Today, Yesterday, Previous 7 days, Previous 30 days, then months and years, via `kotlinx-datetime`), as rows or a gallery of cards with pictures, and a way to start a note, a checklist, a drawing or a template. The drawer shows the last seven days as bars to slide along, live tiles for to-dos, pins and pictures, then the folders with "No folder" after them, and tags; its parts can be hidden and put in another order. To-dos from every note show as cards ticked in place, without opening the note. Folders fold, nest, take a colour and an icon, and are put in order by dragging; notes drag onto folders, Pinned and the trash, and rows and gallery cards swipe to pin or delete. Search as you type with scope chips and marked matches; trash with restore and undo; settings as a hub of pages that says whether the notes are backed up, with a search over all of them that changes them on the spot. Forty app icons to choose from, each with an opening animation and a layer for Android's themed icons. As an experiment, what floats over the notes can be liquid glass (Android 13 and later, and desktop). Right to left ready |
| Editor | One text field per block. `EditorController` (plain Kotlin, tested without a UI) turns each change into the smallest engine edit and handles Enter, Backspace at a block's start, Markdown shortcuts (`# `, `- `, `1. `, `[] `, `> `, ` ``` `, `---`), Tab to nest and Ctrl/Cmd+B, I, U, E for styles, Ctrl/Cmd+Z and Y to undo and redo, Ctrl/Cmd+1, 2, 3 and 0 for headings and body, Ctrl/Cmd+Shift+L for a checklist and Ctrl/Cmd+F to find. A toolbar floats over a note being read, beside a new-note button on phones, and docks above the keyboard while typing (it always floats on wide windows); it opens a format panel for the text style, lists, checklists, nesting, callouts, toggles and dividers, and a paper clip attaches pictures, photos, recordings and places. The top bar holds undo, redo, the note's look, ink and a sheet with the note's day, tiles to pin, lock, be reminded of, share or save it, its contents, find, move, duplicate, copy as Markdown, its length, reading time and dates, and the trash. Under the title are its day, an emoji, its folder and tags, each a tap from being changed. A note can wear a colour (its own or its folder's, grown into a whole Material scheme), a typeface and a paper, all kept in the note so they sync. A locked note opens with the device's own unlock; that hides it, and doesn't encrypt it. Ticked to-dos can move to the bottom, paper can be lined or squared, and a note in the trash opens read-only. A selection runs over any number of lines, by touch, mouse or keyboard, and cut, copy, paste, styles and lists act on all of it in one undo step. Type `/` for a menu that turns the line into any block; web and email addresses show as links with a bar to open or copy them. Type `[[` to link to another note (or make it): the link is ordinary link text to `sheaf://note/<id>`, so it syncs and exports, and the store mirrors links so a note can list the ones that link to it. A sum ending in `=` offers its result, with names given earlier in the note (`rent = 500`). Blocks move with their children by a drag handle (tap it on a phone to move, duplicate or delete the line), by holding the toolbar's arrows and sliding, or with Alt+Shift+Up/Down; pictures, text and Markdown files dropped from other apps go in after the caret |
| Drawing | A drawing block opens on a full-screen canvas: pen with stylus pressure, translucent marker, stroke eraser, eight colours, three widths, undo and redo, and shapes, lines, arrows that hold on to what they touch, and words, all to be chosen, moved, sized, filled and copied; a pen held still tidies its line, circle or box; two fingers pan and zoom, and a stylus keeps the palm from drawing. Strokes live in the note's Loro document, each one change that syncs, merges and undoes on its own; the core renders a PNG of each drawing for list thumbnails and Markdown (`![Drawing](sheaf:<hash>)<!-- sheaf-drawing … -->`, which imports back as the same strokes) |
| Pictures | Several at once from the photo picker, the camera, a drop or a paste. Pictures that follow each other stand in justified rows, whole and in their own shapes (`Mosaic.kt`): hold one and carry it to another place in the row, the grid or the note. With two fingers, or from its menu, one takes a width and a side of its own. A note can open with a cover: one picture, or a large one with the others small beside it, or one at a time; lists show it too. Lines can stand beside one, and a caption under, over, beside or on it. A tap opens them full screen to swipe through, zoom, caption, save and share. The editor crops, turns, straightens, lights and draws on a picture, and the original is always kept |
| Voice | A recording is a block with its loudness drawn in it: play, slide along it, and listen at up to twice the speed. The note stays open to write in while it records, on Android also with the screen off, and leaving the note keeps what was said. The list says which notes speak, and for how long. AAC on Android; on desktops a WAV that every device plays, which the core decodes together with the phone's (`sound.rs`, [Symphonia](https://github.com/pdeljanov/Symphonia), MPL-2.0) |
| Places | A place is a block with a name, an address and a small map kept in the note, so it shows without a connection. The map screen is drawn here from [OpenStreetMap](https://www.openstreetmap.org/copyright)'s tiles, with search by name and where you are; nothing is asked of a server before the person has read whose map it is and what that server sees, and there is no key or account. Exports to Markdown as a link with the coordinates |
| Ink | Write over anything in a note with the drawing tools. Each stroke belongs to the block behind it (`ink.rs`, `InkPlaces.kt`), so it moves with that block, merges, undoes, and prints with the note |
| Tables | A table block with a header row: cells typed in place, Tab, Enter and the arrows to move, rows and columns added, moved and deleted from handles on the focused cell, each change one undo step. Columns share the note's width, and a wide table scrolls on its own. Rows, columns and each cell's text merge apart in the Loro document, so edits on two devices keep both (`table.rs` says how) |
| Export | Any note as a PDF (A4 or Letter by region, pages that break between lines and table rows, with a table's header again on each) or one tall picture, laid out on white paper with every block kind, pictures and drawings, in Arabic too. A table or a drawing can be saved or shared by itself from its own corner. Files go to `Downloads/Sheaf` or a chosen folder without a dialog, or ask each time; each is named by its note, the day and a number, or another way chosen in the settings. Share it (Android) or save it. Android writes real PDF text; the desktop's PDF pages are pictures at 180 dpi, because its Skia has no PDF backend |
| Backup | Everything, or one folder with those inside it, in one ZIP: the notes as Sheaf keeps them, their pictures and folders, and a Markdown copy any app can open. Restoring only adds: a note that is here takes in what it lacks, a deleted one comes back, and nothing is replaced. Backups can make themselves, by the day, week or month and after a number of changed notes, into the folder files are saved to; the newest few of each device are kept, and one that fails says so in the settings and is tried again. A ZIP of Markdown files from another app comes in with its folders (`backup.rs`, `BackupArchive.kt`) |
| Markdown | Export and import in the Rust core (`markdown.rs`): headings, lists with nesting and numbering, to-dos, quotes, callouts (`> [!NOTE]`), code fences, dividers, pipe tables, pictures and every inline style, with a round trip that keeps the blocks. Copy a note as Markdown, share it to another app as text, a PDF or a picture, paste Markdown into the library to import it, or share text into Sheaf from any Android app to make a note |
| Languages | English and Arabic from one typed catalog (`SheafStrings`): a missing translation doesn't compile, Arabic gets all six plural forms, and the layout turns right to left with the language on Android and desktop. Android 13+ lists both under the app's language setting |

The work lands in stages, one pull request per section.

## Building

You need JDK 21, the Android SDK, [Rust](https://rustup.rs) (the version in `rust-toolchain.toml` installs itself)
and [cargo-ndk](https://github.com/bbqsrc/cargo-ndk) for the Android libraries:

```sh
cargo install cargo-ndk --locked
./gradlew build                                  # everything: Rust core, Android, desktop, tests
./gradlew jvmTest -Psheaf.skipScreenshots=true   # fast unit and UI tests without rendering screenshots
./gradlew :app:desktop:run                       # the desktop app
cargo test --workspace                           # the Rust core alone
```

Three benchmarks, for comparing one build with another on the same machine; the number is how many notes to fill in, or
for the last how many lines its long notes have:

```sh
cargo run --release --example perf -p sheaf-core -- 2000                                             # the store
./gradlew :app:shared:jvmTest --tests '*Speed' -Dsheaf.speed=600 -Psheaf.rustRelease=true   # the app: opening, search, writing
./gradlew :app:shared:jvmTest --tests '*Frames' -Dsheaf.frames=1500 -Psheaf.rustRelease=true  # every frame of each screen: still, flung, written in; -Dsheaf.frames.drawn=true draws them too
```

After changing what `crates/sheaf-core` exports, run `scripts/generate-bindings.sh` to refresh the Kotlin bindings.

### Installable builds and releases

Every CI run that builds links a ready-to-install `arm64-v8a` build of **Sheaf Preview** in its summary, an app of its own beside the official one.
`scripts/ship.py` makes any other build, and the releases; it needs Python 3.11 and a signed-in `gh`:

```sh
scripts/ship.py build --pr 12                  # a pull request, downloaded to dist/
scripts/ship.py build --ref main --abis x86_64 # a branch, tag or commit, here for an emulator
scripts/ship.py release beta                   # prepares the next beta; merging its pull request publishes it
```

[docs/RELEASING.md](docs/RELEASING.md) has the rest. Previews are signed with the public key in
`app/android/preview.keystore`, which proves nothing about who built an APK; releases with a secret one.
[docs/remaining.md](docs/remaining.md) lists what is left before the first release.

[docs/services.md](docs/services.md) sets up feedback, usage numbers and crash reports, and [PRIVACY.md](PRIVACY.md) says
what they send.

## Agent skills

Sheaf ships skills for coding agents in [`.agents/skills/`](.agents/skills): Google's official
[Android skills](https://github.com/android/skills), a pull request and debugging set adapted from Theo Browne's
[tstack](https://github.com/t3dotgg/tstack) and [Matt Pocock's skills](https://github.com/mattpocock/skills), and
`ui-hillclimb` for UI/UX overhauls. Upstream licences are kept beside the files. See [AGENTS.md](AGENTS.md) for details.

## License

Sheaf is free software: you can redistribute it and/or modify it under the terms of the
[GNU General Public License v3.0](LICENSE) as published by the Free Software Foundation.
