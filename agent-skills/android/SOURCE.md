# Official Android skills (Google)

- Upstream: https://github.com/android/skills
- Version: tag v1.0.26, commit 3b5552aefa4cdf0fe5996a002ff4dea7f0e14fe9 (2026-12-08)
- Licence: Apache License 2.0, copied unchanged in `LICENSE.txt`. Each `SKILL.md` keeps its `license` and `author` lines.
- Files are copied byte for byte. Nothing was edited.

## Included

| Skill | Why it is here |
| --- | --- |
| `system/edge-to-edge` | Compose insets, IME and system bars for every screen. |
| `performance/r8-analyzer` | Keep-rule review for the release build (R8 runs on the app). |
| `performance/anr-audit-and-fix` | ANR traces and main-thread risk review. |
| `security/android-jni-security` | Sheaf calls a Rust core over JNI/JNA. |
| `security/android-intent-security` | Share targets, widgets and deep links. |
| `testing/testing-setup` | Unit, UI and screenshot test layout. |

`r8-analyzer` asks the agent to run `pip install "protobuf>=6.33.4"` and its own Python scripts, which read R8's report and write under `tmp/`. The scripts were read in full and touch nothing else.

## Left out

- `devtools/android-cli`: its first step installs the Android CLI by piping a remote script into `bash`. Install the CLI yourself if you want that skill.
- `build/agp-9-upgrade`: its own description says not to use it on Kotlin Multiplatform projects, and Sheaf is one.
- The rest (Navigation 3, adaptive layouts, Compose performance, Glance and more) is large. Get the whole set as a Claude Code plugin instead:

```
/plugin marketplace add android/skills
/plugin install android-skills@android-skills
```
