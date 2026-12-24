# The Switch 2 engine, inside Marquee

nx2marquee carries **Swap2-Native** ([mamcjr/Swap2-Native](https://github.com/mamcjr/Swap2-Native), GPL-3.0-or-later as an app) as its
Switch 2 recompiler: a fork of Banana Native with its releases on GitHub (Banana Native's own are only on its maker's site, which turns
automated downloads away). A game's code is rewritten for Android on the phone and its shaders are translated for Vulkan, once; then the
game's own code runs, with no emulator. It plays ten games so far, most of them in their beginnings; each one's state is on its page in
Ports.

**What a phone needs:** Android 13, a Snapdragon with an Adreno GPU, 12 GB of memory or more. The engine's readiness check says what is
missing. Games are the player's own dumps, decrypted, as a `.nup` file or a dump folder.

## What is here

| Where | What |
|---|---|
| `release.properties` | The release embedded: its tag and commit, and its APK's URL and SHA-256 |
| `src/` | That release's Java and resources under names of their own, then `patches/` |
| `patches/` | nx2marquee's changes to it, applied in order (see below) |
| `gen/` | `BuildConfig.java`, read out of the release APK's own; `assets/swap2/games.tsv`, the games the engine knows and how far each got, from the release's README; how the engine names itself |
| `embed/` | Marquee's side: `Swap2Embed` (the folders, starting and preparing games) and `names.c` (the link between the classes and the release's libraries) |
| `AndroidManifest.xml` | The release's manifest as a library's: nothing in it is open to other apps |
| `LICENSE`, `NOTICE.md`, `NOTICE-android.md` | The release's own |
| `update.py`, `stage.py` | Vendors a release; takes its compiled engine and assets out of its APK for ours |

The library module is `android/swap2` (namespace `dev.swap2nat.android`). A build without the staged files compiles and offers nothing
that works.

## Two engines of one origin in one app

Swap2-Native and Peanuts Native (`peanuts/README.md`) both come from nxnative and share the names of their classes, resources, files,
libraries and processes. Everything of this one's gets another name, by the two scripts and nothing by hand:

- The Java package `dev.nxnative.android` is `dev.swap2nat.android`. The libraries know the classes by the old name; `Swap2Embed.bind`
  gives each class its functions by registering them (`names.c`), and the one class a library looks for itself has its name changed in
  place, which is why the new name is as long as the old.
- Every resource has `swap2_` before its name; every asset is in `assets/swap2/`.
- Its libraries have names of their own, changed in place in the files that ask for them. Python (`libpython3.14.so`) is the same file in
  both and is shipped once; `stage.py` checks that it still is.
- Its files are in `files/swap2/` of the app's storage and `Android/data/<app>/files/swap2/` (packs, saves, logs), its settings, notification
  channels and processes have names of their own.

**Left out:** Qualcomm's QNN runtime (135 MB) and the upscaler on the phone's NPU that needs it, whose licence lets only the app it was
given to pass it on; the other upscalers are there. The touch controls drawn after single games' looks (14 MB): every game has the
standard ones. The languages Marquee does not speak.

## What is changed

- `0001-one-set-of-touch-controls`: every game has the standard touch controls.
- `0002-the-engine-under-its-own-names`: the libraries' functions are given to the classes as they are named here.
- `0003-what-marquee-does-itself`: updates come with Marquee's.

## Where things are on the phone

| Where | What |
|---|---|
| `Switch2/Games/` on the shared storage | The player's games: `.nup` files and dump folders. Marquee finds a `.nup` anywhere, the engine a folder only here |
| `Switch2/Work/<title ID>/` | A preparation's files, and `ondevice/job.json`, by which Marquee's builds page follows it |
| `Switch2/Mods/<title ID>/`, `Switch2/save-backups/` | Mods, and the saves the player backs up |
| `Android/data/<app>/files/swap2/files/` | `packs/` (prepared games), `saves/`, `logs/`, `gpu_drivers/` |

These are the places Swap2-Native's own app uses too, except the last: a game it prepared halfway goes on here.

## Updating to another release

```sh
git clone https://github.com/mamcjr/Swap2-Native /tmp/swap2-native   # or fetch the tag into a clone
git -C /tmp/swap2-native fetch --depth 1 origin tag <tag>
curl -LO https://github.com/mamcjr/Swap2-Native/releases/download/<tag>/swap2-native-<version>.apk
pip install androguard
python3 swap2/update.py --repo /tmp/swap2-native --tag <tag> --apk swap2-native-<version>.apk
python3 swap2/stage.py --apk swap2-native-<version>.apk
```

`update.py` counts every change it makes and stops when the release has none of a kind any more; `stage.py` stops when the libraries no
longer ask for each other by the names it knows.
