#!/usr/bin/env python3
"""把存量的攻关档案（files/ + fix.md 的 overlay）迁移成构建配置文件夹。

    python3 $NX2A_REPO/tools/gamespec_migrate.py --game <title ID>   # 迁一局
    python3 $NX2A_REPO/tools/gamespec_migrate.py --all               # 全迁（一局失败不挡别的局）

迁移做什么：给这局建一个配置文件夹（标题「迁移 <日期>」），把 files/ 里的改动按位置分流——
nxnative/dm/games/<tid>/ 下的档案表进 profile/<tid>/，nxnative/ 下的其余文件以完整副本进 overlay/
（清单的 base_refs 记下主代码树侧的当时摘要，供漂移检查）。迁完在档案目录里写一个 MIGRATED 文件：
旧 overlay 只读保留，但不再参与构建——代码态从此在配置文件夹里。

红线与导出同一套：清单里写了游戏文件、密钥或越界路径，这一局就不迁，说清是哪一项。
"""
import argparse
import json
import os
import shutil
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from nx2a_common import add_json, emit, fail, home  # noqa: E402
from gamespec_pack import refuse_reason, read_manifest, gamespec_dir, FILES, MANIFEST  # noqa: E402

sys.path.insert(0, os.environ.get('NX2A_REPO', ''))
from porter import config_store  # noqa: E402

MIGRATED = 'MIGRATED'


def migrated(case: Path) -> bool:
    return (case / MIGRATED).is_file()


def split_path(tid: str, path: str):
    """一个 overlay 路径进配置的哪个部分：('profile', 配置内相对路径) 或 ('overlay', 代码树相对路径)。
    overlay 只装引擎（nxnative/）与移植器（porter/）的改动；别的位置（tools/、toolchain/ 在暂存树里是
    链接，写进去会逃逸回真工具树）不迁。"""
    games_prefix = f'nxnative/dm/games/{tid}/'
    if path.startswith(games_prefix):
        return 'profile', path[len(games_prefix):]
    if path.startswith(('nxnative/', 'porter/')):
        return 'overlay', path
    return None, None


def migrate_one(tid: str) -> dict:
    """一局：files/ overlay -> 一个配置文件夹。返回结果；不行就 fail（SystemExit）。"""
    case = gamespec_dir(tid)
    if not case.is_dir():
        fail(f'这局没有攻关档案：{case}')
    if migrated(case):
        return {'game': tid, 'result': 'already'}
    root = config_store.configs_root()
    tool = config_store.tool_root()
    if root is None or tool is None:
        fail('没有配置目录或代码树（NX2A_CONFIGS / NX2A_REPO）：这个命令只在手机上用')
    paths = read_manifest(case / MANIFEST)
    plan = []
    for path in paths:
        bad = refuse_reason(path)
        if bad:
            fail(bad)
        if not (case / FILES / path).is_file():
            fail(f'清单里列了 {path}，但 files/ 里没有它')
        part, rel = split_path(tid.upper(), path)
        if part is None:
            fail(f'{path}：配置文件夹带不了它（overlay 只装 nxnative/ 与 porter/ 的改动）')
        plan.append((part, rel, path))

    folder = config_store.new_config(root, tid, title=f'迁移 {time.strftime("%Y-%m-%d")}', source='migrate')
    for part, rel, path in plan:
        if part == 'profile':
            dst = folder / config_store.PROFILE_DIR / tid.upper() / rel
        else:
            dst = folder / config_store.OVERLAY_DIR / rel
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(case / FILES / path, dst)
    config_store.record_files(folder, tool=tool)
    (case / MIGRATED).write_text(json.dumps(
        {'config': folder.name, 'date': time.strftime('%Y-%m-%d'),
         'note': 'the overlay is kept read-only; the code state lives in the config folder now'},
        indent=2, ensure_ascii=False) + '\n', encoding='utf-8')
    return {'game': tid, 'result': 'migrated', 'config': folder.name,
            'profile': sum(1 for p, _, _ in plan if p == 'profile'),
            'overlay': sum(1 for p, _, _ in plan if p == 'overlay')}


def main():
    parser = argparse.ArgumentParser(description='把存量的攻关档案迁移成构建配置文件夹')
    parser.add_argument('--game', default='', help='那局的 title ID')
    parser.add_argument('--all', action='store_true', help='所有还没迁的局')
    add_json(parser)
    args = parser.parse_args()

    if not args.game and not args.all:
        fail('给 --game <title ID> 或 --all')
    tids = [args.game] if args.game else sorted(
        p.name for p in (home() / 'gamespec').iterdir()
        if p.is_dir() and (p / FILES).is_dir() and not migrated(p)) if (home() / 'gamespec').is_dir() else []
    results = []
    for tid in tids:
        try:
            results.append(migrate_one(tid))
        except SystemExit as e:
            results.append({'game': tid, 'result': 'failed', 'why': str(e)})
    failed = [r for r in results if r['result'] == 'failed']
    lines = [f"{r['game']}: {r['result']}" + (f"（{r.get('why', '')}）" if r['result'] == 'failed' else '')
             for r in results] or ['(nothing to migrate)']
    emit(args, {'results': results, 'failed': len(failed)}, '\n'.join(lines))
    if failed:
        raise SystemExit(1)


if __name__ == '__main__':
    main()
