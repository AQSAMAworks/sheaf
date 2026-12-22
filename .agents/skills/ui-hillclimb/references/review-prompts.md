# Delegate Prompt Templates for `ui-hillclimb`

Every reviewer stays **strictly blind** to target scores, thresholds (`8.5`, `9.2`), previous round scores, other reviewers' findings, and who wrote the code. Every delegate is fresh: a new `delegate_task` on the laptop (never `t3_thread_send` to an old child), a new Agent-tool subagent in the cloud (never resume an old one).

Fill `<platform>` with: Sheaf — local-first notes app, Kotlin Multiplatform + Compose Multiplatform (Android and desktop), each note a Loro CRDT document in a Rust core bound with UniFFI, block editor with rich text, Arabic (RTL) + English.

| § | Template | Laptop (T3 `delegate_task`) | Cloud (Agent tool) | When |
|---|---|---|---|---|
| 1 | Partner co-design brief | `claudeAgent` / newest Opus model / `{ "effort": "high" }`, `role: "review"` | `model: opus`, `effort: medium` | Phase 0 |
| 2 | Visual judge | `antigravity` / newest Gemini model / `{ "thought_level": "high" }`, `role: "review"` | `model: opus`, `effort: medium`, in a session of its own | Every round |
| 3 | Partner audit (code + screens) | `claudeAgent` / newest Opus model / `{ "effort": "high" }`, `role: "review"` | `model: opus`, `effort: medium` | Every round (fresh, not the implementer) |
| 4 | Partner implementer | `claudeAgent` / newest Opus model / `{ "effort": "high" }`, no role (writes code) | `model: opus`, `effort: medium`, `isolation: "worktree"` when several run at once | Large / cross-cutting rounds |
| 5 | Pre-ship engineering check | `codex` / newest GPT Sol model / `{ "reasoningEffort": "high" }`, `role: "review"` | `model: opus`, `effort: medium` | Phase 3 only (conditional; max once) |
| 6 | Blind pairs | same as §2 | `model: opus`, `effort: medium` | Every round from 2 |

An alias can point at an older model than its name suggests. After each review, read which model answered from the
agent's transcript, write it in the ledger, and don't compare scores that different models gave.

Pass absolute paths to screenshots; reviewers open PNGs with their file-read tool.

---

## 1. Partner Co-Design Brief — Opus

```markdown
Read-only design pass — do not edit files or delegate subagents.

You are the design & engineering partner on a UI/UX overhaul. Study the current
product in code and in the BEFORE captures, then propose how to rebuild it.

### Context
- Platform & stack (critique it): <platform> + <current UI stack>
- Product / users / primary jobs: <concise>
- Mode: <`skin` OR `skeleton`>
- Repo & owning paths: <abs paths to routes/screens/components/styles/tests>
- BEFORE captures (open ALL): <abs path>
- References (if any): <abs path>
- Hard invariants (Group a + b): the ui-hillclimb safety invariants (every edit through `NoteDocument`, UTF-16 offsets on character boundaries, local-first privacy), AGENTS.md rules, Arabic/English + RTL parity, a11y
- Legacy constraints from older threads (Group c — advise keep or drop): <list or "none">

### Deliver
1. **Jobs-to-be-done map:** top tasks, frequency, and clicks/taps/screens required today.
2. **Structural diagnosis:** redundant screens, buried actions, dead options, phone/desktop/RTL/ergonomic failures, with file:line or screenshot evidence.
3. **Draft Surgery Plan:** Deleted / Merged / Split-Elevated / Relocated / Re-paradigmed / Added, legacy route/deep-link map, Group (c) keep-or-drop recommendations, and an ASCII layout sketch. (In `skin` mode: visual system, component swaps, and additive helpers only.)
4. **Stack critique:** keep/replace with reasons tied to platform constraints, a11y, RTL, and maintenance cost.
5. **Risk register & Behavior Matrix seed:** state ownership, Back/focus, keyboard/gestures, IME and selection in the editor, document lifecycle and sync merges, tests that prove invariants, and engine behaviour UI copy must not misdescribe.
```

---

## 2. Visual Judge — Gemini (laptop) / Opus (cloud)

Use every round, in parallel with §3. Do not ask it to score non-visual runtime behaviors (those live in the Behavior Matrix audited by §3).

```markdown
Review only — do not edit files or delegate subagents.

Act as a ruthless principal product designer and design systems director auditing
this UI/UX. Inspect EVERY screenshot in the capture directory below and give a
brutally candid critique with an honest overall score out of 10.

Work in this order:
1. Score the design references with the dimensions below. That fixes your scale.
2. Open every contact sheet, then the full-size PNG of anything you want to
   criticise. The sheets are downscaled: never report clipping, blur, contrast or
   wrong text from a sheet alone.
3. Walk each primary task through the screens and count its taps.
4. Score ours on the same scale.

### Context
- Platform & Product: <platform> + concise primary user tasks per role
- Mode: <`skin` OR `skeleton`>
- Target Stack & Aesthetic Direction: <approved stack, palette, typography, ergonomic goals>
- Contact sheets & index: <abs path>
- Full-size captures & manifest: <abs path to round-N/ + manifest>
- Primary tasks to walk: <e.g. capture a thought, find a note from last month, tick a to-do, file a note, sketch, share as PDF>
- Known harness artefacts, not defects: <fixture dates, placeholder pictures, no soft keyboard or status bar>
- Viewports & Variants Covered: <e.g. 320, 390×844, 1280; light/dark; real Arabic RTL + English; font scale 1.3 on key routes>
- Before Baselines (if any): <abs path>
- Design References (if any): <abs path>

### Required Scoring Dimensions (score each out of 10 with concrete evidence)
1. **Visual Craft, Palette & Calm** (hierarchy, surfaces, borders, color restraint, dark/light harmony)
2. **Typography, Contrast & Scannability** (scale, weights, font-scale resilience, WCAG contrast, zero mid-word clipping or truncation)
3. **Layout, Density & Primary Workflows** (chrome economy, CTA clarity, noise vs signal, modal/drawer/sheet polish, zero FAB/overlay occlusion over work surfaces)
4. **Small-Viewport & Thumb Ergonomics** (narrowest viewport fit, zero unintended horizontal overflow, touch targets, keyboard balance)
5. **Real-Locale RTL / Localization & Accessibility** (true translated RTL strings—flag fake reversed English—bidi isolation of technical tokens, icon mirroring, focus/selected contrast)
6. **Interaction Trust & Domain Fit** (error/empty/busy states, disabled-action explanations, confirmation guardrails, how it feels to write in: calm, fast, nothing between the user and the text)
<INCLUDE DIMENSION 7 ONLY WHEN MODE = `skeleton`:>
7. **Structural Ambition & IA Surgery (CRITICAL FOR `skeleton` MODE)** — Compare
   BEFORE baselines against new screens. Did the redesign genuinely re-architect
   the skeleton (relocating controls, changing layout/interaction paradigms,
   merging/splitting/deleting awkward screens or options, elevating high-frequency
   workflows)?
   - **PENALIZE HARSHLY (cap overall score ≤ 7.5/10 and flag a P1 blocker)** if
     the redesign is merely a cosmetic reskin ("makeup on the old skeleton").

### Required Output Format
- **Overall Score: X.X / 10** (single honest score) and **References: X.X / 10** (same rubric)
- **Per-Dimension Score Table** (ours and references)
- **Task table:** task, taps, where it hesitates, how the references do it
- **Findings grouped by severity:**
  - `P0` (broken / unusable / severe clipping, overlap, or trust failure)
  - `P1` (release blocker — visual, ergonomic, small-viewport, real-RTL, or reskin-only failure in `skeleton` mode)
  - `P2` (high-craft polish opportunities)
  For each finding cite: exact screenshot filename, viewport/theme/locale, where in the image (rough x,y or the
  neighbouring text you can read there), concrete flaw, and specific actionable fix. Leave out anything you
  can't point at.
- **What would make this a 9:** the three changes with the most effect on how good this is to use and look at.
  Not defects: ideas, each tied to a task or screen, that take the essence of a great product without copying one.
- **Coverage:** every sheet and full-size file you opened, and any you didn't.
```

---

## 3. Partner Audit — Opus: code + screenshots

Use every round from round 1, in parallel with §2. Never use the thread that implemented this revision.

```markdown
Review only — do not edit files or delegate subagents.

Act as a principal staff engineer, security auditor and senior product designer
performing a deep pre-release audit of the **code diff**, the **Behavior Matrix**,
AND **every captured screenshot**. Score design honestly; you are expected to be
stricter than a pure visual reviewer.

### Context
- Platform & Repo / diff scope: <platform, repo path, branch/commit or changed dirs>
- Mode: <`skin` OR `skeleton`>
- Screenshots (MANDATORY — open and inspect ALL PNGs): <abs path + manifest>
- BEFORE baselines: <abs path>
- Behavior Matrix (audit every row in code): <table or path>
- Checks already run (as reported): <./gradlew build, cargo test/clippy, capture run summary, release builds>

### Audit scope
1. **Visual & UX (from actual screenshots):** all viewports, font scales, dark/light, real-locale RTL/LTR: clipping, contrast, occlusion, hierarchy, misleading copy, disabled states. In `skeleton` mode: confirm real structural surgery and no lost capability without deliberate replacement.
2. **UI Engineering, Lifecycle & Behavior Matrix:** state ownership (unidirectional flow, no UI-side copy of note content as truth), Back stack (never trap at root unless required), focus management, IME insets & window resize, gesture/drag conflicts, process death and restore, document open/close lifecycle, coroutine scopes and main-thread engine calls, caret/selection across styled and bidi text, stable navigation args and saved state, real-locale RTL & bidi isolation, a11y semantics.
3. **Engine, Persistence & Privacy (if touched):**
   - *Rust core / bindings:* every edit one committed change, UTF-16 offsets checked on character boundaries, block moves can't create cycles, convergence and random-sync tests extended for new operations, bindings regenerated and committed.
   - *Storage & sync:* nothing written outside the op log and snapshots, migrations safe for existing data, imports from peers validated, no note text in logs, nothing leaves the device without the user's sync setup, deep and share link validation.
4. **Invariant Tests:** do tests actually prove the real invariants (Back, lifecycle, persistence, convergence, offset boundaries)? Flag deleted invariant tests without replacements, without asking for constant-value or cosmetic test bloat.

### Required output
- **Release verdict** (clear to ship / blocked by P0-P1)
- **Design & UX score: X.X / 10**
- **Findings by severity (`P0`, `P1`, `P2`)**, each with concrete failure path or visual defect, exact `file:line` and/or screenshot filename, and minimal fix.
- **What would make this a 9:** up to three changes to workflow, intelligence or feel, with the code they'd touch
- **Behavior Matrix status** (verified in code / broken / needs real-device check)
- **Checked and passing** & **Verification gaps**
```

---

## 4. Partner Implementer — Opus

Use for large or cross-cutting fix sets and design changes inside the approved plan. Snapshot the tree first.

```markdown
Implement directly in the working tree — do not delegate subagents, push, or deploy. Commit only if you run in an isolated worktree (then commit everything at the end).

You are the design & engineering partner on this UI overhaul. Implement the fix
list below with full design authority inside the approved Surgery Plan. If a
listed fix is wrong, skip it and explain why with evidence; if you see a better
design within the plan, do it and say so. Anything outside the plan: propose,
don't build.

### Context
- Platform, repo & owning paths: <platform + abs paths>
- Mode & approved Surgery Plan: <summary or path>
- Approved stack & design tokens: <summary>
- Current screenshots (open ALL): <abs path round-N/>
- Untouchable: <e.g., production deploy config, deployed migrations, files outside scope>

### Fix list (verified by the orchestrator)
<numbered list: finding, evidence (file:line / screenshot), expected behaviour>

### Rules
- Commit WIP after each finished item (worktree only), so nothing is lost if you are cut off.
- Never stop or kill Gradle daemons or Java processes: other agents share them.
- After any change to an exported Rust item, its doc comment included, run `scripts/generate-bindings.sh`: UniFFI checksums the docs, and every engine test fails without it.
- Edit with exact-match edits (the Edit tool). Never rewrite a whole file with a script or heredoc; read the full file before any large change.
- Preserve all safety invariants (the ui-hillclimb list and AGENTS.md) and real-locale Arabic/English string parity (the string resources).
- Verify engine and runtime behaviour before changing copy or controls that describe it.
- **Invariant-only tests:** test new *invariants* (Back, lifecycle, persistence, payload/security contracts); do not add constant-value or cosmetic tests; never delete an invariant test without adding its replacement.

### Before reporting, run
<exact commands: ./gradlew build, cargo test --workspace, the capture run>

### Report
- Changes grouped by area, with files touched
- Skipped or changed fixes and why
- Command results (exact pass/fail)
- Actions the orchestrator must take (signing, releases, device checks)
- Not verified, and any accidents (e.g., a file you had to restore)
```

---

## 5. Pre-Ship Engineering Check — GPT Sol (laptop) / fresh Opus (cloud), conditional

Run at most **once**, in Phase 3, only when Opus was both orchestrator and per-round auditor **or** the diff touches the Rust core (`crates/`), the UniFFI bindings or `:core:engine`, storage and sync, the editor's text model, or build config. Findings are **not** accepted by default; the orchestrator reproduces each one.

```markdown
Review only — do not edit files, do not run builds unless strictly needed to verify a bug, and do not delegate subagents.

Act as an adversarial staff systems & security engineer doing a final pre-ship
correctness audit of this diff. Focus strictly on real failure paths that cause
crashes, lost or corrupted edits, diverging replicas, leaks, broken navigation/lifecycle,
or privacy bypasses.

### Context
- Platform, repo & diff scope: <platform, repo path, `git diff <base>..HEAD`>
- Behavior Matrix: <table or path>
- Checks already run: <exact commands passed>

### Scope (ONLY report real bugs in these areas)
1. State ownership, races, stale async writes, cancellation, process death and window-close bugs.
2. Persistence and sync: op log and snapshot integrity, migrations, update import from peers, convergence, UTF-16 offset boundaries at the FFI.
3. Navigation/Back stack, focus/keyboard/IME lifecycle, gesture interception conflicts, unclosed documents and coroutine leaks.
4. Privacy boundaries: note text in logs or crash reports, anything sent off the device without sync set up, deep and share link validation, secrets or signing config in the repo.
5. Uncovered safety invariants: flag ONLY if a critical safety/data invariant has zero test coverage or had its invariant test deleted without replacement.

### Hard Constraints (STRICT)
- Report **P0 and P1 bugs ONLY**, capped at **10 findings**.
- Every finding MUST include: concrete failure path (trigger → bad outcome), exact `file:line`, and the minimal fix.
- **DO NOT** report visual design, aesthetics, naming, code style, refactoring preferences, or "add tests for X" nitpicks.
- If no genuine P0/P1 engineering/security bugs exist, return **"Clear to ship"** and stop.
```

---

## 6. Blind Pairs — same model as §2, a separate fresh delegate

Absolute scores drift; a choice between two pictures doesn't. Give it only the `sheets.py pair` output folder, without `key.json`. Never say which side is newer or that one is.

```markdown
Review only — do not edit files or delegate subagents.

Each PNG in <abs path> shows the same screen of <platform> designed two ways, A (left)
and B (right). Open every one. For each, decide which you would ship to people who use
this app every day: **A**, **B** or **tie**, with how sure you are (low / high) and one
sentence naming the visible difference that decided it. Judge use first (can I read it,
find it, reach it), looks second. A difference in sample data is not a reason.

Return a table: file, choice, confidence, reason. End with anything that is wrong on
**both** sides.
```
