---
name: ui-hillclimb
description: Large UI/UX overhaul with blind review rounds (skin or skeleton mode). Explicit user request only.
disable-model-invocation: true
---

# UI Hillclimb

Deliver a UI that is clearly better to use, not only prettier: plan boldly, build in large batches, look at real screens, take independent critique, repeat.

Before the first capture read the repo's own profile, `docs/design/hillclimb.md`: its capture commands, variants, checks and preview route. If the repo has none, use the closest section of [references/platforms.md](./references/platforms.md) and write the profile once the harness works.

## Mode

- **`skin`**: tokens, components, typography, themes, spacing, ergonomics. Routes and navigation habits stay recognizable.
- **`skeleton`**: everything in `skin`, plus moving controls, merging, splitting or deleting screens, new interaction patterns and workflows, and the state or backend changes they need. A reskin on the old structure is a failure here.

If the user named the mode or the request makes it plain, start. Otherwise ask once, with your recommendation.

## 1. Plan

- Study the code, the product and any references. Capture BEFORE screens.
- Work out the main jobs per role, how many steps each takes today, and what gets in the way.
- Treat constraints from old threads as evidence of intent. Current project rules and safety invariants hold.
- Write the plan: visual direction and tokens, and in `skeleton` mode what is deleted, merged, moved, added, plus the route and deep-link map and a layout sketch.

Send the plan and start building. Wait for approval only if the user asked to approve it, or if it removes a capability without a replacement.

## 2. Build

Take whole screen families at once: every state, every locale, light and dark. The first round should already look like the final product. Design and implement yourself. When families are independent and parallel work pays off, give each to a strong implementer on disjoint files, then read its diff and rerun the checks.

These hold in both modes:

- Server-side authorization, data integrity, write safety and account isolation stay exactly as strong.
- Persisted and navigation keys stay stable, including through minified release builds.
- Locale parity, real RTL, accessibility labels and large-font layouts keep working.
- Copy describes what the system really does. Check the behavior before changing the words.
- Tests of real invariants stay, or are replaced in the same round.

## 3. Look

Capture into `round-N/` with dense realistic data: smallest and typical widths, desktop where it applies, light and dark, real translated RTL, large font, and filled, open, empty, busy and error states. Check first that the captures use the fonts the product ships with; the wrong font makes spacing and truncation findings worthless.

`scripts/sheets.py lint round-N` finds blank and duplicate captures, `pack` makes labelled contact sheets. Open every changed screenshot yourself and fix what you see before asking anyone else. The usual defects:

- text cut at a moving edge (carousels, mid-swipe rows, collapsing bars), and labels ending in "…" that would fit on two lines
- popups and menus over the toolbar or keyboard, or off-screen
- the same action offered twice, and siblings in one row with unequal height or padding
- fades and scrims over a control, or too weak for text on a photo
- numbers, links, code and shortcuts reordered inside Arabic
- the last item unreachable in small, short or font-scaled windows
- fixture artefacts such as a frozen "today": note them for the reviewers so they skip them

Keep a short **behavior matrix** for what a picture can't show: Back and history, focus and keyboard, gestures, background and resume, offline, rotation. Mark each row verified in code or test, verified running, or needs a device.

## 4. Critique

Use fresh reviewers each round, with the prompts in [references/review-prompts.md](./references/review-prompts.md):

- **Visual judge**: a strong vision model from another provider than the implementer when one is available, otherwise a fresh subagent.
- **Audit** of the code, behavior matrix and screens: a fresh strong model that wrote none of it.
- **Blind pairs**, from round 2: `scripts/sheets.py pair round-(N-1) round-N out/` puts old and new side by side in random order. Keep `key.json` from the judge. A screen that loses its pair got worse, whatever its score says: fix or revert it.

In T3 Code, resolve both through `orchestrator_capabilities` and run them with `delegate_task` (`role: "review"`). In Claude Code cloud, use fresh subagents. Say which models ran.

Scores drift by about half a point with nothing changed, so have the visual judge score the references first with the same rubric and compare the gap, not the number.

Reviewers stay blind to targets, earlier scores and each other. Reproduce their findings, fix what is real, and reject the rest with evidence. When the two disagree, decide from the screens, and lean to the audit on workflow, state, accessibility and domain fit.

## 5. Repeat or stop

Fixing findings only gets a design to "nothing wrong with it". From round 2 also ship one to three moves nobody reported as a defect: fewer steps in a frequent task, the weakest dimension against the references, a moment that is merely correct and could be a pleasure. Name the task each one improves; if you can't, it is decoration. When the right design isn't obvious, build two, compare them as a blind pair and delete the loser.

Start another round while there is a concrete defect or a clear improvement worth making. Stop when neither remains; a score alone is no reason for a round. Two or three rounds is typical, five the ceiling unless the user sets another. If a round changes little, rethink the design instead of polishing it.

## 6. Deliver

- Run the project's full checks and its release build route. For risky changes to state, persistence, auth or build config, get one engineering review from a model that didn't take part (§3 of the prompts).
- Give the preview link and a short device checklist taken from the behavior matrix.
- In the PR or reply: mode, main changes, rounds with revision, models and scores (ours and the references'), pairs won and lost, rejected findings with reasons, checks run, edits made after the last review, and what remains unverified.
