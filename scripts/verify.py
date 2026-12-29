"""Smoke-test the distributable independently from the dev classpath."""
import json
import base64
from pathlib import Path
import os
import re
import sys
import zipfile
import role_history
from resource_rules import validate, sources, original as source_model
from collections import Counter
from tool_resources import validate_tools, validate_tool_sources
from motion_resources import validate_motions
from plush_model_repairs import (
    FROZEN_KOYUKI, ICE_SHELL_FACE_FLIPS, ICE_SHELL_OVERLAYS, MOTORS, MOTORS_DECAL_INDEX,
    MOTORS_LABEL_Z, repair_model,
)

if not __debug__:
    raise RuntimeError("Run verification without Python -O")

ns = 'blue_archive_plushies_plus'
root = f'assets/{ns}/'

def faces(elements):
    # Compare geometry per face, including transforms and UV. Splitting a mixed
    # cuboid into two elements must not silently lose or duplicate a face.
    return Counter(json.dumps((dict(e, faces={}), side, face), sort_keys=True)
                   for e in elements for side, face in e['faces'].items())

with zipfile.ZipFile(sys.argv[1]) as jar:
    assert jar.testzip() is None
    assert jar.read('CREDITS.md') and jar.read('META-INF/neoforge.mods.toml')
    assert not any(p.startswith('dev/bapp/') and ('Tests$' in p or p.endswith('Tests.class')) for p in jar.namelist())
    assert not any(p.startswith('dev/bapp/test/') or p.endswith('/empty.nbt') for p in jar.namelist())
    metadata = jar.read('META-INF/neoforge.mods.toml').decode('utf-8')
    optional = next(part for part in metadata.split(f'[[dependencies.{ns}]]') if 'modId="jei"' in part)
    assert 'type="optional"' in optional and 'side="CLIENT"' in optional
    assert 'versionRange="*"' in optional, 'Do not block startup on the optional JEI version'
    assert not any(p.startswith(('mezz/jei/', 'com/github/tartaricacid/netmusic/', 'dev/felnull/imp/'))
                   for p in jar.namelist())
    for cls in ('PlushJeiPlugin', 'SewingCategory', 'SewingTransfer', 'BondTesterCategory', 'BondTesterGuide'):
        data = jar.read('dev/bapp/client/jei/'+cls+'.class')
        if cls == 'PlushJeiPlugin':
            assert b'Lmezz/jei/api/JeiPlugin;' in data
    for cls in jar.namelist():
        if cls.startswith('dev/bapp/') and cls.endswith('.class') and not cls.startswith('dev/bapp/client/jei/'):
            data = jar.read(cls)
            assert b'mezz/jei/' not in data and b'dev/bapp/client/jei/' not in data, cls
    version = re.search(r'(?m)^version="([^"]+)"$', metadata).group(1)
    assert '${' not in version and f'-{version}' in os.path.basename(sys.argv[1]), (version, sys.argv[1])
    catalogue = json.loads(jar.read('bapp/plushies.json'))
    assert 'bapp/variant_unlocks.json' in jar.NameToInfo
    from resource_rules import EVENTS
    assert json.loads(jar.read('bapp/unlock_events.json'))==EVENTS
    validate(lambda path: jar.read(path) if path in jar.NameToInfo else None)
    rules = json.loads(jar.read('bapp/materials.json'))
    life=json.loads(jar.read('bapp/lifecycle.json'))
    role_history.check(jar.read,life,catalogue,json.loads(role_history.BASE.read_bytes()),set(),artwork=True)
    baseline=json.loads(role_history.BASE.read_bytes())
    role_history.locked({k:dict(state=v['state'],revision=v['revision'],
        visual=role_history.visual(jar.read,k) if k in catalogue else None)
        for k,v in life['roles'].items()},baseline)
    for key,row in life['roles'].items():
        if row['state']=='legacy':
            assert json.loads(jar.read(root+'blockstates/'+key+'.json'))['variants']['']['model']==ns+':block/legacy_parcel'
            assert json.loads(jar.read(root+'models/item/'+key+'.json'))['parent']=='minecraft:builtin/entity'
    assert rules.keys() <= catalogue.keys()
    expected = {root+f'models/block/layers/{name}/{kind}.json'
                for name, layers in rules.items() for kind in layers}
    assert expected == {p for p in jar.namelist() if p.startswith(root+'models/block/layers/') and p.endswith('.json')}
    assert 'dev/bapp/client/WorldTranslucency.class' in jar.namelist()
    assert 'LevelRendererMixin' in json.loads(jar.read('bapp.mixins.json'))['client']
    colors = json.loads(jar.read('bapp/colors.json'))
    buffs = json.loads(jar.read('bapp/buffs.json'))
    covered = []
    for base, row in buffs.items():
        assert base in catalogue, base
        assert row['effect'].startswith('minecraft:') and row['amplifier']==0, base
        covered.append(base)
        covered.extend(row.get('variants', []))
        assert all(name in catalogue for name in row.get('variants', [])), base
    assert len(covered) == len(set(covered)) and set(covered) == set(catalogue), 'held buff coverage'
    assert all(len(colors[k])==6 and 0 <= int(colors[k],16) <= 0xffffff for k in catalogue)
    def read(path):
        return json.loads(jar.read(root + path + '.json'))
    assert len({r['effect'] for r in buffs.values()}) <= 14, "add effect pagination before increasing the pool"
    assert 'PlushMigrationMixin' not in json.loads(jar.read('bapp.mixins.json')).get('mixins', [])
    for removed in ('mixin/PlushMigrationMixin','LegacyCustody','JournalMaintenance'):
        assert 'dev/bapp/'+removed+'.class' not in jar.namelist(), removed
    for cls in ('SewingStation','SewingMenu','Patterns','client/SewingScreen','SaveFormat','CompanionRegistry'):
        assert jar.read('dev/bapp/'+cls+'.class')
    for item in ('sewing_station','blank_pattern','pose_pin'):
        assert json.loads(jar.read(f'data/{ns}/recipe/{item}.json'))['result']['id']==ns+':'+item
        assert json.loads(jar.read(f'data/{ns}/advancement/recipes/misc/{item}.json'))['rewards']['recipes']==[ns+':'+item]
        assert read('models/item/'+item)['parent']
    controller_recipe=json.loads(jar.read(f'data/{ns}/recipe/action_controller.json'))
    assert controller_recipe['result']['id']==ns+':action_controller'
    assert json.loads(jar.read(f'data/{ns}/advancement/recipes/misc/action_controller.json'))['rewards']['recipes']==[ns+':action_controller']
    controller_model=read('models/item/action_controller')
    assert controller_model.get('textures', {}).get('0')==ns+':item/action_controller'
    assert controller_model.get('elements')
    for path in jar.namelist():
        if path.startswith(f'data/{ns}/') and path.endswith('.json'):
            assert all((ns+':'+name).encode() not in jar.read(path) for name in ('bond_test_plus','bond_test_minus')), path
    assert jar.read(f'data/{ns}/loot_table/blocks/sewing_station.json')
    machine=read('models/block/sewing_station')
    models=Path(__file__).resolve().parents[1]/'models'
    validate_tools(jar.read,models)
    validate_tool_sources(jar.read,jar.namelist())
    validate_motions(jar.read)
    if any(p.startswith(('bapp/test/', 'dev/bapp/test/')) for p in jar.namelist()):
        raise ValueError('Test fixture in distributable')
    for cls in ('Motions','ActionWheel','client/ActionWheelScreen','client/MotionModels'):
        assert jar.read('dev/bapp/'+cls+'.class')
    assert jar.read('dev/bapp/BondTester.class') and jar.read('dev/bapp/ActionController.class')
    for cls in ('HandbookItem','HandbookItem$Progress','HandbookRoster','client/HandbookScreen'):
        assert jar.read('dev/bapp/'+cls+'.class')
    book=read('models/item/plush_handbook')
    source=json.loads((models/'schale_tablet.bbmodel').read_text('utf8'))
    assert book['display']==source['display'] and len(book['elements'])==len(source['elements'])
    assert book['textures']['0']==ns+':item/plush_handbook'
    assert jar.read(root+'textures/item/plush_handbook.png')==base64.b64decode(source['textures'][0]['source'].split(',')[1])
    for cube,original in zip(book['elements'],source['elements']):
        assert all(cube[k]==original[k] for k in ('from','to'))
        active={k:v for k,v in original['faces'].items() if v.get('texture') is not None}
        assert set(cube['faces'])==set(active)
        for side,face in active.items():
            actual=cube['faces'][side]
            assert actual['texture']=='#'+str(face['texture'])
            assert actual['uv']==[value*16/source['resolution'][axis] for value,axis in zip(face['uv'],('width','height')*2)]
            assert actual.get('rotation',0)==face.get('rotation',0)
    for model,bb in [('plush_handbook','schale_tablet'),('gift_box','gift_box')]:
        from itertools import combinations
        src=json.loads((models/(bb+'.bbmodel')).read_text('utf8'))
        baked=read('models/item/'+model)
        assert baked['display']==src['display']
        assert len(baked['elements'])==len(src['elements'])==len(set(src['outliner']))
        assert jar.read(root+'textures/item/'+model+'.png')==base64.b64decode(src['textures'][0]['source'].split(',')[1])
        for elem in baked['elements']:
            assert all(0<=a<b<=16 for a,b in zip(elem['from'],elem['to']))
            for f in elem['faces'].values():
                assert f['texture']=='#0' and all(0<=x<=16 for x in f['uv'])
        for a,b in combinations(baked['elements'],2):
            assert any(a['from'][i]>=b['to'][i] or a['to'][i]<=b['from'][i] for i in range(3)), (model,a,b)
    assert set(json.loads(jar.read(f'data/{ns}/tags/item/plushies.json'))['values'])=={ns+':'+k for k in life['roles']}
    assert json.loads(jar.read(f'data/{ns}/recipe/gift_box.json'))['result']['id']==ns+':gift_box'
    assert read('models/item/blank_pattern')['textures']['layer0']==ns+':item/blank_pattern'
    for texture,size in [('item/blank_pattern',(32,32)),('gui/handbook',(372,230))]:
        image=jar.read(root+'textures/'+texture+'.png')
        assert image[1:4]==b'PNG' and tuple(int.from_bytes(image[i:i+4],'big') for i in (16,20))==size
    for app in ('roster','partners','compose','office','goals','preferences'):
        icon=jar.read(root+'textures/gui/apps/'+app+'.png')
        assert icon[1:4]==b'PNG' and icon[16:24]==(120).to_bytes(4,'big')*2 and icon[25]==6, app
    item='plush_handbook'
    assert json.loads(jar.read(f'data/{ns}/recipe/{item}.json'))['result']['id']==ns+':'+item
    assert json.loads(jar.read(f'data/{ns}/advancement/recipes/misc/{item}.json'))['rewards']['recipes']==[ns+':'+item]
    print('Handbook verified',len(book['elements']),sum(len(e['faces']) for e in book['elements']))
    export=json.loads((models/'sewing_station.json').read_text('utf8'))
    original=json.loads((models/'sewing_station.bbmodel').read_text('utf8'))
    assert machine['elements']==export['elements'] and machine['display']==export['display']
    assert len(original['elements'])==len(machine['elements'])
    assert machine['render_type']=='minecraft:cutout'
    for slot,ref in machine['textures'].items():
        key=Path(export['textures'][slot]).stem
        data=next(t for t in original['textures'] if Path(t['name']).stem==key)['source']
        assert jar.read(root+'textures/'+ref.split(':')[1]+'.png')==base64.b64decode(data.split(',')[1])
    for e in machine['elements']:
        assert all(f['texture'][1:] in machine['textures'] for f in e['faces'].values())
    states=read('blockstates/sewing_station')['variants']
    for i,direction in enumerate(('south','west','north','east')):
        for low in (False,True):
            assert states['facing='+direction+',lowered='+str(low).lower()]=={
                'model':ns+':block/sewing_station'+('_lowered' if low else ''),'y':90*i}
    low=read('models/block/sewing_station_lowered')
    for cube in low['elements']:
        for key in ('from','to'):
            cube[key][1]+=8
        if 'rotation' in cube:
            cube['rotation']['origin'][1]+=8
    assert low==machine
    assert jar.read(root+'textures/item/pose_pin.png')
    for fx in ('note','star'):
        assert read('particles/'+fx)['textures']==[ns+':'+fx]
        assert jar.read(root+'textures/particle/'+fx+'.png')
    assert 'PlushHandMixin' in json.loads(jar.read('bapp.mixins.json'))['client']
    print('Sewing station verified',len(machine['elements']),sum(len(e['faces']) for e in machine['elements']))
    station_keys = 'upgrade designs slot ready empty charge remove fuel freeSwitch recommend insert toEdit insertHint page upgradeCost craftCost dance patternCost creative apply applied make special learn found missing locked off short count unlock'.split()
    for cls in ('Companions','CompanionEvents','CompanionLedger','core/Bond'):
        assert jar.read('dev/bapp/'+cls+'.class')
    tree = {p.split('/')[-1][:-5]:json.loads(jar.read(p)) for p in jar.namelist()
            if p.startswith(f'data/{ns}/advancement/companions/') and p.endswith('.json')}
    assert len(tree)>=37 and 'met' in tree
    for key,node in tree.items():
        assert node['criteria']['event']['trigger']=='minecraft:impossible'
        path=set()
        while 'parent' in node:
            parent=node['parent']
            assert parent.startswith(ns+':companions/') and parent not in path
            path.add(parent)
            node=tree[parent.split('/')[-1]]
        assert node is tree['met']
    for locale in ('zh_cn', 'en_us', 'ja_jp', 'ko_kr'):
        labels = read('lang/' + locale)
        for trigger in ('dance','minecart','snow','explosion','offhand','biomes'):
            key=ns+'.unlock.'+trigger
            assert labels[key].count('%s')==(2 if trigger in ('explosion','offhand','biomes') else 1),(locale,key)
        for key,node in tree.items():
            for field in ('title','description'):
                k=node['display'][field]['translate']
                assert labels[k].strip(),(locale,k)
        for field in 'partners profile history mine total day time meters maker date guide back none hug sessions rescue worlds bond'.split():
            assert labels[ns+'.album.'+field].strip(),(locale,field)
        assert labels[ns+'.configuration.keepMaxBond'].strip()
        for field in 'roster goals preferences office compose refresh wrapHint deskHint prepare recipient message boxCost confirm send noMail status.ground status.gift status.inbox status.declined status.unknown status.safe copyId withdraw claim decline letters arrival done failed rank1 rank2 rank3 rank4 rank5 back'.split():
            assert labels[ns+'.album.'+field].strip(),(locale,field)
        assert labels['item.'+ns+'.gift_box'].strip()
        for setting in ['bindOwner','autoReturnExpired']:
            assert labels[ns+'.configuration.'+setting].strip()
        assert labels['item.'+ns+'.plush_handbook'] and labels['item.'+ns+'.pose_pin']
        assert ns+'.sew.first' not in labels and ns+'.album.first' not in labels
        for suffix in 'pin.lock pin.unlock pin.hint album.favorites album.star album.unstar album.search album.any album.abydos album.gehenna album.millennium album.arius album.other'.split():
            assert labels[ns+'.'+suffix].strip(), (locale,suffix)
        for setting in ('musicDance musicRotation sideSqueeze plushRenderDistance rescueParticles musicParticles '
                        'particleSize voices voiceVolume favorites fullDanceDistance fullDanceDistance.tooltip '
                        'bondNotices anniversaryNotices noticeDuration partnerSort partnerCarriedOnly partnerSentOnly '
                        'rescueParticleCount musicParticleDensity density.light density.standard density.lively '
                        'musicParticleLimit musicParticleDistance').split():
            assert labels[ns+'.configuration.'+setting].strip(), (locale,setting)
        for setting in ('enableBondTools enableBondTools.tooltip bondToolsRequireOp bondToolsRequireOp.tooltip').split():
            assert labels[ns+'.configuration.'+setting].strip(), (locale,setting)
        for key in ('shortId eraseRecord retire eraseTitle eraseWarning eraseDetails eraseConfirm retireTitle retireWarning '
                    'retireDetails retireFinalTitle retireFinalWarning retireFinalDetails cancel confirm continue '
                    'confirmRetire deleting eraseDone retireDone deleteFailed').split():
            assert labels[ns+'.album.'+key].strip(), (locale,key)
        for key in 'suffix help count patterns record all owned missing variant empty drag learned locked normal dance repeat learn cost related station paper music'.split():
            value=labels[ns+'.album.'+key]
            assert value.strip() and value.count('%s')=={'count':2,'patterns':2,'dance':1,'related':1}.get(key,0),(locale,key)
        for key in 'sew upgrade charge once standard choice guardian cursor clear choose insert charged active stale'.split():
            value = labels[ns+'.viewer.'+key]
            assert value.strip() and value.count('%s') == int(key == 'choice'), (locale,key)
        for key in 'bond_test bond_test.plus bond_test.minus bond_test.hold bond_test.action bond_test.access'.split():
            assert labels[ns+'.viewer.'+key].strip(), (locale,key)
        assert labels['block.'+ns+'.sewing_station'] and labels['item.'+ns+'.blank_pattern']
        for k in station_keys:
            value=labels[ns+'.sew.'+k]
            assert value and value.count('%s')=={'page':2,'found':1,'dance':1,'recommend':1,'count':3}.get(k,0), (locale,k)
        for suffix in ('charged','charge_hint','already_charged','buff'):
            assert labels[ns+'.'+suffix].strip()
        for name in catalogue:
            assert labels[f'block.{ns}.{name}'].strip()
    for name in catalogue:
        assert read('blockstates/'+name)['variants']['']['model'] == ns+':block/'+name
        item = read('models/item/'+name)
        assert item['parent'] == 'minecraft:builtin/entity'
        assert item['gui_light'] == 'front', name
        assert 'head' in item['display']
        model = read('models/block/'+name)
        assert model['render_type'] == 'minecraft:cutout', name
        slots = set()
        layers = {}
        for kind, assigned in rules.get(name, {}).items():
            assert kind in ('translucent',) and assigned and not slots.intersection(assigned)
            slots.update(assigned)
            extra = read(f'models/block/layers/{name}/{kind}')
            assert extra['textures'] == model['textures'] and extra['render_type']=='minecraft:'+kind
            assert {f['texture'] for e in extra['elements'] for f in e['faces'].values()} == set(assigned)
            layers[kind] = extra['elements']
        assert not any(f['texture'] in slots for e in model['elements'] for f in e['faces'].values())
        elements = model['elements'] + [e for part in layers.values() for e in part]
        if name == MOTORS:
            decal = model['elements'][MOTORS_DECAL_INDEX]
            assert decal['from'][2] == decal['to'][2] == MOTORS_LABEL_Z, name
            assert set(decal['faces']) == {'north'}, name
            assert decal['faces']['north']['uv'] == [4.5, 2, 6.5, 2.49975], name
        elif name == FROZEN_KOYUKI:
            assert sum(faces(model['elements']).values()) == 1377
            assert Counter(f['texture'] for e in layers['translucent'] for f in e['faces'].values()) == {'#2':6,'#3':6}
            for index, axis, _, moved in ICE_SHELL_OVERLAYS:
                overlay = elements[index]
                assert overlay['from'][axis] == overlay['to'][axis] == moved, name
            for index, _, outward in ICE_SHELL_FACE_FLIPS:
                sides = elements[index]['faces']
                assert set(sides) == {outward} and sides[outward]['texture'] == '#3', (name, index)
        for tex in model['textures'].values():
            assert tex.startswith(ns+':')
            assert jar.read(root+'textures/'+tex.split(':')[1]+'.png').startswith(b'\x89PNG\r\n\x1a\n')
        for element in elements:
            assert all(-16 <= v <= 32 for v in element['from']+element['to'])
            assert element.get('rotation', {}).get('angle', 0) in (0, 22.5, -22.5, 45, -45)
            for face in element['faces'].values():
                assert face['texture'].removeprefix('#') in model['textures']
        print(name, len(elements), 'elements OK')
    print('JAR integrity and four locales OK')

    # Optional original ZIP for checking a fresh import without redistributing it.
    if len(sys.argv) > 2:
        repo=Path(__file__).resolve().parents[1]
        mapping=sources(repo,catalogue)
        with zipfile.ZipFile(sys.argv[2]) as main, zipfile.ZipFile(sys.argv[3]) as classic:
            for name, source in catalogue.items():
                raw, texture=source_model(main,classic,repo,mapping,name,source)
                baked=read('models/block/'+name)
                for slot,location in raw['textures'].items():
                    dest=baked['textures'][slot].split(':')[1]
                    assert jar.read(root+'textures/'+dest+'.png')==texture(location.removeprefix('minecraft:')), (name,slot)
                display = read('models/item/'+name)['display']
                assert all(display[k] == v for k, v in raw['display'].items()), name
                repair_model(name, raw)
                repaired = read('models/block/'+name)
                combined = faces(repaired['elements'])
                for kind in rules.get(name, {}):
                    combined.update(faces(read(f'models/block/layers/{name}/{kind}')['elements']))
                assert combined == faces(raw['elements']), name
                print(name, 'original settings and geometry match')
