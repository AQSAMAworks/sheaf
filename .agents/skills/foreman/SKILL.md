---
name: foreman
description: Coordinate several workers on a large plan. Explicit user request only.
disable-model-invocation: true
---

# Foreman

Ship a large plan with parallel workers. You own the plan, the contracts, integration and the final result. Workers own complete vertical slices.

## Shape the work

- Plan few, big waves: two or three for a whole project. Fold cleanup, UX and docs into the slice they belong to.
- Give each worker a full slice (backend, UI, legacy removal, checks), sized to what a strong model can finish alone.
- Delegate only slices that are truly independent. Do small changes, decisions, conflicts and tightly coupled code yourself; often that is the whole job.
- With no users to protect, replace old paths in place and delete them in the same wave.

## Environment

- **T3 Code** (`delegate_task` exists): call `orchestrator_capabilities` once, use `isolation: "worktree"` for parallel writers, and choose models from what the catalog offers now. The user's choice of model wins.
- **Claude Code cloud** (`CLAUDE_CODE_REMOTE=true`): use Claude subagents with `isolation: "worktree"`. GraphQL is blocked there, so use REST through `gh api`. Keep the plan's state in the wave PR description.

## Quota

- Check `~/.t3/caches/{claudeAgent,codex,antigravity}.json` → `.usageLimits.windows[]` before a wave. Keep new work off a provider whose window is about 90% used. A missing window does not mean unlimited.
- Several high-effort workers on one provider can drain its session window before any of them finishes. Two at a time is a safe start; spread the rest over other providers.
- Workers die mid-task when quota ends. Tell them to commit early and often. When one stops, commit only the files its task owns and continue from that commit.

## Run a wave

1. **Contract first.** Land shared schema, signatures and types on the wave base. Give each worker disjoint paths to own. Shared files (schema, generated code, localization roots, lint config) stay with you.
2. **Brief.** Goal, base commit, owned paths, acceptance criteria, invariants, gates from the project's instructions, and what this session authorizes. Name push or dev-deploy permission explicitly, or workers will stop to ask. For UI, ask for filled, open and error states, not only empty screens. Ask for a short final reply: what changed, results, SHA, gaps.
3. **Wait for notifications.** Work on independent things meanwhile. No polling.
4. **Integrate.** Merge into one branch, resolve conflicts, run the project's gates yourself. A worker's report is a claim. Integrate before checking anything on a shared dev backend, because parallel deploys overwrite each other.
5. **Review once.** A fresh reviewer who wrote none of it reads the integrated diff. Fix real findings and prove each fix. Tests follow the project's testing bar, not one per finding.
6. **Deliver** one PR per wave, then start the next wave.

Finish the whole plan. Stop early only for a real limit or a decision that belongs to the user, and then report state, open branches and the next step. Merges, production deploys and new threads need the user's request in this session.
