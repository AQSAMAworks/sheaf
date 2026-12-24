#!/usr/bin/env sh
# Regenerates the Kotlin bindings for the Rust core. Run it after changing anything exported from
# crates/sheaf-core; CI fails if the committed bindings are out of date.
set -eu
cd "$(dirname "$0")/.."
cargo build --locked -p sheaf-core
target="${CARGO_TARGET_DIR:-target}"
case "$(uname -s)" in
  Darwin) lib=$target/debug/libsheaf_core.dylib ;;
  MINGW*|MSYS*|CYGWIN*) lib=$target/debug/sheaf_core.dll ;;
  *) lib=$target/debug/libsheaf_core.so ;;
esac
cargo run --locked -q -p uniffi-bindgen -- generate --library "$lib" --language kotlin --no-format \
  --out-dir core/engine/src/jvmShared/kotlin
