# F-Droid

Sheaf has a build of its own for F-Droid, the `fdroid` flavour. It is the official app
(`io.github.aqsamaworks.sheaf`) with two differences: it has no updater, and it sends no usage numbers or crash reports
until the person says yes. F-Droid marks an app that sends them without asking as *Tracking* and hides it from new
users, so keep it that way.

## What is ready in this repository

- **The version** is in `version.properties`, with its code, at every tag. F-Droid reads both.
- **The texts and pictures** are in `fastlane/metadata/android/{en-US,ar}`: the names, the descriptions and
  `changelogs/<code>.txt`, at most 500 characters each. The pictures are in
  `images/phoneScreenshots/`, made by `docs/pictures/frame.py`, and `images/icon.png`.
- **The build** needs no secret, no Google library and no property: `./gradlew :app:android:assembleFdroidRelease`.
  It comes out unsigned.
- **The same APK**, signed with the release key, is on every releases page as `Sheaf-<version>-fdroid.apk`.

## The recipe

It goes into [fdroiddata](https://gitlab.com/fdroid/fdroiddata) as `metadata/io.github.aqsamaworks.sheaf.yml`, in a merge
request from the owner's GitLab account, once the repository is public and has a stable release. It has not been run by
F-Droid's own tools yet: run `fdroid lint` and `fdroid build -v -l io.github.aqsamaworks.sheaf` first.

```yaml
Categories:
  - Note
  - Writing
License: GPL-3.0-or-later
AuthorName: AQSAMAworks
SourceCode: https://github.com/AQSAMAworks/sheaf
IssueTracker: https://github.com/AQSAMAworks/sheaf/issues
Changelog: https://github.com/AQSAMAworks/sheaf/releases

AutoName: Sheaf

RepoType: git
Repo: https://github.com/AQSAMAworks/sheaf.git
Binaries: https://github.com/AQSAMAworks/sheaf/releases/download/v%v/Sheaf-%v-fdroid.apk

Builds:
  - versionName: 0.1.0           # as in version.properties at the tag
    versionCode: 0               # the same
    commit: <the full commit of the tag>
    sudo:
      - apt-get update
      - apt-get install -y openjdk-21-jdk-headless
      - update-java-alternatives -s java-1.21.0-openjdk-amd64
    output: app/android/build/outputs/apk/fdroid/release/*-universal-release-unsigned.apk
    rm:
      - app/android/preview.keystore
    prebuild:
      # Google's copy of Maven Central is asked first here; F-Droid's scanner knows only Central itself.
      - sed -i -e '/MavenCentralMirror/d' settings.gradle.kts
    scandelete:
      - promo
      - tools
    build:
      - source ../../srclib/rustup/rustup-init.sh -y --profile minimal --default-toolchain none
      - source $HOME/.cargo/env
      - rustup target add aarch64-linux-android x86_64-linux-android
      - cargo install cargo-ndk --version 4.1.2 --locked
      - ./gradlew :app:android:assembleFdroidRelease -Psheaf.splitAbis=true
    srclibs:
      - rustup@<version>
    ndk: <the version AGP asks for, see `ndkVersion`>

AllowedAPKSigningKeys: 1d061f9d500fb083f295b05392a8c529d87f84c006ba36d38d2984c608c3d590

AutoUpdateMode: Version
# Stable versions only: v0.2.0, not v0.2.0-beta.3.
UpdateCheckMode: Tags ^v\d+\.\d+\.\d+$
UpdateCheckData: version.properties|code=(\d+)|.|name=(.+)
CurrentVersion: 0.1.0
CurrentVersionCode: 0
```

## The same signature

With `Binaries` and `AllowedAPKSigningKeys`, F-Droid builds the app itself, compares it with the APK on our releases
page, and hands out ours when the two are the same. People can then move between GitHub and F-Droid without installing
anew. The Rust library is what may stop this: the compiler writes paths into it, so the two machines have to build in
the same places, or with `--remap-path-prefix`. If it can't be reached, take both lines out: F-Droid then signs with its
own key, and its app can't be installed over ours.

What already helps: the pull request's number and the time of the build are nowhere in this flavour, the block Google
adds to APKs is off (`dependenciesInfo`), and every version is pinned.

## What F-Droid may ask about

- **Usage numbers and crash reports**: off until asked for in this flavour (`AppBuild.asksFirst`), sent to PostHog in the EU,
  listed in the app (Settings > Privacy and lock). See [services.md](services.md).
- **Google Drive** is a choice among others (*NonFreeNet* at most); it uses no Google library.
- **OpenStreetMap** is asked only after the person has read whose map it is.
- **The preview keystore** in the repository signs previews only.
