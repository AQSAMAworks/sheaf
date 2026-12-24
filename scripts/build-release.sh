#!/usr/bin/env bash
# Builds what .github/workflows/release.yml signs. It runs in the checked-out source, which may be an older commit than
# this file, and leaves its APKs in out/unsigned. The workflow says what to build: NAME, VERSION, CODE, ABIS, PUBLISH
# and BUNDLE.
set -euo pipefail
abis="${ABIS:-$([ "$PUBLISH" = true ] && echo arm64-v8a,x86_64 || echo arm64-v8a)}"
tasks=(:app:android:assembleRelease)
[ "$BUNDLE" = true ] && tasks+=(:app:android:bundleRelease)
# CI has linted every merged commit; only what is published is held to the release lint again.
[ "$PUBLISH" = true ] || tasks+=(-x lintVitalRelease)

rm -rf app/android/build/outputs out
./gradlew "${tasks[@]}" --stacktrace \
  -Psheaf.androidAbis="$abis" -Psheaf.versionName="$VERSION" -Psheaf.versionCode="$CODE"

mkdir -p out/unsigned
cp app/android/build/outputs/apk/release/*.apk "out/unsigned/$NAME.apk"
[ "$BUNDLE" != true ] || cp app/android/build/outputs/bundle/release/*.aab "out/unsigned/$NAME.aab"
cp app/android/build/outputs/mapping/release/mapping.txt out/mapping.txt
{
  echo "package=io.github.aqsama.sheaf"
  echo "code=$CODE"
} >> "$GITHUB_OUTPUT"
