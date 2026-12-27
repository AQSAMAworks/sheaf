"""Cuts the film for many machines without a graphics card: pieces.py [--step 2] [--minutes 20] [scene,scene...] prints JSON.

A piece is `scene:first:end`. How long one lasts comes from SECONDS: what a frame took on four slow cores, with 16 samples.
"""
import argparse, json
from cues import CUTS
SECONDS = dict(open=30, pair=22, tree=24, line=46, tunnel=8, merge=25, folder=30, arabic=30, thumb=44, pace=25, better=8, yes=10, no=17, plugins=12, wool=55, linked=22, web=14, end=26)
FULL = {"open", "pair", "arabic", "thumb", "linked"}                    # their small print needs every pixel; the rest are 1600x900
a = argparse.ArgumentParser(); a.add_argument("scenes", nargs="?", default=""); a.add_argument("--step", type=int, default=2); a.add_argument("--minutes", type=float, default=20); a = a.parse_args(); r = []
for n in a.scenes.split(",") if a.scenes else CUTS:
    first, end = CUTS[n]; first += first % a.step; run = max(10, int(a.minutes * 60 / SECONDS[n])) * a.step
    k = max(1, round((end - first) / run)); at = [first + (end - first) * i // k // a.step * a.step for i in range(k)] + [end]
    r += [dict(scene=n, first=p, end=q, step=a.step, size="1920x1080" if n in FULL else "1600x900") for p, q in zip(at, at[1:])]
print(json.dumps(r))
