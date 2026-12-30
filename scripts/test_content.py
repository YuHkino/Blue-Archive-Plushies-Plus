"""Content tests run without Gradle, Studio, recordings or source archives."""
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

from content import A, LOCALES, NS, RES, candidate, convert, decode, digest, encode, export, load, write_new
from content import D, inspect_content
from content_build import NEO, FABRIC, stage


class ContentTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.source = export()

    def setUp(self):
        self.files = self.source.copy()

    def edit(self, name, update):
        value = decode(self.files[name])
        update(value)
        self.files[name] = encode(value)

    def test_roundtrip(self):
        with TemporaryDirectory() as root:
            folder = Path(root)/'portable'
            write_new(folder,self.files)
            files = load(folder)
            self.assertEqual(digest(files),digest(self.source))
            with self.assertRaises(FileExistsError):
                write_new(folder,files)
            for name,data in convert(files,release=True).items():
                old = (RES/name).read_bytes()
                if '/lang/' in name or '/tags/' in name:
                    self.assertEqual(decode(old),decode(data),name)
                else:
                    self.assertEqual(old,data,name)
            with self.assertRaises(ValueError):
                stage(Path(root),'forge-1.21.1',{})
            (folder/'gradlew.bat').touch()
            with self.assertRaises(ValueError):
                load(folder)

    def test_neoforge_source_layout(self):
        with TemporaryDirectory() as root:
            job = Path(root)
            stage(job, NEO, convert(self.files, release=True))
            for path in ('common/src/main/java/dev/bapp/core/Bond.java',
                         'common/minecraft-1.21.1/src/main/java/dev/bapp/CompanionIdentity.java',
                         'neoforge/src/main/java/dev/bapp/Bapp.java'):
                self.assertTrue((job/path).is_file(), path)
            for path in ('META-INF/neoforge.mods.toml', 'bapp.mixins.json', 'pack.mcmeta'):
                self.assertTrue((job/'neoforge/src/main/resources'/path).is_file(), path)
                self.assertFalse((job/'src/main/resources'/path).exists(), path)
            self.assertFalse((job/'fabric').exists())

    def test_full_fabric_stage(self):
        with TemporaryDirectory() as root:
            job = Path(root)
            resources = convert(self.files,release=True)
            self.assertEqual(stage(job,FABRIC,resources),resources)
            self.assertTrue((job/'fabric/src/main/resources/fabric.mod.json').is_file())
            self.assertTrue((job/'gradle/targets.json').is_file())
            self.assertFalse((job/'neoforge').exists())
            self.assertFalse((job/'scripts/loader-probe').exists())
            for name,value in resources.items():
                self.assertEqual((job/'src/main/resources'/name).read_bytes(),value,name)

    def test_modules(self):
        self.edit('content.json',lambda m:m.update(minor=2,notes={'future':True}))
        self.edit('profiles/hina.json',lambda p:p.update(extra={'future':True}))
        self.assertEqual(convert(self.files)[A+'profiles/hina.json'],self.files['profiles/hina.json'])
        self.edit('content.json',lambda m:m['requires'].update(future=1))
        with self.assertRaisesRegex(ValueError,'future'):
            convert(self.files)

    def test_invalid(self):
        for name,data in [('catalog/colors.json',b'{"a":1,"a":2}'),
                          ('catalog/lifecycle.json',b'{"version":1,"roles":{}}'),
                          ('textures/bad.png',b'bad'),('private.ogg',b'bad'),
                          ('designs/hina/model.json',self.files['designs/hina/model.json']+b' ')]:
            with self.subTest(name=name), self.assertRaises(ValueError):
                convert(self.files | {name:data})

    def test_language_scope(self):
        for key in [NS+'.motion.title',NS+'.doll.hina',NS+'.album.file.bio.hina']:
            path = 'locales/ko_kr.json'
            self.files = self.source.copy()
            self.edit(path,lambda d:d.pop(key) if key in d else d.update({key:'override'}))
            with self.assertRaises(ValueError):
                convert(self.files)

    def test_editor_roundtrip(self):
        role = 'hina'
        path = 'profiles/'+role+'.json'
        key = NS+'.album.file.club.hina'
        self.edit(path,lambda p:p['fields'][0].update(value=key))
        for loc in LOCALES:
            self.edit(f'locales/{loc}.json',lambda d:d.update({key:'Club '+loc}))
        costs = [dict(item='minecraft:diamond',count=1),dict(tag='minecraft:wool',count=3)]
        self.edit('catalog/sewing.json',lambda d:d['overrides'].update(beena=costs))
        self.edit('catalog/variant_unlocks.json',lambda d:d['rules'].update(beena=dict(trigger='biomes',count=4)))
        out = convert(self.files,release=True)
        view = inspect_content(self.files)['designs']
        self.assertEqual(view['beena']['student'],role)
        self.assertEqual(view['beena']['profile'],view[role]['profile'])
        self.assertTrue(view['beena']['explicitSewing'])
        self.assertEqual(view['beena']['sewing'],costs)
        self.assertEqual(view['beena']['unlock'],dict(trigger='biomes',count=4))
        self.assertEqual(decode(out[D+'sewing.json'])['overrides']['beena'],costs)
        self.assertEqual(decode(out['bapp/variant_unlocks.json'])['rules']['beena'],view['beena']['unlock'])
        with TemporaryDirectory() as tmp:
            target = Path(tmp)/'preview'
            write_new(target,out)
            self.assertEqual(export(target),self.files)
        self.assertEqual(self.source,export())

    def test_trigger_editor(self):
        from variant_editor import capabilities, edit
        catalog = capabilities()
        for loc in LOCALES:
            labels = catalog['labels'][loc]
            for key in catalog['events'].keys()-{'press'}:
                self.assertTrue(labels[key])
            for key in catalog['events']['press']['fields']['conditions']['values']:
                self.assertTrue(labels['condition.'+key])
            for key in ('press_all','press_any'):
                self.assertEqual(labels[key].count('%s'),1)
        key='ayane-ii'
        rule=decode((Path(__file__).parent/'fixtures/press-night.json').read_bytes())
        result=edit(self.files,key,rule)
        self.assertEqual({k for k in result if result[k]!=self.files[k]},
                         {'content.json','catalog/variant_unlocks.json'})
        self.assertEqual(inspect_content(result)['designs'][key]['unlock'],rule)
        self.assertEqual(decode(result['content.json'])['requires']['variant_unlocks'],2)
        with self.assertRaises(ValueError):
            convert(result | {'content.json':self.files['content.json']})
        reset=edit(result,key,None)
        self.assertEqual(inspect_content(reset)['designs'][key]['unlock'],{'trigger':'dance'})
        with TemporaryDirectory() as tmp:
            target=Path(tmp)/'converted'
            write_new(target,convert(result,release=True))
            self.assertEqual(export(target),result)
        self.assertEqual(self.files,export())

    def test_reject_unsafe_conditions(self):
        from resource_rules import validate_unlocks
        rule=dict(trigger='press',match='any',conditions=['night','rain'])
        def validate(rule,version=2):
            validate_unlocks(dict(version=version,rules={'v':rule}),{'a':dict(variants=['v'])},{'a','v'})
        validate(rule)
        with self.assertRaises(ValueError):
            validate(rule,1)
        for extra in [dict(conditions=[]),dict(conditions=['snow','snow']),dict(match='not'),
                      dict(conditions=['command']),dict(conditions=['offhand']),dict(item='minecraft:map'),
                      dict(conditions=['offhand'],item='minecraft:air'),dict(command='say')]:
            with self.assertRaises(ValueError):
                validate(rule | extra)

    def test_effective_defaults(self):
        self.edit('catalog/variant_unlocks.json',lambda d:d.update(rules={}))
        convert(self.files)
        view = inspect_content(self.files)['designs']
        self.assertEqual(view['beena']['unlock']['trigger'],'paper')
        self.assertEqual(view['hoshino-classic']['unlock']['trigger'],'dance')
        self.assertFalse(view['hoshino-classic']['explicitUnlock'])

    def test_profile_bounds(self):
        row = decode(self.files['profiles/hina.json'])['fields'][0]
        for rows in [[dict(id='missing',remove=True)],[dict(row,id='bad id')],
                     [dict(row,id='additional'+str(n)) for n in range(10)]]:
            with self.assertRaisesRegex(ValueError,'profiles/beena'):
                convert(self.files | {'profiles/beena.json':encode(dict(version=1,mode='extend',fields=rows))})
        with self.assertRaisesRegex(ValueError,'128 KiB'):
            convert(self.files | {'profiles/hina.json':self.files['profiles/hina.json']+b' '*131072})

    def test_bad_editor_overrides(self):
        for name,update in [
                ('variant_unlocks',lambda d:d['rules'].update(beena=dict(trigger='biomes',count=33))),
                ('sewing',lambda d:d['overrides'].update(hina=[dict(item='minecraft:air',count=1)]*2))]:
            self.files = self.source.copy()
            self.edit('catalog/'+name+'.json',update)
            with self.assertRaises(ValueError):
                convert(self.files)

    def test_add_without_touching_history(self):
        key = 'test_new'
        for part in ('model','item','state'):
            self.files[f'designs/{key}/{part}.json'] = self.files[f'designs/shiroko/{part}.json'].replace(
                b':block/shiroko',b':block/test_new')
        for table in ('colors','buffs','plushies'):
            self.edit(f'catalog/{table}.json',lambda d:d.update({key:d['shiroko']}))
        self.edit('catalog/lifecycle.json',lambda d:d['roles'].update({key:dict(state='active',revision=1)}))
        for loc in LOCALES:
            self.edit(f'locales/{loc}.json',lambda d:d.update({'block.'+NS+'.'+key:key,NS+'.doll.'+key:key}))
        preview = convert(self.files)
        self.assertIn(A+'models/block/test_new.json',preview)
        self.assertEqual(preview['bapp/variant_unlocks.json'],self.source['catalog/variant_unlocks.json'])
        with self.assertRaisesRegex(ValueError,'Unreviewed'):
            convert(self.files,release=True)
        with TemporaryDirectory() as root:
            path = Path(root)/'review'
            write_new(path,{'roles.json':encode(candidate(preview))})
            with patch('role_history.BASE',path/'roles.json'):
                self.assertEqual(convert(self.files,release=True),preview)
