#!/usr/bin/env python3
"""What native code looks up by name is still in the optimised build.

A library in the APK finds the app's classes by their names (FindClass, GetMethodID), where R8 cannot see it: a class or a
method that only native code uses goes unless a rule keeps it, and the first call ends the app. This reads the names out of
the libraries and looks for them in the program code.

Usage: native_names.py <apk> [<the same app without R8>]
Fails when a class a library names is gone. With the second APK also when a class has lost a method or a field it had there
and the library that names the class says its name.
"""
import re
import struct
import sys
import zipfile

# the phone's own classes are not in the APK
PHONE = ("java/", "javax/", "android/", "dalvik/", "sun/", "libcore/", "com/android/", "org/json/", "org/xml/", "org/w3c/")
CLASS = re.compile(rb"^(?:[a-z][a-z0-9_]*/){2,}[A-Za-z_$][\w$]*$")
IN_SIGNATURE = re.compile(rb"L((?:[a-z][a-z0-9_]*/){2,}[A-Za-z_$][\w$]*);")


def uleb(data, at):
    value = shift = 0
    while True:
        byte = data[at]
        at += 1
        value |= (byte & 0x7F) << shift
        shift += 7
        if byte < 0x80:
            return value, at


def defined(dex):
    """{class: the names of the methods and fields it defines} of one dex file."""
    u32 = lambda at: struct.unpack_from("<I", dex, at)[0]
    strings, types, fields, methods = u32(0x3C), u32(0x44), u32(0x54), u32(0x5C)

    def string(i):
        at = u32(strings + 4 * i)
        _, at = uleb(dex, at)
        return dex[at:dex.index(b"\0", at)].decode("utf-8", "replace")

    kind = lambda i: string(u32(types + 4 * i))
    out = {}
    for n in range(u32(0x60)):
        at = u32(0x64) + 32 * n
        names, data = set(), u32(at + 24)
        if data:
            counts = []
            for _ in range(4):
                count, data = uleb(dex, data)
                counts.append(count)
            for part, count in enumerate(counts):
                table, member = (fields, 0) if part < 2 else (methods, 0)
                for _ in range(count):
                    step, data = uleb(dex, data)
                    member += step
                    _, data = uleb(dex, data)
                    if part >= 2:
                        _, data = uleb(dex, data)
                    names.add(string(u32(table + 8 * member + 4)))
        out[kind(u32(at))[1:-1]] = names
    return out


def program(apk):
    with zipfile.ZipFile(apk) as z:
        classes = {}
        for name in z.namelist():
            if re.fullmatch(r"classes\d*\.dex", name):
                classes.update(defined(z.read(name)))
        return classes


def said(apk):
    """{library: every string it holds}, one kind of phone is enough."""
    out = {}
    with zipfile.ZipFile(apk) as z:
        for name in z.namelist():
            m = re.fullmatch(r"lib/arm64-v8a/(.+\.so)", name)
            if m:
                out[m.group(1)] = set(re.findall(rb"[\x20-\x7e]{2,}", z.read(name)))
    return out


def main():
    classes = program(sys.argv[1])
    before = program(sys.argv[2]) if len(sys.argv) > 2 else {}
    packages = {c.rsplit("/", 1)[0] for c in (before or classes)}
    lost = 0
    for library, strings in sorted(said(sys.argv[1]).items()):
        named = {s for s in strings if CLASS.match(s)}
        for s in strings:
            named.update(IN_SIGNATURE.findall(s))
        named = sorted(n.decode() for n in named)
        ours = [n for n in named if not n.startswith(PHONE)]
        # a path or a word that only looks like a class is in no package of the app
        ours = [n for n in ours if n in classes or n in before or (not before and n.rsplit("/", 1)[0] in packages)]
        for n in ours:
            if n not in classes:
                print(f"GONE  {library}: {n}")
                lost += 1
                continue
            gone = sorted(m for m in before.get(n, set()) - classes[n] if m.encode() in strings and not m.startswith("<"))
            if gone:
                print(f"GONE  {library}: {n}: {', '.join(gone)}")
                lost += len(gone)
        if ours:
            print(f"{library}: {len(ours)} of the app's classes by name: {', '.join(n.rsplit('/', 1)[1] for n in ours[:12])}")
    print(f"{len(classes)} classes in the build" + (f", {len(before)} without R8" if before else ""))
    if lost:
        sys.exit(f"{lost} names that native code uses are gone: see android/app/proguard-rules.pro")


if __name__ == "__main__":
    main()
