"""Portable editor: no writes outside temporary snapshots, no release lock mutations."""
import unittest
from pathlib import Path
from tempfile import TemporaryDirectory

from content import LOCALES, NS, TAG, convert, decode, encode, export, inspect_content, write_new
from role_editor import Index, compare, plan, publish_copy, table


class RoleTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.base = Index(export())

    def test_dependencies(self):
        report = self.base.report('hina')
        self.assertIn('beena',report['children'])
        self.assertIn('beena',report['speakerUsers'])
        self.assertNotIn('beena',report['activeDependents'])
        self.assertIn('sakurono_rio',self.base.report('rio')['motions'])
        for key in ('hina','rio','hoshino'):
            with self.assertRaises(ValueError):
                plan(self.base,'archive',key)
        with self.assertRaises(ValueError):
            plan(self.base,'hide','hoshino')
        with self.assertRaises(ValueError):
            plan(self.base,'delete','ayane-ii',unpublished=True)

    def test_transition_and_conflict(self):
        hidden,report = plan(self.base,'hide','hina')
        self.assertEqual(report['changedFiles'],['catalog/lifecycle.json'])
        self.assertEqual(report['reviewRequired'],['hina'])
        with self.assertRaisesRegex(ValueError,'Unreviewed'):
            convert(hidden,release=True)
        restored,_ = plan(Index(hidden),'restore','hina')
        self.assertEqual(convert(restored)['bapp/buffs.json'],self.base.resources['bapp/buffs.json'])
        self.assertEqual(Index(restored).rows,self.base.rows)
        retired,_ = plan(self.base,'retire','hina')
        with self.assertRaises(ValueError):
            plan(Index(retired),'restore','hina')
        with self.assertRaises(ValueError):
            compare(Index(retired),self.base)
        with TemporaryDirectory() as tmp:
            src,dest = Path(tmp)/'source',Path(tmp)/'output'
            write_new(src,self.base.files)
            with self.assertRaises(ValueError):
                publish_copy(src,dest,self.base,hidden,report,'stale')
            (src/'content.json').write_bytes(b'{}')
            with self.assertRaisesRegex(ValueError,'Source changed'):
                publish_copy(src,dest,self.base,hidden,report,report['approval'])
            self.assertFalse(dest.exists())

    def test_archive_and_roundtrip(self):
        key = 'ayane-ii'
        files,report = plan(self.base,'archive',key)
        self.assertEqual(report['after']['state'],'legacy')
        self.assertNotIn(key,table(files,'buffs')['ayane'].get('variants',[]))
        self.assertNotIn(key,table(files,'variant_unlocks')['rules'])
        self.assertNotIn(key,inspect_content(files)['designs'])
        self.assertEqual(inspect_content(files)['lifecycle'][key]['state'],'legacy')
        out = convert(files)
        self.assertIn(NS+':'+key,decode(out[TAG])['values'])
        with TemporaryDirectory() as tmp:
            target = Path(tmp)/'preview'
            write_new(target,out)
            self.assertEqual(export(target),files)
        with self.assertRaises(ValueError):
            plan(Index(files),'restore',key)

    def test_private_translations(self):
        translations = {loc:'test '+loc for loc in LOCALES}
        files,report = plan(self.base,'edit','hina',dict(profile=dict(club=translations),
                                 color='00ABFF',names=translations))
        self.assertIn('beena',report['roles'])
        self.assertEqual(report['reviewRequired'],[])
        for loc in LOCALES:
            path = 'locales/'+loc+'.json'
            self.assertEqual(decode(files[path])[NS+'.album.file.custom.club.hina'],translations[loc])
            self.assertEqual(decode(files[path])[NS+'.album.file.prefect'],
                             decode(self.base.files[path])[NS+'.album.file.prefect'])
        again,_ = plan(Index(files),'edit','hina',dict(profile=dict(club=dict.fromkeys(LOCALES,'updated'))))
        self.assertEqual(decode(again['locales/en_us.json'])[NS+'.album.file.custom.club.hina'],'updated')
        for patch in [dict(revision=True),dict(names={'zh_cn':'only'}),dict(id='new'),dict(parent='beena')]:
            with self.assertRaises(ValueError):
                plan(self.base,'edit','hina',patch)
        self.assertEqual(export(),self.base.files)

    def new_design(self):
        files = self.base.files.copy()
        for name in ('item','model','state'):
            path = 'designs/shiroko/'+name+'.json'
            files[path.replace('shiroko','draft')] = files[path].replace(b':block/shiroko',b':block/draft')
        for name in ('colors','plushies','buffs','lifecycle'):
            data = table(files,name)
            rows = data['roles'] if name=='lifecycle' else data
            rows['draft'] = rows['shiroko']
            files['catalog/'+name+'.json'] = encode(data)
        for loc in LOCALES:
            name = 'locales/'+loc+'.json'
            files[name] = encode(decode(files[name]) | {NS+'.doll.draft':'x','block.'+NS+'.draft':'y'})
        return Index(files)

    def test_shared_texture_and_draft(self):
        draft = self.new_design()
        self.assertTrue(any('shiroko' in owners for owners in draft.report('draft')['textures'].values()))
        with self.assertRaises(ValueError):
            plan(draft,'delete','draft')
        result,_ = plan(draft,'delete','draft',unpublished=True)
        self.assertEqual(Index(result).rows,self.base.rows)
        self.assertEqual(set(result),set(self.base.files))

    def test_snapshot_workflow(self):
        from variant_editor import edit
        draft = self.new_design()
        self.assertIn('draft',compare(self.base,draft)['reviewRequired'])
        files,_ = plan(draft,'edit','draft',dict(names={loc:'Preview '+loc for loc in LOCALES}))
        rule = decode((Path(__file__).parent/'fixtures/press-night.json').read_bytes())
        files = edit(files,'ayane-ii',rule)
        for action,state in [('hide','hidden'),('restore','active'),('retire','retired'),('archive','legacy')]:
            files,report = plan(Index(files),action,'draft')
            self.assertEqual(report['after']['state'],state)
            with TemporaryDirectory() as tmp:
                target = Path(tmp)/'runtime'
                write_new(target,convert(files))
                self.assertEqual(export(target),files)
        self.assertEqual(table(files,'variant_unlocks')['rules']['ayane-ii'],rule)
        with self.assertRaisesRegex(ValueError,'Unreviewed'):
            convert(files,release=True)
        self.assertEqual(self.base.files,export())

    def test_visual_and_reparent(self):
        moved,report = plan(self.base,'edit','ayane-ii',dict(parent='hina'))
        self.assertEqual(Index(moved).parents['ayane-ii'],'hina')
        self.assertIn('family',report['roles']['ayane-ii'])
        key = 'designs/hina/item.json'
        changed = moved | {key:moved[key]+b' '}
        with self.assertRaisesRegex(ValueError,'revision'):
            Index(changed)
        updated,_ = plan(self.base,'edit','hina',dict(revision=2))
        revised = Index(updated | {key:updated[key]+b' '})
        self.assertIn('hina',compare(self.base,revised)['reviewRequired'])
        with self.assertRaises(ValueError):
            compare(revised,self.base)
