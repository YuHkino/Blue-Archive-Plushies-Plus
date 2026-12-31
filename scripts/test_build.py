"""Unified entry point contracts. No network or Gradle required."""
import unittest
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch

import build
from build_targets import FABRIC, FULL, NEO, SAMPLE_ID


class MatrixTests(unittest.TestCase):
    def test_discovery(self):
        info = build.describe()['targets']
        self.assertEqual({k for k,v in info.items() if v['buildable']},{NEO,FABRIC})
        self.assertEqual(info[FABRIC]['storageSchema'],2)
        self.assertEqual(info[NEO]['storageSchema'],3)
        self.assertEqual(info['forge-1.21.1']['scope'], 'skeleton')
        self.assertEqual(info['forge-1.21.1']['java'], 21)
        self.assertFalse(info['forge-1.21.1']['buildable'])
        for k in ('forge-1.20.1','forge-1.21.1',SAMPLE_ID):
            with self.assertRaises(ValueError):
                build.run([k],'never')

    def test_label_and_failure(self):
        with TemporaryDirectory() as folder, patch.object(build,'ROOT',Path(folder)):
            for label in ('','../test','a/b','a b'):
                with self.assertRaises(ValueError):
                    build.run(FULL,label)
            with patch.object(build,'build_converted',side_effect=ValueError('failed target')):
                with self.assertRaisesRegex(ValueError,'failed target'):
                    build.run(FULL,'broken')
            self.assertFalse((Path(folder)/'test-builds'/build.VERSION/'broken').exists())

    def test_fabric_logs(self):
        from target_checks import test_count
        version = build.VERSION+'+fabric.experimental'
        log = '- blue_archive_plushies_plus '+version+chr(10)+'All 63 required tests passed :)'
        self.assertEqual(test_count(log,FABRIC,False),63)
        with_jei = log+chr(10)+'  - jei 19.76'
        self.assertEqual(test_count(with_jei,FABRIC,True),63)
        for bad in (log+log,log.replace('63','1'),log.replace(version,'wrong'),with_jei,''):
            with self.assertRaises(ValueError):
                test_count(bad,FABRIC,False)

    def test_wrong_loader(self):
        from zipfile import ZipFile
        from target_checks import verify_jar
        with TemporaryDirectory() as folder:
            job = Path(folder)
            (job/'CREDITS.md').write_bytes(b'credits')
            with ZipFile(job/'bad.jar','w') as jar:
                for entry in ('dev/bapp/Bapp.class','fabric.mod.json','bapp.fabric.mixins.json',
                              'META-INF/neoforge.mods.toml','bapp.mixins.json'):
                    jar.writestr(entry,b'wrong')
                jar.writestr('CREDITS.md',b'credits')
            with ZipFile(job/'bad.jar') as jar:
                for target in FULL:
                    with self.assertRaisesRegex(ValueError,'loader metadata'):
                        verify_jar(jar,job,target)

    def test_ci_only_full(self):
        from ci_plan import plan
        self.assertEqual([item['target'] for item in plan('all')],list(FULL))
        self.assertEqual(plan(FABRIC),[dict(target=FABRIC,java=21)])
        with self.assertRaises(ValueError):
            plan('forge-1.20.1')

    def test_ci_reject_voice(self):
        from ci_plan import verify
        from local_bundle import sha
        import json
        with TemporaryDirectory() as tmp:
            root = Path(tmp)
            folder = root/FABRIC
            folder.mkdir()
            name = build.artifact(FABRIC)
            (folder/name).write_bytes(b'plain')
            meta = dict(voices=None,artifacts={name:sha(folder/name)},gameTests={'plain':63},contentSha256='sample')
            report = dict(contentSha256='sample',modVersion=build.VERSION,targets={FABRIC:meta})
            (root/'build-report.json').write_text(json.dumps(report))
            (folder/'manifest.json').write_text(json.dumps(meta))
            for where in (root,folder):
                (where/'SHA256SUMS.txt').touch()
            verify(FABRIC,'sample',root)
            with self.assertRaises(ValueError):
                verify(FABRIC,'wrong',root)
            (folder/'private.ogg').touch()
            with self.assertRaises(ValueError):
                verify(FABRIC,'sample',root)
