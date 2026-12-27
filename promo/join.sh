#!/usr/bin/env bash
# Joins the segments, lays the sound under them and checks the result: join.sh <folder> <out.mp4>
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); work=$(cd "$1" && pwd); out=$2; source "$work/env.sh"
want=0
while IFS=: read -r a b _; do
  want=$((want + b - a)); f=$work/seg/$(printf %04d "$a").mp4
  got=$(ffprobe -v error -count_packets -select_streams v -show_entries stream=nb_read_packets -of csv=p=0 "$f")
  [ "$got" = $((b - a)) ] || { echo "$f has $got frames, not $((b - a))" >&2; exit 1; }
done < <(grep -v '^#' "$here/segments.txt" | cut -d' ' -f2- | tr ' ' '\n')
ls "$work"/seg/[0-9]*.mp4 | sort | sed "s/.*/file '&'/" > "$work/list.txt"
ffmpeg -v error -y -f concat -safe 0 -i "$work/list.txt" -i "$work/mix.wav" -map 0:v -map 1:a \
  -c:v copy -c:a aac -b:a 320k -movflags +faststart "$out"
got=$(ffprobe -v error -count_frames -select_streams v -show_entries stream=nb_read_frames -of csv=p=0 "$out")
[ "$got" = "$want" ] || { echo "the film has $got frames, not $want" >&2; exit 1; }
echo "$out: $got frames"
