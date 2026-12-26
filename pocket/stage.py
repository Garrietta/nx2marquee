#!/usr/bin/env python3
"""Stages the Pocket Native engine for the APK (pocket/README.md): out of its release's APK, checked against the SHA-256 the
vendoring recorded, into packaging/android-apk/.cache/pocket, which android/pocket packs.

    python3 pocket/stage.py [--apk <the release's APK, already here>] [--engine <libpocketnative.so, as pocket/engine/build.sh makes it>]

With --engine the engine is that one, compiled from the same release's source with nx2marquee's changes to it, and only the rest comes out
of the APK. Without, it is the release's own, which has the small screen always there.

Two things in the compiled engine are changed on the way, each in place and at its own length:
  - its logo, which is not under its licence and which a fork must leave out, is Marquee's gamepad (mark.alpha) instead;
  - the name it loads libadrenotools by: Marquee carries another build of that library under the plain name.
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
OUT = os.path.join(HERE, "..", "packaging", "android-apk", ".cache", "pocket")
ENGINE = "lib/arm64-v8a/libpocketnative.so"
# where the logo is in the release's own files: its size, 110 x 112, then a byte a pixel
LOGO_SHA256 = "948a30a8173329c6f546baa157379b61e3a44b7feeefd8d3eb5f21045118c6bc"
OLD, NEW = b"libadrenotools.so", b"libpocketadren.so"
# a setting that each of nx2marquee's changes adds (pocket/engine)
OURS = (b"small_shows", b"one_screen")
ASSETS = ("assets/titles/", "assets/drivers/", "assets/adrenotools/")
NOTICES = ("assets/THIRD_PARTY_LICENSES.txt",)


def properties():
    with open(os.path.join(HERE, "release.properties")) as f:
        return dict(line.strip().split("=", 1) for line in f if "=" in line and not line.startswith("#"))


def replaced(data, old, new, what):
    if len(old) != len(new) or data.count(old) != 1:
        sys.exit(f"{what}: {data.count(old)} times in the engine, expected once at the same length - the release has changed")
    return data.replace(old, new)


def without_logo(engine):
    """The engine with Marquee's mark where its logo was, found by the logo's digest: the picture itself is not kept here."""
    with open(os.path.join(HERE, "mark.alpha"), "rb") as f:
        mark = f.read()
    at = engine.find(mark[:4])
    while at >= 0:
        there = engine[at:at + len(mark)]
        if hashlib.sha256(there).hexdigest() == LOGO_SHA256:
            return replaced(engine, there, mark, "the logo")
        at = engine.find(mark[:4], at + 1)
    sys.exit("the engine's logo is not where it was: the release has changed it, and it may not be shipped")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--apk")
    ap.add_argument("--engine")
    a = ap.parse_args()
    release = properties()
    with tempfile.TemporaryDirectory() as tmp:
        apk = a.apk
        if not apk:
            apk = os.path.join(tmp, "pocket-native.apk")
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
            engine = z.read(ENGINE)
            if a.engine:
                with open(a.engine, "rb") as f:
                    engine = f.read()
                for each in OURS:
                    if each not in engine:
                        sys.exit(f"{a.engine} is not the engine with nx2marquee's changes: it does not know {each.decode()}")
            engine = replaced(without_logo(engine), OLD, NEW, "libadrenotools' name")
            put("jniLibs/arm64-v8a/libpocketnative.so", engine)
            put("jniLibs/arm64-v8a/" + NEW.decode(), z.read("lib/arm64-v8a/" + OLD.decode()))
            count = 0
            for name in z.namelist():
                if name.startswith(ASSETS) and not name.endswith("/"):
                    put(name, z.read(name))
                    count += 1
            for name in NOTICES:
                put("assets/pocket/" + os.path.basename(name), z.read(name))
            for name in ("LICENSE", "CREDITS.md", "OFL.txt"):
                with open(os.path.join(HERE, name), "rb") as f:
                    put("assets/pocket/" + name, f.read())
    print(f"Pocket Native {release['tag']}: the engine{', our own build of it,' if a.engine else ''} and {count} assets staged")


if __name__ == "__main__":
    main()
