# Sheaf: brief

The app's brief for the `app-craft` skill. Correct it when the code or the owner says otherwise.

Read on 22 December 2026 at `7dbeafb`, the head of PR #15 (`claude/gallant-carson-p3aajk`), which rebuilds the whole interface. Notes app, Compose Multiplatform for Android and desktop. Everything below describes that branch. Until it merges, `main` has the older interface, so base design work on the branch and expect other sessions to push to it.

**Job:** catch a thought in seconds, find it again without filing it.

**Identity (keep):** paper lying on a tinted ground, dynamic colour with a verdigris seed, soft expressive corners, calm. The rules are in `AGENTS.md`. In a word: quiet.

## Structure

**Jobs, order assumed (owner to correct):** write a thought now; go back to the note I was in; find an old note by a word in it; tick what is done; file things, occasionally.

**Today, on a phone:** opens on the list, search doubling as the top bar, one create button. It also makes a checklist, a drawing or a template. The drawer holds All notes, Pinned, To-dos, Pictures (once there are any), Not in a folder, folders, tags, Trash and Settings.

**What gets in the way:**
- The drawer mixes four sorts of thing: views (Pinned, Pictures, Not in a folder), another kind with its own actions (To-dos, ticked in place), contexts (folders, tags) and rare places (Trash, Settings).
- To-dos is the likeliest daily visit after the list, and it is hidden two touches away at the top corner.
- Search, a main job, sits at the top of the screen. Pinned appears both in the drawer and at the head of the list.

**First guesses, unproven.** From reading code, not from use. They all rearrange tabs, so treat them as a start to argue with, and look for ideas that question more:
- **A, today's, tidied:** drawer only, with Pinned and Pictures as filters on the list. Right if To-dos is seldom used.
- **B, small bar plus drawer:** a bar with Notes and To-dos, search and create as buttons beside it; the drawer keeps only folders, tags, Trash and Settings. The bar changes the kind, the drawer changes the scope.
- **C, no drawer:** Notes, To-dos and Folders in the bar, tags as chips in search, settings behind an icon. Everything visible, but a deep folder tree is slower to jump around.

PR #15 chose the drawer deliberately, so B and C reverse a decision and need the owner. The wide rail and permanent drawer stay in these three.

**Only the owner can answer:** whether they keep to-dos in Sheaf, and whether they file into folders or search.

## Binding facts

- Current Compose with Material 3 Expressive, so nothing in the toolchain limits it.
- On a phone: a modal drawer, search at the top, one create button at the bottom. No bottom bar. Wide layouts and the desktop have a rail or a permanent drawer and need a mouse and keyboard answer for every gesture.
- Already there: swipe to pin or trash with a threshold haptic, hold to select that turns into dragging onto folders, a view menu that stays open, recent searches, templates. Build on these. A lift menu would fight the hold on note rows.
- Haptics are called through Compose directly and have no setting.
- Strings go to both catalogs in `SheafStrings.kt`; counts go through functions.
- Proof: the `Screenshots` harness and Compose UI tests. The Rust core must be built for anything that opens notes, and the owner's laptop has no Rust installed, so use CI or a cloud session. The Preview APK workflow gives a phone build.

## Moments, best first

1. **Hold a bar item** for the last few things inside it. Needs structure B or C.
2. **Hold create, slide, release:** note, checklist, drawing or template in one movement. A tap should make a plain note at once.
3. **Hold Back in a note** to see the notes you came through, and slide to one. Sheaf has links between notes, so the trail is real.
4. **Paint the checkboxes:** slide down a checklist to tick several, one tick of haptic each, one undo for all.
5. **Times on demand:** pull the list sideways to see when each note changed; it springs back. Check it against row swipes.
6. **Haptics setting,** with every existing call going through one named helper.
