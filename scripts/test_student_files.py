"""Studio and runtime contract tests. No voice recordings or network required."""
import json
import unittest
from pathlib import Path
from voice_library import LOCALES, resolve, manifests, unique

ROOT = Path(__file__).resolve().parents[1] / 'src/main/resources'
ASSETS = ROOT / 'assets/blue_archive_plushies_plus'


def read(path):
    return json.loads(path.read_bytes(), object_pairs_hook=unique)


def entry(index):
    return dict(id='line_'+str(index), category='chat', sound='voice/'+str(index),
                captions={lang: lang+str(index) for lang in LOCALES})


class StudentFiles(unittest.TestCase):
    def test_profiles(self):
        families = read(ROOT/'bapp/buffs.json')
        langs = [read(ASSETS/f'lang/{locale}.json') for locale in LOCALES]
        for role, family in families.items():
            path = ASSETS/f'profiles/{role}.json'
            profile = read(path)
            self.assertEqual(profile['version'], 1)
            if family.get('student'):
                self.assertEqual(profile.get('mode'), 'extend')
                self.assertFalse(profile.get('fields') or profile.get('sections'))
                continue
            self.assertNotIn('cv', {row['id'] for row in profile['fields']}, role)
            self.assertTrue({'club', 'job', 'year', 'age', 'birthday', 'height', 'hobby'}
                            <= {row['id'] for row in profile['fields']}, role)
            self.assertTrue({'story', 'sensei'} <= {row['id'] for row in profile['sections']}, role)
            for variant in family.get('variants', []):
                override = ASSETS/f'profiles/{variant}.json'
                if override.exists():
                    self.assertEqual(read(override), dict(version=1, mode='extend'), variant)
            for key, limit in [('fields', 16), ('sections', 12)]:
                rows = profile.get(key, [])
                self.assertLessEqual(len(rows), limit)
                self.assertEqual(len({r['id'] for r in rows}), len(rows))
                for row in rows:
                    for lang in langs:
                        self.assertTrue(lang[row['label']].strip() and lang[row['value']].strip())
        self.assertEqual(families['beena']['student'], 'hina')

    def test_limit_and_stable_captions(self):
        sounds = {'voice/'+str(i) for i in range(31)}
        base = resolve(dict(version=1, entries=[entry(i) for i in range(30)]), {}, sounds)
        add = dict(version=1, mode='extend', entries=[entry(30)])
        with self.assertRaises(ValueError):
            resolve(add, base, sounds)
        add['entries'].insert(0, dict(id='line_0', remove=True))
        variant = resolve(add, base, sounds)
        self.assertEqual(len(variant), 30)
        self.assertIn('line_0', base)
        self.assertEqual(variant['line_1']['captions']['zh_cn'], 'zh_cn1')

    def test_invalid(self):
        for rows in ([entry(1),entry(1)], [entry(2)], [dict(entry(1), captions={})],
                     [entry(1),dict(entry(1),id='other')], [dict(id='unknown',remove=True)]):
            with self.assertRaises(ValueError):
                resolve(dict(version=1,entries=rows), {}, {'voice/1'})

    def test_automatic_pools(self):
        import tempfile
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp)/'case.json'
            def generate(row):
                path.write_text(json.dumps({
                    'base': dict(version=1, entries=[entry(1), row], syncPools=True),
                    'alt': dict(version=1, mode='extend', syncPools=True,
                                entries=[dict(id='line_2', remove=True)])}), encoding='utf8')
                return manifests(path, ['base', 'alt'], {'alt':'base'}, {'voice/1','voice/2'})[1]

            pools = generate(dict(entry(2), triggers=['idle','encounter']))
            self.assertEqual(pools['base'], dict(chat=['voice/1','voice/2'],
                                                idle=['voice/2'], encounter=['voice/2']))
            self.assertEqual(pools['alt'], dict(chat=['voice/1']))
            self.assertEqual(generate(dict(entry(2),category='eat'))['base']['eat'], ['voice/2'])
            for invalid in ('idle', ['chat'], ['idle','idle'], ['typo'], [None]):
                with self.assertRaises(ValueError):
                    generate(dict(entry(2), triggers=invalid))

    def test_runtime_boundaries(self):
        from voice_library import pool_bytes, LIMIT
        self.assertEqual(pool_bytes({}), b'{}')
        self.assertTrue(pool_bytes({'chat':['v'*192]}))
        for path in ('v'*193, 'v'*206, 'a/../b', 'a/./b', '/v', 'a//b', 'a:b', 5):
            with self.assertRaises(ValueError):
                resolve(dict(version=1,entries=[dict(entry(1),sound=path)]),{}, {path})
            with self.assertRaises(ValueError):
                pool_bytes({'chat':[path]})
        for data in (dict(syncPools=1),dict(entries=[dict(entry(1),remove='false')]),dict(extra='a'*LIMIT)):
            with self.assertRaises(ValueError):
                resolve(dict(version=1,**data),{}, {'voice/1'})
        with self.assertRaises(ValueError):
            pool_bytes({'chat':['x'*192]*700})

    def test_legacy_absent(self):
        self.assertEqual(manifests(ROOT/'absent.library.json', {}, {}, {}), ({}, {}))


if __name__ == '__main__':
    unittest.main()
