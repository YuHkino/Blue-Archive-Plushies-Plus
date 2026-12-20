"""Smoke-test the distributable independently from the dev classpath."""
import json
import os
import re
import sys
import zipfile
from plush_model_repairs import (
    FROZEN_KOYUKI, ICE_SHELL_FACE_FLIPS, ICE_SHELL_OVERLAYS, MOTORS, MOTORS_DECAL_INDEX,
    MOTORS_LABEL_Z, repair_model,
)

ns = 'blue_archive_plushies_plus'
root = f'assets/{ns}/'
with zipfile.ZipFile(sys.argv[1]) as jar:
    assert jar.testzip() is None
    assert jar.read('CREDITS.md') and jar.read('META-INF/neoforge.mods.toml')
    assert not any(p.startswith('dev/bapp/test/') or p.endswith('/empty.nbt') for p in jar.namelist())
    metadata = jar.read('META-INF/neoforge.mods.toml').decode('utf-8')
    version = re.search(r'(?m)^version="([^"]+)"$', metadata).group(1)
    assert '${' not in version and f'-{version}' in os.path.basename(sys.argv[1]), (version, sys.argv[1])
    catalogue = json.loads(jar.read('bapp/plushies.json'))
    colors = json.loads(jar.read('bapp/colors.json'))
    buffs = json.loads(jar.read('bapp/buffs.json'))
    covered = []
    for base, row in buffs.items():
        assert base in catalogue, base
        assert row['effect'].startswith('minecraft:') and isinstance(row.get('amplifier'), int) and row['amplifier'] >= 0, base
        covered.append(base)
        covered.extend(row.get('variants', []))
        assert all(name in catalogue for name in row.get('variants', [])), base
    assert len(covered) == len(set(covered)) and set(covered) == set(catalogue), 'held buff coverage'
    assert all(len(colors[k])==6 and 0 <= int(colors[k],16) <= 0xffffff for k in catalogue)
    def read(path):
        return json.loads(jar.read(root + path + '.json'))
    for locale in ('zh_cn', 'en_us', 'ja_jp', 'ko_kr'):
        labels = read('lang/' + locale)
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
        expected_render_type = 'minecraft:translucent' if name == FROZEN_KOYUKI else 'minecraft:cutout'
        assert model['render_type'] == expected_render_type, name
        if name == MOTORS:
            decal = model['elements'][MOTORS_DECAL_INDEX]
            assert decal['from'][2] == decal['to'][2] == MOTORS_LABEL_Z, name
            assert set(decal['faces']) == {'north'}, name
            assert decal['faces']['north']['uv'] == [4.5, 2, 6.5, 2.49975], name
        elif name == FROZEN_KOYUKI:
            for index, axis, _, moved in ICE_SHELL_OVERLAYS:
                overlay = model['elements'][index]
                assert overlay['from'][axis] == overlay['to'][axis] == moved, name
            for index, _, outward in ICE_SHELL_FACE_FLIPS:
                faces = model['elements'][index]['faces']
                assert set(faces) == {outward} and faces[outward]['texture'] == '#3', (name, index)
        for tex in model['textures'].values():
            assert tex.startswith(ns+':')
            assert jar.read(root+'textures/'+tex.split(':')[1]+'.png').startswith(b'\x89PNG\r\n\x1a\n')
        for element in model['elements']:
            assert all(-16 <= v <= 32 for v in element['from']+element['to'])
            assert element.get('rotation', {}).get('angle', 0) in (0, 22.5, -22.5, 45, -45)
            for face in element['faces'].values():
                assert face['texture'].removeprefix('#') in model['textures']
        print(name, len(model['elements']), 'elements OK')
    print('JAR integrity and four locales OK')

    # Optional original ZIP for checking a fresh import without redistributing it.
    if len(sys.argv) > 2:
        with zipfile.ZipFile(sys.argv[2]) as main, zipfile.ZipFile(sys.argv[3]) as classic:
            for name, source in catalogue.items():
                old = source.startswith('classic/')
                original = classic if old else main
                model_path = source.removeprefix('classic/') if old else 'totem_of_undying/'+source
                path = 'assets/minecraft/models/item/' + model_path + '.json'
                raw = json.loads(original.read(path))
                display = read('models/item/'+name)['display']
                assert all(display[k] == v for k, v in raw['display'].items()), name
                render_type = repair_model(name, raw)
                repaired = read('models/block/'+name)
                assert repaired['elements'] == raw['elements'], name
                assert repaired['render_type'] == render_type, name
                print(name, 'original settings and geometry match')
