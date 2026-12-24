#!/usr/bin/env python3
"""Stages the Fulldex program for the APK (fulldex/README.md): out of its release's APK, checked against the SHA-256 the vendoring
recorded, into packaging/android-apk/.cache/fulldex, which android/fulldex packs.

    python3 fulldex/stage.py [--apk <the release's APK, already here>]

The release's 3DS kit is left out - its libraries, its compiler and its titles: it has no source to build them from, and Marquee has
an engine for those games (pocket/README.md). The program looks for the kit by name and does without it.
"""
import argparse
import hashlib
import os
import shutil
import subprocess
import sys
import tempfile
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "packaging", "android-apk", ".cache", "fulldex")
# the program under a name that says whose it is (GameActivity.getLibraries); SDL2 keeps its own, by which the program asks for it
LIBRARIES = {"lib/arm64-v8a/libmain.so": "libfulldex.so", "lib/arm64-v8a/libSDL2.so": "libSDL2.so"}
NOTICES = ("assets/LICENSE-Noto.txt", "assets/FONT-LICENSES.txt")


def properties():
    with open(os.path.join(HERE, "release.properties")) as f:
        return dict(line.strip().split("=", 1) for line in f if "=" in line and not line.startswith("#"))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--apk")
    a = ap.parse_args()
    release = properties()
    with tempfile.TemporaryDirectory() as tmp:
        apk = a.apk
        if not apk:
            apk = os.path.join(tmp, "fulldex.apk")
            subprocess.run(["curl", "-fsSL", "--retry", "3", "-o", apk, release["apk_url"]], check=True)
        with open(apk, "rb") as f:
            sha = hashlib.sha256(f.read()).hexdigest()
        if sha != release["apk_sha256"]:
            sys.exit(f"the APK is not the release's: {sha}, expected {release['apk_sha256']}")
        shutil.rmtree(OUT, ignore_errors=True)
        with zipfile.ZipFile(apk) as z:
            def put(path, data):
                path = os.path.join(OUT, path)
                os.makedirs(os.path.dirname(path), exist_ok=True)
                with open(path, "wb") as f:
                    f.write(data)
            for name, to in LIBRARIES.items():
                data = z.read(name)
                if data[:4] != b"\x7fELF":
                    sys.exit(f"{name} is not a library")
                put("jniLibs/arm64-v8a/" + to, data)
            tables = [n for n in z.namelist() if n.startswith("assets/funcs/") and n.endswith(".txt")]
            for name in tables:
                put(name, z.read(name))
            for name in NOTICES:
                put("assets/fulldex/" + os.path.basename(name), z.read(name))
            for name in ("LICENSE", "NOTICE", "LICENSE-mGBA.txt", "LICENSE-SDL2.txt"):
                with open(os.path.join(HERE, name), "rb") as f:
                    put("assets/fulldex/" + name, f.read())
    if len(tables) < 40:
        sys.exit(f"{len(tables)} tables of functions in the APK: its shape has changed")
    print(f"Fulldex {release['tag']}: the program, SDL2 and {len(tables)} tables staged")


if __name__ == "__main__":
    main()
