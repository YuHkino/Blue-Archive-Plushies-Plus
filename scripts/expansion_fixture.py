"""Generate isolated, non-distributable Mod test projects; never modify a live catalogue."""
from pathlib import Path
import json, shutil, tempfile, sys
from resource_rules import NS, validate

def fixture(kind):
    if kind not in ('independent','family','pages'):
        raise ValueError(kind)
    repo=Path(__file__).resolve().parents[1]
    (repo/'.local').mkdir(exist_ok=True)
    dest=Path(tempfile.mkdtemp(prefix='matrix-'+kind+'-',dir=repo/'.local'))
    for folder in ('common','gradle','src','neoforge','models','scripts'):
        ignore=['*.zip','__pycache__']
        if folder=='scripts':
            ignore.append('loader-probe')
        if folder=='models':
            ignore.append('sewing_station_noise.png')
        shutil.copytree(repo/folder,dest/folder,ignore=shutil.ignore_patterns(*ignore))
    for file in ('gradlew','gradlew.bat','gradle.properties','build.gradle','settings.gradle','CREDITS.md'):
        shutil.copyfile(repo/file,dest/file)
    mods=repo/'build/schema3/gametest-jei/mods'
    if not mods.exists():
        mods=repo/'.local/validation/current/public/build/schema3/gametest-jei/mods'
    if mods.is_dir():
        shutil.copytree(mods,dest/'build/schema3/gametest-jei/mods')
    if (repo/'fabric').is_dir():
        shutil.copytree(repo/'fabric/src',dest/'fabric/src')
        for name in ('build.gradle','settings.gradle'):
            shutil.copyfile(repo/'fabric'/name,dest/'fabric'/name)
    root=dest/'src/main/resources'
    def read(p):
        return (root/p).read_bytes() if (root/p).exists() else None
    def update(path,fn):
        data=json.loads(read(path))
        fn(data)
        (root/path).write_text(json.dumps(data,ensure_ascii=False,indent=2),encoding='utf8')
    prefix=f'assets/{NS}/'
    for i in range(7 if kind=='pages' else 1):
        key='test_'+kind+str(i)
        clone='shiroko'
        for file in ['blockstates','models/block','models/item']:
            data=read(prefix+file+'/'+clone+'.json')
            if file=='blockstates':
                data=data.replace(b':block/shiroko',(':block/'+key).encode())
            (root/prefix/file/(key+'.json')).write_bytes(data)
        for file in ('plushies','colors'):
            update('bapp/'+file+'.json',lambda d:d.update({key:d[clone]}))
        update('bapp/lifecycle.json',lambda d:d['roles'].update({key:dict(state='active',revision=1)}))
        if kind=='independent':
            update('bapp/buffs.json',lambda d:d.update({key:d[clone]}))
        else:
            update('bapp/buffs.json',lambda d:d['hoshino']['variants'].append(key))
        update(f'data/{NS}/tags/item/plushies.json',lambda d:d['values'].append(NS+':'+key))
        for lang in ('zh_cn','en_us','ja_jp','ko_kr'):
            update(prefix+'lang/'+lang+'.json',lambda d:d.update({f'block.{NS}.{key}':key,f'{NS}.doll.{key}':key}))
    update(f'data/{NS}/sewing.json',lambda d:d['overrides'].update({key:[
        {'item':'minecraft:diamond','count':3},{'tag':'minecraft:wool','count':1}]}))
    validate(read)
    from role_history import candidate, BASE
    (dest/'scripts/compat/roles.json').write_text(json.dumps(candidate(root,json.loads(BASE.read_bytes()))))
    return dest

if __name__=='__main__':
    print(fixture(sys.argv[1]))
