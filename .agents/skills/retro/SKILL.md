---
name: retro
description: Look back at a coding session and improve the agent's environment.
disable-model-invocation: true
---

# Retro

Find what slowed or misled the agent in a session, and fix the environment so it doesn't happen again. Default to the current session; otherwise find the one the user names in the local session logs and read the primary record.

Look for:

- **Mistakes a check could catch.** Prefer types, a lint rule, a test or a CI job over prose. First see whether the check exists but is unwired or broken.
- **Instructions that hurt.** Stale commands, dead references, conflicts, stops that weren't needed, rules that made the agent smaller or slower than it is.
- **Slow navigation.** Facts that took long to find and that one pointer would have given.
- **Missing access.** Logs, services or tools the agent needed and lacked.
- **Expensive steps.** Tool calls, builds or reviews that cost more than they returned.

Report the findings in order of impact, each with its evidence from the session and the concrete change. Apply the low-risk ones to instructions and skills using `writing-for-agents`, unless the user asked only for a report. Propose the ones that change code, CI or permissions.
