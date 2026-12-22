"""Ensure the current-build verifier rejects missing, ambiguous and wrong-profile JARs."""
import json
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import unittest
from zipfile import ZipFile

ROOT=Path(__file__).resolve().parents[1]


class CurrentBuildTests(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory(prefix='bapp-current-build-')
        self.addCleanup(self.temp.cleanup)
        self.build=Path(self.temp.name)
        (self.build/'libs').mkdir()
        self.version=re.search(r'(?m)^mod_version=(\S+)$',(ROOT/'gradle.properties').read_text()).group(1)

    def run_verifier(self):
        return subprocess.run([sys.executable,'-B',str(ROOT/'scripts/verify_current.py'),
                               '--build-dir',str(self.build)],capture_output=True,text=True)

    def test_missing(self):
        result=self.run_verifier()
        self.assertNotEqual(result.returncode,0)
        self.assertIn('found 0',result.stderr)

    def test_ambiguous(self):
        for name in ('a','b'): (self.build/'libs'/f'{name}-{self.version}.jar').touch()
        result=self.run_verifier()
        self.assertNotEqual(result.returncode,0)
        self.assertIn('found 2',result.stderr)

    def test_wrong_profile(self):
        with ZipFile(self.build/'libs'/f'a-{self.version}.jar','w') as z:
            z.writestr('bapp/motions.json',json.dumps(dict(version=1,capacity=8,files=['private'])) )
        result=self.run_verifier()
        self.assertNotEqual(result.returncode,0)
        self.assertIn('Wrong motion catalogue',result.stderr)

    def test_missing_default_actions(self):
        with ZipFile(self.build/'libs'/f'a-{self.version}.jar','w') as z:
            z.writestr('bapp/motions.json',json.dumps(dict(version=1,capacity=8,files=[])))
        result=self.run_verifier()
        self.assertNotEqual(result.returncode,0)
        self.assertIn('Wrong motion catalogue',result.stderr)


if __name__=='__main__': unittest.main()
