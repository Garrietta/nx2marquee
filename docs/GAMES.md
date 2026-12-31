# The Games tab (this fork)

The first tab of the nx2marquee app (it was *Library*; `feature/games/`) is a catalog of every game on
the phone, by system, as a wall of covers: nx2arm's own Switch builds, the ROMs a scan found, the
Android games the player added and the native ports whose app is installed (from the
[Discover](DISCOVER.md) catalog). A tap opens the game's sheet: its cover and info, and **Play**.

The **nx2arm** chip keeps the library page as it was (the builds, Run, Build); a built game's tile in
the other chips opens it there.

## The home screen (Switch 2 style)

This is the *Switch 2* look; the *Spotlight* and *Shelf* looks have homes of their own ([LOOKS.md](LOOKS.md)).

The tab opens as a Switch-style home (`feature/switch2/`): a header under the real status bar, the
player's games as tiles, and a dock of four circles (Builds, Ports, Community, Settings) at the foot. The
submenus open as sheets over the home, and the header's search as one with every game in it. The tiles are
square icons, a cover whole on a wash of its own colours; Settings → Look has them as upright game cases
(the Switch case's 104 × 170 mm face, a band in the system's colour along the top) instead.

- **The list** (`GameList`; the Galaxy Z Fold8's cover screen held upright, `railVertical`): one game a
  row, recent games first, *All Ports* last: the tile, the system on its own colour, the name, the last
  play. The row at the top is the picked one: its tile is nearly twice as large, in the console's ring,
  with **Play** and **Options** beside it. Up and Down move it; Down past the last game reaches the dock.
- **The row** (`GameRow`, every wider window): the same tiles side by side, about 2.4 across held upright,
  3.3 on its side, the picked one's name over it and its buttons and its line under it.
- **Moving**: the games move one at a time and the nearest snaps to the leading edge; that one is the
  picked one. Each change gives a haptic tick and the system's navigation sound (which follows the phone's
  touch-sound setting). A tap on the picked tile launches it, a tap on another picks it, a long press opens
  its options. The gamepad: the arrows, A to launch, Start for the options, X for the search.
- **Art**: a tile is the game's icon, its art under its system's header ([LOOKS.md](LOOKS.md), "The icons"); the Shelf look has the
  game's box instead. Each has a picture of its own, picked apart in one picker (`ArtPicker`, feature/switch2/PosterPicker.kt), which the
  options and the game's details open: **Change icon** in Spotlight and Switch 2, **Change box art** on the Shelf, and a switch at its top
  from one to the other. A search field starts with the game's name and takes any other.
  - *Icon* (`IconBody`, IconPicker.kt): square art from SteamGridDB (with a key) and its art without names, the Steam store's, a Switch game's own
    square from Nintendo's store, then the web's (`WebImages`: Bing's square pictures, DuckDuckGo's as a second source, art of any shape, and for a
    ROM the box art last, for a hack often has nothing else). Each is shown as the icon it would make. A tap brings one up large to be moved and
    zoomed, and *Use this icon* sets it, uncut, with the part that was framed; the first tile is the icon as it is, to be framed anew. *Automatic
    icon* goes back to the one the game has by itself.
  - *Box art* (`PosterBody`): the Steam store's and SteamGridDB's posters, then the web's, kept only when portrait, between 0.58 and 0.78 wide
    to tall and at least 560 × 840, or a ROM's box art in the shape a box has; each in the shape of the system's box. A web picture must also
    download whole and at least 800 px tall. *No box art* goes back to the box the app makes.
  - *From photos* takes a picture from the phone, *Paste* one that was copied, or its address. *Google Images* shows Google's own results in the
    picker (`GoogleImages.kt`, a web view): a tap on a picture picks it — its own address found in the page, not Google's small copy. When the page
    does not say where a picture is, the tap opens it larger in Google and a tap there picks it; a long press picks any picture on any page.
  - The automatic fetch never takes a web picture: a name alone does not make one trustworthy ("Moonlight" finds the film).
- **The way home**: the Home pill on a sheet's grip, a drag of the grip down, a tap on the dimmed
  home above it, the lit dock circle, or Back.

## RomM

The player's RomM server (https://romm.app) is a library to download from: `data/catalog/RommLibrary.kt`,
`domain/catalog/Romm.kt`, the page `feature/switch2/RommPage.kt`.

- **Signing in** (Settings → Game sources → RomM): the server's address, then a Client API Token made in
  RomM (Client API Tokens; pasted as it is, `rmm_…`, and checked against the server before it is kept) or
  the 8-digit code RomM's Pair gives for one (traded at `POST /api/client-tokens/exchange`) — the one
  field takes either; the token is sent as `Authorization: Bearer rmm_…` — or a username and password
  (HTTP Basic). Both are kept with the app's other secrets, encrypted.
- **The list**: `GET /api/roms`, 500 a page (`limit`/`offset`, without the provider metadata), kept in
  `files/catalog/romm.json` so the page opens on it at once; Sync reads it again, and an open page asks
  the server whether it is there (a quick check) and reads the list again when it is more than a day
  old. An empty answer never replaces a list of games. Every game's small cover is fetched ahead after
  a sync and kept with the list (`files/catalog/romm-covers/`, not the cache), so away from the server
  the page shows the kept list with its covers, "Offline" in its summary, and the downloads greyed
  out (the games already on the phone still play). RomM's platforms are the app's systems by slug
  (`RommSystems`: IGDB's slugs such as `genesis-slash-megadrive`), else by the platform's folder or name,
  else by the file's extension; a game of another system shows "not a system this app runs".
- **The page** (the cloud button in the home's header, or ⋮ → RomM library): platform chips, a search,
  and each game as the home's upright case with the server's cover, its state in the corner — on the
  phone (a tap plays it), downloading (its progress; a long press stops it), or a download button.
- **Downloads** go through `GameDownloads` (its notification, resume and cancel) to
  `GET /api/roms/{id}/content/{file name}` with the sign-in header, into `ROMs/<system id>/` on the
  phone's storage (the app's own folder when it may not write there). A game of several files comes as a
  zip and is unpacked into a folder named after it; its main file — a .m3u, else a .cue/.gdi/.ccd, else
  the largest file the system reads — is the ROM. The ROM joins the library at once (`RomLibrary.add`,
  the ROMs folder becomes one of the ROM folders) with RomM's cover as its art, and a game is known to be
  on the phone by that file or by a ROM of the same system and file name.

## Where the games come from

- **ROMs** (`data/catalog/RomLibrary.kt`, `domain/catalog/`): *Scan phone* walks every storage volume
  (an SD card too), skipping hidden folders, Android's own folder and the media folders (DCIM,
  Pictures, Movies, Music...). Every time the app comes to the front (`MainActivity.onStart`) a quiet
  refresh reads the ROM folders the player added (Settings → Games) and every folder a kept game is in, so new
  games join and deleted ones leave without a scan; a whole-phone scan more than a day old runs again, quietly,
  after it. The list is a union (`domain/catalog/RomRefresh.kt`): what a reading finds joins, and a game
  leaves only when its file is known to be gone (its storage could be read and the file is not there); a
  folder or card that cannot be read, storage not ready yet (right after an update) or a reading that missed a
  file changes nothing. The list is kept on disk twice — `files/catalog/roms.json` (the one before it as
  `roms.json.bak`) and `Marquee/Library/roms.json` on the phone's storage — and the app opens on the first
  of them that holds games, before any refresh reads against it. Each load, refresh, scan and write is a line
  in `Marquee/Logs/library.log`; the Android app workflow's smoke job scans, closes, reopens and reinstalls
  the app on an emulator and checks that each start opens on the kept list.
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

## Built-in emulation

The Nintendo systems also play inside the app itself, with no emulator to install: **Built-in** is the
first choice for NES / Famicom Disk System, Super Nintendo, Game Boy / Color, Game Boy Advance, Nintendo DS,
Nintendo 64, Virtual Boy, Pokémon mini, Nintendo 3DS, GameCube and Wii, so it is their default unless the
player picked another emulator. The runner and the cores are NX Redux's (GPL-3.0), built into the APK
(`emulation/README.md`): FCEUmm, Snes9x, Gambatte, mGBA, melonDS DS, Mupen64Plus-Next, Beetle VB, PokeMini,
Azahar and Dolphin. melonDS DS draws in software (its GL renderer gave white screens in this runner).

- **The player** (`feature/player/RetroActivity.kt`) runs in a process of its own (`:retro`), turns with the
  phone, and pauses on the skin's menu button, Back, a controller's Home button, or Select and Start together.
  Its menu: Resume, Save state, Load state, Reset, Show / Hide touch controls, Quit game.
- **Skins** (`domain/emulation/PadLayouts.kt`, `domain/emulation/skin/`, drawn by `PadView` through
  `CanvasPen`): each system plays inside a dark take on its own console — the body's colour, the bezel around
  the picture with its power light, the D-pad in its well, the face buttons in the console's colours (the
  four-colour diamond, the N64's yellow C buttons, the GameCube's big green A), slanted Start and Select on the
  Game Boy, a speaker grille where the shell has room. No console's name, logo or lettering is drawn. The skins
  are always dark, whatever the app's theme. The layout is worked out for the screen's shape — the Fold's tall
  cover screen and its near-square inner one, upright or sideways: the picture takes the system's own shape
  and is as large as the controls leave it, with the controls in a band under it or on its two sides (a
  handheld held sideways), whichever gives the larger picture, and never on it. The DS and 3DS show their
  two screens apart (`DualScreens`: each screen cut from the core's one top-over-bottom frame and drawn by
  the runner's screen regions): the top screen large, the touch screen small under it — between the hands
  or above them in the band, with a hinge across the body, or under the top screen between the hands held
  sideways; only the touch screen takes touches. Or one screen is shown as large as it goes and the other small
  over its upper corner, off a game's text (`DualView`): that is how they are while a controller is played (L2 swaps the two), and the
  menu has it for the touch controls too, with a button on the skin that swaps them. The controls: each system's
  own buttons (the N64's C buttons, the GameCube's C-stick, the 3DS's Circle Pad, the Virtual Boy's two
  D-pads, the sideways Wii Remote's 1 and 2), several fingers at once, a finger sliding from button to button.
  A touch on the picture reaches the game (the DS and 3DS touch screen); one on the shell does nothing. The
  skin steps aside while a controller is played (the picture then fills the screen) and comes back when the
  screen is touched.
- **Controllers** play as they are, port by port; the analog triggers reach the GameCube's L and R.
- **Saves**: `Marquee/Saves/<system>/` at the top of the phone's storage (the battery save, written whenever
  the game leaves the screen, and the files Dolphin and Azahar keep), `Marquee/States/<system>/` (the menu's
  state, and the resume state the lighter cores keep at exit so the next start carries on). BIOS files the
  cores can use (`disksys.rom` for the Famicom Disk System, the DS's `bios7.bin` / `bios9.bin` /
  `firmware.bin`, `gba_bios.bin`) go in `Marquee/BIOS/`; none is required.
- A `.zip` of a cartridge game is opened inside (the largest file the core reads); GameCube, Wii and 3DS
  games must be unzipped. Wii games play with a sideways Wii Remote.

## Games built for the phone

Switch, Switch 2 and 3DS games can be recompiled on the phone, once, and then play with no emulator, and the DS and
GBA Pokémon games play on one wide screen, all inside the app: see [ENGINES.md](ENGINES.md).

- **Switch** (Peanuts Native, `peanuts/README.md`): its built games are on the home (`GameItem.Peanuts`, the **Switch**
  chip) with Marquee's art and names; one that is not built yet opens its page.
- **Switch 2** (Swap2-Native, `swap2/README.md`): a `.nup` file is a game of the library like any ROM. Play starts it
  once it is built, and opens the engine's question before that.
- **3DS** (Pocket Native, `pocket/README.md`): Build is on the game's page. Play starts the build once there is one, in the
  built-in emulator's place, unless the player wants the emulator. The top screen has the display to itself, and the touch
  screen comes up in a corner when a game shows something new on it. The Pokémon games, from X and Y to Ultra Sun and Ultra
  Moon, play as if they were made for one screen, their buttons set into the picture.
- **DS and GBA** (Fulldex, `fulldex/README.md`): the Pokémon games it knows start in it, with their saves, unless the
  player wants the emulator. So do the GBA ROM hacks Fulldex has a widescreen for; any other plays in the emulator.

## Names

Any game can be renamed (the long-press options, or its details: **Rename**). The name is kept by the
game's key (`catalog.names`) and shows on the home, in the library and on the launch; the art services
and the art picker search by it, and a game with no cover yet is asked about again under it. *Its own
name* in the dialog goes back to the file's or the app's.

## NX Redux

NX Redux (`com.nxredux.mobile`) is offered as the emulator for every system it plays on Android
(`NxRedux.SYSTEMS`: the Nintendo systems but the Switch, Sony's, Sega's, Atari's and more). It opens a
game the way its own home-screen shortcuts do — its `LaunchActivity`, `VIEW`, and the game's path in its
library in `com.nxredux.mobile.SHORTCUT_GAME` — so the ROM must be in its library:

- in its home folder: `…/NXRedux/Roms/<System (TAG)>/<file>` goes as `/Roms/<System (TAG)>/<file>`;
- in a folder added to NX Redux: `/Extra/<id>/<path inside>`. The id is learnt from NX Redux's own lists
  in its home folder (`.userdata/shared/.minui/recent.txt`, `shortcuts.txt`, `hidden.txt` and
  `Collections/*.txt`): the nearest folder above the ROM in which a game listed as `/Extra/<id>/<inside>`
  is the file `<folder>/<inside>` is that id's folder (`NxRedux.learnRoot`). With nothing learnt, the id
  is worked out as NX Redux makes it for a folder added with All files access — the folder's name and the
  FNV-1a hash of `file://<its path>` (`Sources.idFor`) — for the folder given in Settings → Games → NX
  Redux, else the top folder of the ROM's storage.

A ROM with no path opens NX Redux on its menu and says why; the game's details show the path sent. *Play every system it runs in NX Redux* picks it for
each of the library's systems it plays. The paths and the id were read from NX Redux's source
(`GamePath.kt`, `Sources.kt`, `AndroidPhoneShortcuts.kt`); `NxReduxTest` checks them.

## Art and info

`data/catalog/GameArt.kt` asks the services in turn until a game has a cover, and keeps what it finds
on the phone (`files/catalog/art/`, `files/catalog/info.json`, with `info.json.bak` the last whole copy:
nothing is fetched or written before the file is read, an entry that cannot be read is skipped, and a
file that cannot be read at all is kept aside as `info.json.broken` and the copy read instead; a game
whose art file is still in the folder but missing from the list gets it back, with no network). The home starts the fetch by itself
for the games without art, a moment after it opens, when the phone is on an unmetered network
(Wi-Fi); Settings → Games → Fetch art runs it on any network. The list is written after every game
asked (an app closed half way keeps what was found and what was missed), and the fetch's bar shows
only for games never asked about (a week-old miss is asked again quietly). The ROM list, the art and
RomM's list are read at the app's start, off the main thread (`NxApp.warmCatalog`), and the first
cards' covers are decoded ahead; a card whose art is not known yet stays blank rather than flashing
its name. Their loads and writes are lines in `Marquee/Logs/library.log`.

0. **A poster** (`domain/catalog/Posters.kt`), the 2:3 portrait art the cards are shaped for: the
   Steam store's library poster (no key; not asked for ROMs), then SteamGridDB's best 600 × 900
   static grid (the player's key, or one the build carries from the repository secret
   `SGDB_API_KEY`). The automatic fetch takes one only for a game of the same name (`PosterNames`:
   case, accents, trademarks, a leading "The", a region in brackets and edition words aside), so a
   near miss ("Minecraft" against "Minecraft Dungeons") is left to the picker. A poster is kept cropped
   at its centre to the card's art window (104 : 162, the case under its 4.5% banner; a 2:3 poster
   loses about 2% of its width on each side) and at most 1024 px tall (`PosterShape`).
1. **libretro-thumbnails** - no key; ROMs by system and No-Intro name (the file's own name, then the
   title with a region).
2. **ScreenScraper** - covers and text (synopsis, year, genre, publisher) by file name, size and
   system. Its API needs a developer identity: the player's (Settings → Games) or one the build
   carries from the repository secrets `SCREENSCRAPER_DEVID` / `SCREENSCRAPER_DEVPASSWORD`; the
   player's own account raises the allowance. Asked at about one request a second.
3. **TheGamesDB** - the player's key; asked only for what is still missing (a monthly allowance).

The system ids and libretro names are NX Redux's (nx-redux/nx-mobile, GPL-3.0, as this project).
Logins and keys are kept encrypted with the Android keystore (`DiscoverSources.secret`). A game every
service missed is not asked again for a week unless the player asks (Fetch art again).

## What is verified

- Unit tests: the system identification, the scan (a temporary folder tree), the emulator table and
  the libretro names (`domain/catalog/GameSystemsTest`), and the services' answers parsed from their
  documented JSON shapes (`ArtSourcesTest`), the posters' name matching, crop and answers
  (`PostersTest`).
- The built-in player's core per system and its touch layouts (no control off the screen or on another,
  on the Fold's two screens both ways round and a plain phone): `domain/emulation/BuiltInEmulationTest`.
- The whole app compiles and its tests run on CI. Nothing of this tab has run on a device yet: the
  emulator launches and the services' live answers are untested.
