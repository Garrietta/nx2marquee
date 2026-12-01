# The build configs of the device line (the device-build-configs change): one folder per config under
# files/configs/, never the tool tree. The tool tree is written by the APK update only; everything local -
# the assistant's fixes, an imported archive - lands in one of these folders, so a change for one game has no
# path into another game's build.
#
#   configs/<tid>--<label>/
#   ├── manifest.json     # title, description, source, base code version, per-file digests, base refs
#   ├── profile/<tid>/    # the game's profile tables (per-game by construction; DM_GAMES_DIR points here)
#   └── overlay/          # full copies of the shared engine files the config patches (nxnative/... paths)
#
# A build stages a copy of the engine tree, lays the config's overlay over it, and points the profile search
# at the config's profile dir. The manifest's base_refs (the tool-side digest of each overlay path at record
# time) is what the drift check compares against after an APK update.
import hashlib
import json
import os
import re
import shutil
import tempfile
import time
from pathlib import Path

SCHEMA = 'nx2a.config.v1'
MANIFEST = 'manifest.json'
PROFILE_DIR = 'profile'
OVERLAY_DIR = 'overlay'
TID = re.compile(r'^[0-9A-Fa-f]{16}$')

# Where an overlay file may land in the build tree. nxnative/ is the engine (the usual case); porter/ is
# the pipeline itself - a config that has to patch it to build carries the full file, and the build runs
# the staged porter. Everything else is refused: tools/ and toolchain/ are SYMLINKS into the real tool
# tree in the stage (a write there would escape into it), and the rest has no place in a per-game config.
OVERLAY_ROOTS = ('nxnative/', 'porter/')


def overlay_target(rel: str):
    """The stage-relative path an overlay entry lands at, or None when it may not be carried.
    rel is the path inside overlay/ (e.g. 'nxnative/dm/android/gfx.c')."""
    if rel.startswith(OVERLAY_ROOTS):
        return rel
    return None


def configs_root() -> Path | None:
    """The configs folder (NX2A_CONFIGS, the app points it at files/configs), or None off the device."""
    given = os.environ.get('NX2A_CONFIGS', '').strip()
    return Path(given) if given else None


def tool_root() -> Path | None:
    """The main code tree (NX2A_REPO): read-only for everything but the APK update."""
    given = os.environ.get('NX2A_REPO', '').strip()
    return Path(given) if given else None


def parse_name(name: str):
    """'<tid>--<label>' -> (tid, label), or None when the name is not a config folder's."""
    tid, sep, label = name.partition('--')
    return (tid.upper(), label) if sep and TID.match(tid) and label else None


def folder_name(tid: str, label: str) -> str:
    return f'{tid.upper()}--{label}'


def read_manifest(folder: Path) -> dict:
    try:
        man = json.loads((Path(folder) / MANIFEST).read_text(encoding='utf-8'))
    except (OSError, ValueError):
        return {}
    return man if man.get('schema') == SCHEMA else {}


def write_manifest(folder: Path, man: dict):
    folder = Path(folder)
    pending = folder / (MANIFEST + '.part')
    pending.write_text(json.dumps(man, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')
    os.replace(pending, folder / MANIFEST)


def _sha256(path: Path) -> str:
    h = hashlib.sha256()
    with path.open('rb') as stream:
        for chunk in iter(lambda: stream.read(1 << 20), b''):
            h.update(chunk)
    return h.hexdigest()


def content_files(folder: Path) -> dict:
    """{path inside the config: sha256} over profile/ and overlay/ - the config's content, nothing else."""
    folder = Path(folder)
    out = {}
    for part in (PROFILE_DIR, OVERLAY_DIR):
        base = folder / part
        if not base.is_dir():
            continue
        for p in sorted(base.rglob('*')):
            if p.is_file():
                out[f'{part}/{p.relative_to(base).as_posix()}'] = _sha256(p)
    return out


def digest_of(files: dict) -> str:
    """The config's fingerprint: one sha256 over the sorted (path, digest) pairs."""
    h = hashlib.sha256()
    for path in sorted(files):
        h.update(path.encode()); h.update(b'\0'); h.update(files[path].encode()); h.update(b'\0')
    return h.hexdigest()


def config_digest(folder: Path) -> str:
    """The fingerprint of what the folder holds right now (not what the manifest recorded)."""
    return digest_of(content_files(folder))


def new_config(root: Path, tid: str, *, title: str, source: str, description: str = '',
               base_version: str = '', label: str = '') -> Path:
    """A fresh config folder <tid>--<label> (the label defaults to the current time) with its manifest."""
    if not TID.match(tid):
        raise ValueError(f'not a title ID: {tid!r}')
    label = label or time.strftime('%Y%m%d-%H%M%S')
    folder = Path(root) / folder_name(tid, label)
    n = 2
    while folder.exists():   # two configs in the same second: tell them apart
        folder = Path(root) / folder_name(tid, f'{label}-{n}')
        n += 1
    (folder / PROFILE_DIR / tid.upper()).mkdir(parents=True)
    (folder / OVERLAY_DIR).mkdir(parents=True)
    now = time.strftime('%Y-%m-%dT%H:%M:%S')
    write_manifest(folder, {'schema': SCHEMA, 'game': tid.upper(), 'title': title, 'description': description,
                            'source': source, 'base_code_version': base_version,
                            'created_at': now, 'updated_at': now, 'files': {}, 'base_refs': {}})
    return folder


def record_files(folder: Path, tool: Path = None, base_version: str = '') -> dict:
    """Refresh the manifest after the config's content changed: the per-file digests, the base refs of the
    overlay paths (the tool tree's digest of each, for the drift check) and the update time."""
    folder = Path(folder)
    man = read_manifest(folder)
    if not man:
        raise ValueError(f'{folder} holds no {SCHEMA} manifest')
    files = content_files(folder)
    man['files'] = files
    refs = {}
    for rel in files:
        if not rel.startswith(OVERLAY_DIR + '/'):
            continue
        target = (Path(tool) / rel[len(OVERLAY_DIR) + 1:]) if tool else None
        refs[rel[len(OVERLAY_DIR) + 1:]] = _sha256(target) if target and target.is_file() else ''
    man['base_refs'] = refs
    if base_version:
        man['base_code_version'] = base_version
    man['updated_at'] = time.strftime('%Y-%m-%dT%H:%M:%S')
    write_manifest(folder, man)
    return man


def touches_porter(folder: Path) -> bool:
    """The config patches the porter itself (overlay files under porter/). Such a build runs the staged
    porter, not the APK's - the UI says so, and both build paths re-exec into the stage for it."""
    return any(rel.startswith(OVERLAY_DIR + '/porter/')
               for rel in content_files(folder))


def list_configs(root: Path, tid: str) -> list:
    """The game's configs, newest first: [{folder, name, title, description, digest, porter}]."""
    root = Path(root)
    out = []
    if not root.is_dir():
        return out
    for d in sorted(root.iterdir(), reverse=True):   # the name ends in a timestamp: reverse = newest first
        parsed = parse_name(d.name)
        if not d.is_dir() or not parsed or parsed[0] != tid.upper():
            continue
        man = read_manifest(d)
        out.append({'folder': d, 'name': d.name, 'title': man.get('title', d.name),
                    'description': man.get('description', ''), 'digest': digest_of(man.get('files', {})),
                    'porter': touches_porter(d)})
    return out


def drift(folder: Path, tool: Path) -> list:
    """The overlay paths whose tool-tree file changed since the config recorded its base refs (an APK update):
    the config may no longer fit the code. Profile-only configs never drift."""
    man = read_manifest(folder)
    out = []
    for rel, base in man.get('base_refs', {}).items():
        target = Path(tool) / rel
        if not base or not target.is_file() or _sha256(target) != base:
            out.append(rel)
    return out


def stage_for_build(folder: Path, tool: Path, staging_parent: Path) -> Path:
    """A build tree with the config applied: a copy of the code (nxnative/ with the config's overlay laid over
    it, plus porter/ so a pipeline re-exec runs from the stage) with the heavy read-only prebuilts (tools/,
    toolchain/) linked beside it. The tool tree itself is never touched. Full copies for the code, no hard
    links: the build writes into the tree, and a hard link would pass the writes through into the tool tree.
    The caller removes the staging folder when the build is done."""
    folder, tool = Path(folder), Path(tool)
    stage = Path(tempfile.mkdtemp(prefix='nx2a-build-', dir=staging_parent))
    # docs/ is not a build input (and is absent from the payload's tool tree already); dm/ios and dm/linux
    # are the other platforms' front ends, which an Android build never compiles.
    ignore = shutil.ignore_patterns('__pycache__', '.nx2a-imported', 'docs', 'ios', 'linux')
    shutil.copytree(tool / 'nxnative', stage / 'nxnative', ignore=ignore)
    if (tool / 'porter').is_dir():
        shutil.copytree(tool / 'porter', stage / 'porter', ignore=ignore)
    for name in ('tools', 'toolchain'):   # the prebuilt tools and the compiler: read-only for the build
        src = tool / name
        if not src.is_dir():
            continue
        try:
            os.symlink(src, stage / name)
        except OSError:
            shutil.copytree(src, stage / name, ignore=ignore)
    for rel in content_files(folder):
        if not rel.startswith(OVERLAY_DIR + '/'):
            continue
        inner = rel[len(OVERLAY_DIR) + 1:]
        target = overlay_target(inner)
        if target is None:
            raise ValueError(f'the overlay path may not be carried (only {" / ".join(OVERLAY_ROOTS)}): {inner}')
        src = folder / rel
        dst = stage / target
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(src, dst)
    return stage
