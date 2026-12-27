#!/usr/bin/env bash
# Puts Bloodshot, its toolchain and a software Vulkan driver on an Ubuntu machine: setup.sh <folder> [render-only]
set -euo pipefail
work=$(mkdir -p "$1" && cd "$1" && pwd); mode=${2:-build}
commit=fa47898dacede5d18572f975c8987950b59cb4ac
wgpu=https://github.com/gfx-rs/wgpu-native/releases/download/v29.0.1.1/wgpu-linux-x86_64-release.zip
ffmpeg=https://github.com/FFmpeg-Builds/FFmpeg-Builds/releases/download/autobuild-2026-11-30-12-45/ffmpeg-n8.1.3-1018-g945159fc5b-linux64-gpl-shared-8.1.tar.xz
sudo=$([ "$(id -u)" = 0 ] || echo sudo)

$sudo apt-get update -qq
$sudo env DEBIAN_FRONTEND=noninteractive apt-get install -y -qq --no-install-recommends \
  clang clang-20 lld glslc mesa-vulkan-drivers zlib1g-dev rsync unzip curl xz-utils pkg-config python3-venv \
  libfribidi-dev libfreetype-dev libharfbuzz-dev libfontconfig-dev libpng-dev libcairo2-dev libexif-dev \
  libglu1-mesa-dev libicu-dev libmagickwand-6.q16-dev libwayland-dev libxcb1-dev libxkbcommon-dev libx11-xcb-dev \
  libvulkan-dev fonts-noto-core fonts-dejavu-core fonts-liberation > /dev/null

curl -fsSL --retry 3 -o "$work/wgpu.zip" "$wgpu"
curl -fsSL --retry 3 -o "$work/ffmpeg.tar.xz" "$ffmpeg"
echo "e74164b65c9ea1487ace76af2c1ff7b3b1476bd4d62bd584b0fd986e0a8f3222  $work/ffmpeg.tar.xz" | sha256sum -c -
rm -rf "$work/wgpu" "$work/ffmpeg"; mkdir -p "$work/wgpu" "$work/ffmpeg"
unzip -q "$work/wgpu.zip" -d "$work/wgpu"
tar -xJf "$work/ffmpeg.tar.xz" -C "$work/ffmpeg" --strip-components=1
# Blood finds native libraries in the system's folders.
$sudo cp -a "$work/ffmpeg/include/." "$work/wgpu/include/." /usr/local/include/
$sudo cp -a "$work"/ffmpeg/lib/lib*.so* "$work"/wgpu/lib/libwgpu_native.* /usr/local/lib/
$sudo ldconfig

mkdir -p -m 700 "$work/blood-cache"
cat > "$work/env.sh" <<EOF
export BLOOD_CC=clang-20 CC=clang-20 BLOOD_CACHE_DIR=$work/blood-cache BLOODSHOT=$work/bloodshot
export PATH=$work/ffmpeg/bin:\$PATH LD_LIBRARY_PATH=$work/ffmpeg/lib
EOF
[ "$mode" = render-only ] && exit 0

git init -q "$work/bloodshot"
git -C "$work/bloodshot" fetch -q --depth 1 https://github.com/anomalyco/bloodshot "$commit"
git -C "$work/bloodshot" checkout -q FETCH_HEAD
source "$work/env.sh"
(cd "$work/bloodshot" && bash scripts/install-toolchain.sh && ./scripts/bloodshot setup --no-oidn)
python3 -m venv "$work/venv"
"$work/venv/bin/pip" install -q numpy==2.5.5 scipy==1.18.1 pillow==13.0.0 soundfile==0.14.0
