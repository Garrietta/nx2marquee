# The Handheld look (this fork)

The phone laid out as a handheld console: the games above, the controls under the thumb. It is the app's fourth look
([LOOKS.md](LOOKS.md)) and the default on the branch `nx2marquee-next`.

## The idea

A launcher is opened to play something, most often the same thing as yesterday, one-handed. So the home is not a set of tabs with
a list in each: it is **one line of shelves, ordered by how far a game is from being played**, and **one control** that both chooses and acts.

- **Every game is one box**, whether it is on the phone, on the RomM server, waiting to be built or not owned yet. Light says how far
  it is: a lit box plays now, a dark one does not yet, and one that is on its way fills with light from the bottom.
- **The stick** (`feature/handheld/StickKnob.kt`, `domain/line/Stick.kt`): slide it sideways for the next game, up or down for the next shelf, hold
  it far out to run. Push it, and the game under it does the one thing that makes sense: Play, Get, Build, Install, Stop, Go on.
- **Nothing is lost by leaving it**: every box, shelf label and key is a plain button too, for a finger, a gamepad or TalkBack.

## The line

`domain/line/LineMaker.kt` puts every game on its stops, from what the parts of the app know (`appstate/GameLine.kt` gathers it off the main thread):

| Stop | What stands there | A push |
|---|---|---|
| Now | what was played last, what is ready and new | Play |
| Ready | all that plays now, a shelf a console | Play |
| Coming | downloads and builds under way | Stop, or Go on |
| One step | a file on the server, a game to build, an app to install | Get, Build, Install |
| All | everything, with what is missing for the rest | what it is, or "Needs" |

A game that becomes ready moves by itself; the stick stays on it (`Line.after`). `Spine.kt` is the line's index: the shelf's own spine down the
side, tapped or run along with a thumb. The workbench (`Workbench.kt`) at its foot holds all that is not a game: builds, the shop, sources, settings, help.

## The deck

- **The title plate** is in the game's colour, and the title's width is fitted to it (`core/design/Plate.kt`: Anybody's width axis, 50 to 150).
- **Find** (`Finder.kt`, `domain/line/Keypad.kt`): a twelve-key pad. Each press narrows the boxes above at once; keys that lead nowhere go dark, so
  two or three presses reach a game among hundreds. The phone's own keyboard is one key away.
- **Turn over** (`BoxBack.kt`): the box is turned round, and its back has what a box's back has, with the game's own actions on it.
- Unfolded (from 680 dp wide, wider than tall) the deck stands at the side with the picked box large. Left-handed puts it, and the spine, on the other side.
- A gamepad does the same without a mode: the arrows are the stick, A pushes, X finds, Y turns over, L and R go a stop along.

## The design system (`core/design`)

| | Day | Night |
|---|---|---|
| Shell, the body | #CDCAC2 | #1E2440 |
| Well, sunk: it holds things | #B4B0A5 | #141930 |
| Key, raised: it can be pressed | #E6E3DC | #303962 |
| Print, all that is written | #232B52 | #E9E6DF |

- Two inks that change places at night. The only other colour on screen is the picked game's: the knob, the plate, the glow behind its box.
- Print is 6.3:1 or more on every surface, the softer print 4.7:1 or more on the shell and the keys.
- Type: Anybody for names and labels, Figtree for sentences (both under the SIL Open Font License, `assets/licenses/`).
- Motion clicks like a detent and never floats: press 90 ms, move 190, open 260, turn 420 (`Detents.kt`); each has its own tick in the hand (`Feel.kt`).
- Spacing 4, 8, 16, 28. Everything that is pressed is 44 dp or more. A box is never resized for a grid: 1.1 dp a millimetre of the real one ([LOOKS.md](LOOKS.md)).

## Where the code is

```
app/            AppRoot: setup or the look's shell, and what covers the screen
  nav/          Route, BackStack (saved with the process), Navigator: the app's one navigation graph, in every look
  Shell.kt      what a page may ask of the app; ShellEvents: notifications, finished ports
  AppPages.kt   a Route's page, each with a view model of its own, made when it is opened
  HandheldShell.kt, ClassicShell.kt   the new look, and the three older ones
  Covers.kt     whole-screen covers: file picker, logs, drivers, checklist
appstate/       GameLine, PlayerGames, CatalogState, PortState...: one owner a fact, application-wide
core/design/    the design system above
domain/line/    the line, the stick, the keypad: plain Kotlin, tested without a phone
feature/handheld/   the home
```

Rules that keep it fast, each from a fault that was found:

- Nothing reads a file, asks Android or sorts the library while drawing: `GameLine` hands the screen a finished list.
- A number that changes often (a download's bytes) is read where it is drawn, by a function, never by the page.
- What a shelf's boxes are given stays the same object as long as it says the same (`Settling`, `Cells`), so a change redraws one box.
- State that Compose reads is made on the main thread before the first composition (`NxApp.warmCatalog`).

## Budgets

| | Budget | How it is measured |
|---|---|---|
| Icon to first shelf | 500 ms on a Fold 8, 900 ms on the CI emulator | `am start -W`, middle of 12 |
| Main thread per frame, scrolling | 8.3 ms for 95% of frames (120 Hz) | `dumpsys gfxinfo <app> framestats` |
| Memory on the shelf, 256 games | 150 MB PSS; 115 MB after leaving | `dumpsys meminfo` |
| Back from a game | no frame over 100 ms | `Choreographer` in logcat |
| Idle | no timer, no transfer, no wake lock | `dumpsys batterystats`, `dumpsys power` |
| Network at a start | nothing on mobile data but the update check | `GameArt` and `BoxScans` ask for Wi-Fi first |

`.github/scripts/next_bench.sh` measures them on an emulator beside the build the branch started from, `next_walk.sh` walks the screens;
both run by `.github/workflows/fork-next.yml`.
