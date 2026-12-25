# The app (this fork): structure, navigation, budgets

How Marquee's own part of the app is put together. The homes and their drawing are in [LOOKS.md](LOOKS.md), the games in
[GAMES.md](GAMES.md), the ports page in [DISCOVER.md](DISCOVER.md), the engines in [ENGINES.md](ENGINES.md).

## Layers

| Package | What is in it | What it may know |
|---|---|---|
| `app/` | the root, the shell, the navigation, what lies over the pages | everything below |
| `feature/` | one package a page: its composables and its view model | `appstate`, `data`, `domain`, `core` |
| `appstate/` | state that lives as long as the app: the player's games, a build that runs, the environment | `data`, `domain`, `core` |
| `data/` | files, the network, the package manager; what was read is kept as state the pages observe | `domain`, `core` |
| `domain/` | rules in plain Kotlin, with no Android in them: they have the unit tests | itself |
| `core/` | pictures, files, clocks, the theme, the gamepad | itself |

Three processes: the app, `:play` (nx2arm's games) and `:retro` (the built-in player). A game that crashes takes neither
the app nor the other player with it.

## Where the player is

One stack of typed places (`app/nav/Navigator.kt`): `Home` is under all the others; `Games`, `Builds`, `Ports` and
`Community` replace each other over it; `Settings(section)` and `Help` open over whatever is there and Back returns to it.
The rules are `BackStack`, which knows nothing of Android and has its own test. The stack is kept over a turn, a fold and
the end of the process, as words (`Route.word`).

- `AppRoot` builds the parts once and hands them on. `AppShell` draws the stack in the look that is on: this is the only
  place where the looks differ in structure (sheets over the Switch 2 home, full pages over the other two).
- What lies over the pages (the environment check, a file to pick, a pack to import) is `Covers`: one at a time, by its
  name, not a flag for each.
- A notification, a shortcut and a widget name a place (`Launch(to, buildId, seq)`); nothing else can send the player anywhere.

A gamepad's B is the phone's own Back (`MainActivity.dispatchKeyEvent`): whatever can be left has a `BackHandler`, and needs
nothing else for the gamepad. The other keys come over `UiInput`; `OnNavKey(enabled)` takes them where the page is on top.

To add a page: a `Route`, a line in `PageOf` (`app/AppPages.kt`), and, if the look's navigation leads there, a `LookPlace`.

## Rules the code keeps

1. **Nothing on the main thread waits for a file, the network or another process.** What a page shows first comes from
   state that is already there; the rest arrives when it was read. State Compose reads is created on the main thread before the
   first page (`NxApp.warmCatalog`).
2. **A page reads only what it draws.** Something that ticks (a transfer, four times a second) is handed on as a function
   and read by the piece that shows it. Colours, sizes and offsets that move are read while drawing, not while composing.
3. **Pictures come from one place** (`core/image/Pictures`): in the graphics memory, a few decoded at a time, at the size
   they are drawn at, and gone when the app leaves the screen (`Offstage`): a game needs the memory more.
4. **A file is written whole** (`core/store/WholeFile`): beside the old one, then in its place. What changes often waits for a
   quiet moment (`Settling`) or for the app to leave the screen.
5. **Work that must go on with the screen off holds a wake lock** (`StayAwake`), in a foreground service with one
   notification of its own number, and lets go of it on every way out.
6. **What the player owns is never thrown away on a guess.** An empty answer from a folder, a server or an index is not a
   reason to forget games, art or play history.

## Budgets

On the phone this is made for (a Galaxy Z Fold 8, 120 Hz) and on the emulator of the build machine, which is slower:

| What | Phone | Emulator | How it is read |
|---|---|---|---|
| From the icon to the games on screen, cold | 500 ms | 900 ms | `Marquee/Logs/library.log`, the line `cold start:` |
| Main thread for a frame of a scroll | 95 % within 8.3 ms | 95 % within 8.3 ms | `gfxinfo framestats` |
| Longest hold of the main thread, back from a game | 100 ms | 100 ms | logcat, `Choreographer` |
| Memory on the home, 256 games (PSS, without the graphics memory) | 150 MB | 150 MB | `dumpsys meminfo`, after a collection |
| The pictures, in the graphics memory | 64 MB | 64 MB (it does not count them) | `Pictures.BUDGET` |
| Memory after leaving the app | 115 MB | 115 MB | the same |
| The home, untouched for half a minute | nothing drawn, no timer, no wake lock | the same | `gfxinfo` twice, `dumpsys power` |
| At a start on mobile data | the update check only | the same | the app's own log |

`.github/scripts/next_bench.sh` measures the base branch and this one on the same emulator with the same 256 made-up games
(a commit with `[bench]` in its message on `nx2marquee-next`). The numbers are in the job's log.

## Checks

| Where | What |
|---|---|
| `fork-compile.yml` | compiles, runs the unit tests: every push |
| `fork-next.yml` | the release build walked through in the three looks and four window shapes; `[before]`: the base branch too; `[bench]`: the measurements |
| `fork-engines.yml` | the engines' own code on an arm64 Android: a 3DS game built and played, a GBA and a DS game, the Switch 2 parts: `[engines]` on `nx2marquee-next` |
| `android-apk.yml` | the signed APK, and a smoke test of the built-in player on it: `nx2marquee`, or `[preview]` on `nx2marquee-next` |
| `fork-pocket-engine.yml` | the 3DS engine, compiled from its release's source with `pocket/engine`: called by the two above, kept until either is another |

By hand, with JDK 21, the Android SDK 37, NDK 29.0.14206865 and CMake 3.22.1:

```sh
git clone --recurse-submodules -b nx2marquee https://github.com/Garrietta/nx2marquee && cd nx2marquee/android
./gradlew :app:testDebugUnitTest -PnoPayload              # the unit tests
./gradlew :app:assembleRelease -PnoPayload                # the app as it is shipped, without the porting tools
cd .. && bash .github/scripts/themes_walk.sh android/app/build/outputs/apk/release/app-release.apk after   # on a running emulator (API 34, x86_64)
```

A build without the payload cannot port Switch games; everything else in it works. The full APK is made by
`packaging/android-apk/build_apk.sh release`, or by the workflow.
