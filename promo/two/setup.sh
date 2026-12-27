#!/usr/bin/env bash
# Puts Blender's Python module and the rest on an Ubuntu machine: setup.sh <folder for the virtual environment> [bloodshot folder]
# The second folder is for the part of Bloodshot that sound.py needs, its samples.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); sudo=$([ "$(id -u)" = 0 ] || echo sudo)
$sudo apt-get update -qq
$sudo env DEBIAN_FRONTEND=noninteractive apt-get install -y -qq --no-install-recommends \
  ffmpeg python3-venv libxi6 libxkbcommon0 libsm6 libxxf86vm1 libxfixes3 libxrender1 libgl1 libegl1 > /dev/null
python3 -m venv "$1.uv" && "$1.uv/bin/pip" install -q uv==0.11.32
"$1.uv/bin/uv" venv -q --python 3.13 "$1"
"$1.uv/bin/uv" pip install -q --python "$1/bin/python" -r "$here/requirements.txt"
[ $# -lt 2 ] && exit 0
git init -q "$2"
git -C "$2" fetch -q --depth 1 --filter=blob:none https://github.com/anomalyco/bloodshot "$(sed -n 's/^commit=//p' "$here/../setup.sh")"
git -C "$2" checkout -q FETCH_HEAD -- assets/sfx
