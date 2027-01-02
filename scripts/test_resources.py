"""Dev.22 shared acceptance samples. No writes to project assets."""
import json
import shutil
import subprocess
import tempfile
import unittest
import zipfile
from pathlib import Path
from import_plush import ROOT, ASSETS, TAG, plan, commit
from resource_rules import decode, validate, safe, original, NS
import voice_pack
from voice_pack import resolve

class Rules(unittest.TestCase):
    def setUp(self):
        self.base=ROOT/'src/main/resources'
        self.table={}
        for lang in (self.base/'assets'/NS/'lang').glob('*.json'):
            self.table[lang.relative_to(self.base).as_posix()]=decode(lang.read_bytes())
        for path in list((self.base/'bapp').glob('*.json'))+[self.base/TAG,self.base/f'data/{NS}/sewing.json']:
            self.table[path.relative_to(self.base).as_posix()]=decode(path.read_bytes())

    def check(self):
        return validate(lambda p: json.dumps(self.table[p]) if p in self.table else None)

    def test_item_and_advancement_ids(self):
        from resource_rules import RESERVED
        assets=self.base/'assets'/NS
        data=self.base/'data'/NS
        items={p.stem for p in (assets/'models/item').glob('*.json')}
        blocks={p.stem for p in (assets/'blockstates').glob('*.json')}
        self.assertEqual(items,set(self.table['bapp/lifecycle.json']['roles']) | (RESERVED-{'legacy_parcel'}))
        recipes={p.stem for p in (data/'recipe').glob('*.json')}
        rewards=data/'advancement/recipes/misc'
        self.assertEqual(recipes,{p.stem for p in rewards.glob('*.json')})
        for key in recipes:
            self.assertIn(key,items)
            result=decode((data/'recipe'/(key+'.json')).read_bytes())['result']
            self.assertEqual(result['id'],NS+':'+key)
            self.assertEqual(decode((rewards/(key+'.json')).read_bytes())['rewards']['recipes'],[result['id']])
        labels={('block.' if k in blocks else 'item.')+NS+'.'+k for k in items}
        for path in (data/'advancement/companions').glob('*.json'):
            goal=decode(path.read_bytes())
            parent=goal.get('parent','')
            if parent.startswith(NS+':'):
                self.assertTrue((data/'advancement'/(parent.split(':')[1]+'.json')).is_file(),parent)
            display=goal['display']
            icon=display['icon']['id']
            if icon.startswith(NS+':'):
                self.assertIn(icon.split(':')[1],items)
            for field in ('title','description'):
                labels.add(display[field]['translate'])
        for locale in ('zh_cn','en_us','ja_jp','ko_kr'):
            lang=decode((assets/'lang'/(locale+'.json')).read_bytes())
            self.assertFalse(labels-lang.keys(),(locale,labels-lang.keys()))

    def test_current_and_legacy(self):
        self.check()
        for name in ('schools','effects','format','speakers'):
            del self.table['bapp/'+name+'.json']
        self.check()

    def test_reject_invalid(self):
        samples=[
            ('bapp/variant_unlocks.json',lambda d:d.update(version=True)),
            ('bapp/variant_unlocks.json',lambda d:d['rules'].update(hina={'trigger':'dance'})),
            ('bapp/variant_unlocks.json',lambda d:d['rules']['beena'].update(trigger='unknown')),
            ('bapp/variant_unlocks.json',lambda d:d['rules']['hoshino-wandering'].update(count=True)),
            ('bapp/variant_unlocks.json',lambda d:d['rules']['aru-shocked'].update(radius=33)),
            ('bapp/variant_unlocks.json',lambda d:d['rules']['ayane-ii'].update(item='minecraft:air')),
            ('bapp/format.json',lambda d:d.update(resource_schema=99)),
            ('bapp/plushies.json',lambda d:d.pop('hoshino')),
            ('bapp/colors.json',lambda d:d.pop('rio')),
            (TAG,lambda d:d['values'].append(d['values'][0])),
            (TAG,lambda d:d['values'].pop()),
            ('bapp/schools.json',lambda d:d.update(hina='any')),
            ('bapp/buffs.json',lambda d:d['hina'].pop('amplifier')),
            ('bapp/buffs.json',lambda d:d['hina'].update(variants=['hoshino-wandering'])),
            ('bapp/buffs.json',lambda d:d['hina'].update(variants=['hina'])),
            ('bapp/buffs.json',lambda d:d['hina'].update(variants=['missing'])),
            ('bapp/materials.json',lambda d:d.update(hina={'glow':['#1']})),
            (f'data/{NS}/sewing.json',lambda d:d.update(version=2)),
            (f'data/{NS}/sewing.json',lambda d:d['overrides'].update(missing=d['default'])),
            (f'data/{NS}/sewing.json',lambda d:d['default'][0].update(count=True)),
            (f'data/{NS}/sewing.json',lambda d:d['default'][0].update(count=65)),
            (f'data/{NS}/sewing.json',lambda d:d['default'][0].update(item='minecraft:stone')),
            (f'data/{NS}/sewing.json',lambda d:d['default'][0].update(tag=NS+':plushies')),
            (f'data/{NS}/sewing.json',lambda d:d['default'][1].update(item=NS+':hoshino')),
            ('bapp/effects.json',lambda d:d.pop())]
        for path,change in samples:
            with self.subTest(path=path):
                self.setUp()
                change(self.table[path])
                with self.assertRaises(ValueError):
                    self.check()
        with self.assertRaises(ValueError):
            decode('{"id":1,"id":2}')

    def test_last_recommendation(self):
        self.table['bapp/buffs.json']['hiyori']['effect']='minecraft:speed'
        self.check()
        self.assertIn('minecraft:slow_falling',self.table['bapp/effects.json'])

    def test_malformed_types(self):
        for path,value in (
            ('bapp/format.json',None), ('bapp/effects.json',None),
            ('bapp/schools.json',[]), ('bapp/speakers.json',None),
            ('bapp/schools.json',{'hina':[]}), ('bapp/speakers.json',{'hina':3}),
            ('bapp/buffs.json',{'hoshino':None}),
            ('bapp/materials.json',{'koyuki-ice':None}),
            ('bapp/materials.json',{'koyuki-ice':{'translucent':[[]]}}),
            (TAG,{'values':[{}]}), (TAG,None),
            (f'data/{NS}/sewing.json',None),
            (f'data/{NS}/sewing.json',{'version':1,'default':[None,None],'overrides':{}}),
            (f'data/{NS}/sewing.json',{'version':1,'default':[
                {'item':3,'count':1},{'item':'minecraft:string','count':1}],'overrides':{}})):
            with self.subTest(path=path,value=value):
                self.setUp()
                self.table[path]=value
                with self.assertRaises(ValueError):
                    self.check()

    def test_lifecycle(self):
        life=self.table['bapp/lifecycle.json']['roles']
        life['hina']['state']='hidden'
        self.check()
        for row in ({'state':'legacy','revision':1},{'state':'active','revision':True},
                    {'state':'unknown','revision':1},{'state':'active','revision':0}):
            life['hina']=row
            with self.assertRaises(ValueError):
                self.check()
        del life['hina']
        with self.assertRaises(ValueError):
            self.check()

    def test_replacement_requires_revision(self):
        import role_history
        life=self.table['bapp/lifecycle.json']
        previous=decode(role_history.BASE.read_bytes())
        def read(path):
            raw=(self.base/path).read_bytes()
            return raw+b' ' if path.endswith('/block/hina.json') else raw
        def validate_change():
            role_history.check(read,life,self.table['bapp/plushies.json'],previous,set(),artwork=True)
        with self.assertRaisesRegex(ValueError,'revision bump'):
            validate_change()
        life['roles']['hina']['revision']+=1
        validate_change()
        previous['hina']['state']='legacy'
        with self.assertRaisesRegex(ValueError,'reused'):
            validate_change()

    def test_layer_revision(self):
        import role_history
        from copy import deepcopy
        previous=decode(role_history.BASE.read_bytes())
        current=deepcopy(previous)
        def read(path):
            return (self.base/path).read_bytes()
        def changed(path):
            if path.endswith('/koyuki-ice/translucent.json'):
                return b'{"textures":{}}'
            return read(path)
        with self.assertRaisesRegex(ValueError,'layer without revision bump'):
            role_history.check_layers(read,changed,previous,current)
        current['koyuki-ice']['revision']+=1
        role_history.check_layers(read,changed,previous,current)

    def test_multi_release_lifecycle(self):
        import role_history as history
        from copy import deepcopy
        life=deepcopy(self.table['bapp/lifecycle.json'])
        baseline=decode(history.BASE.read_bytes())
        live=dict(self.table['bapp/plushies.json'])
        life['roles']['fixture_new']=dict(state='active',revision=1)
        live['fixture_new']='fixture'
        next_lock=dict(baseline,fixture_new=dict(state='active',revision=1,visual='fixture'))
        with self.assertRaises(ValueError):
            history.locked(next_lock,baseline)
        history.check(None,life,live,baseline,set())
        with self.assertRaises(ValueError):
            history.check(None,self.table['bapp/lifecycle.json'],self.table['bapp/plushies.json'],next_lock,set())
        life['roles']['fixture_new']['state']='legacy'
        live.pop('fixture_new')
        history.check(None,life,live,next_lock,set())
        next_lock['fixture_new']['state']='legacy'
        live['fixture_new']='unrelated'
        life['roles']['fixture_new']['state']='active'
        with self.assertRaises(ValueError):
            history.check(None,life,live,next_lock,set())

    def test_reserved_id(self):
        self.table['bapp/plushies.json']['sewing_station']='local/model'
        self.table['bapp/colors.json']['sewing_station']='ffffff'
        with self.assertRaisesRegex(ValueError,'reserved registry ID'):
            self.check()

    def test_speakers(self):
        pools={'new':{'chat':['c']},'mapped':{'rescue':['r']},'base':{'chat':['b'],'hold':['h']}}
        self.assertEqual(resolve('new',pools,{'new':'mapped'},{'new':'base'}),
                         {'chat':['c'],'hold':['h'],'rescue':['r']})
        self.assertEqual(resolve('base-name',pools,{},{}),{})
        self.assertEqual(resolve('base-name',pools,None,{}),pools['base'])

    def test_paths(self):
        for bad in ('../x','/x','C:/x','a/../model.json','a\\..\\b','./x'):
            with self.assertRaises(ValueError):
                safe(ROOT,bad)

    def test_voice_pack_end_to_end(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)
            actor=root/'speaker'
            actor.mkdir()
            sample=next((ROOT/'voices').glob('review_ja/*/*.ogg'),None)
            ffmpeg=shutil.which('ffmpeg')
            used_fixture=False
            if ffmpeg:
                result=subprocess.run([ffmpeg,'-v','error','-f','lavfi','-i','sine=frequency=330:duration=0.5',
                                       '-ac','1','-ar','24000','-c:a','libvorbis',str(actor/'tone.ogg')])
                if result.returncode:
                    if sample is None:
                        self.fail('FFmpeg failed and no local OGG fixture is available')
                    shutil.copyfile(sample,actor/'tone.ogg')
                    used_fixture=True
            elif sample is not None:
                shutil.copyfile(sample,actor/'tone.ogg')
                used_fixture=True
            else:
                self.skipTest('FFmpeg or a local OGG fixture is required for voice packaging')
            if used_fixture:
                print('Using local OGG fixture because FFmpeg encoding is unavailable')
            pools={}
            for key in ('chat','hold','release','rescue'):
                shutil.copyfile(actor/'tone.ogg',actor/(key+'.ogg'))
                pools[key]=['speaker/'+key+'.ogg']
            spec=root/'selection.json'
            spec.write_text(json.dumps({'speaker':pools}))
            base=root/(voice_pack.jar_prefix+'test.jar')
            with zipfile.ZipFile(base,'w') as z:
                z.writestr('bapp/plushies.json','{"x":"a","y":"b"}')
                z.writestr('bapp/buffs.json','{"x":{"variants":["y"]}}')
                z.writestr('bapp/speakers.json','{"x":"speaker"}')
            with zipfile.ZipFile(base) as z:
                resources = {n:z.read(n) for n in z.namelist()}
            library = spec.with_suffix('.library.json')
            captions = {lang:lang for lang in ('zh_cn','en_us','ja_jp','ko_kr')}
            entry = dict(id='first',category='chat',sound='voice/speaker/chat',captions=captions)
            library.write_text(json.dumps({'x':dict(version=1,entries=[entry])}))
            voice_pack.check_selection(spec,resources)
            self.assertFalse((root/'test-builds').exists())
            invalid = dict(entry,captions=dict(captions,ko_kr=''))
            library.write_text(json.dumps({'x':dict(version=1,entries=[invalid])}))
            with self.assertRaisesRegex(ValueError,'Missing or long translation'):
                voice_pack.check_selection(spec,resources)
            library.write_text(json.dumps({'x':dict(version=1,entries=[entry])}))
            old=voice_pack.root
            try:
                voice_pack.root=root
                seed=base.read_bytes()
                fabric=root/(voice_pack.fabric_prefix+'test'+voice_pack.fabric_suffix+'.jar')
                fabric.write_bytes(seed)
                with zipfile.ZipFile(fabric,'a') as z:
                    z.writestr('fabric.mod.json',json.dumps(dict(id=voice_pack.ns,version='test'+voice_pack.fabric_suffix)))
                portable=voice_pack.build(fabric,spec,'fabric',pack_only=True)
                self.assertEqual(portable.parent,root/'test-builds'/'test'/'fabric')
                renamed=root/fabric.name.replace('test+', 'wrong+')
                renamed.write_bytes(fabric.read_bytes())
                with self.assertRaises(ValueError):
                    voice_pack.test_build_dir(renamed)
                forge = root/(voice_pack.forge_prefix+'test.jar')
                forge.write_bytes(seed)
                with zipfile.ZipFile(forge,'a') as z:
                    z.writestr('META-INF/mods.toml', f'[[mods]]\nmodId="{voice_pack.ns}"\nversion="test"')
                portable = voice_pack.build(forge,spec,'forge',pack_only=True)
                self.assertEqual(portable.parent,root/'test-builds'/'test'/'forge')
                wrong = root/(voice_pack.forge_prefix+'wrong.jar')
                wrong.write_bytes(forge.read_bytes())
                with self.assertRaises(ValueError):
                    voice_pack.test_build_dir(wrong)
                pack=voice_pack.build(base,spec,'standalone',pack_only=True)
                self.assertEqual(list(pack.parent.iterdir()),[pack])
                self.assertEqual(base.read_bytes(),seed)
                with zipfile.ZipFile(pack) as z:
                    self.assertIn('VOICE_NOTICE.md',z.namelist())
                    self.assertEqual(decode(z.read('pack.mcmeta'))['pack']['pack_format'],34)
                    self.assertIn(ASSETS+'sounds/voice/speaker/chat.ogg',z.namelist())
                    self.assertIn(ASSETS+'voice_library/x.json',z.namelist())
                    self.assertFalse(any(n.endswith(('.class','.jar','selection.json')) for n in z.namelist()))
                with self.assertRaises(ValueError):
                    voice_pack.build(base,spec,'standalone',pack_only=True)
                voice_pack.build(base,spec)
                from local_bundle import NEO, assemble, sha
                report=dict(target=NEO,scope='full',sha256=sha(base),contentSha256='sample',checks=[])
                for selection,expected in [(None,1),(spec,3)]:
                    folder=root/('plain' if selection is None else 'complete')
                    assemble(folder,base,selection,report,{'major':1})
                    self.assertEqual(len(decode((folder/'manifest.json').read_bytes())['artifacts']),expected)
                    for line in (folder/'SHA256SUMS.txt').read_text().splitlines():
                        checksum,name=line.split('  ')
                        self.assertEqual(checksum,sha(folder/name))
                    with self.assertRaises(FileExistsError):
                        assemble(folder,base,selection,report,{'major':1})
                with self.assertRaises(ValueError):
                    assemble(root/'wrong',base,None,dict(report,sha256='bad'),{})
            finally:
                voice_pack.root=old
            with zipfile.ZipFile(next(root.rglob('*local-ja.jar'))) as z:
                self.assertEqual(decode(z.read(ASSETS+'voice_library/x.json'))['entries'],[entry])
                for name in ('x','y'):
                    manifest=decode(z.read(ASSETS+'voices/'+name+'.json'))
                    self.assertEqual(set(manifest),set(pools))

    def test_interrupted_commit(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)
            dest=root/'src/main/resources'
            dest.mkdir(parents=True)
            (dest/'a').write_bytes(b'old')
            with self.assertRaises(ValueError):
                commit(root,{'a':(b'old',b'new'),'b':(b'stale',b'x')})
            self.assertEqual((dest/'a').read_bytes(),b'old')
            self.assertFalse((dest/'b').exists())

    def test_mixed_sources(self):
        archive=next(ROOT.glob('*Blue Archive*zip'),None)
        classic=next(ROOT.glob('*BA Takanashi*zip'),None)
        if not archive or not classic:
            self.skipTest('optional local source ZIPs not present')
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)
            dest=root/'src/main/resources'
            shutil.copytree(self.base,dest)
            src=root/'models/sources'
            src.mkdir(parents=True)
            name='shiroko'
            with zipfile.ZipFile(archive) as z:
                model=decode(z.read('assets/minecraft/models/item/totem_of_undying/sunaookami_shiroko.json'))
                for loc in model['textures'].values():
                    rel=loc.removeprefix('minecraft:')+'.png'
                    image=safe(src,'textures/'+rel)
                    image.parent.mkdir(parents=True,exist_ok=True)
                    image.write_bytes(z.read('assets/minecraft/textures/'+rel))
            (src/'model.json').write_text(json.dumps(model))
            (root/'models/plush_sources.json').write_text(json.dumps({name:
                {'type':'local_model','model':'model.json','textures':'textures'}}))
            labels=dest/ASSETS/'lang/zh_cn.json'
            data=decode(labels.read_bytes())
            data['block.'+NS+'.shiroko']='custom'
            labels.write_text(json.dumps(data))
            tag=decode((dest/TAG).read_bytes())
            tag['values'].pop()
            (dest/TAG).write_text(json.dumps(tag))
            changes=plan(root,archive,classic)
            self.assertEqual(set(changes),{TAG})
            commit(root,changes)
            self.assertFalse(plan(root,archive,classic))
            before=labels.read_bytes()
            image.write_bytes(image.read_bytes()+b'collision')
            with self.assertRaises(ValueError):
                plan(root,archive,classic)
            image.unlink()
            with self.assertRaises(FileNotFoundError):
                plan(root,archive,classic)
            self.assertEqual(labels.read_bytes(),before)

    def test_all_local_without_archives(self):
        archive=next(ROOT.glob('*Blue Archive*zip'),None)
        classic=next(ROOT.glob('*BA Takanashi*zip'),None)
        if not archive or not classic:
            self.skipTest('optional local source ZIPs not present')
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)
            shutil.copytree(self.base,root/'src/main/resources')
            mapping={}
            with zipfile.ZipFile(archive) as main, zipfile.ZipFile(classic) as old:
                for name,source in self.table['bapp/plushies.json'].items():
                    model,texture=original(main,old,root,{},name,source)
                    folder=root/'models/sources'/name
                    folder.mkdir(parents=True)
                    (folder/'model.json').write_text(json.dumps(model))
                    for loc in model['textures'].values():
                        rel=loc.removeprefix('minecraft:')
                        dest=safe(folder,'textures/'+rel+'.png')
                        dest.parent.mkdir(parents=True,exist_ok=True)
                        dest.write_bytes(texture(rel))
                    mapping[name]={'type':'local_model','model':name+'/model.json','textures':name+'/textures'}
            (root/'models/plush_sources.json').write_text(json.dumps(mapping))
            self.assertFalse(plan(root,None,None))

if __name__=='__main__':
    unittest.main()
