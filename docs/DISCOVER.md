# Discover: the games you can port, and your files for them

The **Discover** tab (the second tab of the phone app, after the library; `feature/discover/`) lists
every game the porter knows — the rows of [PORT_CHECKLIST.md](PORT_CHECKLIST.md) — and every game
another native Android port plays (Marquee's port catalog, below), and ties the player's own game
files to them: the dumps on the phone, in the player's own Premiumize cloud and on
the player's own server. It is Marquee's library search and file linking (`Garrietta/ONE-Launcher`,
branch `marquee-redesign`) carried over to nx2Arm's catalog and look. The tab's code number stays the
last one (`Tab.DISCOVER`), so the numbers the notifications carry did not move; only the shown order
(`Tab.displayOrder`) puts it second.

The games already on the phone (ROMs, Android games, installed ports, nx2arm's builds) are on the
[Games tab](GAMES.md).

## What the page shows

- **The list**: every game, with its status dot (green playable, yellow work in progress or
  boots, orange experimental, grey profile only), its title ID, and a chip for every source that has
  a file for it. Search by name or title ID; filter by *All*, *Ported* (has an `android.tsv`), *Has
  files*, *Ready to port* (ported and a base game dump is somewhere).
- **The game**: its status and the checklist's facts, its files (base game, update, DLC; where
  each is; matched by title ID or by name), and the three things a port needs — the base game's dump
  on the phone, `prod.keys`, and the port on the Builds tab. A game already in the library has
  *Open in library*.
- On a wide window the list and the game sit side by side; on a narrow one (a phone upright, a
  foldable's cover screen) the list fills the page and the game opens over it, closed by its back
  arrow, the system back or the gamepad's back.
- **The actions**: *Download* fetches a file from a server or the cloud; *Unpack* takes the dumps out
  of a `.zip`; *Port* hands a dump on the phone to the Builds page as its target (the same door the
  library's build button uses). The gamepad works too: up/down walk the list, confirm takes the first
  action.

## Other systems' games (Marquee's port catalog)

Beside the Switch games nx2arm builds, the list holds every game Marquee lists: the native Android
ports of other systems' games — N64 recompilations, decompilations, PC source ports and the rest —
from the [Recompa](https://recompa.app) catalog (`https://recompa.app/index.json`, a GPL-3.0 index of
ports; it lists ports and never hosts game files) merged with Marquee's five curated ports
(`assets/discover/ports_curated.json`), grouped into games by title and platform, emulators left out.
`data/ports/PortCatalog.kt` keeps the index on disk with its ETag and asks for a newer one at most
twice a day (every time the player taps refresh); with no network and no kept copy the curated ports
are the catalog.

- **Matching is Marquee's own**, copied into `domain/ports/` (`PortMatcher`, `GameExtensions`,
  `RecompaCatalog`, `Port`) with its tests, so a file lands on the same game in both apps: the file's
  extension must be a game file for the port's platform, a platform tag in its name (`(Wii U)`) must
  agree, and its name must hit the game's hints — or, for the many ports the catalog lists no formats
  for, a distinctive hint plus the 90% title-similarity gate (a *by name* match, labelled so).
- **The sources keep every system's files** now (`DiscoverFiles.keeps`): Switch dumps and zips as
  before, plus Marquee's game extensions and `.7z` / `.rar`.
- **The page**: platform chips under the search (all systems, the Switch first, then by size). A
  port's game shows its port type, its app (Open when installed, *Get app* otherwise), the player's
  files with Download (into `Download/nx2arm/<title> (<platform>)/`; a zip holding the port's file has
  that one file taken out, as Marquee does) and the catalog's own words on what the port needs.
- **Port apps** (`data/ports/PortApps.kt`): installed apps are found by the packages the catalog
  lists (the manifest's launcher `<queries>`); *Get app* downloads the fork's latest release APK, checks
  it against the catalog's SHA-256 when it gives one, and hands it to the system installer
  (`REQUEST_INSTALL_PACKAGES`, which the player allows once in the system settings). A fork with no APK
  in the catalog opens its GitHub releases page instead.
- **Ready**: a port's game is ready when a file for it is in a source; on the *Ready* filter and the
  library's shelf it sits beside the Switch games ready to port.

## The same files elsewhere in the app

The sources are read once (`DiscoverViewModel`, shared by the whole main screen) and shown where the
player already is, not only on the Discover tab:

- **Library**: a *Ready from your sources* shelf under the selected game (one line above the details
  on a short window, such as a phone on its side): the Switch games not yet in the library that have
  an Android profile and a base game dump in a source, then the other systems' games with a file in a
  source. A Switch tile ports a dump on the phone in one tap or downloads one; a port's tile plays
  (app and file on the phone), gets the app, or downloads the file. An empty library shows the shelf
  too.
- **A game's panel** (the library's details): the game's files from the sources — the base game,
  its update and DLC — with the same Download / Unpack / Port buttons and their progress.
- **Builds**: *From your sources* under *Start a port*: the same ready Switch games (only the ones
  with an Android profile: the others cannot be built), so a port can start without browsing the
  phone for the file. *Browse games* (the old *Game list*) opens the Discover tab on the Switch.
- **The top bar**: a downloads chip while anything downloads (tapping it opens Discover), and a line
  per download in the activity bar under it. A download that lands or fails is said once, wherever
  the player is.
- **Settings → Game sources**: where the sources are added and removed (below).

## Sources

In **Settings → Game sources** (the Discover tab's tune button opens it). Everything is the player's
own; nothing is prefilled.

| Source | What is read | Kept where |
|---|---|---|
| Your server | A standard HTTP directory listing (Apache `mod_autoindex`, nginx `autoindex`, Python's `http.server`) and its subfolders (3 levels, 60 pages at most), or a JSON file list. Optional HTTP Basic auth. | The URL and user in the app's prefs; the password encrypted with a key of the phone's keystore |
| Premiumize | The files already in the player's own cloud (`/item/listall`), and one file's link (`/item/details`) right before its download. No transfers, no cache search, no hoster links. | The API key, encrypted the same way |
| This phone | The downloads folder (always), and any folder the player adds (4 levels down). | The folder list in the app's prefs |

The JSON file list is the shape Marquee reads (and its `json-adapter.py` writes):

```json
[
  {"name": "Celeste [01002B30028F6000][v0].nsp", "url": "files/Celeste.nsp", "size": 1234567},
  {"name": "Something", "url": "magnet:?xt=urn:btih:…", "kind": "magnet"}
]
```

`name` and `url` are needed (a relative `url` resolves against the list's own address); `size` and
`kind` are optional, other fields are ignored. A **magnet entry** (`kind: "magnet"`, or a `magnet:`
URL) whose name is a game file's is matched to games like a file — by its name alone, as Marquee
does — and listed on the game's page under *Magnet links* with **Copy**, which puts the link on the
clipboard for the player's torrent app. It is never downloaded here (the app is not a torrent
client); it counts for the *Has files* filter, not for *Ready*. A JSON object (a catalog
feed) or a web page that is not a directory listing is refused, with the reason shown on the source.

Plain `http://` is allowed (the manifest's `usesCleartextTraffic`): a home server usually serves it.

## Matching (`domain/discover/`)

1. A file has to be a dump: `.nsp`, `.nsz`, `.xci`, `.xcz` — from its name or its URL — or a `.zip`.
2. **By title ID** when the name carries one: the update's ID (`…800`) and a DLC's (`…+0x1000+n`)
   lead back to the base game by clearing the low 13 bits. An ID that is not in the list matches
   nothing.
3. **By name** otherwise: the title's words on both sides (tags in brackets and parentheses, the
   extension, accents and dump noise dropped; numbers and roman numerals kept, so *Bayonetta 2* is not
   *Bayonetta 3*). The shared words must explain 90% of the smaller title, two words must be shared
   (or all of the game's), the two titles must be at least half the same words, and only the
   best-scoring games keep the file. A region tag on the file picks the regional release
   (*Unicorn Overlord (Asia)*) when it can.
4. The same file in several places is shown once: the phone's copy, then the cloud's, then the
   server's.

A by-name match is labelled as one; the porter's own read of the dump (the Builds page) is what says
which game it is.

## Downloads

A file goes to `Download/nx2arm/<Game name> [<title ID>]/` when the app has the all-files access (the
app's own external folder otherwise): one folder per game, so the base game, its update and its DLC
sit side by side where the porter looks for them. The bytes land in a `.part` file that is put in
place only when whole; a transfer that is cut off resumes where it stopped (a `Range` request, three
times). A downloaded `.zip` is unpacked into the same folder and removed. A foreground service
(`DownloadService`) keeps the process alive while anything is downloading, with the progress in its
notification.

## Window sizes (foldables)

The main screen turns with the phone (`android:screenOrientation="fullUser"`; the game's own screen
keeps its landscape) and lays out by the window's size, not the device:
`core/ui/layout/WindowLayout.kt` reads the window (`ProvideWindowLayout`, at the app's root) and the
screens ask it (`LocalWindowLayout`). Width and height classes break at 600 / 840 dp and 480 / 900 dp.
A fold, unfold or turn only lays the screen out again (the activity's `configChanges`), so nothing is
reloaded.

| Window (Galaxy Z Fold 8, about) | What changes |
|---|---|
| Cover, upright (475 x 750 dp) | Tabs in a bottom bar; the top bar keeps the title, the environment dot and a *More* menu (import, refresh, FAQ). Discover shows one pane at a time; a game's panel, the settings' sections (as a scrolling row) and the source fields go full width. The assistant opens as a full page. |
| Cover, on its side (750 x 475 dp) | Tabs in the top bar, labels smaller, the rest in *More*. A short window: the library's ready games as one line. Discover in two panes; the assistant still a full page. |
| Inner, upright (700 x 930 dp) | As on the cover's side, but tall: the library's shelf under the selected game. The community's cards in one column. |
| Inner, on its side (930 x 700 dp) | The assistant as a side drawer, the community's cards in two columns, the builds and settings pages capped at a reading width and centered. The clock and the top bar's own buttons return from 1000 dp up. |

The assistant's chat page no longer forces portrait: on a wide window it keeps a reading width
(820 dp), centered. `WindowLayoutTest` pins each posture's decisions.

## Building this fork

This fork is its own app, so it installs beside the official nx2arm: the id is `com.nx.arm.marquee`
and the home screen calls it **nx2marquee**. Every build is signed with the fork's key,
`android/signing/nx2marquee.p12` (a PKCS#12 keystore, alias `nx2marquee`, its key encrypted with a
random password), so each build installs over the one before it. The password is not in the
repository: it is the repository secret `NX2A_KEYSTORE_PASSWORD`, and a build without it stops rather
than ship an APK signed with a throwaway key.

A push of the `nx2marquee` branch (or *Run workflow* on the *Android app* workflow) builds the APK;
it is the run's artifact `nx2arm-android-apk`. A push also replaces one pre-release of the fork,
tagged `nx2marquee-build`, with the APK (`nx2marquee-build-<run number>.apk`) and a `Build: <run
number>` line in its notes — the in-app updater's source (the same scheme as the owner's Haven app).
The run number is stamped into the app (`BuildConfig.FORK_BUILD`, from `NX2A_FORK_BUILD`; 0 for a
build made anywhere else), and *Check for updates* in Settings — and a quiet check at every cold
start — offers a build with a higher number: **Update** downloads it (checked against the digest
GitHub gives), and the system installer installs it over this one (same key). `domain/ForkBuild.kt`
reads the release; when GitHub's API limit for the network is used up it reads the release's asset
page instead. The tag is not a version tag (`v*`), so it starts no release build; issues and case
files still go to the upstream project.

The assistant's floating button (and its intro popup) is off in this fork: `agentButton` in
`app/AppRoot.kt`. The fork's app keeps the upstream's version name, so it
takes its game profiles package from the upstream release of that version.

## What is verified, and what is not

- Unit tests cover the catalog, the title IDs, the matching, the listings and the file names
  (`android/app/src/test/java/com/nx/android/domain/discover/`); every one of the checklist's 217
  games matches a file named after it, and only regional twins share a file.
- Marquee's own matcher, extension and catalog tests run against the copied code
  (`android/app/src/test/java/com/nx/android/domain/ports/`), with new ones for the grouping, the
  linking and the org.json reader. The live Recompa index has not been read by the app on a device.
- The directory-listing parser was run against a real Python `http.server` page.
- The whole app compiles in Gradle and its unit tests run there: the fork's *Compile (fork)*
  workflow (`./gradlew :app:testDebugUnitTest -PnoPayload`) on every push of `nx2marquee` or
  `nx2marquee-wip`, and the APK on a push of `nx2marquee`.
- The window layouts were reasoned from the Fold 8's screen sizes and pinned in unit tests; they
  have not been looked at on a device, and nothing of this page has run on a device yet.
