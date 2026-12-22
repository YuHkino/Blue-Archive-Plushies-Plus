"""Validate the versioned classpath motion interface without executing project code."""
import hashlib
from resource_rules import decode, require
import math
import re

NS = 'blue_archive_plushies_plus'


def fingerprint(data):
    return hashlib.sha256(data.replace(b"\r\n", b"\n")).hexdigest()


def number(value):
    return type(value) in (int, float) and math.isfinite(value)


def document(raw):
    value = decode(raw)
    def check(node, depth):
        require(depth <= 64, 'Motion JSON nesting exceeds 64')
        if isinstance(node, dict):
            for child in node.values(): check(child, depth+1)
        elif isinstance(node, list):
            for child in node: check(child, depth+1)
    check(value, 0)
    return value


def validate_motions(read):
    index = document(read('bapp/motions.json'))
    index.setdefault('capacity', 8)
    require(type(index['version']) is int and index['version'] == 1 and type(index['capacity']) is int and 2 <= index['capacity'] <= 12, 'Invalid motion catalogue version or capacity')
    names = index['files']
    require(isinstance(names,list) and all(isinstance(n,str) for n in names)
            and len(names) == len(set(names)) <= 256, 'Invalid motion file list')
    catalogue = decode(read('bapp/plushies.json'))
    materials = decode(read('bapp/materials.json'))
    actions = []
    for name in names:
        require(re.fullmatch(r'[a-z0-9_-]{1,128}', name) and name != 'default', 'Invalid motion file id')
        raw = read('bapp/motions/' + name + '.json')
        require(len(raw) <= 262144, 'Invalid motion file size')
        data = document(raw)
        require(type(data['version']) is int and data['version'] == 1, 'Invalid motion version')
        action = data['action']
        require(action['id'] == name and action.get('playback', 'ONCE') in ('ONCE', 'MUSIC_LOOP'), 'Invalid motion id or playback')
        targets = action['targets']
        require(isinstance(targets,list) and targets and all(isinstance(t,str) and (t=='*' or re.fullmatch(r'[a-z0-9_-]{1,128}',t)) for t in targets)
                and len(set(targets)) == len(targets), 'Invalid motion target list')
        require(set(targets) <= catalogue.keys() or targets == ['*'], 'Invalid motion target scope')
        clip = action['clip']
        require(number(clip['seconds']) and 0 < clip['seconds'] <= 120, 'Invalid motion duration')
        parts = clip['parts']
        require(isinstance(parts,list) and len(parts) <= 1024, 'Invalid motion part count')
        if parts:
            require('*' not in targets, 'Invalid motion wildcard')
            for target in targets:
                require(not materials.get(target), 'Part clips require a single model layer')
                model = read('assets/' + NS + '/models/block/' + target + '.json')
                require(data['models'][target] == fingerprint(model), 'Motion model binding mismatch')
                require(max(p['end'] for p in parts) <= len(decode(model)['elements']), 'Invalid motion part end')
        end = 0
        for part in parts:
            require(type(part['first']) is int and type(part['end']) is int, 'Invalid motion range type')
            require(end <= part['first'] < part['end'], 'Invalid motion part ordering')
            end = part['end']
        key_count = 0
        for track in [clip['root']] + [p['track'] for p in parts]:
            require(set(track['pivot']) == set('xyz'), 'Invalid motion pivot keys')
            require(all(number(v) and abs(v)<=4096 for v in track['pivot'].values()), 'Invalid motion pivot value')
            for channel in ('position', 'rotation', 'scale'):
                require(isinstance(track[channel], list), 'Invalid motion channel type')
                previous = -1
                for key in track[channel]:
                    key_count += 1
                    require(number(key['time']) and 0 <= key['time'] and previous < key['time'] <= clip['seconds'], 'Invalid motion key time')
                    previous = key['time']
                    vector = key['value']
                    require(set(vector) == set('xyz'), 'Invalid motion vector keys')
                    require(all(number(v) and abs(v) <= 4096 for v in vector.values()), 'Invalid motion vector value')
                    if channel == 'scale':
                        require(all(v > 0 for v in vector.values()), 'Invalid motion scale')
        require(key_count <= 10000, 'Invalid motion key count')
        actions.append(action)
    for locale in ('zh_cn', 'en_us', 'ja_jp', 'ko_kr'):
        labels = decode(read('assets/' + NS + '/lang/' + locale + '.json'))
        for action in ['default'] + names:
            require(labels[NS + '.motion.action.' + action].strip(), 'Invalid motion label')
        for key in ('title', 'placed', 'offhand', 'more', 'current', 'once', 'loop', 'controls',
                    'incompatible', 'applied', 'rejected', 'pinned', 'expired'):
            require(labels[NS + '.motion.' + key].strip(), 'Invalid motion control label')
    return actions
