"""Isolated schema-3 restart and catalogue evolution tests. No player worlds."""
import argparse, json, os, shutil, subprocess, tempfile
from pathlib import Path
from resource_rules import NS

ROOT = Path(__file__).resolve().parents[1]

def update(file, edit):
    data=json.loads(file.read_bytes())
    edit(data)
    file.write_text(json.dumps(data,ensure_ascii=False),encoding='utf8')

def changes(root):
    assets=root/'assets'/NS
    old='ayane-ii'
    new='fixture_new'
    for name in ('plushies','colors'):
        update(root/f'bapp/{name}.json',lambda d:d.update({new:d.pop(old)}))
    update(root/'bapp/buffs.json',lambda d:d['ayane'].update(variants=[new]))
    def unlocks(data):
        data['version']=3
        rules=data['rules']
        rules[new]=rules.pop(old)
        rules['yuuka-motors']=dict(trigger='event',action='ride',value='minecart',
                                   match='all',conditions={'min_y':-2048})
        rules['mutsuki-ii']=dict(trigger='event',action='craft',value='minecraft:map')
        rules['koyuki-ice']=dict(trigger='press',match='any',conditions=['snow','rain'])
    update(root/'bapp/variant_unlocks.json',unlocks)
    update(root/'bapp/lifecycle.json',lambda d:d['roles'][old].update(state='legacy'))
    update(root/'bapp/lifecycle.json',lambda d:d['roles'].update({new:dict(state='active',revision=1)}))
    for sub in ('blockstates','models/block','models/item'):
        source=assets/sub/(old+'.json')
        (assets/sub/(new+'.json')).write_bytes(source.read_bytes().replace(old.encode(),new.encode()))
        source.unlink()
    for lang in (assets/'lang').glob('*.json'):
        update(lang,lambda d:d.update({'block.'+NS+'.'+new:new,NS+'.doll.'+new:new}))
    update(root/f'data/{NS}/tags/item/plushies.json',lambda d:d['values'].append(NS+':'+new))
    update(assets/'models/block/hina.json',lambda d:d.update(ambientocclusion=not d.get('ambientocclusion',True)))
    update(root/'bapp/lifecycle.json',lambda d:d['roles']['hina'].update(state='hidden',revision=2))
    from resource_rules import validate
    validate(lambda path:(root/path).read_bytes() if (root/path).exists() else None)

def run(base,phase):
    folder=base/phase
    folder.mkdir()
    for name in ('common','neoforge','src','gradle','scripts'):
        shutil.copytree(ROOT/name,folder/name,ignore=shutil.ignore_patterns('__pycache__','loader-probe'))
    for name in ('gradlew','gradlew.bat','settings.gradle','build.gradle','gradle.properties','CREDITS.md'):
        shutil.copyfile(ROOT/name,folder/name)
    if phase=='after':
        changes(folder/'src/main/resources')
    code=(ROOT/'scripts/fixtures/UpgradeTests.java').read_text(encoding='utf8')
    (folder/'neoforge/src/main/java/dev/bapp/UpgradeTests.java').write_text(code,encoding='utf8')
    with (folder/'build.gradle').open('a',encoding='utf8') as f:
        f.write("""
sourceSets.main.java.exclude('dev/bapp/test/**')
neoForge.runs.gameTestServer {
    gameDirectory = file('../server')
    systemProperty 'bapp.phase', providers.gradleProperty('upgradePhase').get()
}
""")
    steps={'before':['before'],'after':['after','restart','next'],'current':['before','after','restart']}
    for step in steps[phase]:
        if phase=='after' and step=='restart':
            update(folder/'src/main/resources/bapp/lifecycle.json',lambda d:d['roles']['hina'].update(state='active'))
        if step=='next':
            # Simulated next catalogue, not a new release: retire an existing design, advance a model revision.
            update(folder/'src/main/resources/bapp/lifecycle.json',lambda d:d['roles']['hina'].update(state='retired',revision=3))
        cmd=['gradlew.bat'] if os.name=='nt' else ['sh','gradlew']
        subprocess.run(cmd+['--offline','-PupgradePhase='+step,'runGameTestServer'],cwd=folder,check=True)
        log=(base/'server/logs/latest.log').read_text(encoding='utf8',errors='replace')
        if 'All 1 required tests passed' not in log:
            raise RuntimeError('Expected one isolated upgrade test: '+step)
        print('Verified upgrade phase',step,flush=True)

if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('--current',action='store_true',help='fresh world, claim and restart with one working tree build')
    args=parser.parse_args()
    (ROOT/'.local').mkdir(exist_ok=True)
    base=Path(tempfile.mkdtemp(dir=ROOT/'.local',prefix='upgrade-'))
    print(base,flush=True)
    if args.current:
        run(base,'current')
    else:
        run(base,'before')
        run(base,'after')
