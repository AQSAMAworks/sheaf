#!/usr/bin/env bash
# Makes the film from its pieces: join.sh <folder of scene-step-first.mp4> <bloodshot checkout, for its samples> <out.mp4>
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); plates=$(cd "$1" && pwd); samples=$(cd "$2" && pwd); out=$3; python=${PYTHON:-python3}
for first in "$plates"/*-*-00000.mp4 "$plates"/*-*-?????.mp4; do
  [ -e "$first" ] || continue
  whole=${first%-?????.mp4}; [ -e "$whole.mp4" ] && continue
  printf "file '%s'\n" "$whole"-?????.mp4 > "$whole.txt"; ffmpeg -v error -y -f concat -safe 0 -i "$whole.txt" -c copy "$whole.mp4"
done
(cd "$here" && "$python" sound.py "$samples" "$plates/mix.wav")
"$python" "$here/titles.py" "$plates" "$plates/pictures.mp4"
ffmpeg -v error -y -i "$plates/pictures.mp4" -i "$plates/mix.wav" -map 0:v -map 1:a -c:v copy -c:a aac -b:a 320k -movflags +faststart "$out"
want=$(cd "$here" && "$python" -c "from cues import CUTS; print(CUTS['end'][1])")
got=$(ffprobe -v error -count_packets -select_streams v -show_entries stream=nb_read_packets -of csv=p=0 "$out")
[ "$got" = "$want" ] || { echo "the film has $got frames, not $want" >&2; exit 1; }
echo "$out: $got frames"
