# Recompiling games on the phone

Three engines build a game on the phone from the player's own dump. All three are in the Ports page's list.

| System | Engine | How it is in Marquee |
|---|---|---|
| Switch | Peanuts Native | Inside the app; built, queued and played from Marquee's pages |
| Switch 2 | Banana Native | Its own app; Marquee lists its games, opens its download page, starts a game in it |
| 3DS (six Pokémon games) | Pokémon FullDex | Its own app; Marquee lists its games, installs the app, opens it |

## Switch

- `data/recomp/RecompBuilds.kt` holds the queue as Compose state and starts, stops and repeats builds through
  `peanuts/embed` (`PeanutsEmbed.build`, `builds`, `observe`; `EmbedConsole` for keys and firmware). The engine works in its own
  foreground service (`dev.peanuts.build.BuildService`), so a build outlives the app's screen.
- `feature/recomp/RecompViews.kt`: the card on a game's page, the builds page's section, the activity bar's line, and what a first
  build asks for (prod.keys, the yes to downloading build kits, the firmware for the few games that need its fonts).
- The keys and firmware set in Marquee are handed over by themselves. Both engines keep firmware under `files/firmware`: Marquee's
  own files lie in it directly, what Peanuts reads out of them in folders beside them, which clearing the firmware leaves alone.
- `DiscoverCatalog.withRecomp` merges the engine's games with nx2arm's checklist. A game the engine knows is built by it; nx2arm's
  porter stays one tap away for games it has too.

## Switch 2 and 3DS

`domain/ports/EnginePorts.kt` lists the games and says how their files are recognised; `PortApps.open` starts the game itself (Banana Native) or opens the app (FullDex).

- **Why they are not compiled in.** Banana Native has the same Java package and library names as Peanuts Native, so one app cannot
  hold both. FullDex's 3DS part is only in its APK, not in its public source.
- **Banana Native** is given out only on its own site, which turns automated downloads away, so Marquee opens the page. The app is found by its
  label and its `<package>.Launch` entry, since the new maintainer's builds have another package than the old. It reads
  `.nup` and `.nx`, not encrypted dumps.
- **FullDex** is downloaded from its GitHub releases (the newest that has an Android app). It reads `.3ds` from the ROMs folder set in it.
  Its start code for shortcuts (`<package>.GAME`, `--game`) works for DS and GBA games only: in 1.9.3 `pc_launcher.cpp` hands a 3DS game started
  so to the DS engine, a black screen, and `omeganx.GameActivity` is not exported. So Marquee opens its library, which stands on the last game.

## Checking

`.github/scripts/recomp_smoke.sh` walks the pages on an emulator (branch `nx2marquee-engines`). There a build goes as far as the engine's
check of the game file; a whole build needs an arm64 phone, a real dump and keys.
