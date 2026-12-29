#!/usr/bin/env bash
# Builds what .github/workflows/release.yml signs. It runs in the checked-out source, which may be an older commit than
# this file, and leaves its APKs in out/unsigned. The workflow says what to build: NAME, VERSION, CODE, PULL, PREVIEW,
# ABIS, PUBLISH and BUNDLE.
#
# A release is the official app twice: from GitHub, for one processor and for all, and as F-Droid builds it. Anything
# else is Sheaf Preview, an app of its own.
set -euo pipefail
outputs=app/android/build/outputs
rm -rf "$outputs" out
mkdir -p out/unsigned

if [ "$PREVIEW" = true ]; then
  # CI has linted every merged commit; only what is published is held to the release lint again.
  ./gradlew :app:android:assemblePreviewRelease -x lintVitalPreviewRelease --stacktrace \
    -Psheaf.androidAbis="${ABIS:-arm64-v8a}" -Psheaf.versionName="$VERSION" -Psheaf.versionCode="$CODE" -Psheaf.pull="$PULL"
  cp "$outputs"/apk/preview/release/*.apk "out/unsigned/$NAME.apk"
  cp "$outputs/mapping/previewRelease/mapping.txt" out/mapping.txt
  package=io.github.aqsama.sheaf
else
  tasks=(:app:android:assembleGithubRelease :app:android:assembleFdroidRelease)
  [ "$BUNDLE" = true ] && tasks+=(:app:android:bundleGithubRelease)
  ./gradlew "${tasks[@]}" --stacktrace -Psheaf.splitAbis=true -Psheaf.pull="$PULL"
  cp "$outputs"/apk/github/release/*-arm64-v8a-*.apk "out/unsigned/$NAME-android-arm64.apk"
  cp "$outputs"/apk/github/release/*-universal-*.apk "out/unsigned/$NAME-android-universal.apk"
  cp "$outputs"/apk/fdroid/release/*-universal-*.apk "out/unsigned/$NAME-fdroid.apk"
  [ "$BUNDLE" != true ] || cp "$outputs"/bundle/githubRelease/*.aab "out/unsigned/$NAME.aab"
  cp "$outputs/mapping/githubRelease/mapping.txt" out/mapping.txt
  gzip -9nc out/mapping.txt > "out/unsigned/$NAME-mapping.txt.gz"
  gzip -9nc "$outputs/mapping/fdroidRelease/mapping.txt" > "out/unsigned/$NAME-fdroid-mapping.txt.gz"
  # The names and lines in the Rust core, which the APKs go without: what llvm-symbolizer reads for a native crash.
  objcopy=$(find "${ANDROID_HOME:?}/ndk" -path '*/bin/llvm-objcopy' | sort -V | tail -1)
  for library in app/android/build/intermediates/merged_native_libs/githubRelease/*/out/lib/*/libsheaf_core.so; do
    abi=$(basename "$(dirname "$library")")
    "$objcopy" --only-keep-debug "$library" "out/symbols-$abi.so"
    gzip -9nc "out/symbols-$abi.so" > "out/unsigned/$NAME-symbols-$abi.so.gz"
  done
  package=io.github.aqsamaworks.sheaf
fi
{
  echo "package=$package"
  echo "code=$CODE"
} >> "$GITHUB_OUTPUT"
