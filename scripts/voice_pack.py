"""Package local Japanese recordings under test-builds/<version>/.

The voice-less seed, combined local JAR and standalone pack stay isolated
from release artifacts in dist/. No downloads, no modification of the seed.
"""
from pathlib import Path
from collections import Counter
from build_targets import REGISTRY, NEO, FABRIC
from voice_library import manifests, pool_bytes, valid_sound, unique, family_parents
import argparse, hashlib, json, zipfile, re, shutil, tempfile

root = Path(__file__).resolve().parents[1]
ns = 'blue_archive_plushies_plus'
assets = 'assets/'+ns+'/'
variant = {'beena':'hina'}
jar_prefix = REGISTRY[NEO]['archive']+'-'
forge_prefix = 'bapp-forge-1.21.1-development-'
fabric_prefix = REGISTRY[FABRIC]['archive']+'-'
fabric_suffix = REGISTRY[FABRIC]['suffix']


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
    if base.name.startswith(forge_prefix) and base.suffix == '.jar':
        import tomllib
        version = base.stem[len(forge_prefix):]
        with zipfile.ZipFile(base) as jar:
            mods = tomllib.loads(jar.read('META-INF/mods.toml').decode('utf-8')).get('mods', [])
            if not any(mod.get('modId') == ns and mod.get('version') == version for mod in mods):
                raise ValueError('Forge seed metadata mismatch')
    if base.name.startswith(fabric_prefix) and base.name.endswith(fabric_suffix+'.jar'):
        version = base.stem[len(fabric_prefix):-len(fabric_suffix)]
        with zipfile.ZipFile(base) as jar:
            meta = json.loads(jar.read('fabric.mod.json'))
            if meta.get('id') != ns or meta.get('version') != version+fabric_suffix:
                raise ValueError('Fabric seed metadata mismatch')
    if not re.fullmatch(r'[0-9A-Za-z][0-9A-Za-z.-]*', version):
        raise SystemExit('Unexpected NeoForge, Forge or Fabric base JAR name: '+base.name)
    return root/'test-builds'/version

def prepare(selection, catalogue, speakers, families, *, check_only=False):
    """Shared private input checks. Preflight discards audio instead of creating an artifact."""
    if not __debug__:
        raise ValueError('Run without Python -O')
    selected = json.loads(selection.read_text('utf8'), object_pairs_hook=unique)
    counts = Counter()
    sounds, files, pools = {}, {}, {}
    library_only = set()
    for actor, groups in selected.items():
        if not isinstance(groups,dict) or not groups or not set(groups)<={'chat','hold','release','rescue','library'}:
            raise ValueError('Invalid direct event groups: '+actor)
        if speakers is not None and actor not in catalogue and actor not in speakers.values():
            raise ValueError('Unknown speaker: '+actor)
        pools[actor] = {}
        for category, recordings in groups.items():
            if not isinstance(recordings,list) or not recordings:
                raise ValueError('Expected recording list: '+category)
            keys = []
            for rel in recordings:
                if not isinstance(rel,str) or Path(rel).anchor or '..' in Path(rel).parts:
                    raise ValueError('Expected relative voice path')
                path = (selection.parent/rel).resolve()
                assert path.is_relative_to(selection.parent.resolve()) and path.parent.name==actor
                data = path.read_bytes()
                assert data.startswith(b'OggS') and data[29:35]==b'vorbis'
                assert data[39]==1 and int.from_bytes(data[40:44],'little')==24000
                end = data.rfind(b'OggS')+6
                duration = int.from_bytes(data[end:end+8],'little')/24000
                assert .3<duration<12, (path,duration)
                key = 'voice/'+actor+'/'+path.stem
                if not valid_sound(key) or not re.fullmatch('[a-z0-9_/]+',key) or key in sounds:
                    raise ValueError('Invalid or duplicate voice path: '+key)
                keys.append(key)
                sounds[key] = {'sounds':[ns+':'+key]}
                if not check_only:
                    files[assets+'sounds/'+key+'.ogg'] = data
                counts[category] += 1
            if category=='library':
                library_only.update(keys)
            else:
                pools[actor][category] = keys
    parents=family_parents(families)
    if speakers is None:
        assert all(len(g)==4 for g in pools.values()), 'legacy voice selections require four pools'
    library = selection.with_suffix('.library.json')
    if library.is_symlink() or library.resolve().parent != selection.parent.resolve():
        raise ValueError('Expected local voice library')
    referenced = set()
    books, overrides = manifests(library, catalogue, parents, sounds, referenced=referenced)
    if library_only - referenced:
        raise ValueError('Unreferenced library recording: '+min(library_only-referenced))
    for role, manifest in books.items():
        files[assets+'voice_library/'+role+'.json'] = manifest
    for doll in catalogue:
        resolved=overrides[doll] if doll in overrides else resolve(doll,pools,speakers,parents)
        if not resolved and doll not in overrides:
            if not check_only:
                print('No recordings for', doll)
            continue
        files[assets+'voices/'+doll+'.json'] = pool_bytes(resolved)
    files[assets+'sounds.json'] = json.dumps(sounds,separators=(',',':')).encode()
    return files, counts, len(pools), len(sounds)


def check_selection(selection, resources):
    def table(name):
        return json.loads(resources['bapp/'+name+'.json'])
    prepare(selection,table('plushies'),table('speakers'),table('buffs'),check_only=True)


def pack_metadata():
    return {'pack.mcmeta':json.dumps({'pack':{'pack_format':34,
            'description':'BAPP • Optional Japanese voices / 可选日语语音'}}).encode(),
            'VOICE_NOTICE.md':(Path(__file__).resolve().parents[1]/'docs/VOICE_PACK.md').read_bytes()}


def build(base, selection, edition=None, *, pack_only=False, staging=None):
    output = test_build_dir(base)
    if edition is not None:
        if not re.fullmatch('[a-z0-9_-]+', edition):
            raise ValueError('Invalid local build label')
        output = output/edition
    with zipfile.ZipFile(base) as jar:
        if any(n.endswith('.ogg') or n==assets+'sounds.json' or n.startswith((assets+'voices/',assets+'voice_library/'))
               for n in jar.namelist() if not n.endswith('/')):
            raise ValueError('Expected a voice-free base JAR')
        catalogue = json.loads(jar.read('bapp/plushies.json'))
        speakers=json.loads(jar.read('bapp/speakers.json')) if 'bapp/speakers.json' in jar.namelist() else None
        families=json.loads(jar.read('bapp/buffs.json'))
    files, counts, actor_count, sound_count = prepare(selection,catalogue,speakers,families)
    if staging is not None:
        if edition or pack_only or not sound_count:
            raise ValueError('Expected recordings for a fresh local bundle')
        staging.mkdir()
        output = staging
    if pack_only:
        if not edition or output.exists() or not sound_count:
            raise ValueError('Use a fresh edition and at least one recording')
        # Build outside the mod pipeline. Never copy the seed or produce a combined JAR here.
        output.parent.mkdir(parents=True,exist_ok=True)
        with tempfile.TemporaryDirectory(dir=output.parent) as tmp:
            stage=Path(tmp)/'pack'
            stage.mkdir()
            pack=stage/(base.stem+'-voices-ja.zip')
            files.update(pack_metadata())
            with zipfile.ZipFile(pack,'x',zipfile.ZIP_DEFLATED) as z:
                for name,data in files.items():
                    z.writestr(name,data)
            with zipfile.ZipFile(pack) as z:
                if set(z.namelist())!=files.keys() or any(z.read(n)!=data for n,data in files.items()):
                    raise ValueError('Optional resource pack mismatch')
            checksum=hashlib.sha256(pack.read_bytes()).hexdigest()
            stage.rename(output)
            print(pack.name,checksum)
            return output/pack.name
    output.mkdir(parents=True, exist_ok=True)
    seed = output/base.name
    if base.resolve() != seed.resolve():
        shutil.copyfile(base, seed)
    pack = output/(base.stem+'-voices-ja.zip')
    local = output/(base.stem+'-local-ja.jar')
    shutil.copyfile(seed,local)
    with zipfile.ZipFile(pack,'w',zipfile.ZIP_DEFLATED) as z, zipfile.ZipFile(local,'a',zipfile.ZIP_DEFLATED) as jar:
        for name,data in pack_metadata().items():
            z.writestr(name,data)
            if name=='VOICE_NOTICE.md':
                jar.writestr(name,data)
        for name,data in files.items():
            z.writestr(name,data)
            jar.writestr(name,data)
    for artifact in [pack,local]:
        with zipfile.ZipFile(artifact) as z:
            assert z.testzip() is None and len(set(z.namelist()))==len(z.namelist())
            for name,data in files.items():
                assert z.read(name)==data
        print(artifact.name,artifact.stat().st_size)
    print(len(catalogue),actor_count,sound_count,counts)

if __name__=='__main__':
    cli=argparse.ArgumentParser(description=__doc__)
    cli.add_argument('base',type=Path)
    cli.add_argument('selection',type=Path)
    cli.add_argument('edition',nargs='?')
    cli.add_argument('--pack-only',action='store_true',help='only a standalone local resource ZIP; requires fresh edition')
    args=cli.parse_args()
    build(args.base,args.selection,args.edition,pack_only=args.pack_only)
