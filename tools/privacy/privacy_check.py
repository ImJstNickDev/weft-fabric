#!/usr/bin/env python3
"""Stops private data from reaching this public repository.

The hooks in tools/hooks run it before every commit and every push; CI runs it with the generic rules only.
It looks at added lines, file names and commit authors. Words that are private to one person or server
(player names, addresses, the world seed) live in a file outside the repository:
$WEFT_FABRIC_HOME/denylist.txt, by default ~/.local/share/weft-fabric/denylist.txt.
A line that starts with "~" is a word that also occurs in normal code: it is only looked for in data files.
"""
import argparse
import fnmatch
import os
import pathlib
import re
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = (ROOT / "tools/upstream-base.txt").read_text().strip()

BLOCKED_FILES = [
    "*.jar", "*.zip", "*.tar", "*.gz", "*.zst", "*.7z", "*.class", "*.exe", "*.so", "*.dll",
    "*.mca", "*.mcc", "*.dat", "*.dat_old", "*.nbt", "*.sqlite*", "*.db", "*.h2",
    "*.log", "*.jfr", "*.hprof", "*.sparkprofile", "*.sparkheap", "*.pcap",
    "server.properties", "usercache.json", "whitelist.json", "ops.json", "banned-*.json", "session.lock",
    "*.tiny", "*.tsrg", "*.srg", "*.pem", "*.key", "*.pfx", "*.p12", ".env", ".env.*", "id_*", "denylist*",
    "net/minecraft/*", "*/net/minecraft/*", "com/mojang/*", "*/com/mojang/*",
]
ALLOWED_FILES = ["gradle/wrapper/gradle-wrapper.jar"]
DATA_FILES = (".json", ".json5", ".txt", ".csv", ".tsv", ".md", ".yml", ".yaml", ".toml", ".cfg", ".conf", ".properties", ".snbt", ".mcfunction")

OCTET = r"(?:25[0-5]|2[0-4]\d|1?\d?\d)"
RULES = [
    ("private key", re.compile(r"-----BEGIN [A-Z ]*PRIVATE KEY-----")),
    ("access token", re.compile(r"\b(?:gh[pousr]_\w{20,}|github_pat_\w{20,}|AKIA[0-9A-Z]{16}|xox[baprs]-[\w-]{10,}|sk-[\w-]{20,}|eyJ[\w-]{20,}\.[\w-]{10,})")),
    ("password", re.compile(r"(?i)\b(?:password|passwd|passphrase|secret|api[_-]?key)\b[\"']?\s*[:=]\s*[\"']?(?![\"'${<\[(]|ENV\b|null\b|None\b|true\b|false\b)[^\s\"',;]{6,}")),
    ("e-mail address", re.compile(r"\b[\w.+-]+@[\w-]+(?:\.[\w-]+)*\.[A-Za-z]{2,}\b")),
    ("home folder", re.compile(r"/(?:home|Users)/(?!runner\b|container\b|user\b|\$)[\w.-]+|/mnt/sd[a-z]\b")),
    ("IP address", re.compile(rf"(?<![\w.+-]){OCTET}(?:\.{OCTET}){{3}}(?![\w.+-])")),
    ("UUID", re.compile(r"\b[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\b")),
]


def git(*args, check=True):
    done = subprocess.run(["git", *args], cwd=ROOT, capture_output=True)
    if check and done.returncode:
        sys.exit(f"git {' '.join(args)}: {done.stderr.decode(errors='replace')}")
    return done.stdout.decode("utf-8", errors="replace")


def load_allowed():
    lines = (ROOT / "tools/privacy/allow.txt").read_text().splitlines()
    return [re.compile(line) for line in lines if line.strip() and not line.startswith("#")]


def load_words(required):
    home = pathlib.Path(os.environ.get("WEFT_FABRIC_HOME", pathlib.Path.home() / ".local/share/weft-fabric"))
    path = home / "denylist.txt"
    if not path.exists():
        if required:
            sys.exit(f"privacy check: {path} is missing. Create it (empty if you have nothing private to protect).")
        return None, None
    strong, weak = [], []
    for line in path.read_text().splitlines():
        if line.strip() and not line.startswith("#"):
            (weak if line.startswith("~") else strong).append(line.lstrip("~").strip())

    def compile_words(words, flags=0):
        if not words:
            return None
        ordered = sorted(map(re.escape, words), key=len, reverse=True)
        return re.compile(r"(?<![A-Za-z0-9_])(?:" + "|".join(ordered) + r")(?![A-Za-z0-9_])", flags)

    return compile_words(strong, re.IGNORECASE), compile_words(weak)


class Checker:
    def __init__(self, words_required):
        self.allowed = load_allowed()
        self.strong, self.weak = load_words(words_required)
        self.problems = []

    def report(self, where, what, found):
        shown = found if what in ("file type", "author") else found[:3] + "…"
        self.problems.append(f"  {where}: {what} ({shown})")

    def file_name(self, where, path):
        if path in ALLOWED_FILES:
            return
        name = path.rsplit("/", 1)[-1]
        for pattern in BLOCKED_FILES:
            if fnmatch.fnmatch(name if "/" not in pattern else path, pattern):
                self.report(f"{where}{path}", "file type", pattern)
                return
        self.text(f"{where}{path}", path, "names.txt")

    def text(self, where, line, path):
        for what, rule in RULES:
            for match in rule.finditer(line):
                if not any(a.search(match.group()) for a in self.allowed):
                    self.report(where, what, match.group())
        if self.strong and (match := self.strong.search(line)):
            self.report(where, "private word", match.group())
        if self.weak and path.endswith(DATA_FILES) and (match := self.weak.search(line)):
            self.report(where, "private word", match.group())

    def diff(self, prefix, patch):
        path, number = None, 0
        for line in patch.splitlines():
            if line.startswith("+++ "):
                path = line[6:] if line.startswith("+++ b/") else None
            elif line.startswith("@@"):
                number = int(re.search(r"\+(\d+)", line).group(1)) - 1
            elif line.startswith("Binary files") and " and b/" in line:
                target = line.split(" and b/", 1)[1].removesuffix(" differ")
                if target not in ALLOWED_FILES and not target.endswith((".png", ".webp")):
                    self.report(f"{prefix}{target}", "file type", "binary file")
            elif line.startswith("+") and path:
                number += 1
                self.text(f"{prefix}{path}:{number}", line[1:], path)


DIFF = ["--unified=0", "--no-color", "--no-ext-diff", "--no-renames"]


def check_range(checker, revisions):
    commits = git("rev-list", "--reverse", *revisions).split()
    for commit in commits:
        short = commit[:9]
        info = git("show", "-s", "--format=%ae%n%ce%n%B", commit).splitlines()
        for mail in info[:2]:
            if not mail.endswith("@users.noreply.github.com") and mail != "noreply@github.com":
                checker.report(f"commit {short}", "author", "e-mail is not a GitHub noreply address")
        for line in info[2:]:
            checker.text(f"commit {short} message", line, "message.txt")
        for path in git("diff-tree", "--no-commit-id", "--name-only", "--diff-filter=d", "-r", "-m", "--first-parent", commit).splitlines():
            checker.file_name(f"{short} ", path)
        checker.diff(f"{short} ", git("show", "--format=", "-m", "--first-parent", *DIFF, commit))
    return f"{len(commits)} commits"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group(required=True)
    mode.add_argument("--staged", action="store_true", help="what the next commit would contain")
    mode.add_argument("--push", action="store_true", help="commits about to be pushed, read from the pre-push hook input")
    mode.add_argument("--message", metavar="FILE", help="a commit message")
    mode.add_argument("--tree", action="store_true", help="everything that differs from upstream, for CI")
    args = parser.parse_args()
    checker = Checker(words_required=not args.tree)

    if args.staged:
        for path in git("diff", "--cached", "--name-only", "--diff-filter=d").splitlines():
            checker.file_name("", path)
        checker.diff("", git("diff", "--cached", *DIFF))
        checked = "staged changes"
    elif args.message:
        for number, line in enumerate(pathlib.Path(args.message).read_text().splitlines(), 1):
            if not line.startswith("#"):
                checker.text(f"message line {number}", line, "message.txt")
        checked = "commit message"
    elif args.push:
        checked = []
        for line in sys.stdin:
            _, local, _, _ = line.split()
            if set(local) != {"0"}:
                checked.append(check_range(checker, [local, "--not", BASE, "--remotes=origin", "--remotes=upstream"]))
        checked = ", ".join(checked) or "nothing to push"
    else:
        checked = check_range(checker, ["HEAD", "--not", BASE])

    if checker.problems:
        print("Privacy check: stopped. These would become public:", *checker.problems[:40], sep="\n", file=sys.stderr)
        if len(checker.problems) > 40:
            print(f"  … and {len(checker.problems) - 40} more", file=sys.stderr)
        sys.exit(1)
    print(f"privacy check: ok ({checked})")


if __name__ == "__main__":
    main()
