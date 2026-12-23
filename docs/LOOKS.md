# The looks (this fork)

The app has four looks, switched in one tap from the home's ⋮ menu or in Settings → Look. A look is a home, a
navigation, a Ports page, colours and type; the pages behind them (Builds, Community, Settings, a game's sheet) are the
same code and take the look's palette. The choice is `PrefsStore.look` (kept under `look.next`; the key of the builds before Handheld, `look`, still holds the older look last used, so going back to such a build finds it); `NxLook` (`core/ui/theme/Look.kt`) is what the
screens read.

| Look | Home | Ports | Colours | Type |
|---|---|---|---|---|
| **Handheld** (the default) | one line of shelves over a stick and keys ([HANDHELD.md](HANDHELD.md)) | the *One step* and *All* stops; the shop is on the workbench | two inks and the picked game's own | Anybody, Figtree |
| **Spotlight** | `SpotlightHome`: the focused game's art behind everything, its name large, every game in a strip of square tiles | `LookPorts`: the first game's key art across the top, cards of key art | the game's own: `LookColors` takes the art's strongest hue and makes it deep enough for white text | Figtree |
| **Shelf** | `ShelfHome`: the games' boxes on wooden shelves, at their real sizes | the shop: every game's box on a plank with a paper tag | fixed (`ShelfRoom`) | Rubik |
| **Switch 2** | the rail and the dock ([GAMES.md](GAMES.md)) | the store ([DISCOVER.md](DISCOVER.md)) | Basic White or Basic Black | the phone's |

- **Navigation** (Spotlight and Shelf, `LookShell`): the four places are in the header from 600 dp of width, at the foot
  on a narrower window. Spotlight: Home, Ports, Library (`GamesPage`: every game, with a search), Builds; Shelf: Shelf,
  Shop, Workshop, Settings. Community, RomM and the FAQ are in the ⋮ menu.
- **Spotlight's art**: a port's key art or a Switch game's store art fills the window; a cover is tall, so on a wide
  window it stands at the right and melts into a wash of its own colours. A swipe over the art goes to the next game.
- **Shelf's plan** (`domain/look/ShelfPlan.kt`): a console with a few games shows their fronts or cartridges, one with many
  shows spines; small consoles share a shelf, a long one runs on to the next. By console, by last play or by name.
  On the folded phone the first shelf holds every game with the picked one turned to its front; unfolded, the picked
  game stands in the panel at the right.
- **Gamepad**: the arrows walk the games, on to the places (up on a wide window, down on a narrow one), A opens or plays,
  Start opens the options.
- **Checked** by `.github/workflows/fork-looks.yml` (`looks_smoke.sh`): both looks walked through on an emulator, folded and
  unfolded, with made-up games. The fonts are under the SIL Open Font License (`assets/licenses/`).

## The Shelf's boxes

Every box on a shelf has the width, height and depth of the game's real retail box (`domain/look/BoxSize.kt`, in millimetres), all at one
scale: a Switch case is thinner and shorter than a Wii one, a Super Nintendo box lies on its side, a Game Boy one is square. A spine is as wide
as the box is deep; a box with its front out is turned a little, so that part of its depth shows on its left. The sizes are the North American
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
the name. A picture that is a whole printed front covers it as the real sheet does: a scan, a picked cover of the box's own shape, or found
art that has the system's strip printed on it. Any other art goes beside a strip made up here, and art of quite another shape is shown whole
on its own colours.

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
