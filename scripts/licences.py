#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Writes app/android/src/main/assets/works.json: the libraries and fonts inside the app, with their licences.

Run it after adding or updating a library. It reads what Gradle resolves for F-Droid's build (every flavour has the same
libraries), what Cargo resolves for the Rust core on Android, and the fonts' LICENSES.txt. Each text is kept once.
"""

import hashlib
import json
import pathlib
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "app/android/src/main/assets/works.json"
FONTS = ROOT / "core/designsystem/src/commonMain/composeResources/files/fonts/LICENSES.txt"
GRADLE_CACHE = pathlib.Path.home() / ".gradle/caches/modules-2/files-2.1"

# The name each licence goes by here, by what a POM calls it.
NAMES = [
    (r"apache.*2|^apache$|^asf 2", "Apache-2.0"),
    (r"^mit$|mit license", "MIT"),
    (r"bsd.*3|new bsd", "BSD-3-Clause"),
    (r"lgpl.*2\.1", "LGPL-2.1-or-later"),
]


def run(*command):
    return subprocess.run(command, cwd=ROOT, check=True, capture_output=True, text=True).stdout


def tag(element):
    return element.tag.split("}")[-1]


def child(element, name):
    return next((c for c in element if tag(c) == name), None)


def pom(group, name, version):
    return next(GRADLE_CACHE.glob(f"{group}/{name}/{version}/*/{name}-{version}.pom"), None)


def licences(group, name, version):
    """The licences a library names, or its parent's, or that one's parent's; and its page."""
    names, url = [], ""
    while True:
        file = pom(group, name, version)
        if file is None:
            return names, url
        project = ET.parse(file).getroot()
        page = child(project, "url")
        url = url or ((page.text or "").strip() if page is not None else "")
        listed = child(project, "licenses")
        if listed is not None:
            names = [(child(x, "name").text or "").strip() for x in listed if child(x, "name") is not None]
            return names, url
        parent = child(project, "parent")
        if parent is None:
            return names, url
        group, name, version = ((child(parent, k).text or "").strip() for k in ("groupId", "artifactId", "version"))


def plain(name):
    return next((ours for pattern, ours in NAMES if re.search(pattern, name.lower())), name)


def gradle_works():
    tree = run("./gradlew", "-q", "--console=plain", ":app:android:dependencies", "--configuration", "fdroidReleaseRuntimeClasspath")
    found = set()
    for line in tree.splitlines():
        m = re.search(r"--- ([\w.\-]+):([\w.\-]+)(?::([\w.\-]+))?(?: -> (?:([\w.\-]+):([\w.\-]+):)?([\w.\-]+))?", line)
        if not m or " project " in line:
            continue
        group, name = (m[4], m[5]) if m[4] else (m[1], m[2])
        version = m[6] or m[3]
        if version:
            found.add((group, name, version))
    for group, name, version in sorted(found):
        names, url = licences(group, name, version)
        if not names:
            # A platform or a marker with nothing of its own in it.
            if pom(group, name, version) is None:
                print(f"no POM for {group}:{name}:{version}", file=sys.stderr)
            continue
        yield group, version, " or ".join(dict.fromkeys(map(plain, names))), url


def gradle_groups():
    """The libraries of one maker under one licence as one work: nobody reads a list of every part of Compose."""
    groups = {}
    for group, version, licence, url in gradle_works():
        versions, _ = groups.setdefault((group, licence), (set(), url))
        versions.add(version)
    for (group, licence), (versions, url) in sorted(groups.items()):
        yield {"name": group, "version": versions.pop() if len(versions) == 1 else "", "licence": licence, "url": url}


def cargo_works():
    meta = json.loads(run("cargo", "metadata", "--locked", "--format-version", "1", "--filter-platform", "aarch64-linux-android"))
    packages = {p["id"]: p for p in meta["packages"]}
    nodes = {n["id"]: n for n in meta["resolve"]["nodes"]}
    start = [p["id"] for p in meta["packages"] if p["name"] == "sheaf-core"]
    seen, left = set(start), list(start)
    while left:
        for dep in nodes[left.pop()]["deps"]:
            # What only builds or tests the core isn't in it.
            if any(k["kind"] is None for k in dep["dep_kinds"]) and dep["pkg"] not in seen:
                seen.add(dep["pkg"])
                left.append(dep["pkg"])
    for p in sorted((packages[i] for i in seen if i not in start), key=lambda p: p["name"]):
        folder = pathlib.Path(p["manifest_path"]).parent
        files = sorted(f for f in folder.iterdir() if re.match(r"(?i)(licen[cs]e|copying|unlicense|copyright)", f.name) and f.is_file())
        text = "\n\n".join(f.read_text(errors="replace").strip() for f in files if "apache" not in f.name.lower())
        yield {"name": p["name"], "version": p["version"], "licence": (p["license"] or "").replace("/", " or ").replace("  ", " "), "url": p["repository"] or "", "words": text}


def font_works():
    parts = re.split(r"^=+\n(.+)\n=+\n", FONTS.read_text(), flags=re.M)[1:]
    for name, text in zip(parts[::2], parts[1::2]):
        yield {"name": name.replace("-", " ").title().replace("Ibm", "IBM").replace("Dm ", "DM "), "version": "", "licence": "OFL-1.1", "url": "", "words": text.strip()}


def main():
    texts, works = {}, []

    def keep(text):
        mark = hashlib.sha256(text.encode()).hexdigest()[:12]
        texts[mark] = text
        return mark

    apache = (ROOT / "agent-skills/android/LICENSE.txt")
    common = {"Apache-2.0": keep(apache.read_text().strip())} if apache.exists() else {}
    for work in [*font_works(), *gradle_groups(), *cargo_works()]:
        words = work.pop("words", "")
        mark = keep(words) if words else next((m for name, m in common.items() if name in work["licence"]), "")
        works.append({**work, "text": mark})
    unknown = [w for w in works if not w["licence"]]
    if unknown:
        sys.exit(f"no licence known: {unknown}")
    OUT.write_text(json.dumps({"texts": texts, "works": works}, ensure_ascii=False, indent=1, sort_keys=True) + "\n")
    print(f"{len(works)} works, {len(texts)} texts, {OUT.stat().st_size // 1024} KB")
    print(sorted({w["licence"] for w in works}))


if __name__ == "__main__":
    main()
