#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Keeps what a workflow builds on Cloudflare, so nothing counts against GitHub's artifact quota.

    scripts/artifacts.py put NAME FILE...             keep files for a day, and link them from the run
    scripts/artifacts.py put NAME --zip NAME.zip GLOB...   many files, or folders, as one ZIP
    scripts/artifacts.py get NAME --to FOLDER         what this run kept, or --run 123 of this repository
    scripts/artifacts.py pass NAME                    note that something passed, for later runs to find
    scripts/artifacts.py passed NAME                  the run that noted it; fails when none did

It works inside GitHub Actions only, in a job with `id-token: write`: the run proves who it is with GitHub's own
signature and needs no secret. Runs of forks have no such token, so they keep nothing and carry on. Only Python is
needed. The same file in every AQSAMAworks repository; the other side is tools/artifact-store in sheaf.
"""
import argparse
import glob
import hashlib
import json
import os
import re
import sys
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request
import zipfile
from pathlib import Path

STORE = "https://artifacts.a7m3dqa.workers.dev"
AUDIENCE = "aqsamaworks-artifacts"
PART = 64 * 1024 * 1024  # Cloudflare takes requests of up to 100 MB.
NAME = re.compile(r"(?!\.)[A-Za-z0-9._+-]{1,200}")


class Missing(Exception):
    """What was asked for is not there, or no longer."""


def send(request, tries=5, sink=None):
    """The answer's body, or its headers once the body is in `sink`."""
    for attempt in range(1, tries + 1):
        try:
            with urllib.request.urlopen(request, timeout=120) as answer:
                if sink is None:
                    return answer.read()
                sink.seek(0)
                sink.truncate()
                while piece := answer.read(1024 * 1024):
                    sink.write(piece)
                return answer.headers
        except urllib.error.HTTPError as error:
            if error.code == 404:
                raise Missing(urllib.parse.urlsplit(request.full_url).path) from None
            problem = f"{error.code} {error.read(300).decode(errors='replace')}"
            if error.code < 500 and error.code != 429:
                raise SystemExit(f"::error::The artifact store refused: {problem}") from None
        except (OSError, EOFError) as error:
            problem = str(error)
        if attempt < tries:
            time.sleep(2 ** attempt)
    raise SystemExit(f"::error::The artifact store did not answer: {problem}")


def signed_in():
    """False in a fork's pull request, which GitHub gives no token."""
    return bool(os.getenv("ACTIONS_ID_TOKEN_REQUEST_URL"))


def token():
    """Lasts five minutes, so every request asks for its own."""
    request = urllib.request.Request(f"{os.environ['ACTIONS_ID_TOKEN_REQUEST_URL']}&audience={AUDIENCE}",
                                     headers={"Authorization": f"Bearer {os.environ['ACTIONS_ID_TOKEN_REQUEST_TOKEN']}"})
    return json.loads(send(request))["value"]


def call(method, *path, data=None, sink=None, **query):
    if not all(NAME.fullmatch(str(part)) for part in path):
        raise SystemExit(f"::error::{'/'.join(map(str, path))} has a name the artifact store does not take")
    address = "/".join([STORE, "v1", os.environ["GITHUB_REPOSITORY"], *map(str, path)])
    if query:
        address += "?" + urllib.parse.urlencode(query)
    headers = {"Authorization": f"Bearer {token()}", "User-Agent": "artifacts.py",
               "Content-Type": "application/octet-stream"}
    return send(urllib.request.Request(address, data=data, method=method, headers=headers), sink=sink)


def digest(path):
    with open(path, "rb") as file:
        return hashlib.file_digest(file, "sha256").hexdigest()


def upload(run, name, path, hours):
    """Sends one file and returns the link that downloads it."""
    size, sha256, answer = path.stat().st_size, digest(path), b""
    parts, mark = max(1, -(-size // PART)), os.urandom(16).hex()
    with open(path, "rb") as file:
        for part in range(parts):
            data = file.read(PART)
            answer = call("PUT", run, name, path.name, data=data, part=part, parts=parts, size=len(data), upload=mark,
                          sha256=sha256, hours=hours)
    return json.loads(answer)["url"]


def files(run, name):
    """The name, size and SHA-256 of each file of an artifact."""
    return json.loads(call("GET", run, name))["files"]


def download(run, name, folder):
    """Fetches an artifact whole, and checks it. Raises Missing when it is not there."""
    folder = Path(folder)
    folder.mkdir(parents=True, exist_ok=True)
    fetched = []
    for file in files(run, name):
        if not NAME.fullmatch(file["name"]):
            raise SystemExit("::error::The artifact store named a file oddly")
        path = folder / file["name"]
        with open(path, "wb") as sink:
            call("GET", run, name, file["name"], sink=sink)
        if path.stat().st_size != file["size"] or digest(path) != file["sha256"]:
            raise SystemExit(f"::error::{path.name} did not arrive whole")
        fetched.append(path)
    return fetched


def passed(name):
    """What a run noted when `name` passed ("123" or "123/artifact"), or None. A fork can note nothing."""
    if not signed_in():
        return None
    with tempfile.TemporaryDirectory() as folder:
        try:
            download("passed", name, folder)
        except Missing:
            return None
        return (Path(folder) / "by").read_text(encoding="utf-8").strip()


def found(patterns):
    """Files, folders and globs, as pairs of a file and its path from here."""
    here = Path.cwd()
    for pattern in patterns:
        for match in sorted(glob.glob(pattern, recursive=True)):
            path = Path(match)
            for file in sorted(path.rglob("*")) if path.is_dir() else [path]:
                if file.is_file():
                    full = file.resolve()
                    yield file, str(full.relative_to(here)) if full.is_relative_to(here) else file.name


def tell(name, value):
    if path := os.getenv("GITHUB_OUTPUT"):
        with open(path, "a", encoding="utf-8") as file:
            file.write(f"{name}={value}\n")


def command_put(args):
    if not signed_in():
        print("::notice::This run has no token for the artifact store, as in a fork's pull request. Nothing was kept.")
        return
    with tempfile.TemporaryDirectory() as folder:
        chosen = dict(found(args.paths))
        if not chosen:
            if args.optional:
                print(f"There is nothing to keep as {args.name}")
                return
            raise SystemExit(f"::error::There is nothing to keep as {args.name}")
        if args.zip:
            whole = Path(folder) / args.zip
            with zipfile.ZipFile(whole, "w", zipfile.ZIP_DEFLATED) as archive:
                for file, inside in chosen.items():
                    archive.write(file, inside)
            chosen = {whole: args.zip}
        if len({file.name for file in chosen}) != len(chosen):
            raise SystemExit("::error::Two files have the same name: use --zip")
        run = os.environ["GITHUB_RUN_ID"]
        call("DELETE", run, args.name)  # What an earlier attempt of this run left.
        links = []
        for file in chosen:
            link = upload(run, args.name, file, args.hours)
            links.append(f"[{file.name}]({link})")
            if not args.quiet:
                # Shown on the run's page, and where `ship.py build` finds it.
                print(f"::notice title=Download {file.name}::{link}")
        if args.quiet:
            return
        kept = f"{args.hours / 24:g} days" if args.hours > 24 else f"{args.hours:g} hours"
        tell("links", " · ".join(links))
        if path := os.getenv("GITHUB_STEP_SUMMARY"):
            with open(path, "a", encoding="utf-8") as summary:
                summary.write(f"**{args.name}**: {' · '.join(links)} (kept for {kept})\n\n")


def command_get(args):
    try:
        for path in download(args.run or os.environ["GITHUB_RUN_ID"], args.name, args.to):
            print(path)
    except Missing:
        raise SystemExit(f"::error::{args.name} is not kept, or its time is up") from None


def command_passed(args):
    by = passed(args.name)
    if not by:
        raise SystemExit(1)
    print(by)


def command_pass(args):
    if not signed_in():
        return
    with tempfile.TemporaryDirectory() as folder:
        note = Path(folder) / "by"
        note.write_text(args.note or os.environ["GITHUB_RUN_ID"], encoding="utf-8")
        upload("passed", args.name, note, args.hours)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    commands = parser.add_subparsers(dest="command", required=True)
    put = commands.add_parser("put")
    put.add_argument("name")
    put.add_argument("paths", nargs="+")
    put.add_argument("--hours", type=float, default=24)
    put.add_argument("--quiet", action="store_true", help="for a later job, so link it nowhere")
    put.add_argument("--zip", metavar="FILE", help="put everything in one ZIP of this name")
    put.add_argument("--optional", action="store_true", help="finding no file is no failure")
    get = commands.add_parser("get")
    get.add_argument("name")
    get.add_argument("--to", required=True)
    get.add_argument("--run", default="")
    note = commands.add_parser("pass")
    note.add_argument("name")
    note.add_argument("note", nargs="?", default="", help="what to say instead of this run's number")
    note.add_argument("--hours", type=float, default=30 * 24)
    commands.add_parser("passed").add_argument("name")
    args = parser.parse_args()
    globals()[f"command_{args.command}"](args)


if __name__ == "__main__":
    sys.exit(main())
