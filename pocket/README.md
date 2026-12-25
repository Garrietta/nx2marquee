# Pocket Native, inside Marquee

nx2marquee carries **Pocket Native** ([whovian64/pocket-native](https://github.com/whovian64/pocket-native); MIT, its
multiplayer code GPL-3.0) as its 3DS recompiler: a 3DS game's page in the library has **Build**, and once a game is built Play
starts it natively, without the emulator, with one big screen. The queue, the progress and what to do about a stopped build are on
Marquee's own pages (docs/ENGINES.md). Pocket Native's own pages (a game's cheats, mods, textures, buttons and saves) open from
there.

## What is here

| Where | What |
|---|---|
| `release.properties` | The release embedded: its tag and commit, and its APK's URL and SHA-256 |
| `src/` | That release's Java, unchanged but for `patches/` |
| `patches/` | nx2marquee's changes to it, applied in order (see below) |
| `engine/` | nx2marquee's change to the engine itself, which is Rust, and `build.sh`, which compiles it with that |
| `gen/` | `Release.java`, and the games of the release's compatibility list as an asset, both generated |
| `embed/` | Marquee's side: `PocketEmbed` (the folders, the screens, the built games, starting and stopping builds), `PocketJob` (the queue, small files both processes read), `Start` (the way into a game), and their words |
| `mark.alpha` | Marquee's gamepad, drawn from `ic_stat_marquee.xml` at the size of the engine's own logo: two 16-bit numbers, its width and height, then a byte a pixel |
| `AndroidManifest.xml` | The release's manifest as a library's |
| `LICENSE`, `CREDITS.md`, `OFL.txt` | The release's own |
| `update.py`, `stage.py` | Vendors a release; takes its compiled engine and assets out of its APK for ours |

The library module is `android/pocket` (namespace `io.github.pocketnative`, Pocket Native's own).

The engine, `libpocketnative.so`, is compiled from the release's own source, at the commit in `release.properties`, with the
patches in `engine/`: `engine/build.sh` does it as its makers do, and the workflow `fork-pocket-engine.yml` runs that for the
workflows that build the app, once for each release and change. The assets (the games' profiles, the Turnip driver,
libadrenotools) come from the release's APK: `stage.py` checks its SHA-256 and stages all of it in
`packaging/android-apk/.cache/pocket`. Without `--engine` it takes the release's own engine too, which works the same but for the
small screen: that is always there. A build with neither compiles and offers nothing that works.

## What is changed

In the engine's source, by `engine/`:

- `0001-the-small-screen-comes-and-goes`: with one big screen, the other can be there only while something new is on it ("One screen"
  below). The engine's own ways are all still there, and are its defaults. No touch controls lie over a keyboard any more.

In the compiled engine, by `stage.py`, each in place and at its own length:

- **The logo is left out**, as its licence asks of anyone but Pocket Native itself: Marquee's gamepad is in its place.
- It loads `libadrenotools.so` under another name: Marquee carries another build of that library.

In the Java, by `patches/`:

- `0001-a-folder-of-its-own`: everything of the engine's is in one folder of Marquee's storage, and its games in one place.
- `0002-names-beside-the-other-engines`: its processes, its notification and its channel have names nothing else in Marquee has.
- `0003-marquee-queue`: the build service works through Marquee's queue, says how it goes in the queue's files, and puts each game
  in its place itself. Nothing is fetched over plain http, which leaves out the one thing the kit would ask Nintendo's servers for.
- `0004-what-marquee-does-itself`: its Build page, its updates and its app shortcuts are Marquee's.
- `0005-started-again-by-marquee`: Reset in a game's menu goes through `Start`.

## Where things are on the phone

| Where | What |
|---|---|
| `files/pocket/` in the app's storage | The profiles, the settings, the games' code, the queue, `aes_keys.txt` if the player gave one |
| `files/pocket/home/` | The folder the engine calls its own: `games/`, `roms/` and links to the ones below |
| `Marquee/3DS/` on the shared storage | `saves/`, `mods/`, `cheats/`, `textures/`, `amiibo/`, `filters/`: they stay when Marquee is uninstalled |
| `Marquee/Logs/3ds-build.log` | The last build's log |

A build translates the game's code to the phone's own, without a compiler since 0.7.5: seconds for most games, and then the game's file is
copied where a copy is needed. What a build does not reach the engine translates as the game is played, beside the build's code.

A game's file is not kept twice: where the player's own is the one the engine would keep, byte for byte, `roms/` has a link to it.
An encrypted, installable or compressed dump needs the copy the build makes.

## One screen

A game starts with the top screen across the display by itself. The touch screen comes up small in a corner while a game shows
something new on it, and goes again (`[screens]` in `settings.toml`, `PocketEmbed.setScreens`): the engine's own Overlay layout
with `small_shows = "Changes"`, a setting of `engine/`'s. L2 swaps the two, and the game's menu has the rest.

What brings it up, and for how long (`frontend/src/rest.rs` in the patch, with a test for each):

- Another picture on it, or another menu, and the same one again after it was dark or dim for a while, as a menu is when its turn
  comes. Not a map that scrolls as the player walks, a screen that fades out and in, or something that blinks: twenty times a second
  a small look at it is held against the ones before. A screen of one color is taken for one that is off.
- A button that changed some of it, as the next row of a menu does.
- A finger in its corner, which touches nothing in the game the first time, or the right stick, which is the touch cursor. With
  the touch controls up, a faint frame marks the corner while it is gone.
- It stays for six seconds of playing (`small_stays`), and five times as long while the player presses nothing: a menu is being
  read.
- What was there twice for nothing doesn't come up a third time: its time went by, or it went by itself, and the player did
  nothing with it. That is the picture a fight goes on under. One the player did something with, or called, comes up as before.
  This is kept while the game runs.

It is there all the time where it covers none of the game (upright, over the touch controls), while a keyboard or the game's menu
is up, and with the screens swapped. No rule fits every game: Marquee's page of a 3DS game and the game's own menu have the small
screen that is always there, and the menu has one that comes only when it is touched.

`PocketEmbed.arrange` sets the rest of it up for two hands, once, and only while there is no `touch.toml`:

- The corner is the top right. The engine's own is at the bottom, over the end of the line in every game with text there.
- The touch controls of a phone held sideways (`touch.toml`) leave that corner free. In the engine's own places the C-stick, Select and
  Start lie on the small screen, and so on the game's own touch buttons.
- ZL on the touch controls swaps the screens, as L2 on a controller does: ZL is off in the mapping of every game. The few games that
  know the New 3DS's ZL get it back in their menu, under Controls, Buttons.
- The clock over the picture is off.

## Updating to another release

```sh
git clone https://github.com/whovian64/pocket-native /tmp/pocket-native   # or fetch the tag into a clone
git -C /tmp/pocket-native fetch --depth 1 origin tag <tag>
curl -LO https://github.com/whovian64/pocket-native/releases/download/<tag>/pocket-native.apk
python3 pocket/update.py --repo /tmp/pocket-native --tag <tag> --apk pocket-native.apk
python3 pocket/stage.py --apk pocket-native.apk
```

The sources, `gen/` and `release.properties` are rewritten together. A patch that no longer applies, to the Java or to the engine,
stops the update, and an engine whose logo or library name is not where it was stops the staging. Before a changed patch goes in,
the engine's own tests run on any computer with Rust: `cargo test --workspace --features zakuro-gpu/gles`.
