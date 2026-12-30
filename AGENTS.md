# Working on Sheaf

Guidance for coding agents (Claude Code, Codex, Cursor, Gemini CLI and others). Humans are welcome too.

## The project

Sheaf is a local-first notes app: Kotlin Multiplatform with Compose Multiplatform, Android first, desktop from the same
code. Each note is a Loro CRDT document held by a Rust core and bound to Kotlin with UniFFI. Storage is SQLite inside
the same Rust core (`NoteStore`): an update log, snapshots and a trigram FTS5 index, plus columns and tables that mirror
each note's pin, folder, hashtags, to-dos and links to other notes for the app's views. The rows a list reads are small: a note's text is in `note_bodies` and
its snapshot in `note_snapshots`. A save only marks the note in `search_pending`; the index takes it in before the next
search, or at start-up. Pins and folders live in the
note's Loro `props` map so they sync; folders themselves are rows in the store. Kotlin reaches it through `:core:data`'s
`NoteRepository`. `:feature:editor` edits a note: `EditorController` holds the rules, `RangeController` the selection
that runs over several lines, and `NoteEditor` is its Compose UI; `:feature:notes` holds the folders, note list,
calendar, search and trash screens, and `:app:shared`'s `SheafApp` navigates between them; text fields never own text,
they report changes and redraw from the engine. `docs/architecture.md` has the full picture.

- Modules: `:core:model`, `:core:engine`, `:core:data`, `:core:sync`, `:core:service`, `:core:designsystem`, `:feature:*`, `:app:shared`,
  `:app:android`, `:app:desktop`. Packages live under `app.sheaf`.
- Sync (`:core:sync`): the remote is dumb storage. A device writes only files that carry its own id, reads everyone's, and
  marks a file seen or a note sent only after the merge or the upload; `SyncEngine` says why its order matters. What comes
  from the remote is untrusted: names, sizes and rows are checked in `RemoteFormat.kt`. All HTTP goes through
  `syncHttpClient()`, which follows no redirect and keeps plain http inside private networks.
- Encrypted sync: `SealedStorage` wraps the remote and `SyncEngine` doesn't know. The key is sealed by the person's password
  in `lock.json`. A device without the key sends nothing (`KeyNeeded`), and never falls back to plain files.
- What reaches the makers is `:core:service`: crashes (`CrashBox`), usage numbers (`UsageTally`, `ReportSender`), feedback
  (`FeedbackKeeper`), updates (`Updater`). Nothing of a note may enter it: count a `Feature`, never what was in it, and never
  report an exception's message. Change `PRIVACY.md` with what is sent. The server for feedback is `backend/` (Convex).
- Android flavours: `preview` (its own app, public key, updates itself to the next nightly), `github` (updates itself) and
  `fdroid` (no updater, reports off until asked). Three starts that fail bring up `RescueActivity`, which must need
  neither the notes nor Compose to draw.
- After adding or updating a library run `scripts/licences.py`, which writes the list the About page shows.
- Backups: `BackupArchive.kt` (`:core:data`, `jvmShared`) writes and reads the ZIP, `backup.rs` restores. Restoring only
  adds; it never deletes or replaces what is here. What is in a ZIP is untrusted: ids and sizes are checked, and no name in
  it is ever used as a path. The platform only picks the file (`BackupFiles`).
- Automatic backups: `AutoBackups.kt` decides when one is due and which old ones go (only files this device made: their
  names carry its mark, since two devices may share a folder), the platform gives it a shelf and wakes it (`BackupJob` on
  Android, a loop while the desktop app runs).
- A note's cover is a list of attachments in its details (`covers`, `coverLook`), not blocks. Ink over a picture is kept relative to the
  picture as shown (`InkPlaces.kt`), so a picture may take any width and side.
- Pictures, places and recordings are blocks whose text is their name (`BlockKind.isNamed`). A platform brings them in
  through `NoteMedia`; each part may be null, and the editor offers only what is there. Pictures are asked for by the
  note's id, so a photo finds its note even when Android ended the app behind the camera, and a recorder keeps its file
  until the note has it (`Recorded.letGo`). Until `AppSettings.knowsMap`, nothing is asked of the map. It and its search are a
  `MapSource`; `OpenStreetMap` (`:core:sync`) keeps to the rules of the volunteers who run them (says which app asks, keeps
  what it was given, searches only when asked, one name a second), so keep those when changing it. Tests and captures use
  `SampleMedia.kt`, never the real map.
- A changed picture (`PictureEdit.kt`) is a new attachment beside its original; what is drawn on it stays ink, and the block's `cut` takes that ink back to the original. A saved file is named by
  `NoteRepository.nameFile`, whose number is used up by `countFile` only once the file is there.
- The phone's dock is `AppSettings.dock` (`DockLayout`): its places, their order and at most five; Notes always stays. A new
  place is an entry of `DockItem` with its words, icon and card in `PhoneChrome.kt`.
- The map of the notes (`Experiment.NoteMap`, the one experiment that is on by default, `:feature:notes` `map/`): `NoteMap` is what lies on it, `MapLayout` where (tested with
  numbers; a note that has a place keeps it), `NoteMapState` how it is looked at, and `MapPicture` draws all of it in one node, so
  no sheet is a composable but the one a page comes out of. What it knows of links and what it suggests comes from `map.rs`. A
  locked note shows its name there and nothing else. Its `islands` are the folders and one land for the notes in none; the
  neighbourhoods of that land are among its `parts`, which sheets, names and threads go by. What takes two fingers for itself inside a note says so with `keepsPinch`.
- A press on a note in a list is one `NotePress` (`HoldPress.kt`): whatever picks the note by a hold calls `NotesPaneState.hold`, and that
  same press then carries it. Don't time a hold anywhere else. `LastHold` keeps how the last one went, for the Developer page.
- A to-do with no words is none: `digest.rs` leaves it out of a note's counts, and no date is shown for it.
- What belongs to this device alone and is no `AppSettings` field (the order of notes someone arranged, `NoteOrder`) is a
  setting of the store, never part of a note.
- A setting is one entry of `Setting` (`SettingsCatalog.kt`); its switch or value (`SettingsValues.kt`) serves its page, the
  search and the page's reset.
  Its row is drawn in `SettingsPages.kt` out of the rows of `SettingsRows.kt`, which have no icons and say what a tap does with
  `RowEnd`. A page about how something looks names its `SamplePart`; where a choice can be shown, use a `TileRow` and not words.
- Speed: a letter typed redraws only its line (`TypingRedrawTest`). `NoteEditor` reads the note's lines without their text,
  each row (`NoteLine`) reads its own block and is handed what else it shows as a `LineLook`, so a tick or a new line redraws
  that line; what isn't drawn from the whole note takes its part with `collectPart` or
  `derivedStateOf`. Compose compares the model's classes by contents (`compose-stability.conf`), so keep them immutable.
  After an edit the core says which lines changed (`NoteDoc.changes`), and the rest stay the same `Block` instances; a save
  reads only those too (`digest.rs`). Don't walk the whole note for each letter or line, nor ask the store for the library's lists
  for a save that only changed words (`NoteRepository.noteChanged`). The benchmarks are in `docs/architecture.md`.
  On a phone, `FrameWatch` (`:core:designsystem`, `frames`) counts frames for the Developer page's test and its gauge, from the
  platform's `FrameSource`. To see a movement frame by frame, use `FilmStrips.kt`.
  A frame of a movement places pictures and composes nothing: `PhoneStage` keeps the list composed under a note, waits for
  the note to be drawn once, then moves both as `GraphicsLayer`s. What is slow in a page (keyboard, toolbars) waits for
  `LocalPageMoment`'s `arrived`. A page that takes another's place comes with `PushPages`, never by two fades, and one opened from the drawer
  comes over it: set the route, then `closeDrawerUnderPage()`. A row of the list is a `NoteSheet`, not Material's list item, and is made ahead (`RowsAhead`). The
  keyboard moves nothing by composition or padding: `PageCover` counts it, what stands on it reads that as it is placed, and
  `KeyboardRide` alone carries the note's page. The opening is one movement of the splash screen's own icon (`LaunchScreen`). On Android the notes open with the process (`SheafApplication`); whatever the first screen
  doesn't show waits for `Notes.Open.shown`.
- Versions are in `gradle/libs.versions.toml`. Add a library there, never inline in a build file.
- Build and test everything: `./gradlew build`. CI runs `scripts/ci.sh`, one Gradle run on one machine, so a new
  module's tests need `jvmTest` to run there. Tests of a screen take `androidx.compose.ui.test.v2.runDesktopComposeUiTest`:
  the one without `v2` goes on with a screen's coroutines on background threads, and fails now and then. The Rust core alone:
  `cargo test --workspace`. After changing what `crates/sheaf-core` exports, run `scripts/generate-bindings.sh`.
- CI makes no APK. Put the label `apk` on a pull request that changes how notes are saved, synced or backed up, and ask the
  owner to try its build before merging; anything else is tried in the next nightly (`scripts/previews.py`, `nightly.yml`).
- The README's pictures come from `ReadmeScreenshots.kt` and `docs/pictures/frame.py`. After a change to how those screens
  look, make them anew; never use anyone's real notes or photos.
- CI keeps its whole workspace on a Blacksmith sticky disk, and skips files that already passed. Test, build and release
  with `scripts/ship.py` (`docs/RELEASING.md`). It, `scripts/test_ship.py` and `.github/actions/setup` are the same files
  in sheaf, curiosity and FAndroidTerminal: change them in all three. What a run builds is kept on Cloudflare by
  `scripts/artifacts.py`, never with `actions/upload-artifact`, whose quota is full in a day; `docs/artifacts.md`. If Blacksmith's free minutes run out, set the
  repository or organization variable `CI_RUNNER` to `ubuntu-latest` to move every job back to GitHub's runners.
- Design: Android-native **Material 3** (Expressive where the APIs exist). Dynamic colour on Android 12+, Sheaf's
  own seed scheme elsewhere (desktop, older Android); components and tokens come from `MaterialTheme`, set up by
  `SheafTheme` in `:core:designsystem` with a small `SheafExtras` for roles Material lacks. Adaptive layouts by
  window width (`ShellLayout`): under 600dp the list then the editor, with a dock (`PhoneDock`, on `PeekNav` in
  `:core:designsystem`) and a drawer that pushes the page aside (`PushDrawer`); 600 to 1200dp a
  navigation rail | list | editor; from 1200dp a permanent drawer | list | editor.
  A button with a menu goes in a `MenuBox` with `SheafMenu` and `SheafMenuItem`, so that a held finger slides on to a choice (`HoldSlide.kt`).
  On a phone the open note runs under its bars, which hide as it is read (`BarHiding`); `PageCover` says how much they cover.
  What scrolls gets `Modifier.elastic()` and what is pressed `Modifier.squish()`, before its clickable.
  Everything moves at one pace (`PACE`, or the share of it chosen on the Developer page): take `tween`, `spring`, `fadeIn`, `animateFloatAsState` and the like from
  `app.sheaf.core.designsystem.motion`, not from Compose, and write Material's own times.
  Say what just happened with `snackbar.say(words, NoticeKind…)` (`SheafSnackbar.kt`), never with Material's snackbar; what must stay until it is answered with `keepSaying`.
  Vibrate through the helpers in `Haptics.kt`, by meaning; put what is drawn on a selected fill inside `SelectedInk`.
  Liquid glass is an experiment (`Experiment.LiquidGlass`), off by default, and its settings stay on the Experimental page
  until the owner approves otherwise in words: they don't like it yet. Make what floats over a page with `GlassSurface` or
  `Modifier.glass`, bottom sheets with `SheafSheet` and menus with `SheafMenu`, which are plain surfaces while it is off,
  and lay a screen on `Modifier.windowGround()`. The page under the glass is recorded with `glassScene`; never put glass
  inside the scene it looks through to, on other glass, or on a note. The glass is Sheaf's own: `GlassScene` puts the page
  out of focus once for every pane over it, one shader (`GlassShaders`) draws a pane in one pass, and `GlassTone` is that
  shader's sums in Kotlin, for what must stay readable. `GlassPixelsTest` holds the two together: change both or neither.
  Icons are Material icons (`material-icons-extended`, Apache-2.0). The font is the system's until someone chooses one
  of those in `BundledFonts.kt`; the files are unchanged from their makers, so keep them so (OFL), licences beside them. Sheaf matches the
  feature depth of a mature notes app, but never copy another app's look, icons, fonts, names or artwork.
  Settled design decisions, with their reasons and the accepted feel, are in `docs/design/craft.md`: read it before
  changing navigation, gestures or motion.
- App icons: `AppIcon` in `:core:model` lists them. Each is three 108dp vector drawables (`icon_<name>_ground`, `_art`,
  `_mono`) in `:core:designsystem`'s `composeResources/drawable`, which `:app:android` also reads as resources. A new
  one also needs its adaptive icon in `mipmap-anydpi`, its `activity-alias` in the manifest, and its name and idea in
  both string catalogs; `AppIconEntriesTest` and `SheafStringsTest` check. Never rename or remove a shipped alias. Keep
  the art inside the middle 66dp circle.
- Markdown: `crates/sheaf-core/src/markdown.rs` is the one converter both ways; change it with a test in
  `tests/markdown.rs` that keeps the round trip (blocks in, same blocks and same Markdown out).
- Words: every string a person sees comes from `SheafTheme.strings` (`SheafStrings.kt`), in both `EnglishStrings` and
  `ArabicStrings`. Never write UI text inline. Counts go through a function so Arabic can use `arabicPlural`.
- `reference/june`: parts of June, another notes app, to read from; nothing there is compiled. Its `SOURCE.md` says what
  is where, and that code copied out of it would stay GPL-3.0-only: write the idea anew instead.
- `promo/`: the promo film, as code. Nothing in the app's build reads it; the `render-promo` label on a pull request
  renders part one and `render-promo-2` part two (`promo/README.md`).
- Licence: GPL-3.0-or-later. Only add code and dependencies whose licences are compatible with it.

## Agent skills

Skills live in `.agents/skills/`, where Codex and other agents read them. `.claude/skills/` links to the same folders
for Claude Code.

- **Working skills** (`babysit-pr`, `diagnosing-bugs`, `file-pr`, `retro`, `takeover` and the rest) are Sheaf's own
  files, edited in place. Most are shortened from [tstack](https://github.com/t3dotgg/tstack) by Theo Browne and
  [Matt Pocock's skills](https://github.com/mattpocock/skills), both MIT; the `LICENSE` in a skill's folder names its
  source.
- **Android skills** (edge-to-edge, R8, ANRs, JNI and intent security, test setup) are links into
  `agent-skills/android`, an unmodified copy of Google's [android/skills](https://github.com/android/skills). To update
  it, copy the new files from upstream, read every changed file, and update its `SOURCE.md`. `r8-analyzer` asks to
  `pip install protobuf` and runs its own Python scripts.
- **Icon design skills** (`logo-design`, `icon-design`, `icon-draw`, `icon-critique`, `macos-app-icon-designer`,
  `iconfever`) are MIT-licensed icon and brand-mark skills installed in `.agents/skills/` (each carrying its own
  `LICENSE`) and linked in `.claude/skills/`.
- **`ui-hillclimb`** runs a UI/UX overhaul in `skin` or `skeleton` mode with blind review rounds. It is shared between
  the owner's repos; what is specific to Sheaf is in [docs/design/hillclimb.md](docs/design/hillclimb.md). Each subagent
  spends the owner's quota.

`full-send` and `catch-up` can merge, close or force-push (with lease), so they run only when the user asks for them.
Keep a skill to what the code and a capable model don't already supply, and add its link in `.claude/skills/`.
