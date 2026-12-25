"""Read-only checks for the reviewed tool models, source projects and locales."""
import base64
import json
import math
import re

NS = 'blue_archive_plushies_plus'
TOOLS = ('action_controller', 'bond_test_plus', 'bond_test_minus')
ASSETS = 'assets/' + NS + '/'
LOCALES = ('zh_cn', 'en_us', 'ja_jp', 'ko_kr')


def validate_tools(read, models):
    for name in TOOLS:
        source = json.loads((models / (name + '.bbmodel')).read_text(encoding='utf-8'))
        model = json.loads(read(ASSETS + 'models/item/' + name + '.json'))
        png = read(ASSETS + 'textures/item/' + name + '.png')
        assert png.startswith(b'\x89PNG\r\n\x1a\n'), name
        size = tuple(int.from_bytes(png[i:i+4], 'big') for i in (16, 20))
        assert size == (32, 32), name
        assert png == base64.b64decode(source['textures'][0]['source'].split(',')[1]), name
        assert model['textures'] == {'0': NS + ':item/' + name, 'particle': '#0'}, name
        assert model['gui_light'] == 'front' and model['display'] == source['display'], name
        assert len(model['elements']) == len(source['elements']) == 4, name
        assert len(source['outliner']) == len(set(source['outliner'])) == len(source['elements']), name
        assert set(source['outliner']) == {e['uuid'] for e in source['elements']}, name
        for element, original in zip(model['elements'], source['elements']):
            assert element['from'] == original['from'] and element['to'] == original['to'], name
            assert all(math.isfinite(v) for v in element['from'] + element['to']), name
            assert all(0 <= a < b <= 16 for a, b in zip(element['from'], element['to'])), name
            rotation = original.get('rotation', [0, 0, 0])
            if rotation != [0, 0, 0]:
                assert name == 'action_controller' and rotation == [0, 0, 22.5], name
                assert element['rotation'] == {'axis': 'z', 'angle': 22.5, 'origin': original['origin']}, name
            else:
                assert 'rotation' not in element, name
            # Blockbench records hidden faces as null textures; Java omits them.
            visible = {side for side, face in original['faces'].items() if face['texture'] is not None}
            assert visible and set(element['faces']) == visible, name
            for side, face in element['faces'].items():
                assert face['texture'] == '#0' and original['faces'][side]['texture'] == 0, name
                expected = [v * 16 / source['resolution'][axis]
                            for v, axis in zip(original['faces'][side]['uv'], ('width', 'height') * 2)]
                assert face['uv'] == expected and all(math.isfinite(v) and 0 <= v <= 16 for v in expected), name
    placeholder_sets = []
    for locale in LOCALES:
        labels = json.loads(read(ASSETS + 'lang/' + locale + '.json'))
        keys = ['item.' + NS + '.' + name for name in TOOLS]
        keys += [NS + '.action_controller.hint']
        keys += [NS + '.bond_test.' + suffix for suffix in ('hint', 'target', 'denied', 'result')]
        keys += [NS + '.viewer.' + suffix for suffix in
                 ('bond_test', 'bond_test.plus', 'bond_test.minus', 'bond_test.hold', 'bond_test.action', 'bond_test.access')]
        keys += [NS + '.configuration.' + suffix for suffix in
                 ('enableBondTools', 'enableBondTools.tooltip', 'bondToolsRequireOp', 'bondToolsRequireOp.tooltip')]
        assert all(labels[key].strip() for key in keys), locale
        placeholders = {key: re.findall(r'%(?:\d+\$)?s', labels[key]) for key in keys}
        assert len(placeholders[NS + '.bond_test.hint']) == 2, locale
        assert len(placeholders[NS + '.bond_test.result']) == 4, locale
        placeholder_sets.append(placeholders)
    assert all(entry == placeholder_sets[0] for entry in placeholder_sets), 'tool locale placeholders'


def validate_tool_sources(read, paths):
    # Bond stamps remain command/creative-only. The dance slate is the one
    # reviewed tool with a survival recipe and recipe-unlock advancement.
    controller_recipe='data/'+NS+'/recipe/action_controller.json'
    controller_advancement='data/'+NS+'/advancement/recipes/misc/action_controller.json'
    for path in paths:
        if path.startswith('data/') and path.endswith('.json'):
            data = read(path)
            for name in TOOLS:
                if name=='action_controller' and path in (controller_recipe,controller_advancement):
                    continue
                assert (NS + ':' + name).encode() not in data, path
