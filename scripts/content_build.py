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
from build_evidence import execute
from target_checks import run_tests, verify_jar
from build_targets import NEO, FABRIC, FULL, SAMPLE_ID, TARGETS, artifact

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
    require(target in (*FULL,SAMPLE_ID), 'unsupported target: '+target)
    dest = job/'src/main/resources'
    if target in FULL:
        copy(job,['common/src','common/minecraft-1.21.1/src','gradle','gradlew','gradlew.bat','settings.gradle',
                  'build.gradle','gradle.properties','CREDITS.md','scripts/compat','models/sewing_station.json'])
        copy(job,['neoforge/src'] if target==NEO else ['fabric/src','fabric/build.gradle','fabric/settings.gradle'])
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
    build_converted(source,target,output,files,resources,gradle,offline)


def build_converted(source,target,output,files,resources,gradle=None,offline=True,gate=None,verified=False):
    tests = {}
    require(not output.exists(), 'use a new output directory')
    scratch = ROOT/'.local'
    scratch.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=scratch,prefix='content-') as tmp:
        job = Path(tmp)
        selected = stage(job,target,resources)
        opts = ['--no-daemon']+(['--offline'] if offline else [])
        if target in FULL:
            project = job if target==NEO else job/'fabric'
            if target==FABRIC:
                opts += ['-p','fabric']
                api = os.environ.get('BAPP_FABRIC_JEI_API')
                if api:
                    require(Path(api).is_absolute() and Path(api).is_file(), 'Expected absolute JEI API path')
                    opts.append('-PjeiApiJar='+api)
            if verified:
                metadata = ROOT/'gradle/checksums'/target/'verification-metadata.xml'
                destination = project/'gradle/verification-metadata.xml'
                destination.parent.mkdir(parents=True,exist_ok=True)
                shutil.copyfile(metadata,destination)
                opts.extend(['--dependency-verification','strict'])
                if target==FABRIC and api:
                    require(hashlib.sha256(Path(api).read_bytes()).hexdigest() ==
                            'b03f870ac561aeadda7d0d962d5fbec349c5daf9f3e2c6857802e09aee947078',
                            'Unexpected Fabric JEI API checksum')
            wrapper = [str(job/'gradlew.bat')] if os.name=='nt' else ['sh','gradlew']
            env = os.environ.copy()
            cache = env.get('BAPP_'+target.split('-')[0].upper()+'_GRADLE_HOME')
            if cache:
                require(Path(cache).is_absolute(), 'Expected absolute Gradle cache path')
                env['GRADLE_USER_HOME'] = cache
            execute([*wrapper,*opts,'build'],job,env)
            if gate:
                tests = run_tests(target,job,project,[*wrapper,*opts],env,gate)
            if target==NEO:
                subprocess.run([sys.executable,'-B','scripts/verify_current.py'],cwd=job,check=True)
        else:
            require(gradle is not None and gradle.is_absolute() and gradle.is_file()
                    and not gradle.resolve().is_relative_to(source.resolve()), 'trusted absolute Gradle 9.2.1 required')
            project = job/PROBE/'fabric'
            subprocess.run([str(gradle),*opts,'build','runGametest'],cwd=project,check=True)
            log = (project/'run/logs/latest.log').read_text('utf8',errors='replace')
            require('BAPP_PROBE_PASS:' in log and 'All 1 required tests passed' in log,'Fabric probe failed')
        jar, = [p for p in (project/'build/libs').glob('*.jar') if not p.name.endswith('-sources.jar')]
        if target in FULL:
            require(jar.name==artifact(target), 'Unexpected artifact: '+jar.name)
        with ZipFile(jar) as z:
            if target in FULL:
                verify_jar(z,job,target)
            for name, data in selected.items():
                require(z.read(name)==data, 'artifact mismatch: '+name)
        data = jar.read_bytes()
        report = dict(target=target, scope=TARGETS[target],
                      checks=['verify_current','resource-parity'] if target==NEO else (['resource-parity'] if target==FABRIC else ['gametest','sample-parity']),
                      contentSha256=digest(files), artifact=jar.name, sha256=hashlib.sha256(data).hexdigest())
        if target in FULL:
            report['checks'].append('loader-and-shared-resources')
            report['gameTests'] = tests
        write_new(output,{jar.name:data,'report.json':encode(report)})
        print(report)


if __name__=='__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('source',type=Path)
    cli.add_argument('target',choices=(*FULL,SAMPLE_ID))
    cli.add_argument('output',type=Path)
    cli.add_argument('--gradle',type=Path,help='trusted absolute path for Fabric probe')
    cli.add_argument('--offline',action='store_true')
    args = cli.parse_args()
    build(args.source,args.target,args.output,args.gradle,args.offline)
