---
name: writing-for-agents
description: Writing documents for agents. Use when creating or editing skills, or modifying AGENTS.md or CLAUDE.md.
---

# Writing for agents

Write for a strong model. It already knows engineering, so give it what it cannot find or guess: the goal, the owner's decisions and their reasons, real constraints, exact commands, and gotchas.

## What earns a line

- It changes behavior compared with the model's default. "Be thorough" and "write clean code" don't. Delete the whole sentence.
- It isn't one lookup away. `package.json`, `--help` and the code stay current; a copy goes stale. Keep the unwritten convention and the reason behind a choice.
- It has one home. The same rule in two files drifts.
- It is still true. Model names, versions, quotas and dated lessons rot first: name the role or the command that resolves the current value.

## What holds a strong model back

- Fixed procedures for judgment work: mandatory phases, minimum numbers of hypotheses, word limits, "do not proceed until". State the outcome and what counts as done, and let the model choose the route.
- Approval stops for reversible work. Reserve them for permission, money, production, data loss and choices that belong to the owner.
- "Smallest change", "when uncertain do nothing", "ask first". They shrink the goal. Say what is out of scope instead.
- Forced delegation or review rounds. Say when they pay off.
- Shouting. Capitals and repetition make a rule fire where it doesn't belong. State it once with its reason.

Keep hard guardrails firm and short: security, privacy, data integrity, spending and authorization. Never loosen one while trimming.

## Placement

- **`AGENTS.md`** loads every turn: scope, hard rules, commands, pointers. `CLAUDE.md` can be a single `@AGENTS.md` line.
- **A doc** holds detail that some tasks need. The pointer must say when to read it, because its wording decides whether it gets read.
- **A check** beats prose for anything mechanical: a type, lint rule or test whose error names the fix.
- **A skill** holds a workflow or reference for a recognizable situation.

## Skills

- The `description` is loaded in every session, so it is only the trigger: what the skill is and the distinct situations that call for it.
- `disable-model-invocation: true` makes it user-only and free of context cost. Codex needs `policy.allow_implicit_invocation: false` in `agents/openai.yaml` as well. Another skill cannot invoke a user-only skill, but it can read its file by path.
- Move material only some runs need into sibling files and say when to open them.
- In Claude Code a personal skill in `~/.claude/skills` overrides a project skill with the same name. Keep same-named copies identical or give them different names.
- Every skill, file, command and model it mentions must exist.

Write the target behavior rather than the forbidden one. End a step with a condition the agent can check. After editing, reread the document as the agent on a real task, and cut whatever would make you slower, smaller or more hesitant.
