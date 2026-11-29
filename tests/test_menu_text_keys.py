# Targeted checks for the text entry's editing logic (menu/dm_text_keys.h): MHGURecomp's
# keyboard translated to C — insert at the caret, UTF-8-safe Backspace/Delete, Case, select-all,
# caret moves — under the swkbd dual limit (UTF-16 units + byte cap, whole characters only).
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
HARNESS = REPO / 'tests' / 'menu_text_keys_harness.c'


def compile_harness(tmp: Path) -> str | None:
    """Compile the standalone harness; returns its path, or None when no compiler exists."""
    for cc in ('clang', 'gcc', 'cc'):
        if shutil.which(cc):
            out = tmp / 'harness'
            r = subprocess.run([cc, '-std=gnu11', '-O2', '-Wall', '-Wextra', str(HARNESS), '-o', str(out)],
                               capture_output=True, text=True)
            if r.returncode == 0:
                return out
            raise AssertionError(f'{cc} failed: {r.stderr[:2000]}')
    return None


class MenuTextKeys(unittest.TestCase):
    """menu/dm_text_keys.h: the text entry's editing logic."""

    @classmethod
    def setUpClass(cls):
        cls._builddir = Path(tempfile.mkdtemp(prefix='menu-text-keys-test-'))
        cls.harness = compile_harness(cls._builddir)
        if cls.harness is None:
            shutil.rmtree(cls._builddir, ignore_errors=True)
            raise unittest.SkipTest('no C compiler available')

    @classmethod
    def tearDownClass(cls):
        shutil.rmtree(cls._builddir, ignore_errors=True)

    def test_editing_logic(self):
        r = subprocess.run([self.harness], capture_output=True, text=True, errors='replace')
        self.assertEqual(r.returncode, 0, f'{r.stdout}\n{r.stderr}')


if __name__ == '__main__':
    unittest.main()
