"""Append-only catalogue contract for BAPP and Studio. Fingerprints track revisions, never auto-rebind motions."""
import hashlib
import json
from pathlib import Path

BASE = Path(__file__).parent / 'compat' / 'roles.json'
ASSETS = 'assets/blue_archive_plushies_plus/'

def visual(read, key):
    digest = hashlib.sha256()
    def add(path):
        raw = read(ASSETS + path)
        if not raw:
            raise ValueError('Missing ' + path)
        if path.endswith('.json'):
            raw = raw.replace(b'\r\n', b'\n')
        digest.update(path.encode() + b'\0' + raw)
        return raw
    add('blockstates/'+key+'.json')
    add('models/item/'+key+'.json')
    model=json.loads(add('models/block/'+key+'.json'))
    for name in sorted(set(model['textures'].values())):
        if name.startswith('blue_archive_plushies_plus:'):
            add('textures/'+name.split(':')[1]+'.png')
    return digest.hexdigest()

def check_layers(old_read, new_read, previous, current):
    """Compare optional layers against a published jar without rewriting the reviewed base lock."""
    old=json.loads(old_read('bapp/materials.json'))
    new=json.loads(new_read('bapp/materials.json'))
    for key in old.keys() | new.keys():
        if key not in previous or key not in current or current[key]['state']=='legacy':
            continue
        if current[key]['revision']!=previous[key]['revision']:
            continue
        if old.get(key)!=new.get(key):
            raise ValueError('Changed material without revision bump: '+key)
        for kind in new[key]:
            path=ASSETS+f'models/block/layers/{key}/{kind}.json'
            model=json.loads(new_read(path))
            if model!=json.loads(old_read(path)):
                raise ValueError('Changed layer without revision bump: '+key)
            for name in set(model['textures'].values()):
                if name.startswith('blue_archive_plushies_plus:'):
                    texture=ASSETS+'textures/'+name.split(':')[1]+'.png'
                    if old_read(texture)!=new_read(texture):
                        raise ValueError('Changed layer texture without revision bump: '+key)

def check(read, data, live, baseline, reserved, *, artwork=False):
    if not isinstance(data,dict) or type(data.get('version'))!=int or data['version']!=1:
        raise ValueError('lifecycle.version')
    roles=data.get('roles')
    if not isinstance(roles,dict) or not (set(live)|set(baseline))<=roles.keys() or reserved.intersection(roles):
        raise ValueError('lifecycle.history')
    active=set()
    for key,row in roles.items():
        if not isinstance(row,dict) or type(row.get('revision'))!=int or not 1<=row['revision']<=2147483647:
            raise ValueError('revision.'+key)
        state=row.get('state')
        if state not in ('active','hidden','retired','legacy') or (key in live)==(state=='legacy'):
            raise ValueError('state.'+key)
        if state=='active':
            active.add(key)
        prev=baseline.get(key)
        if prev and (row['revision']<prev['revision'] or prev['state']=='legacy' and state!='legacy'
                     or prev['state']=='retired' and state not in ('retired','legacy')):
            raise ValueError('reused or downgraded ID: '+key)
        if artwork and key in live:
            current=visual(read,key)
            if prev and current!=prev['visual'] and row['revision']==prev['revision']:
                raise ValueError('Changed model/texture without revision bump: '+key)
    if not active:
        raise ValueError('At least one active design required')
    return active

def candidate(root, baseline):
    data=json.loads((root/'bapp/lifecycle.json').read_bytes())
    live=json.loads((root/'bapp/plushies.json').read_bytes())
    check(lambda path:(root/path).read_bytes(),data,live,baseline,set(),artwork=True)
    roles=data['roles']
    return {k:dict(state=v['state'],revision=v['revision'],
                   visual=visual(lambda p:(root/p).read_bytes(),k) if v['state']!='legacy' else None)
            for k,v in roles.items()}

def locked(rows, previous):
    if rows!=previous:
        raise ValueError('Unreviewed release history: require exact ID, revision, state and visual match')

if __name__=='__main__':
    import argparse
    from zipfile import ZipFile
    parser=argparse.ArgumentParser()
    parser.add_argument('--previous-jar',type=Path)
    parser.add_argument('--check',action='store_true')
    args=parser.parse_args()
    root=Path(__file__).resolve().parents[1]/'src/main/resources'
    history=json.loads(BASE.read_bytes())
    result=candidate(root,history)
    if args.previous_jar:
        with ZipFile(args.previous_jar) as jar:
            live=json.loads(jar.read('bapp/plushies.json'))
            rows=(json.loads(jar.read('bapp/lifecycle.json'))['roles'] if 'bapp/lifecycle.json' in jar.namelist()
                  else {key:dict(state='active',revision=1) for key in live})
            previous={k:dict(state=v['state'],revision=v['revision'],
                visual=visual(jar.read,k) if k in live else None) for k,v in rows.items()}
            candidate(root,previous)
            check_layers(jar.read,lambda path:(root/path).read_bytes(),previous,result)
    if args.check:
        locked(result,history)
    else:
        print(json.dumps(result,indent=2))
