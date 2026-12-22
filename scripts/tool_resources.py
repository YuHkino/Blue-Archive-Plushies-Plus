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
        assert size == (64, 64), name
        assert png == base64.b64decode(source['textures'][0]['source'].split(',')[1]), name
        assert model['textures'] == {'0': NS + ':item/' + name, 'particle': '#0'}, name
        assert model['gui_light'] == 'front' and model['display'] == source['display'], name
        assert len(model['elements']) == len(source['elements']) <= 12, name
        assert len(source['outliner']) == len(set(source['outliner'])) == len(source['elements']), name
        assert set(source['outliner']) == {e['uuid'] for e in source['elements']}, name
        for element, original in zip(model['elements'], source['elements']):
            assert element['from'] == original['from'] and element['to'] == original['to'], name
            assert all(math.isfinite(v) for v in element['from'] + element['to']), name
            assert all(0 <= a < b <= 16 for a, b in zip(element['from'], element['to'])), name
            assert 'rotation' not in element, name
            assert set(element['faces']) == set(original['faces']), name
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
        assert all(labels[key].strip() for key in keys), locale
        placeholders = {key: re.findall(r'%(?:\d+\$)?s', labels[key]) for key in keys}
        assert len(placeholders[NS + '.bond_test.hint']) == 2, locale
        assert len(placeholders[NS + '.bond_test.result']) == 4, locale
        placeholder_sets.append(placeholders)
    assert all(entry == placeholder_sets[0] for entry in placeholder_sets), 'tool locale placeholders'


def validate_tool_sources(read, paths):
    # No built-in recipe, loot, advancement reward or other survival data source.
    for path in paths:
        if path.startswith('data/') and path.endswith('.json'):
            data = read(path)
            assert all((NS + ':' + name).encode() not in data for name in TOOLS), path
