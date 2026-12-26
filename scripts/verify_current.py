"""Verify exactly the current public or private motion build, without recordings."""
import argparse
import json
from pathlib import Path
import re
import subprocess
import sys
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]


def verify_resources(jar, source, version):
    """Check source parity, not merely the presence of the named resources."""
    names = jar.namelist()
    if len(set(names)) != len(names):
        raise ValueError('Duplicate JAR entry')
    metadata = jar.read('META-INF/neoforge.mods.toml').decode('utf8')
    if re.findall(r'(?m)^version="([^"]+)"$', metadata) != [version]:
        raise ValueError('Wrong mod version')
    assets = 'assets/blue_archive_plushies_plus/'
    for name in names:
        if not name.endswith('/') and (name.startswith((assets+'voices/',assets+'voice_library/',assets+'sounds/voice/'))
                or name==assets+'sounds.json' or name.lower().endswith(('.ogg','.wav','.flac','.mp3','.m4a','.library.json'))):
            raise ValueError('Private voice resource in regular build: '+name)
    for folder in ('profiles/', 'lang/', 'textures/gui/apps/', 'voices/', 'voice_library/'):
        prefix = assets + folder
        expected = {p.relative_to(source).as_posix() for p in (source/prefix).rglob('*') if p.is_file()}
        actual = {name for name in names if name.startswith(prefix) and not name.endswith('/')}
        if actual != expected:
            raise ValueError('Resource set mismatch: '+prefix)
        for name in expected:
            if jar.read(name) != (source/name).read_bytes():
                raise ValueError('Stale asset: '+name)
    for path in (source/'bapp').glob('*.json'):
        if path.name != 'motions.json' and jar.read('bapp/'+path.name) != path.read_bytes():
            raise ValueError('Stale catalogue: '+path.name)


def main():
    if not __debug__:
        raise SystemExit('Run verification without Python -O')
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
        verify_resources(z, ROOT/'src/main/resources', versions[0])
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
