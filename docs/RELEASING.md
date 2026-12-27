# Testing, building and releasing

`scripts/ship.py` does all three, for this repository or for sheaf, curiosity and FAndroidTerminal together. It needs
Python 3.11 and a signed-in `gh`. Everything it starts can also be started in the Actions tab, with the same inputs.

```sh
scripts/ship.py doctor                        # is everything set up
scripts/ship.py status -R all                 # what is running, what was released, everywhere
scripts/ship.py test                          # CI on the current branch
scripts/ship.py test --force                  # from clean, even if these files already passed
scripts/ship.py build --pr 12                 # an APK of a pull request, downloaded to dist/
scripts/ship.py build --ref main --abis all   # of a branch, tag or commit, for chosen processors
scripts/ship.py release beta --draft          # the next beta, left as a draft
scripts/ship.py release minor --notes "…"     # the next minor version, published
scripts/ship.py cost                          # what CI cost lately, from the Blacksmith CLI
```

`release` asks before it starts. It takes `patch`, `minor`, `major`, `beta` or an exact version, counts on from the
newest tag and releases only commits that are on `main`. A version is never replaced.

## What happens

1. **Build** settles the commit and the version, and builds without any signing key. The version code is the number of
   minutes since 2020, so a later build always installs over an earlier one. Files that were built before with the same
   options are not built again.
2. **Sign** runs apart from the build. It refuses an APK that is debuggable or not the app and version it should be.
   Merged commits get the release key; pull requests and other branches get the preview key.
3. **Publish** writes the notes from the merged pull requests, uploads the APKs with their `SHA256SUMS`, and makes the
   release public once everything is up.

The release key is four repository secrets: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`,
`ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD`. What differs between the repositories is in `ship.toml` and
`scripts/build-release.sh`.

## Where builds are kept

On Cloudflare, not in GitHub's artifacts, whose small quota the whole organization shares. `scripts/artifacts.py` puts
them there. A run's page links each file, and the link downloads without signing in, on a phone too: treat it as private
until it expires. Previews and what passing tests leave behind are gone after a day, reports of failures after three,
and what a published release was built from after 14 days, its mapping after 90. [artifacts.md](artifacts.md) has the rest.

## How CI stays fast

- The workspace, with its build folders, caches and toolchains, lives on a Blacksmith sticky disk. A run starts where
  the last one stopped and compiles what changed. Nothing depends on the disk: without it everything is made anew, which
  `test --force` does on purpose. Blacksmith drops a disk nobody used for a week.
- A run that passes leaves a note named after a fingerprint of the files, without the documentation. Another run on the
  same files, such as the merge of an up-to-date pull request, finds it and stops. Forks cannot leave one.
- To start over with an empty disk, change `-workspace-v1` to `-workspace-v2` in the workflows.

Sheaf has no release key yet. Until the four secrets are set, releases are signed with the public preview key, which
proves nothing about who made them. Android will not update from one key to the other: people would have to export their
notes and install anew, so set the secrets before the first release that others get.
