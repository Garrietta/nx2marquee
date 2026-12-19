# The Games tab (this fork)

The first tab of the nx2marquee app (it was *Library*; `feature/games/`) is a catalog of every game on
the phone, by system, as a wall of covers: nx2arm's own Switch builds, the ROMs a scan found, the
Android games the player added and the native ports whose app is installed (from the
[Discover](DISCOVER.md) catalog). A tap opens the game's sheet: its cover and info, and **Play**.

The **nx2arm** chip keeps the library page as it was (the builds, Run, Build); a built game's tile in
the other chips opens it there.

## The home screen (Switch 2 style)

The tab opens as a Switch-style home (`feature/switch2/`): a header under the real status bar, one
rail of game-case cards (the Switch 2 case's 104 × 170 mm face), and a dock of four circles (Builds,
Ports, Community, Settings) floating over the bottom. The submenus open as sheets over the home.

- **The shelf** (`SwitchRail`, every window by default): one row of upright cases, recent games
  first, *All Ports* last. The row is sized to the window: about 1.75 cards across on the Galaxy Z
  Fold8's cover screen, 2.6 on the unfolded screen held upright, 3.9 on it turned on its side. Under
  it, the focused game's panel: **Play**, **Options** (what the long press opens), its system and
  when it was last played (`RecentPlays.playedAt`). The stack (a column of cases on their side) is
  a choice for the cover screen only, in Settings → About.
- **Moving**: the rail moves a card at a time and snaps the nearest card to its leading edge; that
  card is the focused one (zoomed, a cyan ring traced around the case). Each card change gives a
  haptic tick and the system's navigation sound (which follows the phone's touch-sound setting).
  A tap on the focused card launches it, a tap on another card focuses it, a long press opens its
  options. The gamepad: the arrows, A to launch, Start for the options.
- **Covers**: a game's scraped cover fills the card; a game without one (an Android game, a port
  without art) gets a made cover — its icon and name on a ground tinted with the icon's colour.
- **The way home**: the Home pill on a sheet's grip, a drag of the grip down, a tap on the dimmed
  home above it, the lit dock circle, or Back.

## Where the games come from

- **ROMs** (`data/catalog/RomLibrary.kt`, `domain/catalog/`): *Scan phone* walks every storage volume
  (an SD card too), skipping hidden folders, Android's own folder and the media folders (DCIM,
  Pictures, Movies, Music...). ROM folders the player adds (Settings → Games) are read again on every
  refresh. The list is kept on disk (`files/catalog/roms.json`).
  A file's system is decided by `GameSystems.identify`: the nearest of its three folders that names
  a system (`SNES`, `PlayStation`, NX Redux's `Super Nintendo (SFC)`) when that system reads the
  extension, else an extension only one system uses. Extensions other files use too (`.iso`, `.chd`,
  `.zip`, `.md`, `.vb`, `.wad`, `.rom`) count only inside a folder that names the system. A `.bin` next
  to a `.cue`, and `(Track N)` files, are parts of another game.
- **Android games** (`data/catalog/AndroidGames.kt`): an app picker lists every app with a launcher
  icon; the apps that call themselves games (Play's game category) come first, ticked on the first
  visit. Each opens as its own app.
- **Ports**: a Discover port game whose app is installed.

## Play

ROMs open in the emulator chosen for their system (`data/catalog/EmulatorLauncher.kt`, recipes in
`domain/catalog/Emulators.kt`). Only installed emulators are offered; the first that plays the system
is the default, and the player can change it in the game's sheet or in Settings → Games.

- **RetroArch**: its `RetroActivityFuture` with the ROM's path, the system's core
  (`/data/data/<package>/cores/<core>_libretro_android.so`) and its config - the way ES-DE and
  Daijishō start it. The core must be installed in RetroArch (Online Updater).
- **Standalone emulators**: their own activity with the ROM in the extra they read (DuckStation's and
  AetherSX2's `bootPath`, Dolphin's `AutoStartFile`, melonDS's `uri`, DraStic's `GAMEPATH`), then a
  plain VIEW of the ROM's content URI limited to the emulator's package, then the emulator opened for
  the player to pick the file. The ROM is shared through the app's FileProvider (`root-path`, one
  file, read-only).

The package names and activities come from what those apps are known to accept; an app that does not
take a ROM is opened instead, and says so.

## Art and info

`data/catalog/GameArt.kt` asks the services in turn until a game has a cover, and keeps what it finds
on the phone (`files/catalog/art/`, `files/catalog/info.json`):

1. **libretro-thumbnails** - no key; ROMs by system and No-Intro name (the file's own name, then the
   title with a region).
2. **ScreenScraper** - covers and text (synopsis, year, genre, publisher) by file name, size and
   system. Its API needs a developer identity: the player's (Settings → Games) or one the build
   carries from the repository secrets `SCREENSCRAPER_DEVID` / `SCREENSCRAPER_DEVPASSWORD`; the
   player's own account raises the allowance. Asked at about one request a second.
3. **TheGamesDB** - the player's key; asked only for what is still missing (a monthly allowance).
4. **SteamGridDB** - the player's key; covers for Android games, ports and anything still without one.

The system ids and libretro names are NX Redux's (nx-redux/nx-mobile, GPL-3.0, as this project).
Logins and keys are kept encrypted with the Android keystore (`DiscoverSources.secret`). A game every
service missed is not asked again for a week unless the player asks (Fetch art again).

## What is verified

- Unit tests: the system identification, the scan (a temporary folder tree), the emulator table and
  the libretro names (`domain/catalog/GameSystemsTest`), and the services' answers parsed from their
  documented JSON shapes (`ArtSourcesTest`).
- The whole app compiles and its tests run on CI. Nothing of this tab has run on a device yet: the
  emulator launches and the services' live answers are untested.
