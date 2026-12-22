---
name: file-pr
description: File a concise pull request. Use when the user asks to file, open, or create a PR.
---

# File PR

Check whether this branch already has a PR, and read the full diff against the base branch to confirm it matches the goal.

**Title.** Follow the conventions of recently merged PRs. Say why the change matters, not how it is built.

> ❌ perf(server): negotiate permessage-deflate on the websocket
> ✅ perf(server): cut websocket frame size by 70%+ with gzipping

**Description.** Open with the problem in plain words, from the user's original request, then the solution. Leave the implementation inventory to the diff.

> ❌ Removed implicit workspace carry-over from every "new thread" entry point. Deleted buildContextualThreadOptions, startNewThreadInProjectFromContext, and the seed-context machinery.
> ✅ My "new worktree" default was ignored when starting new threads on existing worktrees. Super unintuitive. Now your preferences always apply.

**Verification.** State how you proved the change: commands and results, scenario run, or before/after captures. Write `Tests kept: none` when no permanent test met the repo's bar. Name what stays unverified.

**Attribution.** Use the line the harness gives you. If it gives none, end with `Created with <model> in <harness>.` using the names the harness reports.

Check the title, description and attachments for secrets and private details. Open a real PR, not a draft, so review bots run. If the GraphQL limit is used up, create it through REST: `gh api repos/<owner>/<repo>/pulls -f title=... -f head=... -f base=... -F body=@<file>`.

If the user also asked to babysit it, continue with `babysit-pr`.
