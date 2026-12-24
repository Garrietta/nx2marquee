#!/usr/bin/env python3
"""Vendors one Fulldex release into nx2marquee (fulldex/README.md).

    python3 fulldex/update.py --repo <a fulldex clone> --tag v1.9.3 --apk <its release APK> --sdl <SDL2's release source, .tar.gz>

The clone must have the tag (git fetch --depth 1 origin tag <tag>). The APK is the same release's
(https://github.com/mamesj/fulldex/releases): its compiled program and its tables are what the app ships (fulldex/stage.py takes
them out of it), so the Java built here must be the same release's. SDL2's source is the release tools/android/build_all.sh builds
the APK's libSDL2.so from: its Java and that library check each other's version.

What it writes, under fulldex/:
  src/        the release's Java, then patches/*.patch, and SDL2's
  gen/        Release.java (the release's version) and the games it plays, as an asset
  LICENSE, NOTICE, LICENSE-mGBA.txt, LICENSE-SDL2.txt       the release's own, mGBA's and SDL2's
  release.properties                the tag, the commit, the APK's URL and SHA-256
"""
import argparse
import glob
import hashlib
import io
import json
import os
import re
import shutil
import subprocess
import sys
import tarfile
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
JAVA = "tools/android/allgames/java"
# what Marquee does itself, or has no use for: updates, starting again on the list of games, the music apps' song names
LEFT_OUT = ("Updates.java", "Restart.java", "NowPlayingListener.java")
SDL_JAVA = "/android-project/app/src/main/java/"
URL = "https://github.com/mamesj/fulldex/releases/download/{tag}/pokemon-ds-wide-android.apk"


def git(repo, *args, binary=False):
    out = subprocess.run(["git", "-C", repo, *args], capture_output=True)
    if out.returncode != 0:
        sys.exit(f"git {' '.join(args)}: {out.stderr.decode(errors='replace').strip()}")
    return out.stdout if binary else out.stdout.decode()


def write(path, data):
    path = os.path.join(HERE, path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(data if isinstance(data, bytes) else data.encode())


def games(repo, tag, tables):
    """The games the release plays, as rows: system, game code, name, the save it keeps, how it is said to run ("" for well)."""
    launcher = git(repo, "show", f"{tag}:frontend/launcher.h")
    known = launcher[launcher.index("std::vector<KnownGame> list = {"):launcher.index("RegionalProfiles::profiles) list.push_back")]
    rows = re.findall(r'\{ "([A-Z0-9]{4})", "([^"]+)", "([^"]+)" \}', known)
    rows += [(p["code"], p["name"], p["save"]) for p in json.loads(git(repo, "show", f"{tag}:tools/regions/profiles.json"))["profiles"]]
    out = []
    for code, name, save in rows:
        # SoulSilver and HeartGold are in the program itself; the others need their table of functions (Playable in pc_launcher.cpp)
        if code[:3] not in ("IPG", "IPK") and code not in tables:
            continue
        note = re.search(r" \((.*)\)$", name)
        words = [w.strip() for w in note[1].split(",")] if note else []
        out.append(("nds", code, "Pok\u00e9mon " + re.sub(r"^Pokemon | \(.*\)$", "", name), save,
                    "".join(w.lower() for w in words if w in ("Beta", "Experimental"))))
    if len(out) < 40 or len({r[1] for r in out}) != len(out):
        sys.exit(f"the list of DS games reads as {len(out)} rows: its shape has changed")
    # a GBA game goes by the first three letters of its code, whatever its language; a hack keeps its game's
    codes = git(repo, "show", f"{tag}:frontend/gba_games.h")
    for key, code, name in (("ruby", "AXV", "Ruby"), ("sapphire", "AXP", "Sapphire"), ("emerald", "BPE", "Emerald"),
                            ("firered", "BPR", "FireRed"), ("leafgreen", "BPG", "LeafGreen")):
        if f'if (key == "{key}") return "{code}E";' not in codes:
            sys.exit(f"the GBA games' codes have changed ({key})")
        # (the English game's save; the program names another language's or a hack's itself)
        out.append(("gba", code, "Pok\u00e9mon " + name, key + ".sav", ""))
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", required=True)
    ap.add_argument("--tag", required=True)
    ap.add_argument("--apk", required=True)
    ap.add_argument("--apk-url")
    ap.add_argument("--sdl", required=True)
    a = ap.parse_args()

    commit = git(a.repo, "rev-list", "-n1", a.tag).strip()
    version = a.tag.lstrip("v")
    for name in ("src", "gen"):
        shutil.rmtree(os.path.join(HERE, name), ignore_errors=True)
    tar = tarfile.open(fileobj=io.BytesIO(git(a.repo, "archive", "--format=tar", a.tag, JAVA, binary=True)))
    for m in tar.getmembers():
        if m.isfile() and os.path.basename(m.name) not in LEFT_OUT:
            write(os.path.join("src/main/java", os.path.relpath(m.name, JAVA)), tar.extractfile(m).read())
    for name in ("LICENSE", "NOTICE"):
        write(name, git(a.repo, "show", f"{a.tag}:{name}", binary=True))

    # SDL2: the source the release's own build takes, by the same checksum
    build = git(a.repo, "show", f"{a.tag}:tools/android/build_all.sh")
    sdl_name, sdl_sha = (re.search(rf"^{k}=(\S+)$", build, re.M)[1] for k in ("SDL_NAME", "SDL_SHA256"))
    with open(a.sdl, "rb") as f:
        if hashlib.sha256(f.read()).hexdigest() != sdl_sha:
            sys.exit(f"{a.sdl} is not the {sdl_name} the release is built with")
    with tarfile.open(a.sdl) as sdl:
        for m in sdl.getmembers():
            if m.isfile() and m.name.startswith(sdl_name + SDL_JAVA):
                write(os.path.join("src/main/java", m.name[len(sdl_name + SDL_JAVA):]), sdl.extractfile(m).read())
        write("LICENSE-SDL2.txt", sdl.extractfile(sdl_name + "/LICENSE.txt").read())

    with zipfile.ZipFile(a.apk) as z:
        tables = {n[len("assets/funcs/"):-len(".txt")] for n in z.namelist() if n.startswith("assets/funcs/")}
        write("LICENSE-mGBA.txt", z.read("assets/LICENSE-mGBA.txt"))
    write("gen/java/io/github/mamesj/pokemonds/Release.java", f"""\
package io.github.mamesj.pokemonds;

/** Generated by fulldex/update.py: the Fulldex release Marquee carries. */
final class Release {{
    static final String VERSION = "{version}";

    private Release() {{}}
}}
""")
    rows = games(a.repo, a.tag, tables)
    write("gen/assets/fulldex/games.tsv",
          f"# {a.tag}: the games it plays: system, game code (its first letters for a GBA game), name, save, how it runs\n"
          + "".join("\t".join(r) + "\n" for r in rows))
    print(f"{len(rows)} games")

    for patch in sorted(glob.glob(os.path.join(HERE, "patches", "*.patch"))):
        done = subprocess.run(["git", "apply", "--unsafe-paths", "--directory", os.path.join(HERE, "src/main/java"), patch], cwd="/", capture_output=True)
        if done.returncode != 0:
            sys.exit(f"{os.path.basename(patch)} no longer applies:\n{done.stderr.decode()}")
        print("applied", os.path.basename(patch))

    with open(a.apk, "rb") as f:
        sha = hashlib.sha256(f.read()).hexdigest()
    write("release.properties", f"""\
# The Fulldex release nx2marquee embeds (fulldex/update.py writes this; fulldex/stage.py reads it)
tag={a.tag}
commit={commit}
version={version}
sdl={sdl_name}
apk_url={a.apk_url or URL.format(tag=a.tag)}
apk_sha256={sha}
""")


if __name__ == "__main__":
    main()
