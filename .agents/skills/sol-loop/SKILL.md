---
name: sol-loop
description: Code review loop with OpenAI's strongest available model. Explicit user request only.
disable-model-invocation: true
---

# sol-loop

One OpenAI reviewer checks your change, you fix or rebut, and it checks again.

**Reviewer.** In T3 Code, call `orchestrator_capabilities` and take the version the user named, else the newest GPT Sol, else the strongest OpenAI model in the catalog at high effort. Say which one ran. Start it with `delegate_task` (`role: "review"`, `mode: "async"`), a fresh task each round. Outside T3, use a subagent configured for an OpenAI model. If none is reachable, report that instead of using another provider.

**Scope.** Review the merge base to the working tree, untracked files included, limited to this change's paths. Keep unrelated edits out. Run the covering checks first and note anything that already failed.

**Brief.** Children see no history, so send everything:

```
Review only. Do not edit, commit, push, comment on PRs, or start subagents.
Repo: <abs path>  Base: <sha>  Intent: <intent>  Out of scope: <scope>  Checks: <results>
See: git diff <base> [-- <paths>]; git status --short (read untracked files).
Read the surrounding code. Find bugs, broken callers and mismatches with the intent,
plus code, guards or tests the intent does not need.
blocker = the intended case is wrong. should = a real bug callers will hit. nit = the rest.
Ask for a test only when you can name the regression it would catch.
Reply:
VERDICT: APPROVE or CHANGES
S1 [blocker|should|nit] <file>:<line> <claim>. Fix: <suggestion>
```

**Answer.** Check every finding and its severity yourself. Fix the real ones and prove each fix. Rebut the wrong ones with evidence. List nits and out-of-scope items as follow-ups. Leave scoped files alone while a review runs.

**Next round.** Run one only while a blocker or `should` is open or behavior changed since the last verdict. Send the same brief with what was fixed or disputed and why. Two rounds by default, up to five for security, permissions, data loss or concurrency. A timeout or an empty reply is not approval.

**Stop** at APPROVE on the current behavior diff. When an item stays disputed after two replies, show both sides in two or three lines and let the user decide.

Report rounds, model, what the review changed, and declined findings with reasons. On a PR, add `Reviewed with sol-loop: <N> rounds with <model>.` above the attribution line. Push only if the user asked for it.
