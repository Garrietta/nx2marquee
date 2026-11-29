"""Where the launcher keeps its own settings.

The settings are a small JSON file in the user's config directory; a broken or missing
file means the defaults, never an error: a launcher that cannot start is worse than one
that starts with the wrong library path.
"""
from __future__ import annotations

import json
import os
import sys
from pathlib import Path

# The package's root: the folder the program runs from. Frozen (the AppImage), that is the
# folder holding the executable, and nxnative/, porter/ and the payload sit beside it --
# __file__ is inside the PyInstaller bundle there (_internal/), one level too deep to find
# any of them. From a checkout it is the repository root, one level above launcher/.
PACKAGE_ROOT = (Path(sys.executable).resolve().parent if getattr(sys, 'frozen', False)
                else Path(__file__).resolve().parent.parent)

CONFIG_DIR = Path(os.environ.get('XDG_CONFIG_HOME') or (Path.home() / '.config')) / 'nx2a'
SETTINGS_FILE = CONFIG_DIR / 'launcher.json'
SOURCES_FILE = CONFIG_DIR / 'sources.json'   # every game's last port (title ID → {source, options})
DATA_DIR = Path(os.environ.get('XDG_DATA_HOME') or (Path.home() / '.local' / 'share')) / 'nx2a'
DEFAULT_LIBRARY = DATA_DIR / 'library'
DEFAULT_WORK = DATA_DIR / 'work'        # porter's unpacked resources; the games' RomFS lives here (referenced, not copied)
STATE_DIR = Path(os.environ.get('XDG_STATE_HOME') or (Path.home() / '.local' / 'state')) / 'nx2a'   # logs

LANGUAGES = ('zh', 'en')

DEFAULTS = {
    'library': str(DEFAULT_LIBRARY),   # where the ported games live, one folder each
    'work': str(DEFAULT_WORK),         # porter's unpacked resources; a pack's env.txt points here (DM_ROMFS)
    'language': 'zh',
    'ui_scale': 1.0,        # the player's own multiplier on top of the automatic one
    'porter_dir': '',       # where the porter package is; empty = the checkout next to this launcher
    'firmware_name': '',    # the imported firmware zip's name ('' = none); the files live in DATA_DIR/firmware
    'run_modes': {},        # title ID → the Run mode the player picked for that game ('desktop' / 'droiddeck')
}

RUN_MODES = ('desktop', 'droiddeck')   # launch.MODE_DESKTOP / MODE_DROIDDECK; kept here so settings needs no import
DEFAULT_RUN_MODE = 'desktop'


def load() -> dict:
    """The settings, with the defaults filled in for whatever is missing or broken."""
    settings = dict(DEFAULTS)
    # A fresh mapping every load, on every path (the missing-file early return too):
    # DEFAULTS' own dict must never be handed out, or a run-mode pick would mutate the
    # defaults and leak into every later load().
    settings['run_modes'] = dict(DEFAULTS['run_modes'])
    try:
        data = json.loads(SETTINGS_FILE.read_text(encoding='utf-8'))
    except (OSError, ValueError):
        return settings
    if isinstance(data, dict):
        for key, value in data.items():
            if key in DEFAULTS:
                settings[key] = value
    settings['language'] = settings['language'] if settings['language'] in LANGUAGES else DEFAULTS['language']
    try:
        settings['ui_scale'] = float(settings['ui_scale'])
    except (TypeError, ValueError):
        settings['ui_scale'] = DEFAULTS['ui_scale']
    if not settings['ui_scale'] > 0:
        settings['ui_scale'] = DEFAULTS['ui_scale']
    if not isinstance(settings['run_modes'], dict):   # a broken row in the file
        settings['run_modes'] = {}
    return settings


def save(settings: dict) -> None:
    """Write the settings; the file is replaced atomically, so a crash cannot leave half of it."""
    CONFIG_DIR.mkdir(parents=True, exist_ok=True)
    keep = {k: settings[k] for k in DEFAULTS if k in settings}
    tmp = SETTINGS_FILE.with_suffix('.json.tmp')
    tmp.write_text(json.dumps(keep, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    tmp.replace(SETTINGS_FILE)


def library_dir(settings: dict) -> Path:
    """The data directory, with the default when the setting is empty."""
    raw = str(settings.get('library') or '').strip()
    return Path(raw).expanduser() if raw else DEFAULT_LIBRARY


def library_set(settings: dict) -> bool:
    """Whether the player has named the data directory themselves."""
    return bool(str(settings.get('library') or '').strip())


def run_mode_of(settings: dict, title_id: str) -> str:
    """The Run mode the player picked for this game ('desktop' when never picked, or when
    the remembered value is not a mode any more)."""
    modes = settings.get('run_modes')
    if isinstance(modes, dict):
        mode = modes.get(str(title_id or '').strip().upper())
        if mode in RUN_MODES:
            return mode
    return DEFAULT_RUN_MODE


def set_run_mode(settings: dict, title_id: str, mode: str) -> None:
    """Remember the Run mode for one game and write the settings at once (a pick made on
    the library page must survive the launcher). The default mode is not stored: an absent
    row already means it, so the file stays small."""
    tid = str(title_id or '').strip().upper()
    if not tid or mode not in RUN_MODES:
        return
    modes = settings.get('run_modes')
    if not isinstance(modes, dict):
        modes = {}
        settings['run_modes'] = modes
    if mode == DEFAULT_RUN_MODE:
        modes.pop(tid, None)
    else:
        modes[tid] = mode
    save(settings)


# The option fields a re-port replays from the form (launcher/ui/build_page.py writes them,
# prefill_for_port reads them back). game changes go through a new port, not this memory.
PORT_OPTIONS = ('name', 'language', 'headroom', 'font', 'fps60', 'touch',
                'no_menu', 'mt_replay', 'debug', 'experimental')


def port_sources() -> dict:
    """Every game's last port: title ID → {'source': the game file, the option fields}. A broken
    or missing file means nothing was remembered, never an error."""
    try:
        data = json.loads(SOURCES_FILE.read_text(encoding='utf-8'))
    except (OSError, ValueError):
        return {}
    if not isinstance(data, dict):
        return {}
    return {key: value for key, value in data.items()
            if isinstance(key, str) and isinstance(value, dict) and str(value.get('source') or '').strip()}


def port_source_of(title_id: str) -> dict | None:
    """The remembered port of one game, or None when it was never ported here."""
    return port_sources().get(str(title_id or '').strip().upper())


def remember_port(title_id: str, source: str, options: dict) -> None:
    """Record a game's finished port — where its file was, the options it used — so the library's
    re-port button replays exactly that. The file is replaced atomically, as the settings are."""
    if not str(title_id or '').strip() or not str(source or '').strip():
        return
    data = port_sources()
    data[str(title_id).strip().upper()] = {
        'source': str(source),
        **{key: options[key] for key in PORT_OPTIONS if key in options},
    }
    CONFIG_DIR.mkdir(parents=True, exist_ok=True)
    tmp = SOURCES_FILE.with_suffix('.json.tmp')
    tmp.write_text(json.dumps(data, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    tmp.replace(SOURCES_FILE)
