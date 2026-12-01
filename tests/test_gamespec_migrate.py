"""The migration: an old gamespec overlay (files/ + fix.md) becomes a build-config folder —
profile tables into profile/, the rest of the engine into overlay/, with base refs for the drift check."""
import json
import os
from pathlib import Path
import sys
import tempfile
import unittest
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'phone_tools'))
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from porter import config_store  # noqa: E402
import gamespec_migrate  # noqa: E402

TID = '0100AAAA00000000'


class MigrateTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.tmp = Path(self.temp.name)
        self.home = self.tmp / 'home'
        self.tool = self.tmp / 'tool'
        self.configs = self.tmp / 'configs'
        (self.tool / 'nxnative/dm/android').mkdir(parents=True)
        (self.tool / 'nxnative/dm/android/gfx.c').write_text('int gfx;\n')
        self.configs.mkdir()
        self.env = mock.patch.dict(os.environ, {'NX2A_REPO': str(self.tool),
                                                'NX2A_HOME': str(self.home),
                                                'NX2A_CONFIGS': str(self.configs)}, clear=False)
        self.env.start()
        self.addCleanup(self.env.stop)

    def an_overlay(self, tid=TID, files=None):
        case = self.home / 'gamespec' / tid
        files = files if files is not None else {
            f'nxnative/dm/games/{tid}/shader_map.tsv': 'map\n',
            'nxnative/dm/android/gfx.c': 'int gfx; // fixed\n',
        }
        (case / 'files').mkdir(parents=True)
        (case / 'fix.md').write_text('\n'.join(files) + '\n', encoding='utf-8')
        for rel, text in files.items():
            p = case / 'files' / rel
            p.parent.mkdir(parents=True, exist_ok=True)
            p.write_text(text, encoding='utf-8')
        return case

    def test_an_overlay_becomes_a_config_folder(self):
        case = self.an_overlay()
        out = gamespec_migrate.migrate_one(TID)
        self.assertEqual(out['result'], 'migrated')
        self.assertEqual((out['profile'], out['overlay']), (1, 1))
        folder = self.configs / out['config']
        # the profile table went to profile/, the shared file to overlay/ as a full copy
        self.assertEqual((folder / 'profile' / TID / 'shader_map.tsv').read_text(), 'map\n')
        self.assertEqual((folder / 'overlay/nxnative/dm/android/gfx.c').read_text(), 'int gfx; // fixed\n')
        man = config_store.read_manifest(folder)
        self.assertEqual(man['source'], 'migrate')
        self.assertTrue(man['title'].startswith('迁移'))
        # the base ref is the tool tree's digest of the shared file
        self.assertIn('nxnative/dm/android/gfx.c', man['base_refs'])
        self.assertEqual(config_store.drift(folder, self.tool), [])
        # the case is marked, the old overlay stays read-only where it was
        marker = json.loads((case / 'MIGRATED').read_text())
        self.assertEqual(marker['config'], out['config'])
        self.assertTrue((case / 'files/nxnative/dm/android/gfx.c').is_file())

    def test_migrating_twice_is_a_no_op(self):
        self.an_overlay()
        gamespec_migrate.migrate_one(TID)
        self.assertEqual(gamespec_migrate.migrate_one(TID)['result'], 'already')
        self.assertEqual(len(config_store.list_configs(self.configs, TID)), 1)

    def test_a_porter_patch_migrates_into_the_overlay(self):
        self.an_overlay(files={'porter/pipeline.py': '# patched\n',
                               f'nxnative/dm/games/{TID}/shader_map.tsv': 'map\n'})
        out = gamespec_migrate.migrate_one(TID)
        self.assertEqual(out['result'], 'migrated')
        folder = self.configs / out['config']
        self.assertEqual((folder / 'overlay/porter/pipeline.py').read_text(), '# patched\n')
        self.assertTrue(config_store.touches_porter(folder))

    def test_a_path_outside_the_engine_refuses_the_case(self):
        self.an_overlay(files={'tools/evil.py': 'nope\n'})
        with self.assertRaises(SystemExit):
            gamespec_migrate.migrate_one(TID)
        self.assertEqual(config_store.list_configs(self.configs, TID), [])

    def test_a_red_line_path_refuses_the_case(self):
        self.an_overlay(files={'nxnative/dm/android/prod.keys': 'nope\n'})
        with self.assertRaises(SystemExit):
            gamespec_migrate.migrate_one(TID)


if __name__ == '__main__':
    unittest.main()
