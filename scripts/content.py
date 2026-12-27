"""Portable BAPP content v1. Only the adapter knows the runtime directory layout."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import tempfile

import role_history
from motion_resources import validate_motions
from voice_library import KEY, LIMIT, family_parents
from resource_rules import NS, decode, require, validate

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT/'src/main/resources'
A = f'assets/{NS}/'
D = f'data/{NS}/'
LOCALES = ('zh_cn', 'en_us', 'ja_jp', 'ko_kr')
TABLES = 'plushies buffs lifecycle colors materials schools speakers variant_unlocks motions'.split()
MANIFEST = decode((ROOT/'scripts/compat/content-v1.json').read_bytes())
MODULES = MANIFEST['requires']
TAG = D+'tags/item/plushies.json'


def encode(value):
    return (json.dumps(value, ensure_ascii=False, indent=2, allow_nan=False)+'\n').encode()


def digest(files):
    h = hashlib.sha256()
    for name, data in sorted(files.items()):
        h.update(name.encode()+b'\0'+hashlib.sha256(data).digest())
    return h.hexdigest()


def load(folder):
    # Never follow a link into another checkout. Even unknown files count against the budget.
    files = {}
    remaining = 128 << 20

    def visit(path):
        nonlocal remaining
        require(not path.is_symlink() and not getattr(path.stat(), 'st_file_attributes', 0) & 1024,
                'linked content: '+str(path))
        if path.is_dir():
            for child in path.iterdir():
                require(re.fullmatch(r'[a-z0-9_-]+(?:\.json|\.png)?', child.name)
                        and len(child.relative_to(folder).parts) <= 5, 'unsafe name: '+child.name)
                visit(child)
        else:
            name = path.relative_to(folder).as_posix()
            require(path.is_file() and path.suffix in ('.json', '.png') and len(files) < 16000,
                    'unsupported entry: '+name)
            remaining -= path.stat().st_size
            require(remaining >= 0 and path.stat().st_size <= 8 << 20, 'size: '+name)
            files[name] = path.read_bytes()
    visit(folder)
    return files


def write_new(folder, files):
    if folder.exists():
        raise FileExistsError(folder)
    folder.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=folder.parent) as tmp:
        root = Path(tmp)/'output'
        for name, data in files.items():
            (root/name).parent.mkdir(parents=True, exist_ok=True)
            (root/name).write_bytes(data)
        root.rename(folder)


def layout(ids, materials, motions):
    paths = {'catalog/'+t+'.json': 'bapp/'+t+'.json' for t in TABLES}
    paths['catalog/sewing.json'] = D+'sewing.json'
    for key in ids:
        prefix = 'designs/'+key+'/'
        for name, directory in [('model','models/block'), ('item','models/item'), ('state','blockstates')]:
            paths[prefix+name+'.json'] = A+directory+'/'+key+'.json'
        if key in materials:
            paths[prefix+'translucent.json'] = A+'models/block/layers/'+key+'/translucent.json'
    for name in motions:
        paths['motions/'+name+'.json'] = 'bapp/motions/'+name+'.json'
    return paths


def strings(ids, motions):
    keys = {NS+'.motion.action.'+name for name in motions}
    for key in ids:
        keys.update((NS+'.doll.'+key, 'block.'+NS+'.'+key))
    return keys


def owned(key, keys):
    return key in keys or key.startswith(NS+'.album.file.')


def source_paths(source=RES):
    """Index the embedded fallback independently of the reviewed target history."""
    def get(name):
        return decode((source/'bapp'/f'{name}.json').read_bytes())
    ids, motions = get('plushies'), get('motions')['files']
    paths = layout(ids,get('materials'),motions)
    for folder, path in [('profiles', 'profiles'), ('textures', 'textures/block/plush')]:
        for p in (source/A/path).iterdir():
            if p.is_file():
                paths[folder+'/'+p.name] = p.relative_to(source).as_posix()
    return paths


def export(source=RES):
    files = {name:(source/path).read_bytes() for name,path in source_paths(source).items()}
    version = decode(files['catalog/variant_unlocks.json'])['version']
    files['content.json'] = encode(dict(MANIFEST,requires=dict(MODULES,variant_unlocks=version)))
    keys = strings(decode(files['catalog/plushies.json']),decode(files['catalog/motions.json'])['files'])
    for loc in LOCALES:
        lang = decode((source/A/'lang'/f'{loc}.json').read_bytes())
        files[f'locales/{loc}.json'] = encode({k:v for k,v in lang.items() if owned(k,keys)})
    return files


def check_profiles(files, ids, keys):
    """Resolve the same ordered inheritance and input/merged limits as StudentCatalog."""
    parents = family_parents(decode(files['catalog/buffs.json']))
    profiles = {}
    # The validated family graph is one level deep. Input order need not be parent first.
    for key in sorted(ids, key=parents.__contains__):
        name = 'profiles/'+key+'.json'
        parent = profiles.get(parents.get(key), {})
        if name not in files:
            profiles[key] = parent
            continue
        require(len(files[name]) <= LIMIT, name+': exceeds 128 KiB')
        doc = decode(files[name])
        mode = doc.get('mode','replace')
        require(type(doc['version']) is int and doc['version']==1 and mode in ('extend','replace'), name)
        profiles[key] = {}
        for section, limit in [('fields',16),('sections',12)]:
            rows = doc.get(section, [])
            merged = dict(parent.get(section, {})) if mode=='extend' else {}
            seen = set()
            require(isinstance(rows,list) and len(rows)<=limit, name+': '+section)
            for row in rows:
                ident = row.get('id')
                require(isinstance(ident,str) and KEY.fullmatch(ident) and ident not in seen
                        and ident!='cv', name+': invalid or duplicate id '+str(ident))
                seen.add(ident)
                require(type(row.get('remove',False)) is bool, name+': remove')
                if row.get('remove'):
                    require(ident in merged, name+': unknown inherited '+ident)
                    del merged[ident]
                    continue
                for field in ('label','value'):
                    value = row.get(field)
                    require(isinstance(value,str) and KEY.fullmatch(value)
                            and value.startswith(NS+'.album.file.'), name+': '+field)
                    keys.add(value)
                merged[ident] = row
            require(len(merged)<=limit, name+': too many inherited '+section)
            profiles[key][section] = merged
    return profiles


def inspect_content(files):
    """Non-authoritative view for integration checks, never written back into the source."""
    def table(name):
        return decode(files['catalog/'+name+'.json'])
    ids, buffs = table('plushies'), table('buffs')
    parents = family_parents(buffs)
    rules, costs = table('variant_unlocks')['rules'], table('sewing')
    profiles = check_profiles(files, ids, set())
    designs = {}
    for key in ids:
        default = 'paper' if key in buffs else 'dance'
        designs[key] = dict(student=parents.get(key,key),
                            profile={k:list(v) for k,v in profiles[key].items()},
                            unlock=rules.get(key,dict(trigger=default)), explicitUnlock=key in rules,
                            sewing=costs['overrides'].get(key,costs['default']),
                            explicitSewing=key in costs['overrides'])
    lifecycle = table('lifecycle')['roles']
    return dict(version=1,contentSha256=digest(files),locales=LOCALES,designs=designs,
                lifecycle={k:dict(state=v['state'],revision=v['revision']) for k,v in lifecycle.items()})


def candidate(out):
    roles = decode(out['bapp/lifecycle.json'])['roles']
    return {k:dict(state=v['state'],revision=v['revision'],
                   visual=role_history.visual(out.get,k) if v['state']!='legacy' else None)
            for k,v in roles.items()}


def convert(files, *, release=False):
    manifest = decode(files['content.json'])
    require(manifest['protocol']==MANIFEST['protocol'] and type(manifest['major']) is int
            and manifest['major']==MANIFEST['major'] and type(manifest['minor']) is int and manifest['minor']>=0,
            'unsupported content protocol')
    for name in MODULES.keys() | manifest['requires'].keys():
        version = manifest['requires'].get(name)
        if name=='variant_unlocks':
            require(type(version) is int and version in (1,2,3)
                    and version==decode(files['catalog/variant_unlocks.json'])['version'],
                    'unsupported or mismatched module: '+name)
        else:
            require(type(version) is int and version==MODULES.get(name), 'unsupported module: '+name)
    for name, data in files.items():
        if name.endswith('.json'):
            encode(decode(data))  # reject duplicate keys and non-finite numbers
    def table(name):
        return decode(files['catalog/'+name+'.json'])
    ids, motions = table('plushies'), table('motions')['files']
    for key in [*ids,*motions]:
        require(re.fullmatch('[a-z0-9_-]{1,128}',key), 'invalid id: '+key)
    paths = layout(ids, table('materials'), motions)
    for key in ids:
        profile = 'profiles/'+key+'.json'
        if profile in files:
            paths[profile] = A+profile
        prefix = 'designs/'+key+'/'
        state = decode(files[prefix+'state.json'])
        require(state['variants']['']['model']==NS+':block/'+key, key+': state')
        require(decode(files[prefix+'item.json'])['parent']=='minecraft:builtin/entity', key+': item')
        models = [decode(files[prefix+'model.json'])]
        if prefix+'translucent.json' in paths:
            models.append(decode(files[prefix+'translucent.json']))
        refs = set()
        for model in models:
            require(isinstance(model['elements'],list) and model['elements'], key+': elements')
            refs.update(model['textures'].values())
            for element in model['elements']:
                for face in element['faces'].values():
                    require(face['texture'].startswith('#') and face['texture'][1:] in model['textures'],
                            key+': missing texture slot')
        for ref in refs:
            require(re.fullmatch(NS+r':block/plush/[a-z0-9_-]+', ref), key+': texture '+ref)
            name = 'textures/'+ref.split('/')[-1]+'.png'
            require(files[name].startswith(b'\x89PNG\r\n\x1a\n'), name)
            paths[name] = A+'textures/block/plush/'+name.split('/')[-1]
    out = {path:files[name] for name,path in paths.items()}
    out[TAG] = encode(dict(replace=False, values=[NS+':'+key for key in table('lifecycle')['roles']]))
    for name in ('format','effects'):
        path = 'bapp/'+name+'.json'
        out[path] = (RES/path).read_bytes()
    validate(out.get)
    keys = strings(ids,motions)
    check_profiles(files, ids, keys)
    old = strings(decode((RES/'bapp/plushies.json').read_bytes()),
                  decode((RES/'bapp/motions.json').read_bytes())['files'])
    expected = set(paths) | {'content.json'}
    locale_keys = None
    for loc in LOCALES:
        name = f'locales/{loc}.json'
        expected.add(name)
        values = decode(files[name])
        path = A+f'lang/{loc}.json'
        lang = decode((RES/path).read_bytes())
        ui = {k:v for k,v in lang.items() if not owned(k,old)}
        require(not ui.keys() & values.keys(), name+': core UI collision')
        for k,v in values.items():
            require(owned(k,keys) and isinstance(v,str) and v.strip(), name+': '+k)
        require(keys <= values.keys(), name+': missing '+str(sorted(keys-values.keys())[:3]))
        require(locale_keys is None or locale_keys==values.keys(), name+': locale parity')
        locale_keys = values.keys()
        out[path] = encode(ui | values)
    require(files.keys()==expected, 'unexpected files: '+str(sorted(files.keys()-expected)[:3]))
    validate_motions(out.__getitem__)
    history = decode(role_history.BASE.read_bytes())
    roles = table('lifecycle')
    role_history.check(out.get,roles,ids,history,set(),artwork=True)
    embedded = decode((RES/'bapp/lifecycle.json').read_bytes())['roles']
    role_history.check_layers(lambda p:(RES/p).read_bytes(),out.__getitem__,embedded,roles['roles'])
    if release:
        role_history.locked(candidate(out),history)
    return out


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('action',choices=['export','check','render','review','inspect'])
    cli.add_argument('folder',type=Path)
    cli.add_argument('--out',type=Path)
    cli.add_argument('--locked',action='store_true')
    cli.add_argument('--voice-selection',type=Path,help='check private selection and optional .library.json only')
    args = cli.parse_args()
    if args.voice_selection and args.action!='check':
        cli.error('--voice-selection only applies to check')
    if (args.action in ('render','review')) != bool(args.out):
        cli.error('render and review require --out NEW_DIRECTORY')
    data = export() if args.action=='export' else load(args.folder)
    resources = convert(data,release=args.locked)
    if args.voice_selection:
        from voice_pack import check_selection
        check_selection(args.voice_selection, resources)
    if args.action=='inspect':
        print(json.dumps(inspect_content(data),ensure_ascii=True))
        raise SystemExit(0)
    if args.action=='export':
        write_new(args.folder,data)
    elif args.action=='review':
        write_new(args.out,{'roles.candidate.json':encode(candidate(resources))})
    elif args.out:
        write_new(args.out,resources)
    print('content-v1',digest(data),len(resources),'resources')
