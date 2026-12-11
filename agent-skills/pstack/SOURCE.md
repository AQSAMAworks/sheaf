# pstack (Lauren Tan)

- Upstream: https://github.com/cursor/plugins/tree/main/pstack, Claude Code build at `harness/pstack/claude-code`
- Commit: 8b41f6814e682e6c9614ab8537724a0dc72bdc3a (2026-12-10), plugin version 0.15.51
- Licence: MIT, copied unchanged in `LICENSE`. `.claude-plugin/plugin.json` is upstream's.
- Files are copied byte for byte from the Claude Code build.

pstack expects to run as a plugin named `pstack` (agents are `pstack:poteto-agent` and `pstack:comment-sicko`). This repo's `.claude-plugin/marketplace.json` lists this folder, so in Claude Code:

```
/plugin marketplace add ./
/plugin install pstack@sheaf
```

Read `docs/harness/claude-code.md` first: it maps pstack's Cursor names to Claude Code.

## Included

`architect`, `arena`, `benchmark-checklist`, `blast-radius`, `bro`, `create-verification-skill`, `figure-it-out`, `how`, `in-your-own-words`, `interrogate`, `maintain-verification-skill`, `no-comments`, `poteto-help`, `poteto-mode` (with its playbooks, including `hillclimb`), every `principle-*` skill, `reflect`, `reframe`, `setup-pstack`, `sharpen`, `swarm`, `tdd`, `teach`, `technical-writing`, `unslop`, `why`, and the two agents.

`tdd` shares its name with Matt Pocock's skill. In `.claude/skills` and `.agents/skills` the name `tdd` points to Matt's; pstack's is reached through the plugin as `/pstack:tdd`.

## Read before you run

- Every skill except `setup-pstack` has `disable-model-invocation: true`, so it runs only when you type it.
- `setup-pstack` writes `~/.claude/rules/pstack-models.md` in your home folder.
- `poteto-mode` lets external actions go ahead without asking, and its `autopilot-full` playbook merges PRs.

## Left out

- `skills/poteto-mode/scripts/`: the `watch-pr` helper installs npm packages with `bun install` on first run, and `worktree-audit.sh` reads `~/.cursor` transcripts. The `babysit` and `shipping` playbooks mention `watch-pr`; get it from upstream if you want it.
- `playbooks/worktree-cleanup.md`: deletes worktrees and simulators and needs the script above.
- `statechart`, `make-bot-ui`, `automate-me`, `recall`, `correct`, `ketchup`, `ketchup-video`, `show-me-your-work`, `typescript-best-practices`, `no-prose`, the formal-verification pair and the automations: tied to Cursor's own tooling or to TypeScript.
