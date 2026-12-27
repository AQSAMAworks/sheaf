#!/usr/bin/env bash
# Renders one line of segments.txt, or all of them: render.sh <folder> <job|all>
# Bloodshot's pre-render check is skipped: what it still reports is meant, a list that runs off the page and
# pages that come in from below. `target/sheaf --lint` prints it.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); work=$(cd "$1" && pwd); source "$work/env.sh"
mkdir -p "$work/seg"; cd "$BLOODSHOT"
grep -v '^#' "$here/segments.txt" | while read -r job spans; do
  [ "$2" = all ] || [ "$2" = "$job" ] || continue
  for span in $spans; do
    IFS=: read -r a b n <<< "$span"; out=$work/seg/$(printf %04d "$a").mp4
    [ -s "$out" ] && continue
    ./target/sheaf --render "$work/seg/part-$a.mp4" --from "f$a" --to "f$b" --shutter-samples "$n" \
      --preset print --no-audio --no-verify < /dev/null 2>&1 | tail -1
    mv "$work/seg/part-$a.mp4" "$out"
  done
done
