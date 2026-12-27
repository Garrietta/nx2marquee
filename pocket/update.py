#!/usr/bin/env python3
"""Vendors one Pocket Native release into nx2marquee (pocket/README.md).

    python3 pocket/update.py --repo <a pocket-native clone> --tag v0.7.2 --apk <its release APK>

The clone must have the tag (git fetch --depth 1 origin tag <tag>). The APK is the same release's
(https://github.com/whovian64/pocket-native/releases): its compiled engine and assets are what the app ships
(pocket/stage.py takes them out of it), so the Java built here must be the same release's.

What it writes, under pocket/:
  src/        the release's Java, then patches/*.patch
  gen/        Release.java (the release's version) and the games its compatibility list names, as an asset
  LICENSE, CREDITS.md, OFL.txt      the release's own
  release.properties                the tag, the commit, the APK's URL and SHA-256
"""
import argparse
import glob
import hashlib
import io
import os
import re
import shutil
import subprocess
import sys
import tarfile
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
JAVA = "android/app/java"
FILES = [("LICENSE", "LICENSE"), ("CREDITS.md", "CREDITS.md"), ("assets/fonts/OFL.txt", "OFL.txt")]
URL = "https://github.com/whovian64/pocket-native/releases/download/{tag}/pocket-native.apk"


def git(repo, *args, binary=False):
    out = subprocess.run(["git", "-C", repo, *args], capture_output=True)
    if out.returncode != 0:
        sys.exit(f"git {' '.join(args)}: {out.stderr.decode(errors='replace').strip()}")
    return out.stdout if binary else out.stdout.decode()


def tree(repo, tag, path):
    """{path in the release: its bytes} of every file under path."""
    tar = tarfile.open(fileobj=io.BytesIO(git(repo, "archive", "--format=tar", tag, path, binary=True)))
    return {m.name: tar.extractfile(m).read() for m in tar.getmembers() if m.isfile()}


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(data if isinstance(data, bytes) else data.encode())


def plain(text):
    """A cell of the list without its markdown."""
    text = re.sub(r"\[([^\]]*)\]\([^)]*\)", r"\1", text)
    return re.sub(r"[*`]", "", text).replace("\t", " ").strip()


def games(repo, tag):
    """The compatibility list as rows: name, status, the title IDs of the release's profiles of that name, the testers' notes."""
    ids = {}
    for path, data in tree(repo, tag, "titles").items():
        if not path.endswith("/profile.toml"):
            continue
        name = re.search(r'^name = "(.*)"', data.decode(), re.M)
        if name:
            ids.setdefault(key(name.group(1)), []).append(path.split("/")[1].upper())
    rows, inside = [], False
    for line in git(repo, "show", f"{tag}:docs/compatibility.md").splitlines():
        if line.startswith("| Game | Status |"):
            inside = True
        elif inside and line.startswith("|---"):
            continue
        elif inside and line.startswith("|"):
            cells = [plain(c) for c in re.split(r"(?<!\\)\|", line.strip().strip("|"))]
            # a pair of versions is two games on a phone: "Pokemon X and Y"
            pair = re.fullmatch(r"(Pok\u00e9mon) (.+) and (.+)", cells[0])
            for name in [f"{pair[1]} {pair[2]}", f"{pair[1]} {pair[3]}"] if pair else [cells[0]]:
                rows.append((name, cells[1], ",".join(sorted(ids.pop(key(name), []))), cells[3] if len(cells) > 3 else ""))
        elif inside:
            inside = False
    if len(rows) < 100:
        sys.exit(f"the compatibility list reads as {len(rows)} games: its shape has changed")
    return rows, ids


def key(name):
    return re.sub(r"[^a-z0-9]+", "", name.lower().replace("\u00e9", "e"))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", required=True)
    ap.add_argument("--tag", required=True)
    ap.add_argument("--apk", required=True)
    ap.add_argument("--apk-url")
    a = ap.parse_args()

    commit = git(a.repo, "rev-list", "-n1", a.tag).strip()
    version = a.tag.lstrip("v")
    # the engine's own patches, which pocket/engine/build.sh applies: looked at first, before anything here is rewritten
    with tempfile.TemporaryDirectory() as tmp:
        tarfile.open(fileobj=io.BytesIO(git(a.repo, "archive", "--format=tar", a.tag, "engine", "frontend", "recompiler", "android/src", binary=True))).extractall(tmp, filter="data")
        for patch in sorted(glob.glob(os.path.join(HERE, "engine", "*.patch"))):
            done = subprocess.run(["git", "apply", patch], cwd=tmp, capture_output=True)
            if done.returncode != 0:
                sys.exit(f"engine/{os.path.basename(patch)} no longer applies to {a.tag}:\n{done.stderr.decode()}")
            print("the engine takes", os.path.basename(patch))
    for name in ("src", "gen"):
        shutil.rmtree(os.path.join(HERE, name), ignore_errors=True)
    for path, data in tree(a.repo, a.tag, JAVA).items():
        write(os.path.join(HERE, "src/main/java", os.path.relpath(path, JAVA)), data)
    for src, dest in FILES:
        write(os.path.join(HERE, dest), git(a.repo, "show", f"{a.tag}:{src}", binary=True))

    write(os.path.join(HERE, "gen/java/io/github/pocketnative/Release.java"), f"""\
package io.github.pocketnative;

/** Generated by pocket/update.py: the Pocket Native release Marquee carries. */
final class Release {{
    static final String VERSION = "{version}";

    private Release() {{}}
}}
""")
    rows, left = games(a.repo, a.tag)
    write(os.path.join(HERE, "gen/assets/pocket/games.tsv"),
          f"# {a.tag}: the games of docs/compatibility.md: name, status, title IDs known, notes\n"
          + "".join("\t".join(r) + "\n" for r in rows))
    print(f"{len(rows)} games in the list, {sum(1 for r in rows if r[2])} with a title ID; profiles of games it does not name: {', '.join(sorted(left)) or 'none'}")

    for patch in sorted(glob.glob(os.path.join(HERE, "patches", "*.patch"))):
        done = subprocess.run(["git", "apply", "--unsafe-paths", "--directory", os.path.join(HERE, "src/main/java"), patch], cwd="/", capture_output=True)
        if done.returncode != 0:
            sys.exit(f"{os.path.basename(patch)} no longer applies:\n{done.stderr.decode()}")
        print("applied", os.path.basename(patch))

    with open(a.apk, "rb") as f:
        sha = hashlib.sha256(f.read()).hexdigest()
    write(os.path.join(HERE, "release.properties"), f"""\
# The Pocket Native release nx2marquee embeds (pocket/update.py writes this; pocket/stage.py reads it)
tag={a.tag}
commit={commit}
version={version}
apk_url={a.apk_url or URL.format(tag=a.tag)}
apk_sha256={sha}
""")


if __name__ == "__main__":
    main()
