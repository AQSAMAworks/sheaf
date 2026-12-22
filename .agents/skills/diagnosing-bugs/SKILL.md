---
name: diagnosing-bugs
description: Method for hard bugs. Use when a bug is flaky or intermittent, spans several systems, is a performance regression, or survived a first fix.
---

# Diagnosing hard bugs

An obvious, local cause needs none of this: fix it and prove it. For the rest, the lever is a **red-capable command**: one command you can run unattended that fails on the user's exact symptom and will pass once it is fixed.

## Get the signal

Pick the cheapest route that reaches the real code path: a failing test, an HTTP or CLI script, a headless browser script, a replayed trace, a throwaway harness around one service, a fuzz loop, `git bisect run`, or old and new versions run on the same input. When only a human can trigger it, drive them with `scripts/hitl-loop.template.sh` so their observations come back structured.

- Assert the symptom itself, not "it ran without errors".
- Pin time, seeds, filesystem and network. For a flaky bug, raise the failure rate (loop, parallelise, stress, narrow the timing window) until a change in the rate means something.
- Reading code and building the signal go together. Use each to steer the other.
- Shrink the repro while shrinking is cheap. Fewer moving parts means fewer suspects.

If no signal is possible here, keep going on the evidence you have: read the code path end to end, check logs and history, and rank the causes. Say that the diagnosis is unproven, and name the one artifact or access that would settle it.

## Find the cause

- Each hypothesis predicts something you can check. Test the one that is cheapest to rule out or most likely, and change one variable at a time.
- Tag temporary logs with a unique prefix such as `[DEBUG-a4f2]` so one grep removes them.
- For performance, measure a baseline first (profiler, query plan, timing), then bisect. Logs mislead here.
- Look for the same mistake at sibling call sites once you know the cause.

## Close it

- Watch the original scenario go from red to green, not only the minimised one. If you forced the red by changing a fixture, confirm the change landed before trusting it.
- Keep a permanent test when it meets the repo's testing bar and exercises the real bug pattern. If no place in the code allows such a test, report that as a finding.
- Remove debug logs and throwaway harnesses, and state the confirmed cause in the commit or PR.
- Redact secrets from any command output or captured artifact you show.
