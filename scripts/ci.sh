#!/usr/bin/env bash
# Everything CI checks, on one machine: the Rust core beside one Gradle build of both apps and all their tests.
# Gradle does everything in a single run so that nothing is compiled twice, and skips what did not change.
set -uo pipefail
cd "$(dirname "$0")/.."
mkdir -p .ci

rust() {
  set -e
  python3 -B -m unittest discover -s scripts -p 'test_*.py'
  node --test tools/artifact-store/test/*.mjs
  # The feedback server's and Cargo's own checks are skipped only while no file they read has changed since they passed on this disk.
  local files stamp=.ci/rust-passed server
  server=$(git ls-tree -r HEAD -- backend | sha256sum)
  if [ "$(cat .ci/backend-passed 2>/dev/null)" != "$server" ]; then
    (cd backend && npm ci --no-audit --no-fund && npm run check && npm test)
    echo "$server" > .ci/backend-passed
  fi
  files=$(git ls-tree -r HEAD -- crates Cargo.toml Cargo.lock rust-toolchain.toml scripts core/engine/src/jvmShared | sha256sum)
  if [ "$(cat "$stamp" 2>/dev/null)" = "$files" ]; then
    echo "The Rust core passed with these files before."
    return
  fi
  # A folder of its own, so that Cargo does not wait for the builds Gradle starts.
  export CARGO_TARGET_DIR="$PWD/.ci/target"
  cargo fmt --all --check
  cargo clippy --locked --workspace --all-targets -- -D warnings
  cargo test --locked --workspace
  ./scripts/generate-bindings.sh
  git diff --exit-code -- core/engine/src/jvmShared/kotlin
  echo "$files" > "$stamp"
}

(rust) > .ci/rust.log 2>&1 &
rust=$!

# The preview is what a phone gets from here; the two official builds are compiled, shrunk and linted all the same.
./gradlew --continue --stacktrace --profile -Psheaf.androidAbis=arm64-v8a \
  ${VERSION:+-Psheaf.versionName="$VERSION" -Psheaf.versionCode="$CODE" -Psheaf.pull="$PULL"} \
  :app:android:assemblePreviewDebug :app:android:lint :app:android:test :app:android:assemblePreviewRelease \
  :app:android:assembleGithubRelease :app:android:assembleFdroidRelease compileCommonMainKotlinMetadata \
  -x lintVitalPreviewRelease -x lintVitalGithubRelease -x lintVitalFdroidRelease \
  jvmTest allTests :app:desktop:build
gradle=$?

wait "$rust"
rust=$?
echo "::group::Rust core"
cat .ci/rust.log
echo "::endgroup::"
[ "$rust" = 0 ] || echo "::error::The Rust core did not pass; its log is above."
[ "$gradle" = 0 ] || echo "::error::The Gradle build did not pass."
exit $((rust || gradle))
