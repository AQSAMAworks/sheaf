# Working on Sheaf

Guidance for coding agents (Claude Code, Codex, Cursor, Gemini CLI and others). Humans are welcome too.

## The project

Sheaf is a local-first notes app: Kotlin Multiplatform with Compose Multiplatform, Android first, desktop from the
same code. Each note is a Loro CRDT document held by a Rust core and bound to Kotlin with UniFFI. Storage is
SQLite inside the same Rust core (`NoteStore`): an update log, snapshots and a trigram FTS5 index, plus columns and
tables that mirror each note's pin, folder, hashtags, to-dos and links to other notes for the app's views. Pins and
folders live in the note's Loro `props` map so they sync; folders themselves are rows in the store. Kotlin reaches
it through `:core:data`'s `NoteRepository`. `:feature:editor` edits a note: `EditorController` holds the rules and
`NoteEditor` is its Compose UI; `:feature:notes` holds the folders, note list, search and trash screens, and
`:app:shared`'s `SheafApp` navigates between them; text fields never own text, they report changes and redraw from the engine. The
README has the full picture.

- Modules: `:core:model`, `:core:engine`, `:core:data`, `:core:designsystem`, `:feature:*`, `:app:shared`,
  `:app:android`, `:app:desktop`. Packages live under `app.sheaf`.
- Versions are in `gradle/libs.versions.toml`. Add a library there, never inline in a build file.
- Build and test everything: `./gradlew build`. CI runs the same command. The Rust core alone:
  `cargo test --workspace`. After changing what `crates/sheaf-core` exports, run `scripts/generate-bindings.sh`.
- Design: Android-native **Material 3** (Expressive where the APIs exist). Dynamic colour on Android 12+, Sheaf's
  own seed scheme elsewhere (desktop, older Android); components and tokens come from `MaterialTheme`, set up by
  `SheafTheme` in `:core:designsystem` with a small `SheafExtras` for roles Material lacks. Adaptive layouts by
  window width (`ShellLayout`): under 600dp the list then the editor, with a modal drawer; 600 to 1200dp a
  navigation rail | list | editor; from 1200dp a permanent drawer | list | editor.
  Icons are Material icons (`material-icons-extended`, Apache-2.0); the font is the system font. Sheaf matches the
  feature depth of a mature notes app, but never copy another app's look, icons, fonts, names or artwork.
- Markdown: `crates/sheaf-core/src/markdown.rs` is the one converter both ways; change it with a test in
  `tests/markdown.rs` that keeps the round trip (blocks in, same blocks and same Markdown out).
- Words: every string a person sees comes from `SheafTheme.strings` (`SheafStrings.kt`), in both `EnglishStrings` and
  `ArabicStrings`. Never write UI text inline. Counts go through a function so Arabic can use `arabicPlural`.
- Licence: GPL-3.0-or-later. Only add code and dependencies whose licences are compatible with it.

## Agent skills

`agent-skills/` holds skills copied from their authors' own repositories, each folder with its upstream licence and
a `SOURCE.md` that records the commit, what was included and what was left out.

| Folder | Source | What it is good for here |
| --- | --- | --- |
| `agent-skills/android` | [android/skills](https://github.com/android/skills), Google's official Android skills | Edge-to-edge, R8, ANRs, JNI and intent security, test setup |
| `agent-skills/tstack` | [tstack](https://github.com/t3dotgg/tstack) by Theo Browne | PR flow: filing, babysitting, reviewing, shipping, modernizing |
| `agent-skills/mattpocock` | [mattpocock/skills](https://github.com/mattpocock/skills) by Matt Pocock | Specs, tickets, TDD, design, bug diagnosis, code review |
| `agent-skills/pstack` | [pstack](https://github.com/cursor/plugins/tree/main/pstack) by Lauren Tan | `poteto-mode` and its playbooks (`hillclimb` for iterating on a UI until it is right), principles, review agents |

How each agent finds them:

- **Claude Code** loads the Android, tstack and Matt Pocock skills from `.claude/skills/` (links into
  `agent-skills/`). pstack runs as a plugin from this repo's own marketplace:
  `/plugin marketplace add ./` then `/plugin install pstack@sheaf`.
- **Codex and other agents** that read `.agents/skills/` get every skill there, pstack included.
- `tdd` exists in both Matt Pocock's set and pstack. The bare name is Matt's; pstack's is `/pstack:tdd`.

Before running these, know that:

- tstack's `full-send` and `catch-up` merge, close or force-push (with lease). Use them on purpose.
- pstack's `poteto-mode` goes ahead with external actions without asking, its `autopilot-full` playbook merges, and
  `setup-pstack` writes `~/.claude/rules/pstack-models.md`.
- Android's `r8-analyzer` asks to `pip install protobuf` and runs its own Python scripts.

Sheaf's own skill:

- **`ui-hillclimb`** (`.agents/skills/ui-hillclimb`, linked from `.claude/skills/`) runs a multi-agent UI/UX
  overhaul in `skin` or `skeleton` mode: an Opus co-designer and implementer, a blind visual judge, a fresh
  auditor of code and screenshots, and a pre-ship engineering check. It is adapted from the author's FlagenCare
  repository. It waits for approval of the stack and mode before touching code, and each subagent spends the
  owner's quota. pstack's `hillclimb` playbook is the lighter single-agent version.

To update a set, copy the new files from upstream, read every changed file, and update its `SOURCE.md`.
