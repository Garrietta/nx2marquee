"""How a game is started.

Every game has its own executable, in its own folder in the data directory (the game's
profile is compiled into it).  The runtime takes its data root from the environment and
reads the pack's own `env.txt` and `settings.txt` from there, so a game is started by
running that executable with the pack's folder as its working directory.

Two entries, one shared start.  The pack's folder holds two small scripts the launcher
writes:

  * ``run.sh`` — the ordinary desktop entry (the launcher's Run in the direct mode, the
    system app menu).  No video driver is pinned: SDL picks Wayland or X11 after the
    desktop it runs on.  The gamepad comes through SDL.  It does not touch the gamescope
    WSI switches — those belong to the gamescope entry alone.
  * ``run-gamescope.sh`` — the gamescope-session entry (a Steam shortcut, the launcher's
    Run in the DroidDeck mode).  A gamescope session (Steam Big Picture, DroidDeck's run
    mode) forces X11 for games, so this entry pins X11, and it is the only place the FROG
    WSI fallback lives: when gamescope's ``ENABLE_GAMESCOPE_WSI`` marker says the FROG
    layer is active for this client, the entry disables it (the display-timing path
    crashes it — see the run modes below).

Both end in the same line — ``DM_ROOT="$dir" exec "$exe" "$dir/mods"`` — so the data
root, the modules folder and the executable check exist exactly once; the gamescope
entry only sets its session environment and then execs the ordinary one.  The scripts
keep working when the folder is moved.

The host applies the pack's ``env.txt`` itself (``DM_ROMFS``, the shared fonts, the
rest — read from ``DM_ROOT``), so the launcher's job is the working directory, the
environment, the mods folder as argv[1], and a log file — one per run, under the data
directory: a launch that fails says so in there, nothing goes to /dev/null.

Run modes.  The launcher's Run has two modes, remembered per game:

  * ``desktop`` (the default, 「直接运行」): the ordinary entry, on whatever desktop the
    launcher is on.
  * ``droiddeck`` (「DroidDeck 运行」): the gamescope-session entry.  It is offered only
    when the launcher itself runs inside a gamescope session
    (``GAMESCOPE_WAYLAND_DISPLAY`` is set): the game then joins that session — no Steam
    needed.  Starting a fresh DroidDeck run-mode session from the desktop is the Android
    side's business (the session-switch request bridge); it is not something this script
    can do, so outside a gamescope session the mode is not offered.

One game runs at a time (the first version's rule): a second Run of a live pack is
refused with a clear message, and the launcher keeps the process handle so it can hide
itself while the game is up and come back when the game exits.  Games start in a session
of their own, so quitting the launcher never kills one.
"""
from __future__ import annotations

import os
import shlex
import subprocess
import time
from pathlib import Path

from launcher import settings
from launcher.library import GAMESCOPE_WRAPPER, WRAPPER, Game

MODS = 'mods'   # where the porter's data pack keeps the rewritten modules (porter/datapack.py); the host loads them from its argv[1]
LOGS = 'logs'   # under the data directory: one file per game run, kept (a failed launch says so in there)

MODE_DESKTOP = 'desktop'       # 「直接运行」: the ordinary entry, SDL picks the video driver after the desktop
MODE_DROIDDECK = 'droiddeck'   # 「DroidDeck 运行」: the gamescope-session entry, X11 pinned, the FROG fallback lives here
RUN_MODES = (MODE_DESKTOP, MODE_DROIDDECK)

ENV_GAMESCOPE_SESSION = 'GAMESCOPE_WAYLAND_DISPLAY'   # gamescope's own mark on the clients it runs

_RUNNING: dict[str, tuple[subprocess.Popen, object]] = {}   # pack path → (process, log file); one game at a time


class NoExecutable(Exception):
    """The game has no executable of its own yet."""


class AlreadyRunning(Exception):
    """The same pack is already running (one game at a time)."""

    def __init__(self, game: Game):
        self.game = game
        super().__init__(f'{game.name} is already running')


def is_running(game: Game) -> bool:
    """The game's process from this launcher is still alive."""
    entry = _RUNNING.get(str(game.path))
    return bool(entry and entry[0].poll() is None)


def running_process(game: Game) -> subprocess.Popen | None:
    """The live process for this pack, or None."""
    entry = _RUNNING.get(str(game.path))
    return entry[0] if entry else None


def script_path(game: Game) -> Path:
    return game.path / WRAPPER


def gamescope_script_path(game: Game) -> Path:
    return game.path / GAMESCOPE_WRAPPER


def gamescope_session() -> bool:
    """Whether the launcher itself runs inside a gamescope session.

    gamescope marks the clients it runs with GAMESCOPE_WAYLAND_DISPLAY; a game started
    from here inherits it and lands in the same session.  This is the one honest signal
    that a DroidDeck run is possible — the actual session the child will join, not the
    distribution's name or a path that happens to exist."""
    return bool(os.environ.get(ENV_GAMESCOPE_SESSION))


def modules_path(game: Game) -> Path:
    """The folder the host loads the rewritten modules from: its argv[1].  DM_ROOT stays the pack's folder."""
    return game.path / MODS


def executable_in_pack(game: Game, exe: Path) -> str:
    """The executable's path from the pack's root (the manifest's ``host/dmhost`` keeps its folder)."""
    try:
        return exe.relative_to(game.path).as_posix()
    except ValueError:
        raise NoExecutable(f'{game.name}: {exe} is not inside {game.path}') from None


def write_script(game: Game) -> Path:
    """The ordinary desktop entry: the game with its data root, on the desktop's own session.

    No video driver is pinned — SDL picks Wayland or X11 after the desktop the game lands
    on, so a Wayland desktop is not dragged onto X11.  The gamescope-session entry is
    ``write_gamescope_script``'s; the two share every line but the session environment."""
    exe = game.exe_path
    if not exe:
        raise NoExecutable(f'{game.name}: no executable in {game.path}')
    if not os.access(exe, os.X_OK):
        try:
            exe.chmod(0o755)   # an earlier porter wrote the pack's executable without the bit; the script's check would turn it away
        except OSError:
            pass   # a pack the player cannot write: the script says so when it is run
    rel = executable_in_pack(game, exe)
    path = script_path(game)
    path.write_text(
        '#!/bin/sh\n'
        '# Written by the launcher: it starts this game with its data root.\n'
        '# This is the ordinary desktop entry (the launcher\'s Run in the direct mode, the\n'
        '# system app menu): no video driver is pinned, SDL picks Wayland or X11 after the\n'
        '# desktop. The gamescope-session entry is run-gamescope.sh beside this script.\n'
        'dir=$(cd "$(dirname "$0")" && pwd)\n'
        f'exe="$dir"/{shlex.quote(rel)}\n'
        '[ -x "$exe" ] || { echo "this game has no executable" >&2; exit 1; }\n'
        f'[ -d "$dir/{MODS}" ] || {{ echo "this game has no {MODS} folder" >&2; exit 1; }}\n'
        'cd "$dir" || exit 1\n'
        # The gamepad comes through SDL (the desktop's own, or the Steam Virtual Gamepad);
        # an explicit DM_PAD_BACKEND from the caller (the evdev diagnostics) still wins.
        'export DM_PAD_BACKEND="${DM_PAD_BACKEND:-sdl}"\n'
        f'DM_ROOT="$dir" exec "$exe" "$dir/{MODS}"\n',   # the host's argv[1] is the folder with the rewritten modules
        encoding='utf-8',
    )
    path.chmod(0o755)
    return path


def write_gamescope_script(game: Game) -> Path:
    """The gamescope-session entry: the same game, started for a gamescope session.

    A gamescope session — Steam Big Picture, or DroidDeck's run mode — forces X11 for
    games (droiddeck-session exports SDL_VIDEODRIVER=x11); so this entry pins X11 and
    clears WAYLAND_DISPLAY, exactly as the session itself does.  The shared start (the
    executable, the modules folder, DM_ROOT) stays in run.sh — this script only sets the
    session environment and execs it, so the two entries can never drift apart."""
    write_script(game)   # run.sh beside it, current: the shared start lives there
    path = gamescope_script_path(game)
    path.write_text(
        '#!/bin/sh\n'
        '# Written by the launcher: it starts this game for a gamescope session (a Steam\n'
        '# shortcut, or the launcher\'s Run in the DroidDeck mode). The shared start is in\n'
        '# run.sh beside this script; only the session environment differs here.\n'
        'dir=$(cd "$(dirname "$0")" && pwd)\n'
        # gamescope sessions force X11 for games (droiddeck-session does the same for the
        # Steam client itself): say it here so the window is X11 however the script started.
        'export SDL_VIDEODRIVER=x11\n'
        'export XDG_SESSION_TYPE=x11\n'
        'export DM_PAD_BACKEND=sdl\n'
        'unset WAYLAND_DISPLAY\n'
        # Under gamescope the FROG WSI layer dies on the display-timing path
        # (VK_GOOGLE_display_timing + FROG: VK_ERROR_SURFACE_LOST_KHR / SIGSEGV within a few
        # frames — the investigation is in my-docs/armlinux/10). ENABLE_GAMESCOPE_WSI is
        # gamescope's marker that the layer is active for this client: only then skip it and
        # let Mesa's own xlib WSI (DRI3 over Xwayland) present. It is never set here — the
        # session's own state decides.
        '[ "$ENABLE_GAMESCOPE_WSI" = 1 ] && export DISABLE_GAMESCOPE_WSI=1\n'
        'exec "$dir"/run.sh\n',
        encoding='utf-8',
    )
    path.chmod(0o755)
    return path


def environment(game: Game) -> dict:
    """The environment the runtime is started with.

    The launcher's own payload path (pylibs: its Qt, its ABI modules) is dropped — the
    game runs on the machine's own loader, libc, SDL3 and Vulkan, exactly as the pack's
    run.sh does it on the container. The desktop's display stays: the game window comes
    up on the same screen the launcher is on."""
    env = dict(os.environ)
    for gone in ('LD_LIBRARY_PATH', 'LD_PRELOAD', 'PYTHONPATH', 'PYTHONHOME',
                 'PYTHONUNBUFFERED', 'QT_QPA_PLATFORM'):
        env.pop(gone, None)
    env['DM_ROOT'] = str(game.path)
    return env


def start(game: Game, mode: str = MODE_DESKTOP) -> subprocess.Popen:
    """Start the game with one of the two entries.  One per pack: a second run of a live
    game raises AlreadyRunning.  stdout+stderr go to a log file under the state directory
    (one per run, kept — a launch that failed says so in there).

    The entry's script is (re)written every time: it is cheap, it self-heals a pack whose
    script an older launcher wrote, and the script stays the one place the start lives."""
    if is_running(game):
        raise AlreadyRunning(game)
    if mode == MODE_DROIDDECK:
        script = write_gamescope_script(game)
    elif mode == MODE_DESKTOP:
        script = write_script(game)
    else:
        raise ValueError(f'unknown run mode: {mode!r}')
    log_dir = settings.STATE_DIR / 'logs' / 'games'   # XDG state: logs are reproducible run records, not data
    log_dir.mkdir(parents=True, exist_ok=True)
    stamp = time.strftime('%Y%m%d-%H%M%S')
    safe = ''.join(c if c.isalnum() or c in '-_.' else '_' for c in game.name) or game.title_id
    log = (log_dir / f'{game.title_id}-{safe}-{stamp}.log').open('wb')
    process = subprocess.Popen(
        [str(script)],   # the script execs the host with the modules folder as argv[1]; DM_ROOT is its own line
        cwd=str(game.path), env=environment(game),
        stdout=log, stderr=subprocess.STDOUT,
        stdin=subprocess.DEVNULL,
        start_new_session=True,
    )
    _RUNNING[str(game.path)] = (process, log)
    return process
