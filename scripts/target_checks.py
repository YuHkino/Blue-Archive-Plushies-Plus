"""Verify the actual loader JAR and fresh logs, independent of the content checkout."""
import json
import os
from pathlib import Path
import re
import shutil
from build_evidence import execute

from build_targets import FABRIC, NEO, REGISTRY, VERSION
from quality_gate import check_log
from resource_rules import NS, require


def verify_jar(z, job, target):
    names = set(z.namelist())
    require(len(names)==len(z.namelist()) and z.testzip() is None, 'Invalid or duplicate entries')
    require(z.read('CREDITS.md')==(job/'CREDITS.md').read_bytes(), 'Wrong credits')
    require('dev/bapp/Bapp.class' in names,'No mod entry point')
    neo = {'META-INF/neoforge.mods.toml','bapp.mixins.json'}
    fabric = {'fabric.mod.json','bapp.fabric.mixins.json'}
    require((names & (neo|fabric))==(neo if target==NEO else fabric), 'Wrong loader metadata')
    if target==FABRIC:
        meta = json.loads(z.read('fabric.mod.json'))
        require(meta['id']==NS and meta['version']==VERSION+REGISTRY[target]['suffix']
                and meta['depends']['minecraft']==target.split('-')[1]
                and 'fabric-gametest' not in meta['entrypoints'], 'Wrong Fabric metadata')
        for kind in ('main','client','jei_mod_plugin'):
            for entry in meta['entrypoints'][kind]:
                require(entry.replace('.','/')+'.class' in names, 'Missing entry point '+entry)
    root = job/'src/main/resources'
    for path in root.rglob('*'):
        if not path.is_file():
            continue
        key = path.relative_to(root).as_posix()
        if key.startswith('bapp/test/') or key==f'data/{NS}/structure/empty.nbt':
            require(key not in names,'Bundled test resource '+key)
        else:
            require(z.read(key)==path.read_bytes(),'Missing or stale shared resource '+key)
    for key in names:
        require(not key.startswith(('dev/bapp/test/','dev/bapp/FabricTests','bapp/test/',
                                    f'assets/{NS}/voices/',f'assets/{NS}/voice_library/'))
                and key!=f'assets/{NS}/sounds.json'
                and not key.lower().endswith(('.ogg','.wav','.mp3','.m4a','.flac','.zip','.bbmodel','.library.json')),
                'Unexpected regular JAR entry '+key)
    for key,row in json.loads(z.read('bapp/lifecycle.json'))['roles'].items():
        if row['state']=='legacy':
            state = json.loads(z.read(f'assets/{NS}/blockstates/{key}.json'))
            require(state['variants']['']['model']==NS+':block/legacy_parcel'
                    and f'assets/{NS}/models/item/{key}.json' in names, 'Missing legacy stub '+key)


def test_count(log,target,jei):
    if target==NEO:
        count = check_log(log,VERSION,jei)
        require(count>=141,'Incomplete NeoForge suite')
        return count
    counts = re.findall(r'All (\d+) required tests passed',log)
    require(len(counts)==1 and int(counts[0])>=63 and 'failed at ' not in log,'Incomplete Fabric suite')
    mods = dict(re.findall(r'(?m)^\s*- ([\w-]+) (\S+)',log))
    require(mods.get(NS)==VERSION+REGISTRY[FABRIC]['suffix'] and ('jei' in mods)==jei,
            'Wrong Fabric version or JEI environment')
    return int(counts[0])


def run_tests(target, job, project, command, env, gate):
    neo = target==NEO
    counts = {}
    for jei in ([False,True] if gate=='full' else [False]):
        run = (project/'build/schema3'/('gametest-jei' if jei else 'gametest') if neo
               else project/('build/jei-gametest' if jei else 'run'))
        log = run/'logs/latest.log'
        require(not log.exists(),'Expected a fresh GameTest directory')
        opts = []
        if jei:
            key = 'BAPP_'+target.split('-')[0].upper()+'_JEI_MODS'
            folder = Path(os.environ.get(key,''))
            require(folder.is_absolute() and folder.is_dir(), 'Set '+key+' to a trusted JEI fixture directory')
            mods = run/'mods'
            mods.mkdir(parents=True)
            for jar in folder.glob('*.jar'):
                require(jar.name.lower().startswith(('jei','mezz_config')), 'Unexpected fixture '+jar.name)
                shutil.copyfile(jar,mods/jar.name)
            opts = ['-PtestWithJei' if neo else '-PbappJeiFixture']
        execute([*command,*opts,'runGameTestServer' if neo else 'runGametest'],job,env)
        text = log.read_text('utf8',errors='replace')
        counts['jei' if jei else 'plain'] = test_count(text,target,jei)
        roles = json.loads((job/'src/main/resources/bapp/lifecycle.json').read_bytes())['roles']
        expected = {key for key,row in roles.items() if row['state']=='active'}
        seen = set(re.findall(r'BAPP_CONTENT_ROLE ([a-z0-9_-]+)',text))
        require(expected <= seen,'Missing GameTest roles: '+str(sorted(expected-seen)))
        print('GameTest roles:', ', '.join(sorted(seen)))
    require(len(set(counts.values()))==1,'Different suite sizes with JEI')
    return counts
