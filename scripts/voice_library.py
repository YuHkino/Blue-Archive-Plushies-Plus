"""Validate optional Studio sidecars before writing either local voice artifact."""
import json
import re

KEY = re.compile(r'[a-z0-9_.-]{1,160}')
LOCALES = ('zh_cn', 'en_us', 'ja_jp', 'ko_kr')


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
        key = row['id']
        if not KEY.fullmatch(key) or key in seen:
            raise ValueError('Invalid or duplicate line: '+key)
        seen.add(key)
        if row.get('remove') is True:
            if key not in result:
                raise ValueError('Unknown inherited line: '+key)
            del result[key]
            continue
        if not KEY.fullmatch(row['category']) or not KEY.fullmatch(row.get('title', 'default')):
            raise ValueError('Invalid category or title: '+key)
        if row['sound'] not in sounds:
            raise ValueError('Missing voice: '+key)
        for locale in LOCALES:
            caption = row.get('captions', {}).get(locale)
            if not isinstance(caption, str) or not caption.strip() or len(caption.encode('utf-16-le')) > 480:
                raise ValueError('Missing or long translation: '+key+'/'+locale)
        actions(row)
        result[key] = row
    if len(result) > 30 or len({r['sound'] for r in result.values()}) != len(result):
        raise ValueError('Over 30 lines or duplicate sounds after inheritance')
    return result


def manifests(path, catalogue, parents, sounds):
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
        if data.get('syncPools') is True:
            groups = pools[role] = {}
            for line in lines.values():
                for action in actions(line):
                    groups.setdefault(action, []).append(line['sound'])
    return {role: json.dumps(data, ensure_ascii=False, separators=(',', ':')).encode()
            for role, data in files.items()}, pools
