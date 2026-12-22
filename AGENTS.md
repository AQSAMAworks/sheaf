# Working on Sheaf

Guidance for coding agents (Claude Code, Codex, Cursor, Gemini CLI and others). Humans are welcome too.

## The project

Sheaf is a local-first notes app: Kotlin Multiplatform with Compose Multiplatform, Android first, desktop from the
same code. Each note is a Loro CRDT document held by a Rust core and bound to Kotlin with UniFFI. Storage is
SQLite inside the same Rust core (`NoteStore`): an update log, snapshots and a trigram FTS5 index, plus columns and
tables that mirror each note's pin, folder, hashtags and to-dos for the library's views. Pins and folders live in the
note's Loro `props` map so they sync; folders themselves are rows in the store. Kotlin reaches
it through `:core:data`'s `NoteRepository`. `:feature:editor` edits a note: `EditorController` holds the rules and
`NoteEditor` is its Compose UI; `:feature:notes` holds the folders, note list, search and trash screens, and
`:app:shared`'s `SheafApp` navigates between them; text fields never own text, they report changes and redraw from the engine. The
README has the full picture.

- Modules: `:core:model`, `:core:engine`, `:core:data`, `:core:designsystem`, `:feature:*`, `:app:shared`,
  `:app:android`, `:app:desktop`. Packages live under `app.sheaf`.
- Versions are in `gradle/libs.versions.toml`. Add a library there, never inline in a build file.
- Build and test everything: `./gradlew build`. CI runs the same command. The Rust core alone:
  `cargo test --workspace`. After changing what `crates/sheaf-core` exports, run `scripts/generate-bindings.sh`.
- Design: a grouped list layout (large titles, rounded card groups, hairline dividers, one gold accent). Colours, type,
  shapes and the shared pieces in `Grouped.kt` come from `:core:designsystem` and `:feature:notes`; don't hard-code them
  in features. Never copy another app's icons, fonts, names or artwork; use Lucide icons and the system font.
- Markdown: `crates/sheaf-core/src/markdown.rs` is the one converter both ways; change it with a test in
  `tests/markdown.rs` that keeps the round trip (blocks in, same blocks and same Markdown out).
- Words: every string a person sees comes from `SheafTheme.strings` (`SheafStrings.kt`), in both `EnglishStrings` and
  `ArabicStrings`. Never write UI text inline. Counts go through a function so Arabic can use `arabicPlural`.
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
- **`ui-hillclimb`** runs a UI/UX overhaul in `skin` or `skeleton` mode with blind review rounds. Each subagent spends
  the owner's quota.

`full-send` and `catch-up` can merge, close or force-push (with lease), so they run only when the user asks for them.
Keep a skill to what the code and a capable model don't already supply, and add its link in `.claude/skills/`.
