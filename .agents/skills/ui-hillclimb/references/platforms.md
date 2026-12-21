# Sheaf platform profile for `ui-hillclimb`

Sheaf is one Kotlin Multiplatform codebase: Compose Multiplatform UI in `:app:shared` and `:feature:*`, shipped on
Android and desktop (JVM). Each note is a Loro document in the Rust core (`crates/sheaf-core`), reached through
`:core:engine`. The desktop JVM renders the same composables as Android, so screenshots are taken there; Android-only
behaviour is checked in CI and on a device.

| Area | How |
|---|---|
| **Capture harness** | JVM screenshot tests that render each screen and state with `runComposeUiTest` / `ImageComposeScene` and write PNGs plus a manifest to `build/hillclimb/`. Use the repo's screenshot task if AGENTS.md names one; if the harness doesn't exist yet, building it is the first step of Phase 1. Seed notes through `NoteDocument` with synthetic content (long notes, nested blocks, code, Arabic with English inside). Before the first capture check the typeface: `fc-match "Noto Sans"` or the capture itself must show Roboto with Noto Sans Arabic, as on a phone, not DejaVu Sans (`apt-get install fonts-roboto fonts-noto-core`, then a `fonts.conf` rule that puts Roboto first). A review of the wrong font scores spacing, weight and truncation nobody will see. |
| **Required variants** | Widths 320dp, 390×844, 840dp and desktop 1280; light and dark; `ar` (RTL) and `en`; font scale 1.3 on key screens. Narrow the run while iterating; run the full matrix for round captures. Arabic is real translated copy from the string resources, never mirrored English. |
| **Fast per-round checks** | `./gradlew build` and `cargo test --workspace`; `cargo clippy --all-targets -- -D warnings` and `scripts/generate-bindings.sh` (then `git diff --exit-code core/engine/src/jvmShared`) when `crates/` changed. In a cloud session that can't reach Google's Maven, Gradle runs only in CI: push and read the run. |
| **Release check** | `./gradlew :app:android:assembleRelease` (R8 on, baseline profile) and `:app:desktop:packageDistributionForCurrentOS`, plus the CI workflow on the PR. |
| **Navigation & Back** | Predictive Back on Android and Esc on desktop close sheets, menus and dialogs before leaving a destination; deep and share links land on the right note; no trapped Back at the root. |
| **Input & keyboard** | Visible focus and full keyboard use on desktop (shortcuts for formatting, block moves, search), dialogs trap and restore focus, touch targets ≥ 48dp, IME insets on forms and in the editor, caret and selection correct across styled runs and RTL/LTR mixes, bidi isolation for numbers, code and links inside Arabic text. |
| **Lifecycle & runtime** | Documents opened and closed with their screen; edits survive process death and window close; engine work off the main thread; a sync merge arriving mid-edit keeps the caret and never loses typed text. |
| **Data & privacy boundaries** | All note content through `NoteDocument`; nothing synced without the user's setup; no note text in logs or crash reports; only synthetic data in committed screenshots. |
| **Preview & delivery** | The PR's CI run builds the Android APK and runs every test; desktop runs locally with `./gradlew :app:desktop:run`. Don't start a local Android emulator from a cloud session. |
| **Sheaf's commands** | App screens: `./gradlew :app:shared:jvmTest --tests '*Screenshots*'` into `app/shared/build/hillclimb/`, narrowed with `-Dsheaf.shots=<text>`. Editor, canvas and exports: `:feature:editor:jvmTest --tests '*Screenshots*'` into `feature/editor/build/hillclimb/`. Each full run takes several minutes: run it in the background, and use `--parallel --continue` when building several modules. |
| **References** | Screenshots of comparable apps for calibration stay in the gitignored `build/`; never commit them. Take their essence (hierarchy, density, number of steps), never their look, icons, names or artwork. |
