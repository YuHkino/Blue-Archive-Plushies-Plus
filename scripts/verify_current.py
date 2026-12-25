"""Verify exactly the current public or private motion build, without recordings."""
import argparse
import json
from pathlib import Path
import re
import subprocess
import sys
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('--build-dir', type=Path, default=ROOT/'build')
    cli.add_argument('--private-motions', action='store_true', help='expect local motion resources instead')
    args = cli.parse_args()
    versions = re.findall(r'(?m)^mod_version=([^\s]+)$', (ROOT/'gradle.properties').read_text('utf8'))
    if len(versions) != 1:
        raise SystemExit('Expected one mod_version')
    jars = list((args.build_dir/'libs').glob('*-' + versions[0] + '.jar'))
    if len(jars) != 1:
        raise SystemExit(f'Expected one {versions[0]} JAR; found {len(jars)}')
    jar = jars[0]
    source = ROOT/('.local/private-motions' if args.private_motions else 'src/main/resources')
    catalogue = json.loads((source/'bapp/motions.json').read_bytes())
    with ZipFile(jar) as z:
        if json.loads(z.read('bapp/motions.json')) != catalogue:
            raise SystemExit('Wrong motion catalogue; check the Gradle build profile')
        expected = {'bapp/motions/'+name+'.json' for name in catalogue['files']}
        included = {name for name in z.namelist() if name.startswith('bapp/motions/') and not name.endswith('/')}
        if expected != included or any(name.endswith(('.ogg','.zip','.bbmodel')) for name in z.namelist()):
            raise SystemExit('Unexpected or missing assets in build')
        if any(name.startswith(('bapp/test/','dev/bapp/test/')) or
               name.startswith('dev/bapp/') and ('Tests$' in name or name.endswith('Tests.class'))
               for name in z.namelist()):
            raise SystemExit('Test resources or classes in build')
        if z.read('CREDITS.md') != (ROOT/'CREDITS.md').read_bytes():
            raise SystemExit('Stale asset credits in build')
        for name in expected:
            if z.read(name) != (source/name).read_bytes():
                raise SystemExit('Stale motion: '+name)
    subprocess.run([sys.executable, '-B', str(ROOT/'scripts/verify.py'), str(jar)], check=True)


if __name__ == '__main__':
    main()
