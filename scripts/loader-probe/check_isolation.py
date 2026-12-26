"""Check the two existing fixture selectors without touching a world or invoking Gradle."""
import sys
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import upgrade_fixture
import expansion_fixture


class Checked(Exception):
    pass


def check(src, dst, ignore):
    if src.name == 'scripts':
        if set(ignore(src, ['loader-probe', 'compat', 'fixtures'])) != {'loader-probe'}:
            raise AssertionError('Unexpected copy filter')
        raise Checked


with patch('tempfile.mkdtemp', return_value='scratch'), patch.object(Path, 'mkdir'), patch('shutil.copytree', check):
    for fn, args in [(expansion_fixture.fixture, ('pages',)), (upgrade_fixture.run, (Path('scratch'), 'before'))]:
        try:
            fn(*args)
        except Checked:
            print(fn.__module__, 'isolation OK')
        else:
            raise AssertionError('Missing script copy')
