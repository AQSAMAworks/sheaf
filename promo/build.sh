#!/usr/bin/env bash
# Lays the film's files into the Bloodshot checkout setup.sh made and builds it: build.sh <folder>
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); work=$(cd "$1" && pwd); source "$work/env.sh"
assets=$BLOODSHOT/assets/sheaf; film=$BLOODSHOT/src/examples/flagship/sheaf
mkdir -p "$assets/v" "$film"
cp "$here"/clips/*.mp4 "$assets/v/"
cp "$here/film/main.blood" "$film/"
cp "$here/../core/designsystem/src/commonMain/composeResources/files/fonts/newsreader_bold.ttf" "$assets/"

# The pages the last shot ties together: one still from each clip.
page() { ffmpeg -v error -y -ss "$3" -i "$here/clips/$1.mp4" -frames:v 1 -vf "crop=iw:iw*1.9:0:0,scale=600:1140" "$assets/p$2.png"; }
page search 1 0.2; page table 2 2.5; page draw 3 3.7; page list 4 2.4; page sums 6 3.0
"$work/venv/bin/python" "$here/film/bake.py" "$assets"
(cd "$BLOODSHOT" && ./scripts/bloodshot build src/examples/flagship/sheaf)
"$work/venv/bin/python" "$here/sound/music.py" "$BLOODSHOT" "$work/mix.wav"
