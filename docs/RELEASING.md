# Testing, building and releasing

`scripts/ship.py` does all three. It needs Python 3.11 and a signed-in `gh`. Everything it starts can also be started in
the Actions tab, with the same inputs. The script is the same file in sheaf, curiosity and FAndroidTerminal; what only
Sheaf uses (a version file, a preview app, updates) is switched on by its `ship.toml`.

```sh
scripts/ship.py doctor                        # is everything set up
scripts/ship.py status -R all                 # what is running, what was released, everywhere
scripts/ship.py test                          # CI on the current branch
scripts/ship.py test --force                  # from clean, even if these files already passed
scripts/ship.py build --pr 12                 # Sheaf Preview of a pull request, downloaded to dist/ (the label `apk` does it too)
scripts/ship.py build --ref main --abis arm64-v8a,x86_64
scripts/ship.py release beta                  # prepare the next beta; merging its pull request publishes it
scripts/ship.py cost                          # what CI cost lately, from the Blacksmith CLI
```

## From a change to everyone

1. **A pull request** is tested and linted. It makes no APK, which would take the longest and is seldom looked at. For one
   that is worth trying first, put the label `apk` on it: a comment links the file, and every push makes a new one.
   Whatever changes how notes are saved, synced or backed up gets that label.
2. **A nightly** is `main` as it was that night (`nightly.yml`, 01:17 UTC), when something was merged since the last one and
   CI passed on it. It goes to the releases page as `nightly-20261231`, and phones with Sheaf Preview bring it to
   themselves. The seven newest stay. *Actions > Nightly > Run workflow* makes one at once.
3. **A beta** is a nightly that was fine on a phone. *Prepare release* refuses while `main` has changes that no nightly had;
   run Nightly and try that one, or tick *untried*. Merge nothing between preparing a release and merging its pull request.
4. **A stable version** follows some days of a beta without trouble.

## Two apps, two keys

| | Sheaf | Sheaf Preview |
|---|---|---|
| Made from | a release: beta or stable | `main` every night, pull requests, your own machine |
| Application id | `io.github.aqsamaworks.sheaf` | `io.github.aqsama.sheaf` |
| Signed with | the release key, a secret | `app/android/preview.keystore`, public |
| Gradle | `githubRelease`, `fdroidRelease` | `previewDebug`, `previewRelease` |
| Updates itself | from GitHub (not the F-Droid one) | to the next nightly, from GitHub |

They are installed side by side, each with notes of its own, so a build that goes wrong never touches anyone's real
notes. A beta and the stable version after it have the same id and key: the one installs over the other. Moving notes
from Preview, or from a version older than this split, is a backup there and a restore here. A nightly may be older than
notes a pull request's build wrote, or newer: keep nothing in Preview that you can't lose.

All of them are release builds, shrunk and not debuggable. A debug build exists on a developer's machine only.

## Versions

| Build | Name | |
|---|---|---|
| Stable | `0.2.0` | |
| Beta | `0.2.0-beta.3` | a pre-release on GitHub |
| Nightly | `0.2.0-nightly.20261227` | `.2` at its end for a second one that day |
| From `main`, by hand | `0.2.0-dev.20261227.pr40` | the last merged pull request |
| From a pull request | `0.2.0-pr42.20261227` | |

The code is the day and the pair of minutes: `261227612` is 27 December 2026, 20:24 UTC. It rises by itself, says when a
build was made, and stays below Android's limit until 2100. Settings > About shows all of it with the commit, and copies
it when tapped.

## A release

1. **Prepare.** *Actions > Prepare release > Run workflow*, or `scripts/ship.py release beta`. Choose `patch`, `minor`,
   `major`, `beta` (the next beta), `minor-beta`, `major-beta` or an exact version. It writes `version.properties` and
   `fastlane/metadata/android/{en-US,ar}/changelogs/<code>.txt` on a branch, and turns the README's download links to it.
   Nothing is public yet.
2. **Read it over.** The run's page has a link that opens the pull request. (A person opens it, because GitHub starts no
   CI for one that a workflow opened.) Say what is new in words people know, in both languages, at most 500 characters:
   the releases page, the app and F-Droid all show these.
3. **Merge it.** `release.yml` sees the new version and builds the official app without any key; signs it in a job of
   its own, where no code of the app runs; checks the name, version, certificate and that it isn't debuggable; publishes
   it, a beta as a pre-release; and tells installed copies.

The files are `Sheaf-<version>-android-arm64.apk` (nearly every phone), `-android-universal.apk` (emulators and
Chromebooks too), `-fdroid.apk` (what F-Droid's own build is compared with, [fdroid.md](fdroid.md)), `SHA256SUMS`, and
`-for-developers.zip`. In that one are the R8 mappings that turn a crash report's names back, and the Rust core's symbols,
one file for each processor. For a native crash, unpack the one of that version and ask it about each address:
`llvm-symbolizer --obj=Sheaf-<version>-symbols-arm64-v8a.so 0x3f2a10` (it is in the NDK). The page itself is written by
`page` in `scripts/ship.py`: the download, what is new in both languages, then every change, folded. A version is never replaced. If a run fails halfway, run the
Release workflow by hand with *publish* ticked: it takes the version that is on `main`, and does nothing if that is out.

## Updates

Installed copies from GitHub ask about once a day for `stable.json` or `beta.json` on the `updates` branch, which holds
nothing else. `release.yml` writes them when it publishes: a beta is offered to everyone who chose betas, a stable
version to 20% at first. Sheaf Preview asks for `nightly.json`, which `nightly.yml` writes. It is offered the next nightly
whatever it was made of, but a pull request's build is never replaced without a tap.

*Actions > Push update* changes that afterwards: offer the newest release (or a named one) to 5% to 100% of the
installed copies, or hold it back. Which copies come first is decided by a number each made up for itself. Going back to
an older version isn't possible on Android: fix it, and release again.

The app downloads an update on Wi-Fi, checks its size and SHA-256, and Android checks that the key is the same. From
Android 12 on it can install without a question, while the app is out of sight.

This needs the repository to stay public: the app reads the files without signing in.

## The release key

It is made once, on the owner's computer, and **is never replaced**: Android updates an app only from the key it was
installed with. Without it no release can be made (`ship.py sign` refuses), and nothing can sign one in its place.

```sh
# 1. Make it. keytool asks for a password: a long one, from a password manager. Answer the rest as you like.
keytool -genkeypair -v -keystore sheaf-release.p12 -storetype PKCS12 -alias sheaf \
  -keyalg RSA -keysize 4096 -sigalg SHA256withRSA -validity 18250 -dname "CN=Sheaf, O=AQSAMAworks"

# 2. Give it to the repository. Nothing is printed; each command asks for its value or reads the file.
base64 < sheaf-release.p12 | gh secret set ANDROID_KEYSTORE_BASE64 --repo AQSAMAworks/sheaf
gh secret set ANDROID_KEYSTORE_PASSWORD --repo AQSAMAworks/sheaf
gh secret set ANDROID_KEY_PASSWORD --repo AQSAMAworks/sheaf      # the same password
gh secret set ANDROID_KEY_ALIAS --repo AQSAMAworks/sheaf --body sheaf

# 3. Its fingerprints. The SHA-256, in lower case and without colons, goes into ship.toml ([release] certificate) and
#    the F-Droid recipe; the SHA-1 goes to Google (docs/google-drive.md). They are public.
keytool -list -v -keystore sheaf-release.p12 -alias sheaf | grep -E 'SHA(1|256):'
```

Keep two copies of `sheaf-release.p12` off this computer, on different media, and the password apart from them; the
same four values also go into Doppler. Then delete the file from the folder it was made in. **Never** commit it.

## Before the first release

[remaining.md](remaining.md) lists what is left, and what was already seen to work.

## Where builds are kept

On Cloudflare, not in GitHub's artifacts, whose small quota the whole organization shares. `scripts/artifacts.py` puts
them there. A run's page links each file, and the link downloads without signing in, on a phone too: treat it as private
until it expires. Builds of pull requests and what passing tests leave behind are gone after a day, reports of failures after three,
and what a published release was built from after 14 days, its mapping after 90. [artifacts.md](artifacts.md) has the rest.

## How CI stays fast

- The workspace, with its build folders, caches and toolchains, lives on a Blacksmith sticky disk. A run starts where
  the last one stopped and compiles what changed. Nothing depends on the disk: without it everything is made anew, which
  `test --force` does on purpose. Blacksmith drops a disk nobody used for a week.
- A published release and a fork's pull request never touch the disk: no code from outside can reach what people install
  by way of it. Runs for people outside the organization also wait for *Approve and run*; read the workflows they change first.
- A run that passes leaves a note named after a fingerprint of the files, without the documentation. Another run on the
  same files, such as the merge of an up-to-date pull request, finds it and stops. Forks cannot leave one.
- To start over with an empty disk, change `-workspace-v1` to `-workspace-v2` in the workflows.
