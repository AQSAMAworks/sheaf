---
name: babysit-pr
description: Monitor a pull request through review and CI. Use when the user asks to monitor, watch, or babysit a PR.
---

# Babysit PR

Carry the PR to its merge gate: required checks green, review findings handled, no conflicts, up to date with its base.

## Waiting

Use one watcher per PR and no polling or `sleep` loops. Every watcher on a GitHub account shares one rate limit.

**In T3 Code**, handle the existing checks and comments, call `watch_pull_request`, and end your turn. It wakes you when a check fails, the required checks pass, someone comments or reviews, or the branch conflicts.

- Only the thread that owns the PR watches it. Delegated children never do.
- A wake is news, not a merge decision. Check the gate yourself, including BEHIND, which the watcher does not report.
- Call `unwatch_pull_request` when you stop (ready, blocked, or asking the user something). A merge or close ends the watch.
- "Stopped watching, could not read it" usually means the GraphQL limit is used up. Check `gh api rate_limit --jq .resources.graphql`, wait for `reset` with one background command, then watch again.

**Everywhere else**, run `scripts/pr-wait` from this skill's directory by absolute path:

```bash
pr-wait <pr> [--repo owner/name] [--until ready|green|any-change]
```

- `ready` (default): required checks green, Greptile or Macroscope reviewed the head, no unresolved threads. `green`: required checks only, for repos without those bots. `any-change`: exit on the first event.
- Exit 0 means the condition is met or the PR merged, 1 means it needs you, 2 means bad input.
- In Claude Code run it with the Monitor tool (`timeout_ms: 3600000`). Without a monitor, run it as one long command.
- Start it again after a push, an exit 1 or a resume. It remembers what it reported. If another pid already watches the PR, use that one.

When an event needs no action, end the turn silently.

`gh pr create`, `gh pr view` and `gh pr checks` use GraphQL. When that limit is gone, REST usually still works: `gh api repos/<owner>/<repo>/pulls/<n>` and `gh api repos/<owner>/<repo>/commits/<sha>/check-runs`.

## Findings

- Act on checks and comments newer than the latest push. Verify each bot finding against the source first; bots are often wrong.
- Fix real bugs and real CI failures, prove each fix before pushing, and tell repository failures apart from infrastructure flakes.
- Dismiss the rest with a written reason and resolve the thread. Use `leaving-pr-comments` for every comment.
- Keep the PR about the user's goal. Decline tests the repo's testing bar doesn't call for, guards for cases that don't matter, and extra compatibility. List useful ones as follow-ups.
- If `.macroscope/check-run-agents/*.md` exists, read it before replying to Macroscope. CodeRabbit is advisory: never hold a merge for it.

## Finish

Rebase when the base moves under this PR's files. If another PR makes this one obsolete, stop and tell the user; closing it needs their permission.

Merge only when the user asked for it. Right before merging, fetch and check again: never merge while BEHIND or DIRTY, or when base commits after the last green run touch this PR's files. Otherwise report that the PR is ready.
