# SPDX-License-Identifier: GPL-3.0-or-later
"""The rules of ship.py that a wrong release would come from. The same file in sheaf, curiosity and FAndroidTerminal."""
import base64
import subprocess
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parent))
import ship  # noqa: E402

COMMIT = "a" * 40
NOON = 1_798_459_200  # 28 December 2026, 12:00 UTC


def order(version):
    return ship.precedence(ship.VERSION.fullmatch(version))


class Versions(unittest.TestCase):
    def test_counts_on_from_the_newest(self):
        for asked, tags, expected in [
            ("patch", [], "0.1.0"),
            ("beta", [], "0.1.0-beta.1"),
            ("patch", ["v1.2.3"], "1.2.4"),
            ("minor", ["v1.2.3"], "1.3.0"),
            ("major", ["v1.2.3"], "2.0.0"),
            ("beta", ["v1.2.3"], "1.2.4-beta.1"),
            ("beta", ["v1.2.3", "v1.3.0-beta.9"], "1.3.0-beta.10"),
            ("patch", ["v1.2.3", "v1.3.0-beta.9"], "1.3.0"),
            ("minor", ["v1.9.0", "v1.10.0"], "1.11.0"),
            ("patch", ["v1.2.3", "nightly", "v2-old"], "1.2.4"),
            ("v3.0.0-rc.1", ["v1.2.3"], "3.0.0-rc.1"),
            ("minor-beta", [], "0.1.0-beta.1"),
            ("minor-beta", ["v1.2.3"], "1.3.0-beta.1"),
            ("minor-beta", ["v1.2.3", "v1.3.0-beta.1"], "1.3.0-beta.2"),
            ("minor-beta", ["v1.2.3", "v1.2.4-beta.7"], "1.3.0-beta.1"),
            ("major-beta", ["v1.2.3", "v1.3.0-beta.1"], "2.0.0-beta.1"),
        ]:
            with self.subTest(asked=asked, tags=tags):
                self.assertEqual(expected, ship.next_version(asked, tags, "0.1.0"))

    def test_refuses_what_is_no_version(self):
        for asked in ("", "1.2", "latest", "1.2.3; rm -rf /", "1.2.3-", "1.2.3\n"):
            with self.subTest(asked=asked), self.assertRaises(ValueError):
                ship.next_version(asked, [], "0.1.0")

    def test_a_prerelease_comes_before_its_release(self):
        versions = ["1.0.0-alpha.2", "1.0.0-beta.2", "1.0.0-beta.10", "1.0.0", "1.0.1-beta.1", "1.10.0"]
        self.assertEqual(versions, sorted(reversed(versions), key=order))


class Resolving(unittest.TestCase):
    """`resolve`, with GitHub's answers made up."""

    def resolve(self, source="main", version="patch", publish=False, tags=(), status="identical", head="me/app",
                kept=None, release=None, name=""):
        answers = {
            "repos/me/app/pulls/12": {"head": {"sha": COMMIT, "repo": {"full_name": head}}},
            f"repos/me/app/commits/{source}": {"sha": COMMIT},
            f"repos/me/app/compare/main...{COMMIT}": {"status": status},
            "repos/me/app/git/matching-refs/tags/v": [{"ref": f"refs/tags/{tag}"} for tag in tags],
            f"repos/me/app/commits/{COMMIT}/pulls": [{"number": 40, "merged_at": "2026-12-27T20:24:22Z"}],
            f"repos/me/app/contents/version.properties?ref={COMMIT}":
                kept and {"content": base64.b64encode(kept.encode()).decode()},
        }
        given = {}
        arguments = mock.Mock(source=source, version=version, publish=publish)
        arguments.name = name  # Mock keeps a name of its own.
        settings = {"name": "App", "release": {"first_version": "0.1.0", **(release or {})}}
        with mock.patch.dict("os.environ", {"GITHUB_REPOSITORY": "me/app"}), \
                mock.patch.object(ship, "api", lambda path, *_, **__: answers[path]), \
                mock.patch.object(ship, "config", lambda: settings), \
                mock.patch.object(ship, "summary"), \
                mock.patch.object(ship.time, "time", lambda: NOON), \
                mock.patch.object(ship, "emit", lambda **values: given.update(values)):
            ship.command_resolve(arguments)
        return given

    def test_releases_merged_commits_only(self):
        self.assertEqual("v1.0.1", self.resolve(publish=True, tags=["v1.0.0"], status="behind")["tag"])
        for reason in ({"status": "ahead"}, {"status": "diverged"}, {"source": "12"}):
            with self.subTest(reason=reason), self.assertRaises(SystemExit):
                self.resolve(publish=True, **reason)

    def test_never_goes_back_or_repeats(self):
        for version in ("1.0.0", "0.9.0", "1.0.0-beta.1"):
            with self.subTest(version=version), self.assertRaises(SystemExit):
                self.resolve(publish=True, version=version, tags=["v1.0.0"])

    def test_only_merged_commits_get_the_release_key(self):
        self.assertFalse(self.resolve()["preview"])
        self.assertTrue(self.resolve(source="12")["preview"])
        self.assertTrue(self.resolve(source="topic", status="ahead")["preview"])

    def test_refuses_forks_and_odd_names(self):
        for source in ({"source": "12", "head": "someone/app"}, {"source": "../main"}, {"source": "a b"}):
            with self.subTest(source=source), self.assertRaises(SystemExit):
                self.resolve(**source)

    def test_the_version_code_is_one_android_takes_and_above_earlier_ones(self):
        self.assertEqual(261228360, self.resolve()["code"])
        # Codes were once minutes since 2020, and Android takes none above 2,100,000,000.
        self.assertTrue(3_700_000 < ship.version_code(NOON) < ship.version_code(NOON + 120) < ship.version_code(NOON + 86_400))
        self.assertLess(ship.version_code(4_102_444_799), 2_100_000_000)

    def test_a_build_says_its_day_and_its_pull_request(self):
        self.assertEqual("0.1.0-dev.20261228.pr40", self.resolve()["version"])
        self.assertEqual("0.1.0-pr12.20261228", self.resolve(source="12")["version"])
        kept = {"release": {"version_file": "version.properties"}}
        self.assertEqual("0.2.0-dev.20261228.pr40", self.resolve(kept="name=0.2.0-beta.3\ncode=261228000", **kept)["version"])
        self.assertEqual("0.1.0-dev.20261228.pr40", self.resolve(kept="name=0.0.0\ncode=0", **kept)["version"])

    def test_a_build_can_be_given_its_name(self):
        self.assertEqual("0.2.0-nightly.20261228", self.resolve(name="0.2.0-nightly.20261228")["version"])
        with self.assertRaises(SystemExit):
            self.resolve(name="tonight")

    def test_a_kept_version_is_released_once_and_as_it_was_prepared(self):
        kept = {"publish": True, "release": {"version_file": "version.properties"}}
        given = self.resolve(kept="# why\nname=0.2.0-beta.3\ncode=261227001\n", tags=["v0.2.0-beta.2"], **kept)
        self.assertEqual(("0.2.0-beta.3", 261227001, False), (given["version"], given["code"], given["skip"]))
        for nothing in ({"kept": "name=0.0.0\ncode=0"}, {"kept": "name=0.2.0\ncode=1", "tags": ["v0.2.0"]}):
            with self.subTest(nothing=nothing):
                self.assertTrue(self.resolve(**nothing, **kept)["skip"])
        with self.assertRaises(SystemExit):
            self.resolve(kept="name=soon\ncode=1", **kept)

    def test_with_an_app_for_previews_only_releases_get_the_release_key(self):
        apart = {"release": {"preview_package": "app.preview", "version_file": "version.properties"}, "kept": "name=1.0.0\ncode=5"}
        self.assertTrue(self.resolve(**apart)["preview"])
        self.assertFalse(self.resolve(publish=True, **apart)["preview"])


class Announcing(unittest.TestCase):
    RELEASE = {
        "tag_name": "v0.2.0", "published_at": "2026-12-28T12:00:00Z", "body": "New\n<!-- version-code: 261228360 -->",
        "assets": [{"name": name, "size": 5, "browser_download_url": f"https://github.com/me/app/{name}", "digest": digest}
                   for name, digest in [("App-0.2.0-android-arm64-v8a.apk", "sha256:" + "b" * 64),
                                        ("App-0.2.0-android-universal.apk", "sha256:" + "c" * 64),
                                        ("App-0.2.0-fdroid.apk", "sha256:" + "d" * 64), ("SHA256SUMS", None)]],
    }

    def test_offers_what_was_published(self):
        told = ship.update_of(self.RELEASE, {"en": "Faster", "ar": ""}, 25)
        self.assertEqual({"arm64-v8a", "universal"}, set(told["files"]))
        self.assertEqual("b" * 64, told["files"]["arm64-v8a"]["sha256"])
        self.assertEqual((261228360, 25, {"en": "Faster"}), (told["code"], told["rollout"], told["notes"]))

    def test_offers_nothing_without_a_code_or_a_digest(self):
        for wrong in ({"body": "New"}, {"assets": [{**self.RELEASE["assets"][0], "digest": None}]}):
            with self.subTest(wrong=wrong), self.assertRaises(SystemExit):
                ship.update_of({**self.RELEASE, **wrong}, {}, 100)

    def test_offers_what_is_said_to_be_its_version(self):
        nightly = {**self.RELEASE, "tag_name": "nightly-20261228", "body": "", "assets": [
            {**self.RELEASE["assets"][0], "name": "App-Preview-0.3.0-nightly.20261228-android-arm64.apk"}]}
        told = ship.update_of(nightly, {}, 100, version="0.3.0-nightly.20261228", code=261228002)
        self.assertEqual(("0.3.0-nightly.20261228", 261228002, {"arm64"}), (told["version"], told["code"], set(told["files"])))

    def test_only_versions_are_announced(self):
        releases = [{"tag_name": "nightly-20261229", "draft": False}, {**self.RELEASE, "draft": False, "prerelease": False}]
        settings = {"name": "App", "release": {"updates_branch": "updates", "changelogs": "words"}}
        with mock.patch.object(ship, "config", lambda: settings), mock.patch.object(ship, "file_at", lambda *_: "Faster"), \
                mock.patch.object(ship, "api", lambda *_, **__: releases), mock.patch.object(ship, "summary"), \
                mock.patch.object(ship, "offer") as offer, mock.patch.dict("os.environ", {"GITHUB_REPOSITORY": "me/app"}):
            ship.command_announce(mock.Mock(tag="", rollout=20, paused=False))
        _, _, channels, told, _ = offer.call_args[0]
        self.assertEqual((["stable.json", "beta.json"], "0.2.0", 20), (channels, told["version"], told["rollout"]))

    def test_what_is_new_fits_a_store(self):
        text = ship.bullets([f"Change number {i} of many" for i in range(60)])
        self.assertLessEqual(len(text), 500)
        self.assertTrue(text.startswith("- Change number 0 of many\n- "))


class Publishing(unittest.TestCase):
    PLACE = "https://github.com/me/app/releases/download/v0.2.0"

    def test_the_file_people_want_comes_first(self):
        text = ship.page(self.PLACE, ["App-0.2.0-android-arm64.apk", "App-0.2.0-android-universal.apk"],
                         {"en": "• Faster\n• A map", "ar": "• أسرع"}, "## What's Changed\n* Faster (#2)", COMMIT, "261228360")
        self.assertTrue(text.startswith(f"### [Download for Android]({self.PLACE}/App-0.2.0-android-arm64.apk)\n"))
        order = [text.index(part) for part in ("App-0.2.0-android-universal.apk)", "- Faster\n- A map", '<div dir="rtl">', "- أسرع",
                                               "<details>", "Faster (#2)", "</details>", COMMIT, "<!-- version-code: 261228360 -->")]
        self.assertEqual(sorted(order), order)

    def test_leaves_out_what_there_is_not(self):
        text = ship.page(self.PLACE, ["App-0.2.0.apk"], {"en": "", "ar": ""}, None, COMMIT, 5)
        for part in ("What’s new", "rtl", "<details>", "Others"):
            self.assertNotIn(part, text)
        self.assertIn("/App-0.2.0.apk)", text)

    def test_what_developers_need_is_one_file(self):
        with tempfile.TemporaryDirectory() as folder:
            self.assertIsNone(ship.pack(folder, "App-0.2.0", folder))
            for name in ("App-mapping.txt.gz", "App-symbols.so.gz", "App.apk"):
                (Path(folder) / name).write_bytes(b"x")
            packed = ship.pack(folder, "App-0.2.0", folder)
            self.assertEqual("App-0.2.0-for-developers.zip", packed.name)
            with zipfile.ZipFile(packed) as archive:
                self.assertEqual(["App-mapping.txt.gz", "App-symbols.so.gz"], archive.namelist())


class Preparing(unittest.TestCase):
    def test_writes_the_version_and_the_words(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            (root / "version.properties").write_text("# why\nname=0.0.0\ncode=0\n")
            settings = {"name": "App", "release": {"first_version": "0.1.0", "version_file": "version.properties", "changelogs": "words"}}
            with mock.patch.object(ship, "ROOT", root), mock.patch.object(ship, "config", lambda: settings), \
                    mock.patch.object(ship, "tags_of", lambda _: []), mock.patch.object(ship, "summary") as said, \
                    mock.patch.object(ship, "output", lambda *_, **__: "Add a map (#41)\nFix a crash (#40)"), \
                    mock.patch.object(ship, "emit"), mock.patch.object(ship.time, "time", lambda: NOON), \
                    mock.patch.dict("os.environ", {"GITHUB_REPOSITORY": "me/app"}):
                ship.command_prepare(mock.Mock(version="beta", notes="", notes_ar="خريطة"))
                with self.assertRaises(SystemExit):
                    ship.command_prepare(mock.Mock(version="beta", notes="x" * 501, notes_ar=""))
            self.assertEqual("# why\nname=0.1.0-beta.1\ncode=261228360\n", (root / "version.properties").read_text())
            self.assertEqual("- Add a map\n- Fix a crash\n", (root / "words/en-US/changelogs/261228360.txt").read_text())
            self.assertEqual("خريطة\n", (root / "words/ar/changelogs/261228360.txt").read_text())
            self.assertIn("compare/main...release/v0.1.0-beta.1?quick_pull=1", said.call_args[0][0])


    def test_the_readme_leads_to_the_newest_but_never_from_a_stable_version_to_a_beta(self):
        link = "[Get it](https://github.com/me/app/releases/tag/v{})."
        for before, version, after in [("0.1.0-beta.1", "0.1.0-beta.2", "0.1.0-beta.2"), ("0.1.0-beta.2", "0.1.0", "0.1.0"),
                                       ("0.1.0", "0.1.1-beta.1", "0.1.0"), ("0.1.0", "0.2.0", "0.2.0")]:
            with self.subTest(before=before, version=version):
                self.assertEqual(link.format(after), ship.relink(link.format(before), "me/app", version))
        self.assertEqual(link.format("1.0.0"), ship.relink(link.format("1.0.0"), "you/app", "2.0.0"))


class Passing(unittest.TestCase):
    def test_ignores_what_cannot_change_a_build(self):
        with tempfile.TemporaryDirectory() as folder:
            def commit(name, text):
                (Path(folder) / name).write_text(text)
                subprocess.run(["git", "add", "-A"], cwd=folder, check=True)
                subprocess.run(["git", "-c", "user.name=t", "-c", "user.email=t@t", "-c", "commit.gpgsign=false",
                                "commit", "-qm", name], cwd=folder, check=True)
                return ship.fingerprint(folder, ["*.md"])

            subprocess.run(["git", "init", "-q"], cwd=folder, check=True)
            first = commit("main.kt", "1")
            self.assertEqual(first, commit("README.md", "words"))
            self.assertNotEqual(first, commit("main.kt", "2"))

    def test_a_fork_cannot_say_that_something_passed(self):
        with mock.patch.dict("os.environ", clear=True), mock.patch.object(ship.artifacts, "send") as send:
            self.assertIsNone(ship.artifacts.passed("check-x"))
            send.assert_not_called()

    def test_downloads_only_what_the_store_offers(self):
        link = f"{ship.artifacts.STORE}/v1/me/app/1/release/App.apk?key=k"
        notes = [("Download App.apk", link), ("Download App.apk", "https://example.com/App.apk"),
                 ("Download ../App.apk", link), (None, "A warning")]
        answers = [{"jobs": [{"id": 5}]}, [{"title": title, "message": message} for title, message in notes]]
        with mock.patch.object(ship, "api", side_effect=answers):
            self.assertEqual([("App.apk", link)], list(ship.links("me/app", 1)))


if __name__ == "__main__":
    unittest.main()
