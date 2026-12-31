# Fulldex, inside Marquee

nx2marquee carries **Fulldex** ([mamesj/fulldex](https://github.com/mamesj/fulldex), GPL-3.0-or-later) for the DS and GBA Pokémon
games: Play on a game it knows shows it on one wide screen, the touch screen's buttons beside the action, rather than as two small
screens in the emulator. Nothing is built for it. The game runs on the melonDS or mGBA core inside the program (HeartGold's and
SoulSilver's own code partly recompiled ahead of time), with a layer that knows the game and lays its picture out anew. The card on
the game's page says so, sets how the two screens are shown, and goes back to the emulator.

## What is here

| Where | What |
|---|---|
| `release.properties` | The release embedded: its tag and commit, its SDL2, and its APK's URL and SHA-256 |
| `src/` | That release's Java, unchanged but for `patches/`, and SDL2's, unchanged |
| `patches/` | nx2marquee's changes to it, applied in order (see below) |
| `gen/` | `Release.java`, and as assets the games the release plays and what its widescreen needs of a GBA game, all generated |
| `embed/` | Marquee's side: `FulldexEmbed` (the folders, the settings that say where they are, the screens), `Start` (the way into a game), and their words |
| `AndroidManifest.xml` | The release's manifest as a library's |
| `LICENSE`, `NOTICE`, `LICENSE-mGBA.txt`, `LICENSE-SDL2.txt` | The release's own, mGBA's and SDL2's |
| `update.py`, `stage.py` | Vendors a release; takes its compiled program and its tables out of its APK for ours |

The library module is `android/fulldex` (namespace `io.github.mamesj.pokemonds`, Fulldex's own: its native code asks for the class
by name). The compiled program (`libmain.so`, here `libfulldex.so`), SDL2 and the tables of the games' functions come from the
release's APK: `stage.py` checks its SHA-256 and stages them in `packaging/android-apk/.cache/fulldex`. A build without them compiles
and offers nothing that works. Fulldex's source at the release's tag, with SDL2 2.32.10, is what they are built from
(`tools/android/build_all.sh` there).

**Left out:** the 3DS kit of the release's APK (its libraries, its compiler, its titles). It has no public source, and Marquee has an
engine for those games: `pocket/README.md`. The program looks for the kit by name and does without it.

## What is changed

In the Java, by `patches/`:

- `0001-a-folder-of-its-own`: everything of the program's is in one folder, and it is given one game at a time.
- `0002-one-game-and-back-to-marquee`: its own list of games never opens. A game that ends takes its process with it, and the player
  is back in Marquee; one it cannot start says so.
- `0003-what-marquee-does-itself`: updates come with Marquee's. The music bar in the pause menu has its buttons without the songs'
  names, which would need access to the phone's notifications.
- `0004-the-whole-display`: a game is on all of the display, on whichever side of it the camera's hole is: Android keeps an app clear
  of one at a long side, as some phones that fold have it, unless the app asks for that too.

## Where things are on the phone

| Where | What |
|---|---|
| `Marquee/Fulldex/` on the shared storage | `settings.cfg`, `game.log`, `saves/`, `states/`, `cheats/`, `settings/`: they stay when Marquee is uninstalled |
| `Marquee/Fulldex/saves/<game>/` | One game's saves, by its file's name; `replaced/` has the ones a newer save took the place of |
| `Marquee/Fulldex/ds/native/` | Native builds of Platinum, HeartGold and SoulSilver made on a PC (Fulldex's Put On My Phone): the program plays one it finds here |
| `files/fulldex/roms/` in the app's storage | A link to the file of the game it plays, and nothing else |

**One game, one progress.** Fulldex and Marquee's built-in player each keep a game's save in a file of their own; whichever starts the
game takes the newer one first (`SaveBridge`). The first start in Fulldex also looks beside the game's file, and where Fulldex's own
app keeps its saves. A save state belongs to the program that made it: the built-in player does not return to one that is older than
the save it was given.

## Which GBA games it gets

A ROM hack keeps the code of the game it was made from in its header, whatever became of that game's code behind it. Fulldex's widescreen
for a game is put over some of the game's functions, calls others where they are, and is written into free room; Fulldex puts it on many
a hack it does not fit as well ("tried anyway"). One hack was a white screen and nothing else there, with the widescreen on. So Marquee
asks the cartridge first (`domain/recomp/FulldexWide.kt`), by the release's own lists (`gen/assets/fulldex/gba-wide.txt`):

| The cartridge | Play starts |
|---|---|
| A game as it was sold, by its SHA-1, or one of the nine builds of hacks the release has a widescreen for (Monomyth, Radical Red, Unbound, ...) | Fulldex, unless the player wants the emulator |
| Another hack that has everything its game's widescreen needs | the emulator; the game's page offers to try Fulldex |
| Any other hack | the emulator, and Fulldex is not offered |

Marquee's log says which it is (`Marquee/Logs/library.log`, `fulldex:`).

## Updating to another release

```sh
git clone https://github.com/mamesj/fulldex /tmp/fulldex   # or fetch the tag into a clone
git -C /tmp/fulldex fetch --depth 1 origin tag <tag>
curl -LO https://github.com/mamesj/fulldex/releases/download/<tag>/pokemon-ds-wide-android.apk
curl -LO https://github.com/libsdl-org/SDL/releases/download/release-2.32.10/SDL2-2.32.10.tar.gz   # the one its build_all.sh names
python3 fulldex/update.py --repo /tmp/fulldex --tag <tag> --apk pokemon-ds-wide-android.apk --sdl SDL2-2.32.10.tar.gz
python3 fulldex/stage.py --apk pokemon-ds-wide-android.apk
```

The sources, `gen/` and `release.properties` are rewritten together. A patch that no longer applies, or a list of games whose shape
has changed, stops the update.
