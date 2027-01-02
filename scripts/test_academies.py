"""MR-12 contract fixtures. No changes to the embedded students."""
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch

import content
import content_feedback
from role_impact import Index, compare
from content import LOCALES, decode, encode, export, convert
from resource_rules import ACADEMY_FILE, ACADEMY_PREFIX, SCHOOLS


def legacy_fixture():
    # Keep these cases reproducible after the first real academy extension is shipped.
    files = export()
    files.pop(ACADEMY_FILE,None)
    manifest = decode(files['content.json'])
    manifest['requires'].pop('academies',None)
    files['content.json'] = encode(manifest)
    schools = {k:v for k,v in decode(files['catalog/schools.json']).items() if v in SCHOOLS}
    schools.update(hina='gehenna',hoshino='abydos')
    files['catalog/schools.json'] = encode(schools)
    for loc in LOCALES:
        path = f'locales/{loc}.json'
        files[path] = encode({k:v for k,v in decode(files[path]).items()
                              if not k.startswith(ACADEMY_PREFIX)})
    return files


def fixture():
    files = legacy_fixture()
    manifest = decode(files['content.json'])
    manifest['requires']['academies'] = 1
    files['content.json'] = encode(manifest)
    rows = [dict(id='trinity',name=ACADEMY_PREFIX+'trinity',order=500,color='#F4DDA5')]
    rows += [dict(id='example'+str(i),name=ACADEMY_PREFIX+'example'+str(i),order=600+i)
             for i in range(10)]
    files[ACADEMY_FILE] = encode(dict(version=1,academies=rows))
    schools = decode(files['catalog/schools.json'])
    schools.update(hina='trinity',koyuki='trinity')
    files['catalog/schools.json'] = encode(schools)
    for loc,title in zip(LOCALES,('圣三一综合学园','Trinity General School','トリニティ総合学園','트리니티 종합학원')):
        path = f'locales/{loc}.json'
        lang = decode(files[path])
        for row in rows:
            lang[row['name']] = title if row['id']=='trinity' else title+' '+row['id']
        files[path] = encode(lang)
    return files


class Academies(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.files = fixture()

    def rejected(self,files,code):
        with patch('content_feedback.load',return_value=files):
            report = content_feedback.check(None,False,None)
        self.assertFalse(report['ok'])
        self.assertIn(code,{issue['code'] for issue in report['errors']})
        return report['errors']

    def test_legacy(self):
        files = legacy_fixture()
        self.assertNotIn(ACADEMY_FILE,files)
        self.assertNotIn('academies',decode(files['content.json'])['requires'])
        self.assertNotIn('bapp/academies.json',convert(files,release=True))
        info = content.inspect_content(files)
        self.assertEqual([x['id'] for x in info['academies']],
                         ['abydos','gehenna','millennium','arius','other'])
        self.assertEqual(info['designs']['beena']['school'],'gehenna')
        self.assertEqual(content.inspect_content(files | {'catalog/schools.json':b'{}'})
                         ['designs']['beena']['school'],'other')

    def test_extension_roundtrip(self):
        info = content.inspect_content(self.files)
        self.assertEqual(len(info['academies']),16)
        self.assertEqual(info['academies'][-1]['id'],'other')
        for key in ['hina','beena','koyuki','koyuki-ice']:
            self.assertEqual(info['designs'][key]['school'],'trinity')
        self.assertEqual(info['designs']['hoshino']['school'],'abydos')
        with TemporaryDirectory() as tmp:
            dest = Path(tmp)/'resources'
            content.write_new(dest,convert(self.files,release=True))
            self.assertEqual(export(dest),self.files)
        caps = content.capabilities()
        self.assertEqual(caps['modules']['academies'],[1])
        self.assertIn('academies',caps['optionalModules'])
        for loc in LOCALES:
            self.assertEqual(len(caps['academyLocales'][loc]),5)

    def test_impact_reaches_inherited_designs(self):
        path = 'locales/en_us.json'
        lang = decode(self.files[path])
        lang[ACADEMY_PREFIX+'trinity'] = 'Trinity'
        changed = compare(Index(self.files),Index(self.files | {path:encode(lang)}))
        self.assertEqual(set(changed['roles']),{'hina','beena','koyuki','koyuki-ice'})
        self.assertFalse(changed['reviewRequired'])

    def test_invalid_definitions(self):
        for field,value,code in [('id','any','duplicate'),('id','other','duplicate'),
                                 ('id','Trinity','id'),('order',True,'order'),
                                 ('order',10000,'order'),('color','red','color'),('name','wrong','name')]:
            data = decode(self.files[ACADEMY_FILE])
            data['academies'][0][field] = value
            self.rejected(self.files | {ACADEMY_FILE:encode(data)},'academy.'+code)
        data = decode(self.files[ACADEMY_FILE])
        data['academies'].append(data['academies'][0])
        self.rejected(self.files | {ACADEMY_FILE:encode(data)},'academy.duplicate')
        self.rejected(self.files | {ACADEMY_FILE:b'{"version":true,"academies":[]}'},'academy.format')

    def test_remove_after_reassignment(self):
        files = self.files.copy()
        path = 'catalog/schools.json'
        schools = decode(files[path])
        del schools['koyuki']
        schools['hina'] = 'gehenna'
        files[path] = encode(schools)
        data = decode(files[ACADEMY_FILE])
        del data['academies'][0]
        files[ACADEMY_FILE] = encode(data)
        for loc in LOCALES:
            path = f'locales/{loc}.json'
            values = decode(files[path])
            del values[ACADEMY_PREFIX+'trinity']
            files[path] = encode(values)
        convert(files,release=True)
        info = content.inspect_content(files)
        self.assertEqual(info['designs']['koyuki-ice']['school'],'other')
        self.assertEqual(info['designs']['beena']['school'],'gehenna')

    def test_dependencies_and_locales(self):
        data = decode(self.files[ACADEMY_FILE])
        data['academies'].pop(0)
        errors = self.rejected(self.files | {ACADEMY_FILE:encode(data)},'school.invalid')
        self.assertEqual({e['role'] for e in errors if e['code']=='school.invalid'},{'hina','koyuki'})
        files = self.files.copy()
        del files[ACADEMY_FILE]
        self.rejected(files,'academy.module')
        self.rejected(self.files | {'catalog/schools.json':b'{"beena":"trinity"}'},'school.base')
        loc = 'locales/ko_kr.json'
        lang = decode(self.files[loc])
        del lang[ACADEMY_PREFIX+'trinity']
        self.rejected(self.files | {loc:encode(lang)},'academy.translation')
