"""Validate optional Studio sidecars before writing either local voice artifact."""
import json
import re

KEY = re.compile(r'[a-z0-9_.-]{1,160}')
LOCALES = ('zh_cn', 'en_us', 'ja_jp', 'ko_kr')


LIMIT = 128 * 1024


def encode(data):
    return json.dumps(data, ensure_ascii=False, separators=(',', ':'), allow_nan=False).encode()


def valid_sound(path):
    return (isinstance(path, str) and len(path) <= 192 and '..' not in path
            and all(part != '.' and re.fullmatch('[a-z0-9_.-]+', part) for part in path.split('/')))


def pool_bytes(groups):
    if not isinstance(groups, dict):
        raise ValueError('Expected event pools')
    for event, clips in groups.items():
        if event not in DIRECT + AUTOMATIC or not isinstance(clips, list) or not all(map(valid_sound, clips)):
            raise ValueError('Invalid voice pool: '+event)
    payload = encode(groups)
    if len(payload) > LIMIT:
        raise ValueError('Oversized voice pool')
    return payload


def unique(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError('Duplicate key: '+key)
        result[key] = value
    return result


DIRECT = ('chat', 'hold', 'release', 'rescue')
AUTOMATIC = ('idle', 'encounter', 'eat', 'eat_moving')


def actions(line):
    """One captioned clip may opt into additional automatic scenes."""
    category = line['category']
    triggers = line.get('triggers', [])
    if (not isinstance(triggers, list) or any(t not in AUTOMATIC for t in triggers)
            or len(set(triggers)) != len(triggers) or category in triggers):
        raise ValueError('Invalid automatic triggers: '+line['id'])
    return ([category] if category in DIRECT + AUTOMATIC else []) + triggers


def resolve(data, inherited, sounds):
    if not isinstance(data, dict) or type(data.get('syncPools', False)) is not bool or len(encode(data)) > LIMIT:
        raise ValueError('Invalid or oversized voice library')
    if type(data.get('version')) is not int or data['version'] != 1:
        raise ValueError('Unsupported voice library')
    mode = data.get('mode', 'replace')
    if mode not in ('replace', 'extend'):
        raise ValueError('Invalid mode')
    result = dict(inherited) if mode == 'extend' else {}
    entries = data.get('entries', [])
    if not isinstance(entries, list) or len(entries) > 30:
        raise ValueError('Invalid entry count')
    seen = set()
    for row in entries:
        if not isinstance(row, dict) or type(row.get('remove', False)) is not bool:
            raise ValueError('Invalid entry or remove flag')
        key = row.get('id')
        if not isinstance(key, str) or not KEY.fullmatch(key) or key in seen:
            raise ValueError('Invalid or duplicate line')
        seen.add(key)
        if row.get('remove') is True:
            if key not in result:
                raise ValueError('Unknown inherited line: '+key)
            del result[key]
            continue
        if not all(isinstance(k, str) and KEY.fullmatch(k) for k in (row.get('category'),row.get('title','default'))):
            raise ValueError('Invalid category or title: '+key)
        if not valid_sound(row.get('sound')) or row['sound'] not in sounds:
            raise ValueError('Missing voice: '+key)
        if not isinstance(row.get('captions'), dict):
            raise ValueError('Missing captions: '+key)
        for locale in LOCALES:
            caption = row.get('captions', {}).get(locale)
            if not isinstance(caption, str) or not caption.strip() or len(caption.encode('utf-16-le')) > 480:
                raise ValueError('Missing or long translation: '+key+'/'+locale)
        actions(row)
        result[key] = row
    if len(result) > 30 or len({r['sound'] for r in result.values()}) != len(result):
        raise ValueError('Over 30 lines or duplicate sounds after inheritance')
    return result


def family_parents(families):
    parents = {v:k for k,row in families.items() for v in row.get('variants',[])}
    parents.update({k:row['student'] for k,row in families.items() if 'student' in row})
    return parents


def manifests(path, catalogue, parents, sounds, *, referenced=None):
    if not path.exists():
        return {}, {}
    files = json.loads(path.read_bytes(), object_pairs_hook=unique)
    if not isinstance(files, dict) or not files.keys() <= set(catalogue):
        raise ValueError('Unknown voice library design')
    pools = {}
    for role, data in files.items():
        base = parents.get(role)
        inherited = resolve(files[base], {}, sounds) if base in files else {}
        lines = resolve(data, inherited, sounds)
        if referenced is not None:
            referenced.update(line['sound'] for line in lines.values())
        if data.get('syncPools') is True:
            groups = pools[role] = {}
            for line in lines.values():
                for action in actions(line):
                    groups.setdefault(action, []).append(line['sound'])
    return {role: encode(data) for role, data in files.items()}, pools
