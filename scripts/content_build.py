"""One isolated job per target. Never execute Gradle or scripts from the content checkout."""
import argparse
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
from zipfile import ZipFile

from content import A, RES, ROOT, convert, digest, encode, load, source_paths, write_new
from resource_rules import require

NEO = 'neoforge-1.21.1'
FABRIC = 'fabric-1.21.1-hina-probe'
TARGETS = {NEO:'full', FABRIC:'hina-probe-only', 'forge-1.21.1':'blocked'}
PROBE = 'scripts/loader-probe'
SAMPLE = (A+'models/block/hina.json', A+'textures/block/plush/sorasaki_hina.png')


def copy(job, names):
    for name in names:
        src, dst = ROOT/name, job/name
        dst.parent.mkdir(parents=True,exist_ok=True)
        if src.is_dir():
            shutil.copytree(src,dst,ignore=shutil.ignore_patterns('__pycache__','.gradle','build','run'))
        else:
            shutil.copyfile(src,dst)


def stage(job, target, resources):
    require(target in (NEO,FABRIC), 'unsupported target: '+target)
    dest = job/'src/main/resources'
    if target==NEO:
        copy(job,['common/src','common/minecraft-1.21.1/src','neoforge/src','gradle','gradlew','gradlew.bat','settings.gradle',
                  'build.gradle','gradle.properties','CREDITS.md','scripts/compat','models/sewing_station.json'])
        copy(job,[p.relative_to(ROOT) for p in (ROOT/'models').glob('*.bbmodel')])
        copy(job,[p.relative_to(ROOT) for p in (ROOT/'scripts').glob('*.py')])
        # Start with the trusted core only. Old role files cannot leak back into this snapshot.
        owned = set(source_paths().values()) | resources.keys()
        for p in RES.rglob('*'):
            if p.is_file() and p.relative_to(RES).as_posix() not in owned:
                copy(job,[p.relative_to(ROOT)])
        selected = resources
    else:
        copy(job,['common/src', 'src/main/resources/data/blue_archive_plushies_plus/structure/empty.nbt'])
        copy(job,[PROBE+'/'+p for p in ('shared','shared.gradle','fabric/src','fabric/build.gradle',
                                         'fabric/settings.gradle','fabric/gradle.properties')])
        selected = {name:resources[name] for name in SAMPLE}
    for name, data in selected.items():
        (dest/name).parent.mkdir(parents=True,exist_ok=True)
        (dest/name).write_bytes(data)
    return selected


def build(source, target, output, gradle=None, offline=False):
    require(__debug__ and not os.getenv('PYTHONOPTIMIZE'), 'assertions required')
    files = load(source)
    resources = convert(files,release=True)
    require(not output.exists(), 'use a new output directory')
    scratch = ROOT/'.local'
    scratch.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=scratch,prefix='content-') as tmp:
        job = Path(tmp)
        selected = stage(job,target,resources)
        opts = ['--no-daemon']+(['--offline'] if offline else [])
        if target==NEO:
            project = job
            wrapper = [str(job/'gradlew.bat')] if os.name=='nt' else ['sh','gradlew']
            subprocess.run([*wrapper,*opts,'build'], cwd=job,check=True)
            subprocess.run([sys.executable,'-B','scripts/verify_current.py'],cwd=job,check=True)
        else:
            require(gradle is not None and gradle.is_absolute() and gradle.is_file()
                    and not gradle.resolve().is_relative_to(source.resolve()), 'trusted absolute Gradle 9.2.1 required')
            project = job/PROBE/'fabric'
            subprocess.run([str(gradle),*opts,'build','runGametest'],cwd=project,check=True)
            log = (project/'run/logs/latest.log').read_text('utf8',errors='replace')
            require('BAPP_PROBE_PASS:' in log and 'All 1 required tests passed' in log,'Fabric probe failed')
        jar, = [p for p in (project/'build/libs').glob('*.jar') if not p.name.endswith('-sources.jar')]
        with ZipFile(jar) as z:
            for name, data in selected.items():
                require(z.read(name)==data, 'artifact mismatch: '+name)
        data = jar.read_bytes()
        report = dict(target=target, scope=TARGETS[target],
                      checks=['verify_current','resource-parity'] if target==NEO else ['gametest','sample-parity'],
                      contentSha256=digest(files), artifact=jar.name, sha256=hashlib.sha256(data).hexdigest())
        write_new(output,{jar.name:data,'report.json':encode(report)})
        print(report)


if __name__=='__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('source',type=Path)
    cli.add_argument('target',choices=(NEO,FABRIC))
    cli.add_argument('output',type=Path)
    cli.add_argument('--gradle',type=Path,help='trusted absolute path for Fabric probe')
    cli.add_argument('--offline',action='store_true')
    args = cli.parse_args()
    build(args.source,args.target,args.output,args.gradle,args.offline)
