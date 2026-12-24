#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Turns test results into a job summary and marks failures on their files. Gradle decides whether the job passes."""
import os
import re
import xml.etree.ElementTree as ElementTree
from pathlib import Path


def escape(text):
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def main():
    cases, failures = [], []
    for path in sorted(Path().glob("*/*/build/test-results/*/TEST-*.xml")):
        module = "/".join(path.parts[:2])
        for case in ElementTree.parse(path).getroot().iter("testcase"):
            name = f"{case.get('classname', '').rsplit('.', 1)[-1]}.{case.get('name')}"
            cases.append((float(case.get("time") or 0), f"{module} `{name}`"))
            problem = case.find("failure") if case.find("failure") is not None else case.find("error")
            if problem is not None:
                trace = problem.text or problem.get("message") or "Failed"
                failures.append((name, trace))
                frame = re.search(r"\((\w+\.kt):(\d+)\)", trace[trace.find(case.get("classname", "")):])
                source = frame and next(Path(module).glob(f"src/**/{frame[1]}"), None)
                where = f"file={source},line={frame[2]}," if source else ""
                print(f"::error {where}title={escape(name)}::{escape(trace.splitlines()[0])}")
    lines = [f"### {'Failed' if failures else 'Passed'}: {len(cases) - len(failures)} of {len(cases)} tests", ""]
    for name, trace in failures:
        lines += [f"<details open><summary><code>{name}</code></summary>", "", "```", *trace.splitlines()[:25], "```",
                  "", "</details>", ""]
    lines += ["<details><summary>Slowest tests</summary>", "", "| Time | Test |", "|---:|---|"]
    lines += [f"| {seconds:.1f} s | {name} |" for seconds, name in sorted(cases, reverse=True)[:15]]
    text = "\n".join([*lines, "", "</details>", ""])
    if summary := os.getenv("GITHUB_STEP_SUMMARY"):
        with open(summary, "a", encoding="utf-8") as file:
            file.write(text)
    print(text)


if __name__ == "__main__":
    main()
