#!/usr/bin/env python3
"""Checks that privacy_check.py really stops private data. Runs in a throwaway repository."""
import os
import pathlib
import shutil
import subprocess
import sys
import tempfile
import unittest

SOURCE = pathlib.Path(__file__).resolve().parents[2]
NOREPLY = "1+tester@users.noreply.github.com"


class PrivacyCheckTest(unittest.TestCase):
    def setUp(self):
        self.root = pathlib.Path(tempfile.mkdtemp(prefix="privacy-test-"))
        self.repo, self.home = self.root / "repo", self.root / "home"
        self.home.mkdir()
        (self.home / "denylist.txt").write_text("SecretPlayer\n~stone\n")
        for name in ("tools/privacy/privacy_check.py", "tools/privacy/allow.txt"):
            (self.repo / name).parent.mkdir(parents=True, exist_ok=True)
            shutil.copy(SOURCE / name, self.repo / name)
        self.git("init", "-q", "-b", "main")
        (self.repo / "start.txt").write_text("start\n")
        self.git("add", "start.txt")
        self.commit("start")
        (self.repo / "tools/upstream-base.txt").write_text(self.git("rev-parse", "HEAD"))

    def tearDown(self):
        shutil.rmtree(self.root)

    def git(self, *args):
        env = {**os.environ, "GIT_CONFIG_GLOBAL": "/dev/null"}
        return subprocess.run(["git", *args], cwd=self.repo, env=env, capture_output=True, text=True, check=True).stdout

    def commit(self, message, mail=NOREPLY):
        self.git("-c", "user.name=t", "-c", f"user.email={mail}", "commit", "-q", "-m", message)

    def check(self, *args, stdin=""):
        env = {**os.environ, "WEFT_FABRIC_HOME": str(self.home)}
        done = subprocess.run([sys.executable, "-I", "tools/privacy/privacy_check.py", *args], cwd=self.repo, env=env, input=stdin, capture_output=True, text=True)
        return done.returncode, done.stdout + done.stderr

    def staged(self, name, content):
        path = self.repo / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(content if isinstance(content, bytes) else content.encode())
        self.git("add", "-f", name)
        code, output = self.check("--staged")
        self.git("rm", "-q", "--cached", name)
        return code, output

    def test_stops_private_data(self):
        ip = ".".join(["192", "168", "7", "9"])
        cases = {
            "a.md": f"connect to {ip}\n",
            "b.md": "ask secretplayer about it\n",
            "c.json": '{"block": "stone"}\n',
            "d.md": "mail me: someone" + "@" + "gmail.com\n",
            "e.txt": "id 1b4e28ba-2fa1-11d2" + "-883f-0016d3cca427\n",
            "f.sh": "cd /home" + "/someone/world\n",
            "g.properties": "rcon.pass" + "word=hunter2hunter2\n",
            "h.txt": "-----BEGIN OPENSSH" + " PRIVATE KEY-----\n",
            "world/region/r.0.0.mca": "x\n",
            "server.properties": "x\n",
            "mod.jar": b"PK\x03\x04\x00\x00",
            "blob.bin": b"\x00\x01\x02\x00",
            "SecretPlayer.md": "x\n",
        }
        for name, content in cases.items():
            with self.subTest(name):
                code, output = self.staged(name, content)
                self.assertEqual(code, 1, output)
                self.assertNotIn("secretplayer", output.lower().replace(name.lower(), ""), "the report must not repeat the private word")

    def test_lets_normal_files_pass(self):
        code, output = self.staged("Ok.java", "// Stone is a stone, version 0.17.0+mixin.0.8.7, JDK 21, 127.0.0.1\nString password = null;\n")
        self.assertEqual(code, 0, output)

    def test_push_checks_every_commit_and_author(self):
        head = lambda: self.git("rev-parse", "HEAD").strip()
        push = lambda: self.check("--push", stdin=f"refs/heads/main {head()} refs/heads/main {'0' * 40}\n")
        (self.repo / "note.md").write_text("SecretPlayer\n")
        self.git("add", "note.md")
        self.commit("add")
        self.git("rm", "-q", "note.md")
        self.commit("remove again")
        self.assertEqual(push()[0], 1, "a private word in an older commit is still public")
        self.git("reset", "-q", "--hard", "HEAD~2")
        self.commit_empty("someone" + "@" + "corp.example.net")
        self.assertEqual(push()[0], 1, "a real e-mail address in the author field is public too")

    def commit_empty(self, mail):
        self.git("-c", "user.name=t", "-c", f"user.email={mail}", "commit", "-q", "--allow-empty", "-m", "x")

    def test_refuses_without_word_list(self):
        (self.home / "denylist.txt").unlink()
        self.assertEqual(self.check("--staged")[0], 1)


if __name__ == "__main__":
    unittest.main()
