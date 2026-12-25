"""Build isolated real dev.30 -> current -> restart GameTest worlds. Never accepts a game directory."""
import json, os, shutil, subprocess, tempfile, zipfile
from pathlib import Path
from resource_rules import NS

ROOT = Path(__file__).resolve().parents[1]
BASE = '4dc0ced7abf10e8d392ecff5aa062df35ee99230'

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
    update(root/'bapp/lifecycle.json',lambda d:d['roles']['hina'].update(revision=2))
    from resource_rules import validate
    validate(lambda path:(root/path).read_bytes() if (root/path).exists() else None)

def run(base,phase):
    folder=base/phase
    folder.mkdir()
    if phase=='before':
        archive=base/'baseline.zip'
        subprocess.run(['git','archive','--format=zip','-o',str(archive),BASE],cwd=ROOT,check=True)
        with zipfile.ZipFile(archive) as src:
            src.extractall(folder)
    else:
        for name in ('common','neoforge','src','gradle','scripts'):
            shutil.copytree(ROOT/name,folder/name,ignore=shutil.ignore_patterns('__pycache__'))
        for name in ('gradlew','gradlew.bat','settings.gradle','build.gradle','gradle.properties','CREDITS.md'):
            shutil.copyfile(ROOT/name,folder/name)
        changes(folder/'src/main/resources')
    code=(ROOT/'scripts/fixtures/UpgradeTests.java').read_text(encoding='utf8')
    if phase!='before':
        if code.count('var ticket=ledger.desk')!=1:
            raise ValueError('Missing compaction test hook')
        code=code.replace('var ticket=ledger.desk', '''h.assertTrue(ledger.journal.compact(),"compact");
                ledger.journal.step();
                ledger.journal.finish();
                h.assertTrue(ledger.journal.stats().contains("singles=0") &&
                        ledger.journal.evidence(serial).contains("item"),"lost old journal");
                var ticket=ledger.desk''')
    (folder/'neoforge/src/main/java/dev/bapp/UpgradeTests.java').write_text(code,encoding='utf8')
    with (folder/'build.gradle').open('a',encoding='utf8') as f:
        f.write("""
sourceSets.main.java.exclude('dev/bapp/test/**')
neoForge.runs.gameTestServer {
    gameDirectory = file('../server')
    systemProperty 'bapp.phase', providers.gradleProperty('upgradePhase').get()
}
""")
    for step in (['before'] if phase=='before' else ['after','restart','next']):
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
    (ROOT/'.local').mkdir(exist_ok=True)
    base=Path(tempfile.mkdtemp(dir=ROOT/'.local',prefix='upgrade-'))
    print(base,flush=True)
    run(base,'before')
    run(base,'after')
