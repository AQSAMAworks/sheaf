#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Puts the captures of ReadmeScreenshots.kt into phones and a window, for the README and the stores.

    gh workflow run design-shots.yml -f ref=BRANCH -f shots=readme-     draws them, onto the branch design-shots
    docs/pictures/frame.py FOLDER                                       makes the pictures here of what is in FOLDER

It needs rsvg-convert and ImageMagick.
"""
import base64
import os
import subprocess
import sys
import tempfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

HERE = Path(__file__).resolve().parent
STORE = HERE.parents[1] / "fastlane/metadata/android"
# A phone's screen in dp, with the system's own two bars around what the app draws.
WIDE, TALL, TOP, FOOT = 390, 844, 34, 18


def colour(shot, x, y):
    said = subprocess.run(["magick", shot, "-crop", f"1x1+{x}+{y}", "-format", "%[hex:u.p{0,0}]", "info:"], check=True, capture_output=True, text=True)
    return "#" + said.stdout.strip()[:6]


def data(shot, wide):
    small = subprocess.run(["magick", shot, "-resize", f"{wide}x", "png:-"], check=True, capture_output=True).stdout
    return "data:image/png;base64," + base64.b64encode(small).decode()


def phone(shot, mark, scale):
    """A phone showing a capture, at 0,0 in dp, and its size."""
    ground, below = colour(shot, 6, 6), colour(shot, 6, TALL * 3 - 6)
    ink = "#ffffff" if int(ground[1:3], 16) < 110 else "#1b1f1d"
    rim, high = 9, TOP + TALL + FOOT
    return f"""<g>
  <rect width="{WIDE + 2 * rim}" height="{high + 2 * rim}" rx="54" fill="#1c1f1e"/>
  <rect x="1.5" y="1.5" width="{WIDE + 2 * rim - 3}" height="{high + 2 * rim - 3}" rx="52.5" fill="none" stroke="#5a605d" stroke-width="1.5"/>
  <clipPath id="{mark}"><rect width="{WIDE}" height="{high}" rx="45"/></clipPath>
  <g transform="translate({rim} {rim})"><g clip-path="url(#{mark})">
    <rect width="{WIDE}" height="{high}" fill="{ground}"/>
    <rect y="{TOP + TALL - 1}" width="{WIDE}" height="{FOOT + 1}" fill="{below}"/>
    <image y="{TOP}" width="{WIDE}" height="{TALL}" href="{data(shot, round(WIDE * scale * 1.5))}"/>
    <text x="30" y="24" font-family="Roboto, Noto Sans, sans-serif" font-weight="600" font-size="14" fill="{ink}">9:41</text>
    <circle cx="{WIDE / 2}" cy="18" r="8" fill="#0c0e0d"/>
    <g fill="{ink}"><path d="M322 24 L336 24 L336 10 Z"/><rect x="343" y="11" width="21" height="12" rx="3.5"/><rect x="365" y="14.5" width="2" height="5" rx="1"/></g>
    <rect x="{WIDE / 2 - 54}" y="{high - 11}" width="108" height="4" rx="2" fill="{ink}" opacity=".75"/>
  </g></g>
</g>""", WIDE + 2 * rim, high + 2 * rim


def write(name, body, wide, high, pixels, quality=88):
    with tempfile.TemporaryDirectory() as folder:
        svg, png = Path(folder) / "a.svg", Path(folder) / "a.png"
        svg.write_text(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {wide} {high}">{body}</svg>', encoding="utf-8")
        subprocess.run(["rsvg-convert", "--unlimited", "-w", str(pixels), "-o", png, svg], check=True)
        subprocess.run(["magick", png, "-quality", str(quality), "-define", "webp:method=6", HERE / f"{name}.webp"], check=True)


def alone(shots, shot, name):
    body, wide, high = phone(shots / f"readme-{shot}.png", "a", 1.6)
    write(name, body, wide, high, 660)


def hero(shots, theme):
    wide, high = 1480, 1080
    ground = ("#0f1a16", "#1d332b") if theme == "dark" else ("#dfeee6", "#f6efe2")
    parts = [f'<defs><linearGradient id="g" x2="1" y2="1"><stop stop-color="{ground[0]}"/><stop offset="1" stop-color="{ground[1]}"/></linearGradient>'
             '<filter id="s" x="-20%" y="-20%" width="140%" height="150%"><feDropShadow dy="18" stdDeviation="22" flood-color="#000" flood-opacity=".28"/></filter></defs>'
             f'<clipPath id="c"><rect width="{wide}" height="{high}" rx="44"/></clipPath><g clip-path="url(#c)"><rect width="{wide}" height="{high}" fill="url(#g)"/>']
    for i, (shot, x, y, size) in enumerate([("list", 78, 110, .94), ("map", 1018, 110, .94), ("note", 526, 60, 1.05)]):
        body, *_ = phone(shots / f"readme-{shot}-en-{theme}.png", f"p{i}", 1.4)
        parts.append(f'<g transform="translate({x} {y}) scale({size})" filter="url(#s)">{body}</g>')
    write(f"hero-{theme}", "".join(parts) + "</g>", wide, high, 1760)


def window(shots, theme):
    shot, bar = shots / f"readme-desktop-en-{theme}.png", 40
    ground = colour(shot, 4, 4)
    ink = "#ffffff" if theme == "dark" else "#000000"
    body = (f'<clipPath id="w"><rect width="1360" height="{860 + bar}" rx="16"/></clipPath><g clip-path="url(#w)">'
            f'<rect width="1360" height="{860 + bar}" fill="{ground}"/><image y="{bar}" width="1360" height="860" href="{data(shot, 1900)}"/>'
            f'<g fill="{ink}" opacity=".22">' + "".join(f'<circle cx="{26 + i * 22}" cy="21" r="6.5"/>' for i in range(3)) + "</g></g>"
            f'<rect x=".75" y=".75" width="1358.5" height="{858.5 + bar}" rx="15.5" fill="none" stroke="{ink}" stroke-opacity=".16" stroke-width="1.5"/>')
    write(f"desktop-{theme}", body, 1360, 860 + bar, 1700)


def store(shots, language, short, i, shot):
    """A screen as it is, for F-Droid and stores like it."""
    folder = STORE / language / "images/phoneScreenshots"
    folder.mkdir(parents=True, exist_ok=True)
    subprocess.run(["magick", shots / f"readme-{shot.format(short)}.png", "-resize", "1080x", "-colors", "255", "-define",
                    "png:compression-level=9", folder / f"{i}.png"], check=True)


def main():
    shots = Path(sys.argv[1])
    alones = ("media-en-light", "work-en-light", "gallery-en-light", "todos-en-light", "calendar-en-light", "map-chosen-en-light",
              "list-ar-light", "note-ar-light", "map-chosen-ar-light", "gallery-en-dark", "note-en-dark", "calendar-en-dark")
    stored = ("list-{}-light", "note-{}-light", "map-{}-light", "media-{}-light", "todos-{}-light", "gallery-{}-dark")
    # Half the processors: each piece of it uses more than one by itself.
    with ThreadPoolExecutor(max(2, (os.cpu_count() or 2) // 2)) as pool:
        work = [pool.submit(make, shots, theme) for theme in ("light", "dark") for make in (hero, window)]
        work += [pool.submit(alone, shots, shot, shot) for shot in alones]
        work += [pool.submit(store, shots, language, short, i, shot) for language, short in (("en-US", "en"), ("ar", "ar"))
                 for i, shot in enumerate(stored, 1)]
        for piece in work:
            piece.result()


if __name__ == "__main__":
    main()
