"""Tool asset regression tests. Does not launch Minecraft or modify resources."""
from pathlib import Path
import json
import unittest
from tool_resources import ASSETS, NS, TOOLS, validate_tools, validate_tool_sources
from resource_rules import RESERVED

ROOT = Path(__file__).resolve().parents[1]
RESOURCES = ROOT / 'src/main/resources'


class Tools(unittest.TestCase):
    def read(self, path):
        return (RESOURCES / path).read_bytes()

    def test_reviewed_models_and_locales(self):
        validate_tools(self.read, ROOT / 'models')

    def test_no_survival_sources_and_reserved_ids(self):
        paths = [p.relative_to(RESOURCES).as_posix() for p in (RESOURCES / 'data').rglob('*.json')]
        validate_tool_sources(self.read, paths)
        self.assertTrue(set(TOOLS) <= RESERVED)
        bad = 'data/example/recipe/tool.json'
        with self.assertRaises(AssertionError):
            validate_tool_sources(lambda _: json.dumps({'id': NS + ':bond_test_plus'}).encode(), [bad])
        self.assertEqual(json.loads(self.read('data/'+NS+'/recipe/action_controller.json'))['result']['id'],
                         NS+':action_controller')

    def test_reject_changed_uv_or_display(self):
        path = ASSETS + 'models/item/bond_test_plus.json'
        for field in ('uv', 'display'):
            model = json.loads(self.read(path))
            if field == 'uv':
                model['elements'][0]['faces']['south']['uv'][0] += .25
            else:
                model['display']['gui']['rotation'][0] += 1
            with self.subTest(field=field), self.assertRaises(AssertionError):
                validate_tools(lambda p: json.dumps(model).encode() if p == path else self.read(p), ROOT / 'models')

    def test_reject_changed_texture_or_missing_translation(self):
        texture = ASSETS + 'textures/item/bond_test_plus.png'
        locale = ASSETS + 'lang/en_us.json'
        labels = json.loads(self.read(locale))
        labels.pop('item.' + NS + '.action_controller')
        for path, data in ((texture, self.read(texture) + b'changed'), (locale, json.dumps(labels).encode())):
            with self.subTest(path=path), self.assertRaises((AssertionError, KeyError)):
                validate_tools(lambda p: data if p == path else self.read(p), ROOT / 'models')

    def test_reject_wrong_pivot_or_missing_visible_face(self):
        for name in ('action_controller', 'bond_test_minus'):
            path = ASSETS + 'models/item/' + name + '.json'
            model = json.loads(self.read(path))
            if name == 'action_controller':
                arm = next(e for e in model['elements'] if 'rotation' in e)
                arm['rotation']['origin'][0] += 1
            else:
                del model['elements'][0]['faces']['south']
            with self.subTest(name=name), self.assertRaises(AssertionError):
                validate_tools(lambda p: json.dumps(model).encode() if p == path else self.read(p), ROOT / 'models')

if __name__ == '__main__':
    unittest.main()
