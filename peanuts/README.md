# Peanuts Native, inside Marquee

nx2marquee carries **Peanuts Native** ([igawa6/peanuts-native](https://github.com/igawa6/peanuts-native),
GPL-3.0, like this app) as its Switch recompiler: a game's page in Ports has **Build**, and the queue, the
progress and what to do about a stopped build are on Marquee's own pages (docs/ENGINES.md). Peanuts' own pages (its
mods, cheats and per-game settings) are behind the home's ⋮ menu › **Switch engine settings**. Both come
from the same engine family (nxnative); Peanuts' table of games is its own (about 200, half of them not in
Marquee's), as are its build kits, which it fetches from its releases.

## What is here

| Where | What |
|---|---|
| `release.properties` | The release embedded: its tag and commit, and its APK's URL and SHA-256 |
| `src/` | That release's Android sources, unchanged but for `patches/`: the app (`main/java`, `main/res`), the on-device packer (`ondevice/java`), the release's look (`peanuts/res`), the test icon's badge (`variant-test/res`), Mistel (`mistel/java`, MIT) |
| `patches/` | nx2marquee's changes to them, applied in order (see below) |
| `gen/` | `BuildConfig.java`, generated from the release APK's own (so the Java agrees with the compiled engine on every shared constant; `APPLICATION_ID` is Marquee's, which also keeps Peanuts' self-update off), and `app_name` |
| `embed/` | `PeanutsEmbed`: what the release's Application does at start, run from Marquee's (`NxApp`), the way into Peanuts' home, and its builder and queue for Marquee's pages; `EmbedConsole`: the keys and firmware without Peanuts' screens |
| `AndroidManifest.xml` | The release's manifest as a library's: no application attributes, no launcher icon, the on-device packer's services merged in, its home in a task of its own |
| `LICENSE`, `NOTICE-android.md` | The release's licence and notices |
| `update.py` | Vendors a release (below) |

The library module is `android/peanuts` (namespace `dev.nxnative.android`, Peanuts' own). The compiled engine
(`lib/arm64-v8a`: the generic host, the launcher, the packer with its Python, the shader tools) and the assets
(the per-game profiles, the build kits' index, the packer's tools) come from the release's APK: the Android app
workflow downloads it, checks its SHA-256 and stages them in `packaging/android-apk/.cache/peanuts`. Its two
libadrenotools hook libraries are left out for the app's own.

## nx2marquee's changes

- `0001-system-bars-own-pages-only.patch`: Peanuts fits the system bars of its own pages only (it fitted every
  activity of the app, Marquee's included).
- `0002-themes-own-pages-only.patch`: likewise its theme colours.
- `0003-marquee-play-starts-the-game.patch`: a game started from Marquee's Play (the frontend entry with the
  `marquee` extra) starts at once on the system GPU driver too, as Home's "Play anyway" does, instead of going
  through Home's Turnip recommendation.

## Updating to another release

```sh
git clone https://github.com/igawa6/peanuts-native /tmp/peanuts-native   # or fetch the tag into a clone
git -C /tmp/peanuts-native fetch --depth 1 origin tag <tag>
curl -LO https://github.com/igawa6/peanuts-native/releases/download/<tag>/<the APK>
pip install androguard
python3 peanuts/update.py --repo /tmp/peanuts-native --tag <tag> --apk <the APK> --apk-url <its URL>
```

The sources, `gen/`, the manifest and `release.properties` are rewritten together; a patch that no longer
applies stops the update.
