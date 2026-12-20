---
name: ui-hillclimb
description: >-
  Run a multi-agent UI/UX hill-climbing overhaul of Sheaf (Kotlin Multiplatform + Compose Multiplatform,
  Android and desktop, Arabic RTL and English) in `skin` mode (visual/component/ergonomic overhaul that keeps
  the core IA) or `skeleton` mode (unrestricted structural, IA, layout and interaction surgery). Roles are
  assigned by job: an Opus co-designer and implementer, a blind visual judge, a fresh Opus code+screenshot
  auditor, and an optional pre-ship engineering check. Works on the laptop (T3 Code: Gemini judge, GPT Sol
  check) and in Claude Code cloud sessions (Claude subagents only). Use when the user asks for `ui-hillclimb`,
  UI hill climbing, skin vs skeleton redesign, or a deep multi-agent UI/UX overhaul. Explicit user request only.
disable-model-invocation: true
---

# UI Hillclimb (`skin` & `skeleton`)

Adapted for Sheaf from the `ui-hillclimb` skill in the author's FlagenCare repository. The method is the same;
the stack, commands and safety invariants are Sheaf's.

Deliver transformative UI/UX through four gates:
**0. Stack, constraints & mode (wait for approval)** → **1. Baseline, build & evidence** → **2. Partnered hill
climb** → **3. Release check, preview & ship**.

**Ambition (default stance):** models get stronger every month, so never hold back. Each round takes a **large
batch of changes at once**: whole screen families or the whole app, all states, Arabic and English, light and
dark, phone and desktop. Don't polish one screen at a time; rounds 1–2 should already look like the final
product. Run independent screen families (library and home, editor, search, settings and sync, onboarding) in
parallel, one implementer per family on disjoint files. Within a family the order stays: judge and audit, then
fix. Target 2–3 rounds, cap at 5. In `skin` mode push as far as the IA allows; in `skeleton` mode make the bold
structural move in round 1.

Read [references/platforms.md](./references/platforms.md) (Sheaf capture, checks and preview) before Phase 1.
For a lighter single-agent loop, pstack's `hillclimb` playbook (`agent-skills/pstack`) covers the same idea.

## Where am I? (decide once)

| Check | Environment | How to delegate |
|---|---|---|
| `orchestrator_capabilities` / `delegate_task` exist | **Laptop (T3 Code)** | `delegate_task`; call `orchestrator_capabilities` once first. Reviewers get `role: "review"`. |
| `CLAUDE_CODE_REMOTE=true`, no T3 tools | **Cloud (Claude Code on the web)** | Agent tool, a fresh subagent per job (`model: opus` / `sonnet`). Reviewers get "Review only" prompts; parallel implementers get `isolation: "worktree"`. |

If a required model is unavailable, say so; never silently substitute across providers.

## The team (roles by job; the orchestrator never scores its own work)

| Job | Laptop (T3) | Cloud |
|---|---|---|
| Co-design & large implementation | fresh `claudeAgent` with the newest Opus model, `{ "effort": "high" }` (or the orchestrator) | fresh `opus` subagent (or the orchestrator) |
| Per-round visual judge (blind) | fresh `antigravity` with the newest Gemini model, `{ "thought_level": "high" }` | fresh `sonnet` subagent (a different model from the implementer) |
| Per-round audit (code + screens) | fresh `claudeAgent` with the newest Opus model, high effort, never the implementer | fresh `opus` subagent, never the implementer |
| Pre-ship engineering check (conditional, once) | `codex` with the newest GPT Sol model, `{ "reasoningEffort": "high" }` | fresh `opus` subagent with the §5 prompt |

If Gemini or Codex orchestrates on the laptop, Opus still co-designs, implements and audits; a Codex
orchestrator skips the pre-ship check (it already covers engineering). Log which model orchestrated each round.

- **Why Opus is a partner:** it catches workflow, Back/focus, state-race, lifecycle, test-coverage and
  data-model bugs that pure visual judges miss, and it scores more strictly. Guard against scripted whole-file
  edits wiping code and broken capture scripts: snapshot before handing off and keep the canonical captures
  with the orchestrator.
- **Taking the partner seriously:** accept Opus P0/P1 and engineering findings by default; reject one only after
  reproducing it and citing counter-evidence (`file:line`, contract, screenshot) in the ledger. When the judge
  and the auditor disagree, decide from the screenshots and prefer the auditor on workflow, state, a11y and
  editing-model fit. The partner has real design authority inside the approved plan; anything outside it comes
  back as a proposal.
- **Pre-ship check guardrails:** never a visual judge, designer or UI writer. Runs at most once, in Phase 3,
  only when (a) Opus was both orchestrator and auditor, or (b) the diff touches the Rust core
  (`crates/`), the UniFFI bindings or `:core:engine`, storage and sync, the editor's text model, or build
  config. Its findings are **not** accepted by default: each needs a concrete P0/P1 failure path plus
  `file:line`, reproduced by the orchestrator. Track in the ledger whether it caught anything unique; after two
  climbs with nothing unique, drop it.

---

## Phase 0 — Stack, constraints & mode (HARD STOP BEFORE CODING)

Do **not** edit application code until the user approves both the **UI stack** and the **mode**.

1. **Inspect** AGENTS.md, README, the owning code under `app/shared`, `feature/*`, `core/designsystem`, and any
   user-supplied media or mockups. Capture BEFORE screens (Phase 1 step 1) now if none exist.
2. **Sort inherited constraints:**
   - **(a) Hard safety invariants** — never broken (the list below).
   - **(b) Current-user & AGENTS.md rules** — kept unless the user changes them (the approved "calm ink"
     direction, design tokens from `:core:designsystem`, GPL-compatible dependencies).
   - **(c) Legacy constraints from older threads / weaker models** — evidence of intent, not law. List them once
     as **"keep or drop?"**; in `skeleton` mode propose dropping any that clearly harm UX.
3. **Partner co-design pass:** a fresh Opus with the **Co-Design Brief** ([review-prompts.md](./references/review-prompts.md)
   §1) and the BEFORE captures. Merge the best of its plan with yours and credit where its ideas won.
4. **Co-design the stack with the user:** Compose primitives and `:core:designsystem` tokens, Material 3 usage,
   typography for Arabic and Latin, light/dark, RTL, phone, foldable and desktop window classes, keyboard and
   pointer on desktop, and any engine or state change the UX needs.
5. **Lock the mode:**

| Mode | Scope & authority | Choose when |
|---|---|---|
| **`skin`** | Visual, component and ergonomic overhaul **keeping the core IA**: tokens, primitives, typography, themes, icons, spacing, adaptive polish, additive helpers; destinations and screens stay recognizable. | Navigation, habits or route contracts must stay stable; the gap is craft or polish. |
| **`skeleton`** | **Unrestricted structural, IA and UX surgery**: everything in `skin` plus relocating controls, changing layouts and interaction paradigms, merging/splitting/deleting screens and options, new high-leverage workflows, rewriting UI structure, tests and (when needed) state shapes. No makeup-only reskins. | You want reconstructive surgery, not a new coat of paint. |

6. **`skeleton` pre-build gate:** a concise **Surgery Plan**: Deleted / Merged / Split or Elevated / Relocated /
   Re-paradigmed / Added, the destination and deep-link map (navigation routes, share and `sheaf://` links),
   group (c) keep-or-drop, and a compact wireframe. Wait for go-ahead unless the user granted full autonomy up
   front. Pre-alpha with no users: delete replaced screens in the same change (no twins, flags or redirects kept
   "just in case").

### Non-negotiable safety invariants (both modes, every writer)

Freedom is unlimited for UI, layout, IA, navigation and interaction — **never** for the user's notes, privacy or
data integrity:
- Every edit goes through `NoteDocument` (the Rust core); the UI never keeps its own copy of note content as the
  source of truth, and no gesture, undo or navigation path can drop a committed edit.
- Offsets crossing the engine boundary are UTF-16 and on character boundaries; never split a surrogate pair or
  a grapheme in the editor.
- Documents are closed when their screen leaves; engine calls stay off the main thread when they can block.
- Local-first: nothing leaves the device unless the user set up sync; no note text in logs, analytics or
  screenshots committed to the repo (harness data is synthetic).
- Arabic/English parity, real RTL (mirrored layouts, bidi-isolated numbers, code and links), accessibility
  semantics and roles, large-font resilience.
- Never silently drop a capability without a cleaner replacement or user approval.
- Invariant-only tests: keep the Rust convergence and random-sync tests and the engine tests green and extend
  them; no constant-value or cosmetic tests; never delete an invariant test without its replacement in the same
  round.
- Secrets and signing config stay out of the repo and out of `BuildConfig`.

---

## Phase 1 — Baseline, build & evidence

1. **BEFORE baseline:** run the capture harness (platforms.md) and copy the result to
   `build/hillclimb/before/`.
2. **Build the approved scope.** Never two writers on the same files at once; families run on disjoint paths.
3. **Canonical capture pack (orchestrator-owned)** in `build/hillclimb/round-N/`: the PNGs plus a manifest
   (screen, state, locale, theme, width, font scale). Cover the smallest phone width (320dp and 390×844),
   a foldable or tablet width (840dp), desktop 1280, light + dark, real Arabic, font scale 1.3 on key screens,
   and the critical states (dialogs, sheets, menus, validation errors, empty, loading, a long note, an
   Arabic note with English code inside). Dense seeded data, never empty screens.
4. **Behavior Matrix** (what a PNG can't show): predictive Back and dialog dismissal, desktop Esc and keyboard
   shortcuts, focus traversal, IME and keyboard insets, text selection and caret behaviour in the editor, drag
   to reorder blocks, process death and restore, window resize and fold changes, sync conflicts arriving while
   editing. Mark each row verified-by-code/test, verified-in-harness, or needs-device. The auditor checks it in
   code; the visual judge doesn't score it; it becomes the Phase 3 device checklist.

---

## Phase 2 — Partnered hill-climbing loop

### Each round

0. **Orchestrator spot-check first:** `./gradlew build` and `cargo test --workspace` (plus
   `cargo clippy --all-targets -- -D warnings` if `crates/` changed), capture `round-N/`, and **open every
   changed screenshot**. Fix clipping, missing strings and broken layouts before paying for reviewers.
1. **Judge in parallel (fresh delegates):**
   - **Visual judge** — §2 with `round-N/`, `before/`, the manifest and any references. In `skeleton` mode add the
     structural diff and require a ruthless Structural Ambition score.
   - **Partner audit** — §3: code diff, Behavior Matrix **and** the screenshots. From round 1.
2. **Triage:** reproduce, merge and dedupe; record accept/reject with evidence. Accept Opus P0/P1 by default.
3. **Implement:**
   - Large or cross-cutting fix sets (≥ ~5 findings, multi-file state/nav/a11y/design work): a **fresh Opus
     implementer** per family (§4; cloud: `isolation: "worktree"` when several run at once).
   - Small fixes (copy, tokens, spacing): edit directly.
   - Snapshot first (`git stash create` or a WIP commit). Afterwards read the diff and re-run the checks
     yourself; the implementer's report is a claim, not proof.
4. **Re-capture** `round-(N+1)/` and start the next round with **brand-new** reviewers (never reuse one).

### Blindness & integrity
- Never leak target scores, thresholds, previous scores or the other reviewer's verdict into a reviewer prompt.
- Bind scores to revisions (SHA); disclose any unreviewed edits after the final review.
- Push back with evidence on invalid or regressive suggestions from any reviewer.

### Stop conditions & budget
- **Default stop:** stop as soon as there are zero P0/P1 defects and no concrete actionable visual/UX flaw
  remains. Use the numeric scores as diagnostic signal, never as a reason to run an extra round when no specific
  defect exists. A score the user asked for (say "reach 9/10") is a target to report against, not a licence to
  keep spending once nothing concrete is left to fix.
- **Round cap:** 3 evaluation rounds by default (judge + audit = 1 round; hard cap 5 if explicitly requested).
  Stop early after a stalled round or a hard blocker. At most one implementer per family per round.
- **Cloud budget:** every subagent spends the owner's Claude quota. Keep at most 2 Opus subagents running at
  once and prefer bigger, fewer rounds.

---

## Phase 3 — Release check, preview & deliver

1. **Full checks:** `./gradlew build` (unit tests, Android lint, desktop tests), the Rust job (fmt, clippy,
   tests, bindings drift), a final full capture run, and the release builds
   (`./gradlew :app:android:assembleRelease :app:desktop:packageDistributionForCurrentOS`). Never report an
   unavailable check as a pass.
2. **Conditional pre-ship engineering check** (§5), once, per the guardrails above.
3. **Preview & device checklist:** native Android behaviour goes through the PR's CI build (the APK artifact);
   desktop runs with `./gradlew :app:desktop:run`. Present the device checklist from the Behavior Matrix,
   separating harness-verified, CI-verified and unverified-on-device.
4. **Ledger** (in the PR body):
   - Mode, approved stack, key surgery and group (c) overrides.
   - Per-round table: round, SHA, orchestrator model, judges and scores, implementers, key fixes, rejected
     findings with reasons, deferred P2s.
   - Unique catches per reviewer (and whether the pre-ship check found anything unique).
   - Verification summary: exact commands and summary lines, artifact links, remaining device gaps.
