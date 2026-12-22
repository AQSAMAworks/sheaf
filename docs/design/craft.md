# Sheaf: brief

The app's brief for the `app-craft` skill. Correct it when the code or the owner says otherwise.

Updated 22 December 2026 on `feat/living-library`, which rebuilds the phone's structure on top of PR #15. Notes app, Compose Multiplatform for Android and desktop.

**Job:** catch a thought in seconds, find it again without filing it.

**Identity (keep):** paper lying on a tinted ground, dynamic colour with a verdigris seed, soft expressive corners, calm. The rules are in `AGENTS.md`. In a word: quiet.

## Structure

**Jobs, order assumed (owner to correct):** write a thought now; go back to the note I was in; find an old note by a word in it; tick what is done; file things, occasionally.

**On a phone (structure B, chosen 22 December 2026).** The owner found the drawer "far from creative or smart" and the app "not modern by this month's standards", and left the choice open; B was picked for them and waits for their verdict from a phone.

- The list runs edge to edge under two round buttons: the menu, and the view's options. The view's name is a large title that moves up between them once it scrolls away; tapping it goes back to the top.
- **The dock**, under the thumb, holds what is done daily: Notes, To-dos, Search, and create apart from them. It changes the kind of thing. Its first item is also where you are: in a folder it takes that folder's icon and name, and tapping it goes back to all notes.
- **The drawer** changes the scope, and answers questions before it is a menu: the week as bars (slide along the days for what was written on each), live tiles (to-dos left, what is pinned, what has no folder, the last picture), folders in their colours, tags. Settings, Trash and New note stay at its foot. It pushes the page aside as a card and follows the finger.
- Picking notes and searching take the dock's place, so their buttons are under the thumb too. Search has its field over the keyboard and its filters over the field.
- "Jump back in" is no longer a row of chips over the list; it is behind a hold on Notes.
- A note without a title goes by its first line everywhere (`NoteSummary.headline`); "Untitled" is only for an empty one.

The wide rail and the permanent drawer keep their places and have the same tiles and week.

**Only the owner can answer:** whether they keep to-dos in Sheaf, whether they file into folders or search, and whether the week strip earns its place at the top of the drawer.

## Binding facts

- Current Compose with Material 3 Expressive, so nothing in the toolchain limits it.
- On a phone: `PhoneChrome.kt` (dock, top buttons, picking, search) and `PushDrawer.kt`. Wide layouts and the desktop have a rail or a permanent drawer and need a mouse and keyboard answer for every gesture.
- Already there: swipe to pin or trash with a threshold haptic (rows and gallery cards), hold to select that turns into dragging onto folders, a view menu that stays open, recent searches, templates. Build on these. A lift menu would fight the hold on note rows.
- Every vibration passes through `GatedHaptics` (one setting, at most one frequent tick in 35 ms). New gestures use the named helpers in `Haptics.kt` (`tick`, `hold`, `threshold`, `confirm`); some older calls still name the Compose type directly.
- Wallpaper colours can make `secondaryContainer` dark in a light theme, so anything on a selected fill goes inside `SelectedInk`.
- Strings go to both catalogs in `SheafStrings.kt`; counts go through functions.
- Proof: the `Screenshots` harness and Compose UI tests. The Rust core must be built for anything that opens notes; the owner's laptop can do it since 22 December 2026 (rustup, `cargo-ndk`), one heavy job at a time. The Preview APK workflow gives a phone build.

## Moments

Built, waiting for the owner's thumb:
1. **Hold a dock item, slide, let go.** Notes: four to pick up again. To-dos: the next ones, and letting go on one ticks it without opening a note (Undo follows). Search: recent words. Create: template, drawing, checklist, note. A tap makes a plain note at once. Tuned in `PeekNavState`.
2. **Hold and slide a line** (Sheaf's own). The typing row's arrows move the line the caret is in, a step per row's height, so the thumb stays by the keyboard. The handle in the margin is a pill a thumb can hit: drag to move, tap for move, duplicate and delete. It keeps Android's Back gesture off its bit of the edge.
3. **Slide along the week** in the drawer.

Next, best first:
1. **Hold Back in a note** to see the notes you came through, and slide to one. Sheaf has links between notes, so the trail is real.
2. **Paint the checkboxes:** slide down a checklist to tick several, one tick of haptic each, one undo for all.
3. **Times on demand:** pull the list sideways to see when each note changed; it springs back. Check it against row swipes.
