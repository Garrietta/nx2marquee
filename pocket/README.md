# Pocket Native, inside Marquee

nx2marquee carries **Pocket Native** ([whovian64/pocket-native](https://github.com/whovian64/pocket-native); MIT, its
multiplayer code GPL-3.0) as its 3DS recompiler: a 3DS game's page in the library has **Build**, and once a game is built Play
starts it natively, without the emulator, with one big screen, and the Pokémon games as if they were made for one ("Made for one
screen" below). The queue, the progress and what to do about a stopped build are on
Marquee's own pages (docs/ENGINES.md). Pocket Native's own pages (a game's cheats, mods, textures, buttons and saves) open from
there.

## What is here

| Where | What |
|---|---|
| `release.properties` | The release embedded: its tag and commit, and its APK's URL and SHA-256 |
| `src/` | That release's Java, unchanged but for `patches/` |
| `patches/` | nx2marquee's changes to it, applied in order (see below) |
| `engine/` | nx2marquee's changes to the engine itself, which is Rust, and `build.sh`, which compiles it with them |
| `gen/` | `Release.java`, and the games of the release's compatibility list as an asset, both generated |
| `embed/` | Marquee's side: `PocketEmbed` (the folders, the screens, the built games, starting and stopping builds), `PocketJob` (the queue, small files both processes read), `Start` (the way into a game), and their words |
| `mark.alpha` | Marquee's gamepad, drawn from `ic_stat_marquee.xml` at the size of the engine's own logo: two 16-bit numbers, its width and height, then a byte a pixel |
| `AndroidManifest.xml` | The release's manifest as a library's |
| `LICENSE`, `CREDITS.md`, `OFL.txt` | The release's own |
| `update.py`, `stage.py` | Vendors a release; takes its compiled engine and assets out of its APK for ours |

The library module is `android/pocket` (namespace `io.github.pocketnative`, Pocket Native's own).

The engine, `libpocketnative.so`, is compiled from the release's own source, at the commit in `release.properties`, with the
patches in `engine/`: `engine/build.sh` does it as its makers do, and the workflow `fork-pocket-engine.yml` runs that for the
workflows that build the app, once for each release and change. The assets (the games' profiles, the Turnip driver,
libadrenotools) come from the release's APK: `stage.py` checks its SHA-256 and stages all of it in
`packaging/android-apk/.cache/pocket`. Without `--engine` it takes the release's own engine too, which works the same but for the
screens: the small one is always there, in every game. A build with neither compiles and offers nothing that works.

## What is changed

In the engine's source, by `engine/`:

- `0001-the-small-screen-comes-and-goes`: with one big screen, the other can be there only while something new is on it ("One screen"
  below). The engine's own ways are all still there, and are its defaults. No touch controls lie over a keyboard any more.
- `0002-made-for-one-screen`: some games are played as if they had been made for one screen ("Made for one screen" below). Code of
  FullDex's and Ropeaway's is in it, so it is under the GPL-3.0, and the engine as Marquee builds it is too. It also puts a game's
  menu and a keyboard up again when the phone is folded, unfolded or turned while one is open: the engine left them stretched. It
  fills a display that is nearly the top screen's shape, as a folded one is, to its edges. And the frame rate and the time are at the
  top while the touch controls are up, rather than over their buttons.
- `0003-some-rows-of-a-drawing-cleared`: a fault of the engine's that made Ultra Sun's and Ultra Moon's picture flash with its speed
  hacks on. What it was, and the test for it, are in the patch.
- `0004-phones-newer-than-the-list`: a phone whose processor the engine doesn't name was taken for a slow one, and so started at the
  3DS's own resolution with those speed hacks. The ones since are listed, and what comes after them is as good as they are; the newest
  start at three times the resolution, and a heavy scene no longer takes it below two. Settings from before are raised once.
- `0005-no-picture-without-what-was-drawn`: on an Adreno 8xx the Vulkan driver is told to draw straight to memory (`TU_DEBUG=sysmem`),
  and a picture that is presented again isn't copied to the display's side again. The first was meant against the flashes there, and
  wasn't what they came from: that is `0008`.
- `0006-a-menu-to-touch`: a game's menu is a sheet for a finger ("The menu" below) wherever there is a screen to touch.
- `0007-pictures-between-from-real-ones`: where a game's pictures are shown more often than it draws them, each picture between two is
  made of pieces of those two, moved to where they are by then. The engine's way was for pictures of the console's size: at several
  times that the thin lines around characters were half as dark, in pieces or gone in all but every fourth picture, and flickered.
- `0008-clears-drawn`: on an Adreno 8xx a buffer is cleared by drawing over it. The Vulkan driver's own clears went missing there for
  whole pictures on end, on a Galaxy Z Fold 8, which flashed. OpenGL ES draws on such a GPU now unless Vulkan is chosen, for the same
  reason: nobody has seen yet that Vulkan is right there with this.
- `0009-a-glow-as-soft-as-the-consoles`: Sun, Moon and the Ultra games lay a small soft picture of a scene over it as its glow. Drawn
  ten times the size that was sharp, and there were faint second copies of heads and doors beside them.
- `0010-what-jumps-in-one-piece`: somebody who leaps or turns around, or a health bar that goes, can't be followed from one picture to
  the next, and was in scraps in those between. All of it is as one of the two pictures has it now, while the rest goes on.
- `0011-as-large-as-is-of-use`: a game is drawn a quarter larger than the display shows it at most, and only up to 6.5x of that,
  whatever is set, and smaller for as long as the GPU can't keep up or the phone is warm. Ten times the console's size was four times
  the work for a folded phone, and at 120 pictures a second it was late for them.
- `0012-an-item-is-no-move`: the page of an item in a battle's bag, in Ultra Sun and Ultra Moon, was taken for the moves and cut apart.

In the compiled engine, by `stage.py`, each in place and at its own length:

- **The logo is left out**, as its licence asks of anyone but Pocket Native itself: Marquee's gamepad is in its place.
- It loads `libadrenotools.so` under another name: Marquee carries another build of that library.

In the Java, by `patches/`:

- `0001-a-folder-of-its-own`: everything of the engine's is in one folder of Marquee's storage, and its games in one place.
- `0002-names-beside-the-other-engines`: its processes, its notification and its channel have names nothing else in Marquee has.
- `0003-marquee-queue`: the build service works through Marquee's queue, says how it goes in the queue's files, and puts each game
  in its place itself. Nothing is fetched over plain http, which leaves out the one thing the kit would ask Nintendo's servers for.
- `0004-what-marquee-does-itself`: its Build page, its updates and its app shortcuts are Marquee's.
- `0005-started-again-by-marquee`: Reset in a game's menu goes through `Start`.
- `0006-the-whole-display`: held sideways a game is on all of the display, the camera's hole in it. Upright it starts under that.
- `0007-as-sharp-as-the-phone-is-strong`: the settings page shows the resolution a game starts at while none is picked, which the
  engine says now, rather than 1x for every phone.

## Where things are on the phone

| Where | What |
|---|---|
| `files/pocket/` in the app's storage | The profiles, the settings, the games' code, the queue, `aes_keys.txt` if the player gave one |
| `files/pocket/home/` | The folder the engine calls its own: `games/`, `roms/` and links to the ones below |
| `Marquee/3DS/` on the shared storage | `saves/`, `mods/`, `cheats/`, `textures/`, `amiibo/`, `filters/`: they stay when Marquee is uninstalled |
| `Pictures/Marquee/` on the shared storage | What **Save both screens** in a Pokémon game's menu makes: a picture of both screens as the game has them, with a note in the file of what the engine took them for and which textures they have |
| `Marquee/Logs/3ds-build.log` | The last build's log |

A build translates the game's code to the phone's own, without a compiler since 0.7.5: seconds for most games, and then the game's file is
copied where a copy is needed. What a build does not reach the engine translates as the game is played, beside the build's code.

A game's file is not kept twice: where the player's own is the one the engine would keep, byte for byte, `roms/` has a link to it.
An encrypted, installable or compressed dump needs the copy the build makes.

## The menu

**Menu** on the screen, Back, or L3 and R2 on a controller open it over a game that waits under it, and close it again; so does a touch
beside it. Held sideways it is at the right, clear of the camera's hole, with the game live beside it, and upright it comes up from
below, where it can be pulled down again.

| Page | What is on it |
|---|---|
| The first | Three saved states, the pages below, **Reset** and **Quit game**, which ask first |
| **Display** | Where the screens are and how they come and go, the resolution, a filter, the shape, what is over the game, what it is drawn with |
| **Speed** | The frame cap and what fills it, fast forward, and what may be left out while a scene is too much |
| **Controls** | The buttons on the screen, a controller's buttons, sticks and shortcuts, tilting |
| **This game** | Its options, cheats, mods, an amiibo, Play Coins |
| **Multiplayer**, **Advanced** | As the engine has them |

What a setting does is under its name, and it does it at once: a layout is seen beside the menu as it is picked. What the game takes up
only as it starts has the menu offer to start it again. A row that has too many choices to be beside each other has a page of them. A
controller goes through all of it, with a line around what it is on. The settings are the engine's own and are kept where they were
(`frontend/src/menu.rs`); how they are shown and touched is `frontend/src/menu/sheet.rs`, whose tests touch every row of every page.

## Made for one screen

Pokémon X, Y, Omega Ruby, Alpha Sapphire, Sun, Moon, Ultra Sun and Ultra Moon (and the hacks with a title ID of their own that are
made of them: X and Y Legacy, Rising Ruby, Sinking Sapphire, Prismatic Moon) are played as FullDex plays the DS games: the top
screen all the time, and of the touch screen only what there is to do with it. `[screens]` has `one_screen`, on
unless a player turns it off in the game's menu (**Made for one screen**), and `one_size`, how big the buttons are, in percent
(**Button size**). It takes the Overlay layout with `small_shows` other than `"Always"`, which is what `PocketEmbed` starts with;
the first start after an update from before it sets that once.

| On the touch screen | On the display |
|---|---|
| A battle's FIGHT, BAG, RUN and POKéMON, the ball thrown last, the weather, the Pokémon there are | Buttons over the battle at the bottom right, made of the game's own pictures and letters, in any language |
| The moves, Mega Evolution, Z-Power, Z-moves, targets, a move's details | The game's own buttons cut out along their edges, at the same place |
| Yes and no, or other answers, in a battle or as whether someone new gets a name | Bars over the message box, only as wide as what is written on them |
| The X menu | Its buttons at the right over the game on a dark panel, as many as there are yet, with L and R once it has another page |
| A page: the bag, a summary, the Pokédex, the map, the passport and whatever else fills it | The page with the top screen: side by side over the whole width of a display that is long, as a folded phone's, where the touch controls are seen through over them; one over the other between the touch controls on one that isn't. One that is fine without (the party) by itself, as big as it goes, unless the display is big enough for both |
| The PC's boxes, the options | The page, and of the top screen what it says about what is picked, at the side or at the foot, where that leaves the page bigger |
| The party, the bag and the move to forget in a battle, the keyboard, the Ride Pager, Quick Link | A card at the right over the game, which is seen beside it |
| What Rotom has to say, the Roto Loto, Festival Plaza's menu | A small card under the corner's mark, while the game goes on beside it. A touch on the mark makes it larger, and another sends it away until it is wanted again |
| Saving: the notebook, whether to, and that it is done | One card over the game, which is darker behind it, from the first to the last |
| A question that looks like none of these | A card over the game, the same way |
| The Rotom Pokédex and its map while walking about, a battle while a turn goes on, the title and what is picked there | Nothing |
| What isn't known | The small screen of "One screen" below |

X, Y, Omega Ruby and Alpha Sapphire have the same (`one/six.rs`): FIGHT, BAG, RUN and POKéMON, the moves with Mega Evolution, the
arrows of a Rotation Battle and SHIFT of a Triple one, the targets, two or three in a row, a battle's bag and party, and the X menu,
be there four buttons of it yet or six, are the game's own buttons cut out along their edges. A place with nothing on it isn't there, as
a move not learned yet or a party of one, and a button that ends where the touch screen does has an edge of its own there. What is
behind a pocket or someone of the party is cut out the same way in X and Y, six things with the arrows to more, one of them with what
it does, and what there is to do with a Pokémon. In Omega Ruby and Alpha Sapphire those pages are cut out by what is behind them
(`one/loose.rs`), whatever they have on them: that is the battle's commands, blurred, as the commands themselves say and what the bag
and the party leave free of it. What looks so on a page is left out, and so is a place with nothing on it, which that shows through;
the rest is over the battle as it is. A page with something else behind it is a card over the game.

The top screen has a bar at its foot under the X menu that says to look at the other one: the world goes on there as it was a moment
before, as dark as the game has made the rest. Omega Ruby and Alpha Sapphire ask the player's name on the top screen, and what they ask
is right over the keyboard. Nothing is there of the PlayNav or the PSS while walking about, but for the DexNav while a Pokémon is
searched for, in a small card. A photo spot's camera has both screens.

What the game's cursor is on has a gold edge. A touch goes to the button that is under it and nowhere else, and
one that is down while a menu changes touches nothing in the next. The corner at the top right, marked while the touch controls are
up, calls the touch screen while walking (small in the later four, then larger, then gone), and turns a page from by itself to beside
the top screen and back; so does the right stick, the touch cursor. In a battle it does the same while there is nothing to pick, and
is marked once that takes longer than a turn. The touch controls that lie under a menu are gone while it is there. Upright, a menu is
under the picture.

Between two menus nothing is there that the game only shows on the way: the empty battle from one of its menus to the next, its
commands once more after a move is picked, a page that goes dark or isn't lit yet. In X, Y, Omega Ruby and Alpha Sapphire the
commands, the bag and the party stay as they are until the menu they lead to is there. The top screen goes to its place beside a page
and comes back from it, and is never seen twice. The touch controls a menu lay over stay away until it is clear that no other comes.

What is on the touch screen is told by three things, each of which others found in the games themselves:

- **The textures the game draws with** (`engine/gpu/src/marks.rs`, `one/marks.rs`). A menu has one that nothing else has, in every
  language. The hashes, and what each is of, are FullDex's, whose emulator tells menus so in its next version (`emu3ds`).
- **Which of the game's program parts are loaded**, whose names are the same in every language and version: `Battle`, `Status`,
  `Zukan`, `Box` and so on (`PAGES` in `one/mod.rs`), with `Dll` before them in the older four.
- **Its picture**, read back as small as the console has it, thirty to seventy times a second (`one/alola.rs`, `one/six.rs`): which
  buttons a menu has, and what the cursor is on. The places and colors are FullDex's, Ropeaway's and usum-onescreen's contributors',
  measured on the English games.

What isn't known for a while goes to the small screen, so no game stops for it.

None of the games were at hand here: `one/tests.rs` has pictures drawn by hand for every one of these screens, and on every size of
display each button is where a finger on it touches the right place. How long each screen takes to give way to the next, and how the first
battle, the X menu, its pages and saving look, is held against a player's recordings of Ultra Sun's and Alpha Sapphire's first minutes.
How X's and Y's bag and party and what is behind them look, and how long they take, is as FullDex's code has it, and wasn't seen. Nor
was what is behind Omega Ruby's and Alpha Sapphire's: that is tried on pages drawn over what is behind the two in the recording. What a
player finds isn't right is best shown by **Save both screens** in the game's menu: the picture's comment has what the engine took them
for, and the size and the hash of every texture they were drawn with, which is what a screen that isn't known yet is added by.

## One screen

Any other game starts with the top screen across the display by itself. The touch screen comes up small in a corner while a game
shows something new on it, and goes again (`[screens]` in `settings.toml`, `PocketEmbed.setScreens`): the engine's own Overlay layout
with `small_shows = "Changes"`, a setting of `engine/`'s. L2 swaps the two, and the game's menu has the rest.

What brings it up, and for how long (`frontend/src/rest.rs` in the patch, with a test for each):

- Another picture on it, or another menu, and the same one again after it was dark or dim for a while, as a menu is when its turn
  comes. Not a map that scrolls as the player walks, a screen that fades out and in, or something that blinks: twenty times a second
  a small look at it is held against the ones before. A screen of one color is taken for one that is off.
- A button that changed some of it, as the next row of a menu does.
- A finger in its corner, which touches nothing in the game the first time, or the right stick, which is the touch cursor. With
  the touch controls up, a faint frame marks the corner while it is gone.
- It stays for six seconds of playing (`small_stays`), and five times as long while the player presses nothing: a menu is being
  read.
- What was there twice for nothing doesn't come up a third time: its time went by, or it went by itself, and the player did
  nothing with it. That is the picture a fight goes on under. One the player did something with, or called, comes up as before.
  This is kept while the game runs.

It is there all the time where it covers none of the game (upright, over the touch controls), while a keyboard or the game's menu
is up, and with the screens swapped. No rule fits every game: Marquee's page of a 3DS game and the game's own menu have the small
screen that is always there, and the menu has one that comes only when it is touched.

`PocketEmbed.arrange` sets the rest of it up for two hands, once, and only while there is no `touch.toml`:

- The corner is the top right. The engine's own is at the bottom, over the end of the line in every game with text there.
- The touch controls of a phone held sideways (`touch.toml`) leave that corner free. In the engine's own places the C-stick, Select and
  Start lie on the small screen, and so on the game's own touch buttons.
- ZL on the touch controls swaps the screens, as L2 on a controller does: ZL is off in the mapping of every game. The few games that
  know the New 3DS's ZL get it back in their menu, under Controls, Buttons.
- The clock over the picture is off.

## Updating to another release

```sh
git clone https://github.com/whovian64/pocket-native /tmp/pocket-native   # or fetch the tag into a clone
git -C /tmp/pocket-native fetch --depth 1 origin tag <tag>
curl -LO https://github.com/whovian64/pocket-native/releases/download/<tag>/pocket-native.apk
python3 pocket/update.py --repo /tmp/pocket-native --tag <tag> --apk pocket-native.apk
python3 pocket/stage.py --apk pocket-native.apk
```

The sources, `gen/` and `release.properties` are rewritten together. A patch that no longer applies, to the Java or to the engine,
stops the update, and an engine whose logo or library name is not where it was stops the staging. Before a changed patch goes in,
the engine's own tests run on any computer with Rust: `cargo test --workspace --features zakuro-gpu/gles`.
