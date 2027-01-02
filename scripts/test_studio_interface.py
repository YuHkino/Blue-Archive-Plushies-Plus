"""No Studio checkout, original artwork archive or recordings required."""
from pathlib import Path
import json
import tempfile
import unittest
from unittest.mock import patch
import zlib

import build
import content
import content_feedback
import ci_plan
import voice_pack


class StudioTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.snapshot = content.export()

    def test_discovery(self):
        caps = content.capabilities()
        self.assertEqual(caps['targets'],build.describe()['targets'])
        self.assertEqual(caps['modules']['variant_unlocks'],[1,2,3])
        self.assertIn('schale_tablet',caps['reservedIds'])
        self.assertIn('ride',caps['unlocks']['v3']['actions'])
        self.assertEqual(caps['historySha256'],content.history_hash(caps['history']))

    def test_all_locales_missing_and_invalid_textures(self):
        files = self.snapshot.copy()
        for loc in content.LOCALES:
            path = f'locales/{loc}.json'
            doc = content.decode(files[path])
            del doc[content.NS+'.album.file.play']
            files[path] = content.encode(doc)
        with self.assertRaises(ValueError):
            content.convert(files)
        a,b = [k for k in files if k.endswith('.png')][:2]
        files[a] = files[a][:8]
        raw = bytearray(files[b])
        raw[16:24] = (8192).to_bytes(4,'big')*2
        raw[29:33] = zlib.crc32(raw[12:29]).to_bytes(4,'big')
        files[b] = bytes(raw)
        with patch('content_feedback.load',return_value=files):
            result = content_feedback.check(None,False,None)
        self.assertFalse(result['ok'])
        self.assertEqual({a,b},{e['file'] for e in result['errors'] if e['code']=='texture.invalid'})
        self.assertEqual(4,sum(e['code']=='locale.required' for e in result['errors']))

    def test_ready_is_separate_from_editing(self):
        files = self.snapshot.copy()
        del files['profiles/shiroko.json']
        with patch('content_feedback.load',return_value=files):
            self.assertTrue(content_feedback.check(None,False,None)['ok'])
            report = content_feedback.check(None,True,None,True)
            self.assertIn('shiroko',[e['role'] for e in report['errors']])

    def test_review_binding(self):
        resources = content.convert(self.snapshot,release=True)
        report = content.review(self.snapshot,resources)
        self.assertEqual(report['changes'],[])
        files = self.snapshot.copy()
        name = 'catalog/lifecycle.json'
        life = content.decode(files[name])
        life['roles']['hina']['revision'] += 1
        files[name] = content.encode(life)
        updated = content.review(files,content.convert(files))
        self.assertEqual([('hina',['revision'])],[(e['role'],e['fields']) for e in updated['changes']])
        self.assertNotEqual(updated['reviewSha256'],report['reviewSha256'])
        with self.assertRaises(ValueError):
            content.convert(files,release=True)

    def test_remote_snapshot(self):
        with tempfile.TemporaryDirectory() as tmp:
            source, dest = Path(tmp)/'content', Path(tmp)/'snapshot'
            content.write_new(source,self.snapshot)
            expected = content.digest(self.snapshot)
            with self.assertRaisesRegex(ValueError,'digest mismatch'):
                ci_plan.prepare(dest,source,'0'*64)
            self.assertFalse(dest.exists())
            ci_plan.prepare(dest,source,expected)
            self.assertEqual(content.digest(content.load(dest)),expected)

    def test_failure_evidence(self):
        with tempfile.TemporaryDirectory() as tmp, patch.object(build,'ROOT',Path(tmp)):
            with self.assertRaises(OSError):
                build.run(build.FULL,'failed',Path(tmp)/'missing')
            root = Path(tmp)/'test-builds'/build.VERSION
            self.assertFalse((root/'failed').exists())
            report, = root.glob('failures/*/build-report.json')
            self.assertEqual('failed',json.loads(report.read_bytes())['status'])
            self.assertTrue(report.with_name('failure.log').is_file())

    def test_library_only(self):
        with tempfile.TemporaryDirectory() as tmp:
            folder = Path(tmp)
            (folder/'hina').mkdir()
            # Header fixture exercises routing only. Real packaging has its own audio test.
            data = bytearray(80)
            data[:4] = b'OggS'
            data[29:35] = b'vorbis'
            data[39] = 1
            data[40:44] = (24000).to_bytes(4,'little')
            data[60:64] = b'OggS'
            data[66:74] = (24000).to_bytes(8,'little')
            (folder/'hina/one.ogg').write_bytes(data)
            spec = folder/'selection.json'
            spec.write_bytes(content.encode({'hina':{'library':['hina/one.ogg']}}))
            with self.assertRaisesRegex(ValueError,'Unreferenced'):
                voice_pack.prepare(spec,['hina'],{}, {})
            for category in ['preview','idle','eat']:
                row = dict(id='one',category=category,sound='voice/hina/one',
                           captions={k:'one' for k in content.LOCALES})
                spec.with_suffix('.library.json').write_bytes(content.encode(
                    {'hina':dict(version=1,syncPools=True,entries=[row])}))
                files,*_ = voice_pack.prepare(spec,['hina'],{}, {})
                pool = json.loads(files[voice_pack.assets+'voices/hina.json'])
                self.assertEqual(pool,{} if category=='preview' else {category:['voice/hina/one']})
