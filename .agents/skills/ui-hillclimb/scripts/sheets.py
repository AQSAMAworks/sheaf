#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Labelled contact sheets for a capture pack, and a check that every capture proves something.

  sheets.py pack <captures> <out> [--match REGEX] [--per N] [--height PX]
      One sheet per N captures, each captioned with its file name, plus out/index.txt (sheet -> files).
  sheets.py pair <old> <new> <out> [--match REGEX] [--seed N]
      Old and new side by side as A and B in a random order per screen, only where they differ. The order goes to
      out/key.json: keep it from the judge.
  sheets.py lint <captures> [--allow REGEX]
      Lists captures that are byte-identical under different names (one of them proves nothing) and blank ones.
      Exits 1 when it finds any that --allow doesn't cover.

Needs Pillow.
"""
import argparse
import hashlib
import json
import pathlib
import random
import re
import sys

from PIL import Image, ImageDraw, ImageFont

GAP, CAPTION = 16, 30


def captures(folder, match):
    return [p for p in sorted(pathlib.Path(folder).glob("*.png")) if not match or re.search(match, p.stem)]


def font():
    try:
        return ImageFont.load_default(20)
    except TypeError:  # Pillow before 10.1
        return ImageFont.load_default()


def sheet(cells, height, path):
    """Writes (caption, image path) cells in a row, each scaled to height."""
    images = []
    for caption, p in cells:
        im = Image.open(p).convert("RGB")
        images.append((caption, im.resize((max(1, im.width * height // im.height), height), Image.LANCZOS)))
    out = Image.new("RGB", (sum(i.width + GAP for _, i in images) + GAP, height + CAPTION + GAP), "#777777")
    draw, x = ImageDraw.Draw(out), GAP
    for caption, im in images:
        draw.text((x, 5), caption, fill="white", font=font())
        out.paste(im, (x, CAPTION))
        x += im.width + GAP
    out.save(path)


def pack(a):
    out = pathlib.Path(a.out)
    out.mkdir(parents=True, exist_ok=True)
    files, index = captures(a.captures, a.match), []
    # Wide windows take the room of about three phones: never mix the two on a sheet.
    wide = [p for p in files if (lambda s: s[0] > s[1])(Image.open(p).size)]
    for kind, group, per in (("phone", [p for p in files if p not in wide], a.per), ("wide", wide, max(1, a.per // 3))):
        for i in range(0, len(group), per):
            name = f"{kind}-{i // per + 1:02}.png"
            sheet([(p.stem, p) for p in group[i:i + per]], a.height, out / name)
            index.append(name + ": " + ", ".join(p.stem for p in group[i:i + per]))
    (out / "index.txt").write_text("\n".join(index) + "\n")
    print(f"{len(files)} captures on {len(index)} sheets")


def pair(a):
    out = pathlib.Path(a.out)
    out.mkdir(parents=True, exist_ok=True)
    rng, key = random.Random(a.seed), {}
    for new in captures(a.new, a.match):
        old = pathlib.Path(a.old) / new.name
        if not old.exists() or old.read_bytes() == new.read_bytes():
            continue
        order = [("old", old), ("new", new)]
        rng.shuffle(order)
        key[new.stem] = {"A": order[0][0], "B": order[1][0]}
        sheet([(f"A  {new.stem}", order[0][1]), ("B", order[1][1])], a.height, out / new.name)
    (out / "key.json").write_text(json.dumps(key, indent=1))
    print(f"{len(key)} pairs")


def lint(a):
    seen, bad = {}, []
    for p in captures(a.captures, None):
        digest = hashlib.sha256(p.read_bytes()).hexdigest()
        if digest in seen:
            bad.append((p.stem, f"identical to {seen[digest]}"))
        seen.setdefault(digest, p.stem)
        if len(Image.open(p).convert("RGB").getcolors(1 << 24) or []) < 8:
            bad.append((p.stem, "blank"))
    bad = [b for b in bad if not (a.allow and re.search(a.allow, b[0]))]
    for name, why in bad:
        print(f"{name}: {why}")
    print(f"{len(bad)} captures prove nothing")
    return 1 if bad else 0


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = parser.add_subparsers(required=True)
    for name, run, places in (("pack", pack, ("captures", "out")), ("pair", pair, ("old", "new", "out")), ("lint", lint, ("captures",))):
        s = sub.add_parser(name)
        s.set_defaults(run=run)
        for place in places:
            s.add_argument(place)
        s.add_argument("--match")
        s.add_argument("--allow")
        s.add_argument("--per", type=int, default=5)
        s.add_argument("--height", type=int, default=1100)
        s.add_argument("--seed", type=int, default=0)
    a = parser.parse_args()
    sys.exit(a.run(a))


main()
