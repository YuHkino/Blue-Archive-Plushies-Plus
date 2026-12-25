"""Package local Japanese recordings under test-builds/<version>/.

The voice-less seed, combined local JAR and standalone pack stay isolated
from release artifacts in dist/. No downloads, no modification of the seed.
"""
from pathlib import Path
from collections import Counter
from voice_library import manifests
import json, zipfile, sys, re, shutil

root = Path(__file__).resolve().parents[1]
ns = 'blue_archive_plushies_plus'
assets = 'assets/'+ns+'/'
variant = {'beena':'hina'}
jar_prefix = 'BlueArchivePlushiesPlus-neoforge-1.21.1-'
def resolve(name, pools, speakers, parents):
    if speakers is None:
        return pools.get(variant.get(name,name.split('-')[0]))
    base=parents.get(name)
    order=[name,speakers.get(name),base,speakers.get(base)]
    result={}
    for key in ('chat','hold','release','rescue'):
        for actor in order:
            if pools.get(actor,{}).get(key):
                result[key]=pools[actor][key]
                break
    return result

def test_build_dir(base):
    version = base.stem[len(jar_prefix):] if base.stem.startswith(jar_prefix) else ''
    if not re.fullmatch(r'[0-9A-Za-z][0-9A-Za-z.-]*', version):
        raise SystemExit('Unexpected base JAR name (expected '+jar_prefix+'<version>.jar): '+base.name)
    return root/'test-builds'/version

def build(base, selection, edition=None):
    output = test_build_dir(base)
    if edition is not None:
        if not re.fullmatch('[a-z0-9_-]+', edition):
            raise ValueError('Invalid local build label')
        output = output/edition
    output.mkdir(parents=True, exist_ok=True)
    seed = output/base.name
    if base.resolve() != seed.resolve():
        shutil.copyfile(base, seed)
    selected = json.loads(selection.read_text('utf8'))
    counts = Counter()
    sounds, files, pools = {}, {}, {}
    for actor, groups in selected.items():
        assert groups and set(groups)<={'chat','hold','release','rescue'}
        pools[actor] = {}
        for category, recordings in groups.items():
            assert recordings
            keys = []
            for rel in recordings:
                path = (selection.parent/rel).resolve()
                assert path.is_relative_to(selection.parent.resolve()) and path.parent.name==actor
                data = path.read_bytes()
                assert data.startswith(b'OggS') and data[29:35]==b'vorbis'
                assert data[39]==1 and int.from_bytes(data[40:44],'little')==24000
                end = data.rfind(b'OggS')+6
                duration = int.from_bytes(data[end:end+8],'little')/24000
                assert .3<duration<12, (path,duration)
                key = 'voice/'+actor+'/'+path.stem
                assert re.fullmatch('[a-z0-9_/]+',key) and key not in sounds
                keys.append(key)
                sounds[key] = {'sounds':[ns+':'+key]}
                files[assets+'sounds/'+key+'.ogg'] = data
                counts[category] += 1
            pools[actor][category] = keys
    with zipfile.ZipFile(base) as jar:
        catalogue = json.loads(jar.read('bapp/plushies.json'))
        speakers=json.loads(jar.read('bapp/speakers.json')) if 'bapp/speakers.json' in jar.namelist() else None
        families=json.loads(jar.read('bapp/buffs.json'))
        parents={v:k for k,row in families.items() for v in row.get('variants',[])}
        parents.update({k:row['student'] for k,row in families.items() if 'student' in row})
        if speakers is None:
            assert all(len(g)==4 for g in pools.values()), 'legacy voice selections require four pools'
    books, overrides=manifests(selection.with_suffix('.library.json'), catalogue, parents, sounds)
    for role, manifest in books.items():
        files[assets+'voice_library/'+role+'.json'] = manifest
    for doll in catalogue:
        resolved=overrides[doll] if doll in overrides else resolve(doll,pools,speakers,parents)
        if not resolved:
            print('No recordings for', doll)
            continue
        files[assets+'voices/'+doll+'.json'] = json.dumps(resolved).encode()
    files[assets+'sounds.json'] = json.dumps(sounds,separators=(',',':')).encode()
    pack = output/(base.stem+'-voices-ja.zip')
    local = output/(base.stem+'-local-ja.jar')
    shutil.copyfile(seed,local)
    with zipfile.ZipFile(pack,'w',zipfile.ZIP_DEFLATED) as z, zipfile.ZipFile(local,'a',zipfile.ZIP_DEFLATED) as jar:
        z.writestr('pack.mcmeta',json.dumps({'pack':{'pack_format':34,'description':'Blue Archive Plushies Plus • Japanese voices (local preview)'}}))
        for name,data in files.items():
            z.writestr(name,data)
            jar.writestr(name,data)
    for artifact in [pack,local]:
        with zipfile.ZipFile(artifact) as z:
            assert z.testzip() is None and len(set(z.namelist()))==len(z.namelist())
            for name,data in files.items():
                assert z.read(name)==data
        print(artifact.relative_to(root).as_posix(),artifact.stat().st_size)
    print(len(catalogue),len(pools),len(sounds),counts)

if __name__=='__main__':
    build(Path(sys.argv[1]),Path(sys.argv[2]), *sys.argv[3:])
