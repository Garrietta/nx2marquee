# The looks (this fork)

The app has three looks, switched in one tap from the home's ⋮ menu or in Settings → Look. A look is a home, a
navigation, a Ports page, colours and type; the pages behind them (Builds, Community, Settings, a game's sheet) are the
same code and take the look's palette. The choice is `PrefsStore.look`; `NxLook` (`core/ui/theme/Look.kt`) is what the
screens read.

| Look | Home | Ports | Colours | Type |
|---|---|---|---|---|
| **Spotlight** (the default) | `SpotlightHome`: the focused game on a lit stage, every game in one strip of icons | `LookPorts`: the first game's key art across the top, cards of key art | the game's own: `LookColors` takes the art's strongest hue and makes it deep enough for white text | Figtree |
| **Shelf** | `ShelfHome`: a bookcase with its lamps on, the games in it as their boxes at their real sizes | the shop: every game's box on a lit shelf with a paper tag | fixed (`ShelfRoom`) | Rubik |
| **Switch 2** | `SwitchRail`: a list of icons folded, a row of them unfolded, the picked one in the console's ring | the store ([DISCOVER.md](DISCOVER.md)) | Basic White or Basic Black | the phone's |

- **Navigation** (`LookShell`): the four places are at the foot, under the thumb, folded and unfolded; only a window under
  480 dp tall has them in its header. Spotlight: Home, Ports, Library (`GamesPage`: every game, with a search), Builds;
  Shelf: Shelf, Shop, Workshop, Settings; Switch 2 has its dock. The search in every look's header opens `GamesPage`.
  Community, RomM and the FAQ are in the menu.
- **Spotlight's stage** (`Stage`): folded, the game's art stands across the width without what is only a box's, its edges melting
  into a wash of its own colours; unfolded, the game's icon stands large in a beam of light, beside the words or over them; key
  art, which has no name or frame of its own, fills the stage in both, unless the player picked an icon: then that is the art.
  Nothing dims the art above the words. A swipe over the art goes to the next game.
- **Shelf's plan** (`domain/look/ShelfPlan.kt`): a console stands together, the last game played with its front out and the
  others spine out; the room left over on a shelf turns more of its games to their fronts; small consoles share a shelf, a
  long one runs on to the next. By console, by last play or by name: one menu in the header. On the folded phone the first
  shelf holds every game with the picked one at its left, front out, over the drawer with its name, Play and options; unfolded,
  the picked game stands in the niche at the right, over the same drawer.
- **Shelf's first shelf** (`PickedShelf.kt`, `domain/look/Ratchet.kt`): it moves as a ratchet does. A finger goes 44 dp from
  one game to the next, and the next takes over a little past half way. Each game ticks and turns from its spine to its front as
  it comes to the left end, and a flick runs on for up to 16, slower and slower. The shelf has no scroll place of its own: the turned boxes pull it to where it stands.
- **Shelf's materials** (`ShelfWood.kt`): the wall, the lamps, the planks, the drawer, the brass and the lacquer are gradients
  worked out once for a size (`drawWithCache`) and one picture of a board, `res/drawable-nodpi/maple.webp`. The board was
  drawn for this app from sums of waves; it meets itself at every edge, and each plank is cut from another part of it.
  The other pages' panels (`GlassPanel`) are slates in maple frames here: a look gives them a face with `LocalPanelFace`.
- **Type**: one scale for every page (`NxTypography`): titles 16 and 20 sp, text 14, notes 12.5, tags 11.5, and nothing to be
  read under that. A line that may not fit says itself shorter instead of being cut (`FirstFit`).
- **Switch 2's list**: every row is laid out as tall as a small tile. The one at the top grows out of its row and the rows
  under it move down by as much, both read from the scroll while drawing: a scroll lays nothing out again. The ring turns
  three times after a change of game and rests, so a phone left on the home draws nothing.
- **Gamepad**: the arrows walk the games, on to the places (down; up on a short window), and go on while they are held; A opens
  or plays, Start opens the options (up, down and A in them), X the search, L and R go through the places. In the library the
  arrows go from game to game. B is the phone's Back, everywhere. Only a real gamepad's arrows do this: a keyboard's are for
  text.
- **Checked** by `.github/workflows/fork-next.yml` (`themes_walk.sh`): the three looks walked through on an emulator, folded,
  unfolded both ways up and on their side, with made-up games, before and after a change. The fonts are under the SIL Open
  Font License (`assets/licenses/`).

## The icons

Spotlight and Switch 2 show a game as a console does: a square (or, in Settings, an upright one), its art edge to edge under a header in the
system's colours (`feature/look/GameTile.kt`). The Shelf shows boxes. A game has a picture for each, and they are picked apart: "Change icon" in
the two looks, "Change box art" on the Shelf, and a switch at the picker's top that goes from one to the other.

**The header** (`domain/look/SystemHead.kt`, drawn by `feature/look/IconHead.kt`) takes 15.5 % of the icon's width. It has the system's colours, its
name in one of seven letterings, and a small drawing of something of the machine: the two lines round a Game Boy's screen, the two screens of a
DS, the four buttons of a Super Nintendo pad, the vents of an Xbox. The drawings are plain shapes made for this app, and none is a maker's logo.
Small icons have the short name ("GBA"). A system nothing is known of gets its name on its box's colour. The letterings are cuts of free fonts
(`devtools/head_fonts.py`, `assets/licenses/heads-OFL.txt`).

**The art**, first one found:

1. the player's own icon (`IconPicture`, kept in `catalog/art` as `icon-*.jpg`, uncut) and the part of it they framed: one finger moves it, two
   fingers or a slider zoom it, and it always fills the icon. A picture with clear places (a logo, a figure cut out) stands on its system's
   colour, or on near white or near black where its outline would be lost on that; one that only lacks its corners goes on into them;
2. square art fetched on Wi-Fi: Nintendo's own square picture for a Switch game (by its title ID), SteamGridDB's for a game of the same name
   (with a key). A game the player picked a cover for keeps that one instead;
3. the game's cover as it was found, before it was cut to a poster;
4. an app's icon, its layers without the shape the phone cuts them to; then the name on the system's colours.

**A cover frames itself** (`domain/look/IconArt.kt`): the system's strip is cut off where it ends (found row by row, for some bow), and so are a
scan's plain frame, the black frame of a Super Nintendo box and the red tab of a Switch case. An icon's art is wider than what is left of most
boxes, so the window goes where most of the picture is: how much each row differs from its neighbours, less at the foot, where the age rating
and the makers' names stand, and no edge through a busy row, which would cut the name in half: where the header would, the window goes up to the
quiet place above the name, unless one at the foot would pay for it. Between two places as good the upper one is taken: most names stand at
the top. It was tuned on some six hundred scans of fifteen systems, shrunk as the phone shrinks them and looked through by eye: the names are
whole on nearly all of them; one that begins beside the wave of a Wii's strip, or that stands at the foot of a tall case under a large picture,
may lose a line. The Game Boys' strips are found on all 231 square fronts tried, and on one of the same 231 with
their strips cut off.
The result is kept in `catalog/icon-looks.txt`.

Icons are drawn from pictures of the very size they are shown at (`Pictures.part`): sharp, and a tenth of the memory of the whole cover.

## The Shelf's boxes

Every box on a shelf has the width, height and depth of the game's real retail box (`domain/look/BoxSize.kt`, in millimetres), all at one
scale: a Switch case is thinner and shorter than a Wii one, a Super Nintendo box lies on its side, a Game Boy one is square. A spine is as wide
as the box is deep. Every box is seen straight on, as on a shelf one stands before: its spine or its front, never both. The sizes are the North American
boxes'. An app never had a box: it gets a DVD case's.

| Measured | Source |
|---|---|
| Switch 105 x 170 x 10 | printables.com model 423359, duplication.ca |
| 3DS 133 x 121 x 10, Xbox 360 | duplication.com |
| DS, 14 deep | stoneagegamer.com |
| GameCube (a DVD case) 135 x 190 x 14, Nintendo 64, Game Boy, Virtual Boy | github.com/loociano/videogame-box-size-database |
| NES 128 x 179 x 24, Super Nintendo 179 x 128 x 31 | the "Game Box Dimensions" videos (NES, SNES) |
| Genesis, Master System, 32X, Saturn, Sega CD, Game Gear, 3DO, Atari | pacsam.ca (its protectors' inner sizes) |

The fronts' shapes were checked against a dozen scans a system (`LookTest`). Where no measurement was found (Famicom Disk System, Pokemon
mini, Lynx, Jaguar, Neo Geo Pocket, WonderSwan) the size follows the scans' shape.

What is on the front, first one found: a cover the player picked; a scan of the real box (`data/catalog/BoxScans.kt`, from
libretro-thumbnails; the names of its scans are in `assets/boxes`, one list a system, best region first); the home's own art; the app's icon;
the name. A picture that is a whole printed front covers it as the real sheet does: a scan, a picked cover of the box's own shape, or any
picture that has the system's strip printed on it. Its own shape may be off by up to a quarter: one in five of the Game Boy Advance's scans
is kept in 256 by 229, and that box is square. A front has its box's shape, so such a picture is squeezed back into it, by an eighth at most,
and what is over is cut (`BoxFit.stretch`). Any other art goes beside a strip made up here, or covers the front without one where it is too
wide for that place but not for the front. Art of quite another shape is shown whole on its own colours.

A Game Boy's printed strip is known by where it ends (`BoxWrap.printedOn`): it is as grey as many a cover, but only a strip has one edge
from top to bottom. Of 235 scanned fronts of the three systems 226 are known by it.

### How the sheet goes round the box

`domain/look/BoxWrap.kt` says, for each system, where its strip runs on the front, how large it is, its colours, the case's plastic, and
whether the spine follows the cover. The places and sizes are the parts that do not change over 12 to 48 scans of real fronts a system:

| Strip | Systems, and its share of the front |
|---|---|
| down the left | Game Boy 18 %, Game Boy Color 20 %, Game Boy Advance 22 %, DS 14 %, PlayStation 15 % |
| down the right | 3DS 11 %, Super Nintendo and Nintendo 64 18 % |
| across the top | GameCube 9 %, Wii 10 %, Wii U 9 %, PS2 9.5 %, PS3 9 %, PS4 11 %, PSP 6 %, Vita 8.5 %, Xbox 12 %, Xbox 360 12 % |
| none: a small tab | Switch, NES, and every system not listed |

The spine and the visible side take the cover's strongest colour (`LookColors.paint`, the system's strip left out of it), with a third of the
art's left edge mixed in from top to bottom, and the title in white or dark ink, whichever is readable. A strip across the top goes on over
the spine. Switch (red), Wii (white) and PlayStation (black) keep one spine for every game, as their real boxes do. The strips are plain
colours and plain words: none of the makers' logos are drawn.

`.github/scripts/boxes_smoke.sh` walks these pages on an emulator (branch `nx2marquee-boxes`).
