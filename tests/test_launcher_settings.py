"""The settings: what they are, and that a broken file does not stop the launcher."""
import json
import os
import sys
import tempfile
import unittest
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(REPO))

from launcher import settings   # noqa: E402


class Settings(unittest.TestCase):
    def setUp(self):
        self.folder = tempfile.TemporaryDirectory()
        self.addCleanup(self.folder.cleanup)
        self.original = settings.SETTINGS_FILE
        settings.SETTINGS_FILE = Path(self.folder.name) / 'launcher.json'
        self.addCleanup(lambda: setattr(settings, 'SETTINGS_FILE', self.original))
        # The library override is a test/development seam: keep the player's own out.
        original_override = os.environ.pop('NX2A_LIBRARY', None)
        self.addCleanup(lambda: (None if original_override is None
                                 else os.environ.__setitem__('NX2A_LIBRARY', original_override)))

    def test_without_a_file_the_defaults_are_used(self):
        current = settings.load()
        self.assertEqual(current['language'], 'zh')
        self.assertEqual(current['ui_scale'], 1.0)

    def test_what_was_saved_is_read_back(self):
        settings.save({'language': 'en', 'ui_scale': 1.25})
        current = settings.load()
        self.assertEqual(current['language'], 'en')
        self.assertEqual(current['ui_scale'], 1.25)

    def test_a_broken_file_does_not_stop_the_launcher(self):
        settings.SETTINGS_FILE.write_text('{not json', encoding='utf-8')
        self.assertEqual(settings.load()['language'], 'zh')

    def test_a_key_that_is_not_ours_is_ignored(self):
        settings.SETTINGS_FILE.write_text(json.dumps({'language': 'en', 'nonsense': 1}), encoding='utf-8')
        current = settings.load()
        self.assertEqual(current['language'], 'en')
        self.assertNotIn('nonsense', current)

    def test_a_language_that_does_not_exist_falls_back(self):
        settings.SETTINGS_FILE.write_text(json.dumps({'language': 'kl'}), encoding='utf-8')
        self.assertEqual(settings.load()['language'], 'zh')

    def test_a_broken_scale_falls_back(self):
        settings.SETTINGS_FILE.write_text(json.dumps({'ui_scale': 'big'}), encoding='utf-8')
        self.assertEqual(settings.load()['ui_scale'], 1.0)

    def test_the_library_is_fixed_at_the_xdg_default(self):
        self.assertEqual(settings.library_dir(), settings.DEFAULT_LIBRARY)

    def test_the_library_override_is_the_test_and_development_seam(self):
        os.environ['NX2A_LIBRARY'] = str(Path(self.folder.name) / 'library')
        self.assertEqual(settings.library_dir(), Path(self.folder.name) / 'library')

    def test_stale_library_keys_are_ignored_and_dropped(self):
        """An old launcher.json may still carry 'library'/'porter_dir' (the data root was
        a setting once): they are ignored on load and gone after the next save."""
        settings.SETTINGS_FILE.write_text(json.dumps({
            'library': '/opt/nx2a-data/library', 'porter_dir': '/opt/nx2a/porter',
            'language': 'en'}), encoding='utf-8')
        current = settings.load()
        self.assertNotIn('library', current)
        self.assertNotIn('porter_dir', current)
        self.assertEqual(current['language'], 'en')   # the valid keys still land
        settings.save(current)
        on_disk = json.loads(settings.SETTINGS_FILE.read_text(encoding='utf-8'))
        self.assertNotIn('library', on_disk)
        self.assertNotIn('porter_dir', on_disk)

    def test_a_game_defaults_to_the_direct_run_mode(self):
        self.assertEqual(settings.run_mode_of({}, '0100000000010000'), 'desktop')
        self.assertEqual(settings.run_mode_of({'run_modes': {}}, '0100000000010000'), 'desktop')

    def test_the_run_mode_is_remembered_per_game(self):
        current = settings.load()
        settings.set_run_mode(current, '0100000000010000', 'droiddeck')
        # the pick is on disk at once (a launcher restart keeps it), and only for that game
        reloaded = settings.load()
        self.assertEqual(settings.run_mode_of(reloaded, '0100000000010000'), 'droiddeck')
        self.assertEqual(settings.run_mode_of(reloaded, '0100000000010001'), 'desktop')

    def test_picking_the_default_mode_stores_nothing(self):
        current = settings.load()
        settings.set_run_mode(current, '0100000000010000', 'droiddeck')
        settings.set_run_mode(current, '0100000000010000', 'desktop')
        self.assertEqual(settings.load().get('run_modes'), {})   # the default is an absent row

    def test_a_broken_run_mode_row_falls_back_to_direct(self):
        settings.SETTINGS_FILE.write_text(
            json.dumps({'run_modes': {'0100000000010000': 'steam', '0100000000010001': 'droiddeck'}}),
            encoding='utf-8')
        current = settings.load()
        self.assertEqual(settings.run_mode_of(current, '0100000000010000'), 'desktop')   # not a mode
        self.assertEqual(settings.run_mode_of(current, '0100000000010001'), 'droiddeck')

    def test_a_broken_run_modes_value_falls_back(self):
        settings.SETTINGS_FILE.write_text(json.dumps({'run_modes': 'droiddeck'}), encoding='utf-8')
        self.assertEqual(settings.load()['run_modes'], {})

    def test_an_unknown_mode_is_not_remembered(self):
        current = settings.load()
        settings.set_run_mode(current, '0100000000010000', 'steam')
        self.assertEqual(settings.run_mode_of(current, '0100000000010000'), 'desktop')


class SecondInstance(unittest.TestCase):
    """One launcher at a time: a second click must not open a second window (inside the
    tablet's gamescope container it would only pile another shell around the first)."""

    def setUp(self):
        self.folder = tempfile.TemporaryDirectory()
        self.addCleanup(self.folder.cleanup)
        self.original = settings.CONFIG_DIR
        settings.CONFIG_DIR = Path(self.folder.name) / 'nx2a'
        self.addCleanup(lambda: setattr(settings, 'CONFIG_DIR', self.original))

    def test_a_second_instance_is_refused(self):
        from launcher.__main__ import single_instance
        self.assertTrue(single_instance())
        self.assertFalse(single_instance())
        self.assertFalse(single_instance())


if __name__ == '__main__':
    unittest.main()
