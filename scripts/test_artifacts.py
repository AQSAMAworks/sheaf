# SPDX-License-Identifier: GPL-3.0-or-later
"""What artifacts.py does with files, against a store made up here. The same file in every AQSAMAworks repository."""
import contextlib
import hashlib
import io
import json
import os
import sys
import tempfile
import unittest
import urllib.parse
import zipfile
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parent))
import artifacts  # noqa: E402

RUN = {"ACTIONS_ID_TOKEN_REQUEST_URL": "https://token/?a=b", "ACTIONS_ID_TOKEN_REQUEST_TOKEN": "t",
       "GITHUB_REPOSITORY": "me/app", "GITHUB_RUN_ID": "12"}


class Store(unittest.TestCase):
    def setUp(self):
        self.kept, self.parts = {}, []
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.addCleanup(os.chdir, os.getcwd())
        os.chdir(folder.name)
        for patch in (mock.patch.dict("os.environ", RUN, clear=True), mock.patch.object(artifacts, "send", self.send)):
            patch.start()
            self.addCleanup(patch.stop)

    def send(self, request, sink=None):
        address = urllib.parse.urlsplit(request.full_url)
        if address.netloc == "token":
            return b'{"value": "signed"}'
        self.assertEqual("Bearer signed", request.get_header("Authorization"))
        run, name, *file = address.path.removeprefix("/v1/me/app/").split("/")
        if request.method == "DELETE":
            self.kept.pop((run, name), None)
            return b"{}"
        if request.method == "PUT":
            query = dict(urllib.parse.parse_qsl(address.query))
            self.parts.append(int(query["size"]))
            content = self.kept.setdefault((run, name), {})
            content[file[0]] = (b"" if query["part"] == "0" else content[file[0]]) + request.data
            return json.dumps({"url": f"https://store/{file[0]}"}).encode()
        if (run, name) not in self.kept:
            raise artifacts.Missing(name)
        content = self.kept[run, name]
        if file:
            return sink.write(content[file[0]])
        return json.dumps({"files": [{"name": key, "size": len(value), "sha256": hashlib.sha256(value).hexdigest()}
                                     for key, value in content.items()]}).encode()

    def run_tool(self, *arguments):
        said = io.StringIO()
        with mock.patch.object(sys, "argv", ["artifacts.py", *arguments]), contextlib.redirect_stdout(said):
            artifacts.main()
        return said.getvalue()

    def test_a_folder_comes_back_as_it_was_and_large_files_go_in_parts(self):
        Path("out").mkdir()
        Path("out/app.apk").write_bytes(b"0123456789")
        Path("out/empty").touch()
        with mock.patch.object(artifacts, "PART", 4):
            self.assertIn("::notice title=Download app.apk::https://store/app.apk", self.run_tool("put", "build", "out"))
        self.assertEqual([4, 4, 2, 0], self.parts)
        self.run_tool("get", "build", "--to", "back")
        self.assertEqual(b"0123456789", Path("back/app.apk").read_bytes())
        self.assertEqual(b"", Path("back/empty").read_bytes())

    def test_reports_keep_their_folders_in_a_zip(self):
        for name in ("a/build/reports/index.html", "b/build/reports/index.html"):
            Path(name).parent.mkdir(parents=True)
            Path(name).write_text(name)
        with self.assertRaises(SystemExit):
            self.run_tool("put", "reports", "**/build/reports/")
        self.run_tool("put", "reports", "**/build/reports/", "--zip", "reports.zip", "--quiet")
        with zipfile.ZipFile(io.BytesIO(self.kept["12", "reports"]["reports.zip"])) as archive:
            self.assertEqual(["a/build/reports/index.html", "b/build/reports/index.html"], sorted(archive.namelist()))

    def test_says_when_there_is_nothing(self):
        for arguments in (("put", "x", "none/*.apk"), ("get", "x", "--to", "back")):
            with self.assertRaises(SystemExit):
                self.run_tool(*arguments)
        self.run_tool("put", "x", "none/*.apk", "--optional")

    def test_refuses_what_did_not_arrive_whole(self):
        Path("app.apk").write_bytes(b"right")
        self.run_tool("put", "build", "app.apk")
        with mock.patch.object(artifacts, "files", lambda *_: [{"name": "app.apk", "size": 5, "sha256": "0" * 64}]), \
                self.assertRaises(SystemExit):
            self.run_tool("get", "build", "--to", "back")

    def test_later_runs_find_what_passed(self):
        self.assertIsNone(artifacts.passed("check-1"))
        self.run_tool("pass", "check-1")
        self.assertEqual("12", artifacts.passed("check-1"))
        self.run_tool("pass", "check-1", "12/release-App")
        self.assertEqual("12/release-App", artifacts.passed("check-1"))

    def test_a_fork_keeps_nothing_and_carries_on(self):
        Path("app.apk").write_bytes(b"x")
        with mock.patch.dict("os.environ", {"ACTIONS_ID_TOKEN_REQUEST_URL": ""}):
            self.run_tool("put", "build", "app.apk")
            self.run_tool("pass", "check-1")
        self.assertEqual({}, self.kept)


if __name__ == "__main__":
    unittest.main()
