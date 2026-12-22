---
name: council
description: Independent review by one strong model from each of three providers. Explicit user request only.
disable-model-invocation: true
---

# Council

Get three independent opinions on a change, a plan or a question, then decide with evidence.

**Prepare.** Fix the issues you already know about, handle open PR comments and run the relevant checks first, unless the code is about to be thrown away.

**Pick.** Use the members the user names. Otherwise take the current flagship from three different providers at high effort. In T3 Code, `orchestrator_capabilities` lists what is available now and `delegate_task` (`role: "review"`) starts them in parallel. Elsewhere use the harness's subagents. If fewer than three providers are reachable, say so and run with those you have.

**Brief.** Give each delegate the goal, the diff command or material, constraints and checks already run. Read-only. For code, ask for real bugs with `file:line` and a failure scenario, and a score out of 10 that does not punish missing permanent tests when proof exists.

**Judge.** Check each finding against the code as it arrives. Leave the checkout untouched while a delegate is still reading it. Agreement between reviewers is a hint, not proof, and a lone finding can be the important one. Reject wrong findings with a reason.

**Close.** Fix what is real, then ask for one re-review of the changed parts if behavior changed. Two rounds in total unless the user wants more. Don't grow the scope or add tests to raise a score.

Report the useful findings, the disagreements and your decisions. When there is a PR, add the scores to its description above the attribution line, writing `no score` where a delegate gave none:

```markdown
## Council review

| Delegate | Round 1 | Round 2 |
| --- | --- | --- |
| <model> | 7/10 | 9/10 |
```
