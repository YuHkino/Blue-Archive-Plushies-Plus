"""Extract a linear clip onto a matching BAPP model. Writes reviewable JSON to stdout."""
import argparse
import json
import math
from motion_resources import fingerprint
from pathlib import Path

ASSETS = Path(__file__).resolve().parents[1] / 'src/main/resources/assets/blue_archive_plushies_plus'


def vector(values):
    xyz = dict(zip('xyz', map(float, values)))
    if len(xyz) != 3 or not all(map(math.isfinite, xyz.values())):
        raise ValueError('Invalid vector')
    return xyz


def extract(doc, model, target, action):
    animation, = doc['animations']
    if animation['loop'] != 'once' or doc['meta']['model_format'] != 'free':
        raise ValueError('Expected one free-format, single-play animation')
    groups = {g['uuid']: g for g in doc['groups']}
    root, = [uid for uid, g in groups.items() if g['name'] == target]
    animated = {uid: a['keyframes'] for uid, a in animation['animators'].items() if a.get('keyframes')}
    members = {}

    def visit(nodes, path):
        for node in nodes:
            if isinstance(node, str):
                members[node] = path
            else:
                visit(node['children'], path + [node['uuid']])

    visit(doc['outliner'], [])
    elements = [e for e in doc['elements'] if members[e['uuid']][:1] == [root]]
    if len(elements) != len(model['elements']) or not elements:
        raise ValueError('Model size changed. Review part mapping.')
    offset = [b-a for a, b in zip(elements[0]['from'], model['elements'][0]['from'])]
    ranges = {}
    for i, (src, dst) in enumerate(zip(elements, model['elements'])):
        for key in ('from', 'to'):
            if any(abs(a+d-b) > .005 for a, b, d in zip(src[key], dst[key], offset)):
                raise ValueError(f'Model geometry or order changed at element {i}')
        path = members[src['uuid']]
        if any(any(groups[g].get('rotation', [])) for g in path):
            raise ValueError('Nonzero bind rotation')
        children = [g for g in path[1:] if g in animated]
        if children:
            child, = children
            ranges.setdefault(child, []).append(i)
    if set(animated) != {root, *ranges}:
        raise ValueError('Unexpected animated object outside target')

    def track(uid):
        pivot = vector(a+d for a, d in zip(groups[uid]['origin'], offset))
        channels = dict(position=[], rotation=[], scale=[])
        for frame in sorted(animated[uid], key=lambda k: k['time']):
            if frame['interpolation'] != 'linear':
                raise ValueError('Unsupported interpolation')
            point, = frame['data_points']
            value = vector(point[k] for k in 'xyz')
            channels[frame['channel']].append(dict(time=frame['time'], value=value))
        return dict(pivot=pivot, **channels)

    parts = []
    for uid, indices in ranges.items():
        if indices != list(range(indices[0], indices[-1]+1)):
            raise ValueError('Non-contiguous bone assignment')
        parts.append(dict(first=indices[0], end=indices[-1]+1, track=track(uid)))
    clip = dict(seconds=animation['length'], root=track(root), parts=parts)
    return dict(version=1, action=dict(id=action, targets=[target], playback='ONCE', clip=clip))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('source', type=Path)
    parser.add_argument('target')
    parser.add_argument('action')
    args = parser.parse_args()
    if args.target not in json.loads((ASSETS.parents[1]/'bapp/plushies.json').read_text(encoding='utf8')):
        parser.error('Unknown plush')
    block = ASSETS / 'models/block' / (args.target+'.json')
    result = extract(json.loads(args.source.read_text(encoding='utf8')),
                     json.loads(block.read_text(encoding='utf8')), args.target, args.action)
    result['models'] = {args.target: fingerprint(block.read_bytes())}
    print(json.dumps(result, allow_nan=False, separators=(',', ':')))
