# The looks (this fork)

The app has three looks, switched in one tap from the home's ⋮ menu or in Settings → Look. A look is a home, a
navigation, a Ports page, colours and type; the pages behind them (Builds, Community, Settings, a game's sheet) are the
same code and take the look's palette. The choice is `PrefsStore.look`; `NxLook` (`core/ui/theme/Look.kt`) is what the
screens read.

| Look | Home | Ports | Colours | Type |
|---|---|---|---|---|
| **Spotlight** (the default) | `SpotlightHome`: the focused game's art behind everything, its name large, every game in a strip of square tiles | `LookPorts`: the first game's key art across the top, cards of key art | the game's own: `LookColors` takes the art's strongest hue and makes it deep enough for white text | Figtree |
| **Shelf** | `ShelfHome`: cases, spines and cartridges on wooden shelves | the shop: every game a case on a plank with a paper tag | fixed (`ShelfRoom`) | Rubik |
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
