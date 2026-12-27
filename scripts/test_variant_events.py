import unittest

from content import export, convert, decode
from resource_rules import validate_unlocks
from variant_editor import edit, capabilities


class EventTests(unittest.TestCase):
    def validate(self, row, version=3):
        validate_unlocks(dict(version=version,rules={'v':row}),{'a':dict(variants=['v'])},{'a','v'})

    def test_module(self):
        row=dict(trigger='event',action='press',match='all',conditions={'music':True})
        source=export()
        out=edit(source,'ayane-ii',row)
        self.assertEqual({k for k in out if out[k]!=source[k]}, {'catalog/variant_unlocks.json','content.json'})
        self.assertEqual(decode(out['content.json'])['requires']['variant_unlocks'],3)
        self.assertEqual(decode(convert(out,release=True)['bapp/variant_unlocks.json'])['rules']['ayane-ii'],row)
        self.assertEqual(edit(out,'ayane-ii',row),out)
        self.assertEqual(decode(edit(out,'ayane-ii',None)['catalog/variant_unlocks.json'])['version'],3)
        self.validate(dict(trigger='press',match='any',conditions=['rain']))
        for version in (1,2):
            with self.assertRaises(ValueError):
                self.validate(row,version)
        for change in [dict(value=1),dict(conditions={}),dict(match='not'),dict(action='unknown'),
                       dict(conditions={'music':False}),dict(conditions={'offhand':'minecraft:air'})]:
            with self.assertRaises(ValueError):
                self.validate(row | change)

    def test_vehicles(self):
        rule=dict(trigger='event',action='ride',value='boat',match='all',conditions={'driver':True})
        for value in capabilities()['eventRules']['actions']['ride']['value']['values']:
            self.validate(rule | dict(value=value))
        for bad in [rule | dict(value='car'),rule | dict(conditions={'music':True}),
                    dict(trigger='event',action='swim',match='any',conditions={'driver':True}),
                    dict(trigger='event',action='ride'),dict(trigger='minecart',match='all')]:
            with self.assertRaises(ValueError):
                self.validate(bad)

    def test_environment(self):
        ride=dict(trigger='event',action='ride',value='minecart',match='all')
        self.validate(ride | dict(conditions=dict(time='night',min_y=-64,max_y=0,moon=0)))
        for filters in [dict(time='sun'),dict(min_y=10,max_y=9),dict(min_light=16),dict(moon=True),
                        dict(min_light=10,max_light=0),dict(biome='plains'),dict(below='minecraft:air'),
                        dict(time='night',min_y=1,max_y=2,moon=1,sky='open',powder=True)]:
            with self.assertRaises(ValueError):
                self.validate(ride | dict(conditions=filters))

    def test_signals(self):
        for action,value in dict(craft='minecraft:map',eat='minecraft:apple',tame='minecraft:wolf',
                                 mine='minecraft:stone',drink='minecraft:milk_bucket').items():
            row=dict(trigger='event',action=action,value=value)
            self.validate(row)
            with self.assertRaises(ValueError):
                self.validate(row | dict(value='other:missing'))
        self.validate(dict(trigger='event',action='fish'))
        with self.assertRaises(ValueError):
            self.validate(dict(trigger='event',action='fish',value='minecraft:cod'))

    def test_catalog(self):
        catalog=capabilities()
        spec=catalog['eventRules']
        for labels in catalog['labels'].values():
            for key in ['held','all','any']:
                self.assertTrue(labels[key])
            for prefix,entries in [('action',spec['actions']),('filter',spec['filters'])]:
                for key,entry in entries.items():
                    field=entry.get('value',{}) if prefix=='action' else entry
                    self.assertEqual(labels[prefix+'.'+key].count('%s'),int(bool(field) and field['type']!='flag'),key)
                    for option in field.get('values',[]):
                        self.assertTrue(labels['option.'+option])
