# Recompiling games on the phone

Five engines in the app play a console's games without the usual emulator, from the player's own dumps. Each is another project's
release, vendored at one tag under a folder of its own at the top of the repository; that folder's README says what it is, what is
changed in it, and how to take a newer release.

| System | Engine | In the repository | What it does |
|---|---|---|---|
| Switch | nx2Arm's own porter | `porter/`, `nxnative/` | Builds a game from its profile; see `docs/ARCHITECTURE.md` |
| Switch | Peanuts Native | `peanuts/`, `android/peanuts` | Recompiles a game on the phone, once; then it plays natively |
| Switch 2 | Swap2-Native | `swap2/`, `android/swap2` | The same, for the games it has a profile for |
| 3DS | Pocket Native | `pocket/`, `android/pocket` | The same, for 3DS games in general; its testers' list says how each one plays |
| DS, GBA | Fulldex | `fulldex/`, `android/fulldex` | Shows the Pokémon games on one wide screen; melonDS and mGBA run them |

## How an engine is tied in

- **Its own process.** Every engine's games run in a process of its own, and so do the builds, in a foreground service: one that
  crashes takes nothing of Marquee with it, and a build outlives the app's screen.
- **Its `…Embed` class** (`peanuts/embed`, `swap2/embed`, `pocket/embed`, `fulldex/embed`) is the only thing of it that Marquee calls:
  where its files are, what is built, starting a build or a game.
- **A singleton of Marquee's** holds its state for the pages (`data/recomp/`): `RecompBuilds` (Switch), `Swap2Builds`, `PocketBuilds`,
  and `FulldexPlayer`. The three that build are each a `BuildQueue`; `BuildQueues` is all of them, for the builds page and the activity
  bar. They build side by side.
- **A card on the game's page** (`feature/recomp/`): the offer, the build as it goes, what stopped it, what there is to set. A Switch
  game's is on its page in Ports; a Switch 2, 3DS, DS or GBA game's on its page in the library.
- **Play** (`GamesViewModel.play`) asks the 3DS builds, then Switch 2, then Fulldex, and starts the emulator when none of them takes the
  file. The player can have the emulator all the same, game by game.

`packaging/android-apk/.cache/<engine>` is where each engine's `stage.py` (Peanuts: the Android app workflow) puts its compiled files,
out of its release's APK, checked against the SHA-256 the vendoring recorded; the 3DS engine itself is compiled here (below). No two may
have a file of the same name: the workflow stops when they do.

## Switch

- `data/recomp/RecompBuilds.kt` holds the queue as Compose state and starts, stops and repeats builds through
  `peanuts/embed` (`PeanutsEmbed.build`, `builds`, `observe`; `EmbedConsole` for keys and firmware). The engine works in
  `dev.peanuts.build.BuildService`.
- `feature/recomp/RecompViews.kt`: the card on a game's page, the builds page's section, the activity bar's line, and what a first
  build asks for (prod.keys, the yes to downloading build kits, the firmware for the few games that need its fonts).
- The keys and firmware set in Marquee are handed over by themselves. Both engines keep firmware under `files/firmware`: Marquee's
  own files lie in it directly, what Peanuts reads out of them in folders beside them, which clearing the firmware leaves alone.
- `DiscoverCatalog.withRecomp` merges the engine's games with nx2arm's checklist. A game the engine knows is built by it; nx2arm's
  porter stays one tap away for games it has too.

## Switch 2

- A game is one `.nup` file, decrypted, in any of the player's game folders. (Dump folders are found by the engine itself, in
  `Switch2/Games`, and show on its own pages.)
- Build opens the engine's own question, which says how long this phone will need and how much space; the work is done by its
  `PackService`. Marquee follows it by the files it keeps (`Swap2Embed.tasks`), not through the service, so it sees a build however it
  was started.
- Needs Android 13, a Snapdragon with an Adreno GPU, and 12 GB of memory or more; the engine's readiness check says what is missing.

## 3DS

- A game is a `.3ds`, `.cci`, `.cia`, `.zcci` or `.zcia` file. `domain/recomp/N3dsFile.kt` reads its header: which game it is, whether it
  is a game at all or an update, and whether it is encrypted (then `aes_keys.txt` of the console is needed).
- One screen is the default: the top one large, the bottom one small in the upper corner while a game shows something new on it, off a
  game's text and clear of the touch controls, swapped by a button (pocket/README.md, "One screen"). `PocketScreens` are the choices.
- The Pokémon games, from X and Y to Ultra Sun and Ultra Moon, are played as if they were made for one screen, their touch screen's
  buttons set into the picture and its pages opening by themselves (pocket/README.md, "Made for one screen").
- The engine is compiled from its release's source for both, with the patches in `pocket/engine`: `fork-pocket-engine.yml`, which the
  app's builds call.
- The save follows the player between a build and the built-in player (`N3dsSaves`): the two keep a game's files in the same shape. Every
  3DS game writes a save as it first starts, so the newer one is not taken for the right one: a save goes only to where there is none, or
  to one that was the same when it last changed hands and was not written since. Where each has one of its own, the game's page asks.
- Log: `Marquee/Logs/3ds-build.log`. Saves, mods, cheats and textures: `Marquee/3DS/`.

## DS and GBA

- Fulldex knows a game by the code in its header (`domain/recomp/FulldexGames.kt`), and Marquee offers it for those games only. A GBA ROM
  hack has its game's code there too, so the cartridge is looked at as well (`FulldexWide.kt`): a hack Fulldex has no widescreen of its
  own for plays in the emulator, and Fulldex is offered beside it only where its game's widescreen fits.
- The save goes with the game both ways: `SaveBridge` hands the newer one of the built-in player's and Fulldex's to the one that starts,
  and keeps what it replaces.

## The same games in Ports

`domain/ports/EnginePorts.kt` lists what the engines build beside the catalog's ports: every Switch 2 game Swap2-Native has a profile for
(`swap2/gen/assets/swap2/games.tsv`), and every 3DS game Pocket Native's testers got into (`pocket/gen/assets/pocket/games.tsv`). The
player's files are tied to them by title ID or name (`TitlePattern.kt`). Two recompilers with apps of their own are listed beside them,
for the games they have:

- **Banana Native** (Switch 2) is given out only on its own site, which turns automated downloads away, so Marquee opens the page. The app
  is found by its label and its `<package>.Launch` entry, since the new maintainer's builds have another package than the old. It reads
  `.nup` and `.nx`, not encrypted dumps.
- **Pokémon FullDex** (six 3DS games) is downloaded from its GitHub releases (the newest that has an Android app). Its 3DS part is
  not in its public source. It reads `.3ds` from the ROMs folder set in it. Its start code for shortcuts (`<package>.GAME`, `--game`) works for DS and
  GBA games only: in 1.9.3 `pc_launcher.cpp` hands a 3DS game started so to the DS engine, a black screen, and `omeganx.GameActivity` is not
  exported. So Marquee opens its library, which stands on the last game.

## Checking

- `.github/workflows/fork-engines.yml` (a push whose message has `[engines]`) runs the engines' arm64 code on an Android in a container on
  an arm64 runner: a free 3DS game is built, played by touch and with a controller, and built again; a free DS game is played in the
  built-in player, for its one large screen; Fulldex, Swap2-Native's pages, graphics test and packer are started (`engines_smoke.sh`). There is no free game that Fulldex or Swap2-Native plays, so their games are only tried on a phone.
- `.github/scripts/recomp_smoke.sh` walks the Switch pages on an emulator (branch `nx2marquee-engines`). There a build goes as far as the
  engine's check of the game file; a whole build needs an arm64 phone, a real dump and keys.
