#!/usr/bin/env python3
"""Vendors one Swap2-Native release into nx2marquee (swap2/README.md).

    python3 swap2/update.py --repo <a Swap2-Native clone> --tag v0.2.7-beta --apk <its release APK>

The clone must have the tag (git fetch --depth 1 origin tag <tag>). The APK is the same release's
(https://github.com/mamcjr/Swap2-Native/releases): its compiled engine and its assets are what the app ships (swap2/stage.py takes
them out of it), so the Java built here must be the same release's; every constant the two share (BuildConfig) is read from that
APK's dex. Needs androguard (pip install androguard).

Swap2-Native and Peanuts Native, the Switch engine Marquee has (peanuts/README.md), come from the same project and share the names of
their classes, resources, files and processes. So the release's sources are taken in under names of their own, all by this script:
  - the Java package dev.nxnative.android is dev.swap2nat.android, as long as the old name, which stage.py puts into the engine too
  - every resource has "swap2_" before its name, every asset lies in assets/swap2/
  - its files are in folders of their own (Swap2Embed), its processes, settings, channels and libraries have names of their own

What it writes, under swap2/:
  src/        the release's Java and resources under those names, then patches/*.patch
  gen/        BuildConfig.java (the release's values; APPLICATION_ID is Marquee's), the app's name, and assets/swap2/games.tsv: the
              games it knows and how far each one got, from the release's README
  AndroidManifest.xml   the release's manifest for a library: no application attributes, no launcher entry, nothing for other apps
  LICENSE, NOTICE.md, NOTICE-android.md     the release's own
  release.properties    the tag, the commit, the APK's URL and SHA-256
"""
import argparse
import hashlib
import io
import os
import re
import shutil
import subprocess
import sys
import tarfile
import xml.etree.ElementTree as ET
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
MARQUEE_APP_ID = "com.nx.arm.marquee"
APP = "android/app/src"
ANDROID = "http://schemas.android.com/apk/res/android"
A = "{%s}" % ANDROID
URL = "https://github.com/mamcjr/Swap2-Native/releases/download/{tag}/swap2-native-{version}.apk"
PACKAGE, OURS = "dev.nxnative", "dev.swap2nat"
PREFIX = "swap2_"
# the app speaks these; the engine's pages follow it
LANGUAGES = ("values", "values-night", "values-b+zh+Hans", "values-b+zh+Hant")
PROCESSES = {":game": ":swap2game", ":pack": ":swap2pack", ":selftest": ":swap2test", ":warm": ":swap2warm", ":readiness": ":swap2ready"}
# Qualcomm's own runtime, which only an app that is given it may pass on: its helper has nothing to do here
WITHOUT = (".S2nsrService",)
# the touch controls drawn after a game's own look, 14 MB of them: every game has the standard ones here (patches/0001)
PICTURES_LEFT_OUT = re.compile(r"s2_(?!standard_)\w+_controls(_v\d+)?\.png")
TYPES = "string|plurals|array|color|drawable|style|raw|mipmap|xml|dimen|bool|integer|anim|font|layout|menu"


def git(repo, *args, binary=False):
    out = subprocess.run(["git", "-C", repo, *args], capture_output=True)
    if out.returncode != 0:
        sys.exit(f"git {' '.join(args)}: {out.stderr.decode(errors='replace').strip()}")
    return out.stdout if binary else out.stdout.decode()


def tree(repo, tag, path):
    """{path under path: its bytes} of every file there."""
    tar = tarfile.open(fileobj=io.BytesIO(git(repo, "archive", "--format=tar", tag, path, binary=True)))
    return {os.path.relpath(m.name, path): tar.extractfile(m).read() for m in tar.getmembers() if m.isfile()}


def write(path, data):
    path = os.path.join(HERE, path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(data if isinstance(data, bytes) else data.encode())


class Changes:
    """Replaces by pattern and keeps count, so that a release that no longer has what is changed is noticed."""

    def __init__(self):
        self.done = {}

    def __call__(self, what, pattern, to, text):
        text, n = re.subn(pattern, to, text)
        self.done[what] = self.done.get(what, 0) + n
        return text

    def check(self):
        for what, n in self.done.items():
            print(f"  {what}: {n}")
        missing = [w for w, n in self.done.items() if n == 0]
        if missing:
            sys.exit("the release has none of these any more: " + ", ".join(missing))


def java(name, text, change):
    """One class under Marquee's names. Its own folders are asked of Swap2Embed, by the class itself where it asks as a context."""
    text = change("package", re.escape(PACKAGE), OURS, text)
    # (its own R, by itself or by its whole name; android.R is the phone's)
    text = change("resources", rf"(?<![\w.])((?:{re.escape(OURS)}\.android\.)?R)\.({TYPES})\.(\w+)", rf"\1.\2.{PREFIX}\3", text)
    text = change("resources by name", r'getIdentifier\((?="|res\b)', f'getIdentifier("{PREFIX}" + ', text)
    text = change("assets", r"((?:getAssets\(\)|\bam)\.(?:open|list)\()", r'\1"swap2/" + ', text)
    for call, ours in (("getExternalFilesDir(null)", "external"), ("getFilesDir()", "files"), ("getCacheDir()", "cache"), ("getNoBackupFilesDir()", "scratch")):
        text = change(call, r"\b(\w+(?:\.this)?)\." + re.escape(call), rf"Swap2Embed.{ours}(\1)", text)
        text = change(call, r"(?<![\w.])" + re.escape(call), f"Swap2Embed.{ours}({name}.this)", text)
    text = change("settings", r"getSharedPreferences\(", f'getSharedPreferences("{PREFIX}" + ', text)
    for old, new in PROCESSES.items():
        if old in (":game", ":pack"):   # the others are only named in comments
            text = change(f"process {old}", f'"{old}"', f'"{new}"', text)
    text = change("libraries", r'loadLibrary\("nx(host|launch|pack)"\)', r'loadLibrary("s2\1")', text)
    text = change("the translator", r'"libdmsh_xlate\.so"', '"libs2sh_xlate.so"', text)
    text = change("SPIRV-Tools", r'"libSPIRV-Tools-shared\.so"', '"libSPIRV-Tools-swap2n.so"', text)
    text = change("the data folder", r"\b(\w+)\.getDataDir\(\)", r"Swap2Embed.data(\1)", text)
    text = change("the logs' provider", r'BuildConfig\.APPLICATION_ID \+ "\.logs"', 'BuildConfig.APPLICATION_ID + ".swap2.logs"', text)
    text = change("channels", r'CHANNEL = "', f'CHANNEL = "{PREFIX}', text)
    text = change("the preparation's notification", r"int NOTE = 1;", "int NOTE = 0x52;", text)
    return text


def resource(path, data, change):
    """One resource file as (its new path, its bytes); None for one that is left out."""
    folder, file = path.split("/")
    if PICTURES_LEFT_OUT.fullmatch(file):
        return None
    if folder.startswith("values"):
        if folder not in LANGUAGES:
            return None
        text = data.decode()
        text = change("names in values", r'<(string|plurals|string-array|array|color|drawable|dimen|bool|integer|style)(\s[^>]*?)?\bname="(?!android:)', rf'<\1\2name="{PREFIX}', text)
        return f"{folder}/{PREFIX}{file}", references(text, change).encode()
    if file.endswith(".xml"):
        data = references(data.decode(), change).encode()
    return f"{folder}/{PREFIX}{file}", data


def references(text, change):
    return change("references", rf"@({TYPES})/", rf"@\1/{PREFIX}", text)


def manifest(repo, tag, change):
    ET.register_namespace("android", ANDROID)
    main = ET.fromstring(git(repo, "show", f"{tag}:{APP}/main/AndroidManifest.xml"))
    over = ET.fromstring(git(repo, "show", f"{tag}:{APP}/ondevice/AndroidManifest.xml"))
    app = main.find("application")
    app.attrib.clear()
    have = {p.get(A + "name") for p in main.findall("uses-permission")}
    for p in over.findall("uses-permission"):
        if p.get(A + "name") not in have:
            main.insert(0, p)
    for child in over.find("application"):
        app.append(child)
    for child in list(app):
        # the ways in for other apps are Marquee's own
        if child.tag in ("activity-alias", "uses-native-library") or child.get(A + "name") in WITHOUT:
            app.remove(child)
            continue
        for f in child.findall("intent-filter"):
            child.remove(f)
        child.set(A + "exported", "false")
        process = child.get(A + "process")
        if process:
            child.set(A + "process", PROCESSES[process])
        # tasks of its own beside Marquee's: a game that ends puts its task away, and Marquee is there again
        if child.tag == "activity" and child.get(A + "taskAffinity") is None:
            child.set(A + "taskAffinity", "${applicationId}.swap2")
        if child.get(A + "name") == ".LogProvider":
            child.set(A + "authorities", "${applicationId}.swap2.logs")
    ET.indent(main, space="    ")
    body = references(ET.tostring(main, encoding="unicode"), change)
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            f"<!-- Generated by swap2/update.py from Swap2-Native {tag} (GPL-3.0): its manifest as a library's, without the application's\n"
            "     attributes and the entries for other apps, with the on-phone packer's, under names of its own. -->\n" + body + "\n")


def java_string(s):
    out = []
    for ch in s:
        o = ord(ch)
        out.append({"\\": "\\\\", '"': '\\"', "\n": "\\n", "\t": "\\t"}.get(ch) or ("\\u%04x" % o if o < 0x20 or o > 0x7E else ch))
    return '"' + "".join(out) + '"'


def build_config(apk):
    """The release's own BuildConfig, out of its program code. (A string longer than a Java constant may be is joined at class load there and here.)"""
    import logging
    from androguard.core.dex import DEX
    logging.disable(logging.CRITICAL)
    try:
        from loguru import logger
        logger.remove()
    except ImportError:
        pass
    lines = []
    with zipfile.ZipFile(apk) as z:
        for name in sorted(n for n in z.namelist() if re.fullmatch(r"classes\d*\.dex", n)):
            for c in DEX(z.read(name)).get_classes():
                if c.get_name() != "Ldev/nxnative/android/BuildConfig;":
                    continue
                for f in c.get_fields():
                    init, kind, field = f.get_init_value(), f.get_descriptor(), f.get_name()
                    value = init.get_value() if init is not None else None
                    if field == "APPLICATION_ID":
                        value = MARQUEE_APP_ID
                    if field == "NX_QNN":
                        value = False   # the upscaler on the phone's NPU is Qualcomm's runtime, which is left out (stage.py)
                    if kind == "Ljava/lang/String;" and value is None:
                        sys.exit(f"BuildConfig.{field} is made at class load: not handled")
                    if kind == "Ljava/lang/String;" and len(value.encode()) > 60000:
                        parts = ", ".join(java_string(value[i:i + 15000]) for i in range(0, len(value), 15000))
                        lines.append(f"    public static final String {field} = String.join(\"\", new String[] {{{parts}}});")
                    elif kind == "Ljava/lang/String;":
                        lines.append(f"    public static final String {field} = {java_string(value)};")
                    elif kind == "Z":
                        lines.append(f"    public static final boolean {field} = {'true' if value else 'false'};")
                    elif kind == "I":
                        lines.append(f"    public static final int {field} = {int(value or 0)};")
                    else:
                        sys.exit(f"BuildConfig.{field}: type {kind} not handled")
    if not lines:
        sys.exit("no BuildConfig in the APK")
    return ("// Generated by swap2/update.py from the Swap2-Native release APK's own BuildConfig (its dex): the constants its compiled\n"
            "// engine was built with, the games it knows among them. APPLICATION_ID is Marquee's.\n"
            f"package {OURS}.android;\n\npublic final class BuildConfig {{\n" + "\n".join(lines) + "\n}\n")


def games(repo, tag, config):
    """The games the engine has a profile for (its BuildConfig), with what the README's table says of those that were played."""
    plain = lambda cell: re.sub(r"\[([^\]]*)\]\([^)]*\)", r"\1", cell).replace("**", "").replace("`", "").strip()
    said = {}
    for line in git(repo, "show", f"{tag}:README.md").splitlines():
        cells = [c.strip() for c in line.strip().strip("|").split("|")]
        if len(cells) == 5 and re.fullmatch(r"`[0-9A-F]{16}`", cells[1]):
            how = "plays" if cells[4].startswith("**Plays**") else "early"
            said[plain(cells[1])] = (how, plain(cells[2]), plain(cells[4]), plain(cells[3]))
    if len(said) < 5:
        sys.exit("the README's table of games has another shape now")
    known = re.search(r'NX_PROFILES = "((?:[^"\\]|\\.)*)"', config) or sys.exit("no list of games in BuildConfig")
    rows = [f"# {tag}: the games the engine knows: title ID, name, how far it got, the version of the dump, what was seen, the frame rate measured"]
    for profile in known[1].encode().decode("unicode_escape").split("\n"):
        titleid, name = profile.split("\t")[:2]
        rows.append("\t".join((titleid, name, *said.pop(titleid, ("untried", "", "", "")))))
    if said:
        sys.exit(f"the README names games the engine does not know: {', '.join(said)}")
    return "\n".join(rows) + "\n"


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", required=True)
    ap.add_argument("--tag", required=True)
    ap.add_argument("--apk", required=True)
    ap.add_argument("--apk-url")
    a = ap.parse_args()

    commit = git(a.repo, "rev-list", "-n1", a.tag).strip()
    for name in ("src", "gen"):
        shutil.rmtree(os.path.join(HERE, name), ignore_errors=True)
    change = Changes()
    for part in ("main", "ondevice"):
        for path, data in tree(a.repo, a.tag, f"{APP}/{part}/java").items():
            name = os.path.basename(path)[:-len(".java")]
            write(os.path.join("src", part, "java", path.replace("dev/nxnative", "dev/swap2nat")), java(name, data.decode(), change))
    for path, data in tree(a.repo, a.tag, f"{APP}/main/res").items():
        new = resource(path, data, change)
        if new:
            write(os.path.join("src/main/res", new[0]), new[1])
    write("AndroidManifest.xml", manifest(a.repo, a.tag, change))
    for path, to in (("LICENSE", "LICENSE"), ("NOTICE.md", "NOTICE.md"), ("android/NOTICE.md", "NOTICE-android.md")):
        write(to, git(a.repo, "show", f"{a.tag}:{path}", binary=True))
    config = build_config(a.apk)
    write(f"gen/java/{OURS.replace('.', '/')}/android/BuildConfig.java", config)
    write("gen/assets/swap2/games.tsv", games(a.repo, a.tag, config))
    write("gen/res/values/swap2_name.xml", f"""\
<?xml version="1.0" encoding="utf-8"?>
<!-- Generated by swap2/update.py: how the engine names itself on its pages (the release's build makes it) -->
<resources>
    <string name="{PREFIX}app_name" translatable="false">Swap2-Native</string>
</resources>
""")
    change.check()

    for patch in sorted(os.listdir(os.path.join(HERE, "patches"))):
        done = subprocess.run(["git", "apply", "--unsafe-paths", "--directory", os.path.join(HERE, "src"), os.path.join(HERE, "patches", patch)], cwd="/", capture_output=True)
        if done.returncode != 0:
            sys.exit(f"{patch} no longer applies:\n{done.stderr.decode()}")
        print("applied", patch)

    with open(a.apk, "rb") as f:
        sha = hashlib.sha256(f.read()).hexdigest()
    write("release.properties", f"""\
# The Swap2-Native release nx2marquee embeds (swap2/update.py writes this; swap2/stage.py reads it)
tag={a.tag}
commit={commit}
version={a.tag.lstrip("v")}
apk_url={a.apk_url or URL.format(tag=a.tag, version=a.tag.lstrip("v"))}
apk_sha256={sha}
""")


if __name__ == "__main__":
    main()
