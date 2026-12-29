#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Sheaf Preview, the app beside Sheaf: a nightly from main, and a build of a pull request that asks for one.

    scripts/previews.py look                  (in nightly.yml) is there anything new on main to build tonight
    scripts/previews.py publish FOLDER ...    (in nightly.yml) put the nightly on the releases page, and offer it
    scripts/previews.py tried                 (in prepare-release.yml) was main tried in a nightly as it is now
    scripts/previews.py comment --pull 12     (in apk.yml) say on the pull request where its APK is

Only Sheaf has these. What it shares with the other repositories is in ship.py.
"""
import argparse
import os
import re
import shutil
import subprocess
import tempfile
import time
from datetime import datetime, timezone
from pathlib import Path

import ship

KEPT = 7
TAG = re.compile(r"nightly-(\d{8})(?:\.(\d+))?")
MARK = re.compile(r"<!-- nightly: (\S+) (\d+) ([0-9a-f]{40}) ([0-9a-f]{32}) -->")
# What a release changes of itself; nothing in it needs another night.
OWN = ["version.properties", "fastlane/*"]


def place(tag):
    found = TAG.fullmatch(tag)
    return found and (int(found[1]), int(found[2] or 1))


def nightlies(releases):
    """The nightlies among a repository's releases, the newest first."""
    return sorted((r for r in releases if place(r["tag_name"])), key=lambda r: place(r["tag_name"]), reverse=True)


def releases_of(repo):
    return ship.api(f"repos/{repo}/releases?per_page=100") or []


def last(releases):
    """The newest nightly that is out, as its version, code, commit and the digest of its files; or None."""
    return next((m.groups() for r in nightlies(releases) if not r["draft"] and (m := MARK.search(r["body"] or ""))), None)


def files():
    return ship.fingerprint(ship.ROOT, ship.config()["ci"]["ignore"] + OWN)


def name_for(prepared, now, tags):
    """The version and tag of a nightly: what main leads up to, and the day."""
    base = ship.VERSION.fullmatch(prepared)
    major, minor, patch = (int(base[i]) for i in (1, 2, 3))
    if not base[4]:
        patch += 1  # That one is out, so this is on the way to the next.
    day = f"{datetime.fromtimestamp(now, timezone.utc):%Y%m%d}"
    count = max((n for tag in tags if (at := place(tag)) and at[0] == int(day) for n in [at[1]]), default=0) + 1
    when = day if count == 1 else f"{day}.{count}"
    return f"{major}.{minor}.{patch}-nightly.{when}", f"nightly-{when}"


def changes(since):
    """The titles of what was merged after `since`, the newest first."""
    known = since and not subprocess.run(["git", "cat-file", "-e", f"{since}^{{commit}}"], cwd=ship.ROOT, capture_output=True).returncode
    span = [f"{since}..HEAD"] if known else ["-15"]
    return ship.output("git", "log", "--first-parent", "--format=%s", *span, cwd=ship.ROOT).splitlines()


def checked(repo, commit, tries=60):
    """Waits until CI is done with this commit, and stops the night when it didn't pass."""
    for _ in range(tries):
        runs = ship.api(f"repos/{repo}/commits/{commit}/check-runs?check_name=Check&per_page=50")["check_runs"]
        newest = max(runs, key=lambda r: r["id"], default=None)
        if newest and newest["status"] == "completed":
            if newest["conclusion"] != "success":
                ship.fail(f"CI did not pass on {commit[:7]} ({newest['conclusion']}), so nothing is built of it: {newest['html_url']}")
            return
        time.sleep(30)
    ship.fail(f"CI has not finished on {commit[:7]}")


def command_look(args):
    repo = os.environ["GITHUB_REPOSITORY"]
    releases, now = releases_of(repo), files()
    before = last(releases)
    if before and before[3] == now and not args.force:
        ship.emit(go=False)
        ship.summary(f"### Nothing new since {before[0]}\n\nMain is as it was that night, so there is nothing to build.")
        return
    commit = ship.output("git", "rev-parse", "HEAD", cwd=ship.ROOT).strip()
    checked(repo, commit)
    kept = dict(line.split("=", 1) for line in (ship.ROOT / "version.properties").read_text(encoding="utf-8").splitlines()
                if "=" in line and not line.startswith("#"))["name"].strip()
    version, tag = name_for("0.1.0-dev" if kept == "0.0.0" else kept, time.time(), [r["tag_name"] for r in releases])
    ship.emit(go=True, commit=commit, version=version, tag=tag, files=now)


def page(link, size, titles, version, code, commit, digest):
    """What stands on a nightly's page."""
    listed = "\n".join(f"- {title}" for title in titles[:40]) or "- Built again from the same files."
    return "\n\n".join([
        f"### [Download Sheaf Preview]({link})",
        f"Main as it was this night, {size / 1048576:.0f} MB, for nearly every phone. Sheaf Preview is **an app of its own**: "
        "it stands beside Sheaf, with notes of its own, and brings itself the next nightly. New things come here first, "
        "and so do their faults.",
        '<div dir="rtl">\n\nنسخة هذه الليلة من Sheaf Preview، وهو تطبيق مستقل بجانب Sheaf وله ملاحظاته الخاصة. '
        "يصل الجديد إليه أولًا، ومعه أخطاؤه، ويحدّث نفسه كل ليلة.\n\n</div>",
        f"## Since the last one\n\n{listed}",
        f"<sub>Built from {commit}, version code {code}. The {KEPT} newest nightlies are kept.</sub>",
        f"<!-- nightly: {version} {code} {commit} {digest} -->"]) + "\n"


def command_publish(args):
    repo, settings = os.environ["GITHUB_REPOSITORY"], ship.config()
    releases = releases_of(repo)
    before = last(releases)
    built = sorted(Path(args.folder).glob("*.apk"))
    if len(built) != 1:
        ship.fail(f"A nightly is one APK, and there are {len(built)}")
    titles = changes(before and before[2])
    with tempfile.TemporaryDirectory() as directory:
        apk = Path(directory) / f"{settings['name']}-Preview-{args.version}-android-arm64.apk"
        shutil.copyfile(built[0], apk)
        text = Path(directory) / "notes.md"
        link = f"https://github.com/{repo}/releases/download/{args.tag}/{apk.name}"
        text.write_text(page(link, apk.stat().st_size, titles, args.version, args.code, args.commit, args.files), encoding="utf-8")
        ship.gh("release", "create", args.tag, apk, "--repo", repo, "--target", args.commit, "--draft", "--prerelease",
                "--title", f"{settings['name']} Preview {args.version}", "--notes-file", text)
    ship.gh("release", "edit", args.tag, "--repo", repo, "--draft=false")
    out = ship.api(f"repos/{repo}/releases/tags/{args.tag}")
    words = {"en": ship.bullets(re.sub(r" \(#\d+\)$", "", title) for title in titles)}
    ship.offer(repo, settings["release"]["updates_branch"], ["nightly.json"],
               ship.update_of(out, words, 100, version=args.version, code=int(args.code)), args.tag)
    # The older ones are of no use once a newer one is there: a phone with any of them goes straight to the newest.
    for old in nightlies([*releases, out])[KEPT:]:
        ship.gh("release", "delete", old["tag_name"], "--repo", repo, "--cleanup-tag", "--yes")
    ship.summary(f"### [{args.version}]({out['html_url']}) is out\n\nPhones with Sheaf Preview hear of it within a day.")


def command_tried(args):
    """Holds a release back until what is on main was in a nightly, unless told otherwise."""
    before = last(releases_of(os.environ["GITHUB_REPOSITORY"]))
    if before and before[3] == files():
        ship.summary(f"Main is what {before[0]} was made of.\n")
        return
    new = "\n".join(f"- {title}" for title in changes(before and before[2]))
    text = f"### Not in a nightly yet\n\n{new}\n"
    ship.summary(text)
    if not args.anyway:
        ship.fail("Main has changes that no nightly had. Run the Nightly workflow and try it on a phone first, or tick `untried` "
                  "to go on without.")


def command_comment(args):
    repo, run = os.environ["GITHUB_REPOSITORY"], os.environ["GITHUB_RUN_ID"]
    link = next((link for name, link in ship.links(repo, run) if name.endswith(".apk")), None)
    if not link:
        ship.fail("This run links no APK")
    text = (f"### [Download the APK]({link})\n\nSheaf Preview with this pull request, at {args.commit}. It installs over the "
            "Preview on a phone and keeps its notes; the next nightly takes its place when you let it. The link works for a day, "
            "and every push makes a new one while the label `apk` is on.")
    ship.gh("pr", "comment", args.pull, "--repo", repo, "--body", text, "--edit-last", "--create-if-none")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    commands = parser.add_subparsers(dest="command", required=True)
    look = commands.add_parser("look")
    look.add_argument("--force", action="store_true", help="build it even if nothing changed")
    publish = commands.add_parser("publish")
    publish.add_argument("folder")
    for option in ("--tag", "--version", "--code", "--commit", "--files"):
        publish.add_argument(option, required=True)
    commands.add_parser("tried").add_argument("--anyway", action="store_true")
    comment = commands.add_parser("comment")
    for option in ("--pull", "--commit"):
        comment.add_argument(option, required=True)
    args = parser.parse_args()
    globals()[f"command_{args.command}"](args)


if __name__ == "__main__":
    main()
