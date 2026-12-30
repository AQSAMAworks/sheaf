# SPDX-License-Identifier: GPL-3.0-or-later
"""What a wrong nightly would come from: its name, what it is compared with, and which ones are deleted."""
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parent))
import previews  # noqa: E402

COMMIT, FILES = "a" * 40, "f" * 32
NIGHT = 1_798_507_020  # 29 December 2026, 01:17 UTC


def release(tag, body="", draft=False):
    return {"tag_name": tag, "body": body, "draft": draft, "html_url": f"https://github.com/me/app/releases/tag/{tag}"}


class Nightlies(unittest.TestCase):
    def test_is_named_after_what_it_leads_up_to_and_its_day(self):
        for prepared, tags, expected in [
            ("0.1.0-beta.1", [], ("0.1.0-nightly.20261229", "nightly-20261229")),
            ("0.1.0", ["v0.1.0", "nightly-20261228"], ("0.1.1-nightly.20261229", "nightly-20261229")),
            ("0.1.0-beta.1", ["nightly-20261229"], ("0.1.0-nightly.20261229.2", "nightly-20261229.2")),
            ("0.1.0-beta.1", ["nightly-20261229", "nightly-20261229.9"], ("0.1.0-nightly.20261229.10", "nightly-20261229.10")),
        ]:
            with self.subTest(prepared=prepared, tags=tags):
                self.assertEqual(expected, previews.name_for(prepared, NIGHT, tags))
                self.assertTrue(previews.ship.VERSION.fullmatch(expected[0]))

    def test_the_next_one_reads_what_this_one_wrote(self):
        body = previews.page("https://x/a.apk", 5, ["Add a map (#4)"], "0.1.0-nightly.20261229", 261229038, COMMIT, FILES)
        releases = [release("v0.1.0", "<!-- version-code: 5 -->"), release("nightly-20261228", "older"),
                    release("nightly-20261230", body.replace("20261229", "20261230"), draft=True), release("nightly-20261229", body)]
        self.assertEqual(("0.1.0-nightly.20261229", "261229038", COMMIT, FILES), previews.last(releases))
        self.assertIsNone(previews.last(releases[:2]))
        self.assertNotIn("version-code:", body)  # A beta's code is compared with these, and a nightly is another app.

    def look(self, releases, force=False, checks=({"id": 1, "status": "completed", "conclusion": "success", "html_url": "x"},)):
        given = {}
        with mock.patch.object(previews, "releases_of", lambda _: releases), mock.patch.object(previews, "files", lambda: FILES), \
                mock.patch.object(previews.ship, "api", lambda *_: {"check_runs": list(checks)}), \
                mock.patch.object(previews.ship, "output", lambda *_, **__: COMMIT + "\n"), \
                mock.patch.object(previews.ship, "summary"), mock.patch.object(previews.time, "sleep"), \
                mock.patch.object(previews.ship, "emit", lambda **values: given.update(values)), \
                mock.patch.dict("os.environ", {"GITHUB_REPOSITORY": "me/app"}):
            previews.command_look(mock.Mock(force=force))
        return given

    def test_builds_only_what_is_new_and_passed(self):
        same = [release("nightly-20261228", f"<!-- nightly: 0.1.0-nightly.20261228 5 {COMMIT} {FILES} -->")]
        self.assertEqual({"go": False}, self.look(same))
        self.assertEqual((True, COMMIT), (self.look(same, force=True)["go"], self.look([])["commit"]))
        for checks in ([], [{"id": 1, "status": "in_progress"}],
                       [{"id": 1, "status": "completed", "conclusion": "success", "html_url": "x"},
                        {"id": 2, "status": "completed", "conclusion": "failure", "html_url": "x"}]):
            with self.subTest(checks=checks), self.assertRaises(SystemExit):
                self.look([], checks=checks)

    def test_publishes_offers_and_deletes_only_old_nightlies(self):
        old = [release(f"nightly-202612{day}") for day in range(20, 29)] + [release("v0.1.0-beta.1"), release("nightly-notes")]
        out = {**release("nightly-20261229"), "published_at": "now", "assets": [
            {"name": "Sheaf-Preview-0.1.0-nightly.20261229-android-arm64.apk", "size": 3, "digest": "sha256:" + "b" * 64,
             "browser_download_url": "https://github.com/me/app/x.apk"}]}
        asked = []
        with tempfile.TemporaryDirectory() as folder, mock.patch.object(previews, "releases_of", lambda _: old), \
                mock.patch.object(previews, "changes", lambda _: ["Add a map (#4)"]), \
                mock.patch.object(previews.ship, "gh", lambda *a, **_: asked.append(a)), \
                mock.patch.object(previews.ship, "api", lambda *_: out), mock.patch.object(previews.ship, "summary"), \
                mock.patch.object(previews.ship, "offer") as offer, mock.patch.dict("os.environ", {"GITHUB_REPOSITORY": "me/app"}):
            (Path(folder) / "Sheaf.apk").write_bytes(b"apk")
            previews.command_publish(mock.Mock(folder=folder, tag="nightly-20261229", version="0.1.0-nightly.20261229",
                                               code="261229038", commit=COMMIT, files=FILES))
        self.assertEqual(["nightly-20261222", "nightly-20261221", "nightly-20261220"], [a[2] for a in asked if a[1] == "delete"])
        _, branch, channels, told, _ = offer.call_args[0]
        self.assertEqual(("updates", ["nightly.json"], 261229038, {"en": "- Add a map"}), (branch, channels, told["code"], told["notes"]))
        self.assertEqual({"arm64"}, set(told["files"]))


if __name__ == "__main__":
    unittest.main()
