#!/usr/bin/env python3
"""Stages the Switch 2 engine, Swap2-Native, for the APK (swap2/README.md): out of its release's APK, checked against the SHA-256
the vendoring recorded, into packaging/android-apk/.cache/swap2, which android/swap2 packs.

    python3 swap2/stage.py [--apk <the release's APK, already here>]

Its libraries have the names of the Switch engine's (peanuts/README.md), with which it shares its origin: each gets a name of its own
of the same length, in the file's name and wherever one library asks for another, and the Java package's name is changed in them in
the same way (update.py). Nothing else in them is touched. Python itself is the same file in both and is shipped once.

Left out: Qualcomm's runtime for the phone's NPU and what is there for it only (the helper, the weights). Its licence lets only the
app it was given to pass it on.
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
CACHE = os.path.join(HERE, "..", "packaging", "android-apk", ".cache")
OUT = os.path.join(CACHE, "swap2")
LIB = "lib/arm64-v8a/"
NAMES = {
    b"libnxhost.so": b"libs2host.so",
    b"libnxlaunch.so": b"libs2launch.so",
    b"libnxpack.so": b"libs2pack.so",
    b"libdmsh_xlate.so": b"libs2sh_xlate.so",
    b"libSPIRV-Tools-shared.so": b"libSPIRV-Tools-swap2n.so",
    b"libnxadreno.so": b"libs2adreno.so",
    b"libhook_impl.so": b"libs2ok_impl.so",
    b"libmain_hook.so": b"libs2in_hook.so",
    b"libfile_redirect_hook.so": b"libs2le_redirect_hook.so",
    b"libbinder_compat_hook.so": b"libs2nder_compat_hook.so",
}
PACKAGE = (b"dev/nxnative/", b"dev/swap2nat/")
# who asks for whom: a release where this is not so any more needs looking at
ASKS = {b"libnxhost.so": (b"libnxadreno.so",), b"libnxlaunch.so": (b"libnxhost.so", b"dev/nxnative/android/TextInput"), b"libnxadreno.so": (b"libhook_impl.so", b"libmain_hook.so")}
PYTHON = "libpython3.14.so"
LEFT_OUT = ("assets/qnn/", "assets/s2nsr/")


def properties():
    with open(os.path.join(HERE, "release.properties")) as f:
        return dict(line.strip().split("=", 1) for line in f if "=" in line and not line.startswith("#"))


def renamed(data):
    for old, new in (*NAMES.items(), PACKAGE):
        if len(old) != len(new):
            sys.exit(f"{old} and {new} are not as long")
        data = data.replace(old, new)
    return data


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--apk")
    a = ap.parse_args()
    release = properties()
    with tempfile.TemporaryDirectory() as tmp:
        apk = a.apk
        if not apk:
            apk = os.path.join(tmp, "swap2.apk")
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
            for old, new in NAMES.items():
                data = z.read(LIB + old.decode())
                missing = [name.decode() for name in ASKS.get(old, ()) if name not in data]
                if missing:
                    sys.exit(f"{old.decode()} does not name {', '.join(missing)} any more: how the libraries find each other has changed")
                put("jniLibs/arm64-v8a/" + new.decode(), renamed(data))
            python = z.read(LIB + PYTHON)
            other = os.path.join(CACHE, "peanuts/jniLibs/arm64-v8a", PYTHON)
            if not os.path.exists(other):
                put("jniLibs/arm64-v8a/" + PYTHON, python)
            else:
                with open(other, "rb") as f:
                    if f.read() != python:
                        sys.exit(f"{PYTHON} is not the Switch engine's any more: the two need names of their own")
            known = set(NAMES) | {PYTHON.encode(), b"libs2nsr.so"}
            new = [n for n in z.namelist() if n.startswith(LIB) and n[len(LIB):].encode() not in known]
            if new:
                sys.exit(f"the release has libraries this script does not know: {', '.join(new)}")
            count = 0
            for name in z.namelist():
                if name.startswith("assets/") and not name.endswith("/") and not name.startswith(LEFT_OUT):
                    put("assets/swap2/" + name[len("assets/"):], z.read(name))
                    count += 1
            for name in ("LICENSE", "NOTICE.md", "NOTICE-android.md"):
                with open(os.path.join(HERE, name), "rb") as f:
                    put("assets/swap2/" + name, f.read())
    print(f"Swap2-Native {release['tag']}: {len(NAMES)} libraries and {count} assets staged")


if __name__ == "__main__":
    main()
