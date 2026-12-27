"""Edit one variant in a portable snapshot or print the Studio form catalogue."""
import argparse
import json
from pathlib import Path

from content import A, LOCALES, RES, NS, convert, decode, encode, load, write_new
from resource_rules import EVENTS, require
from voice_library import family_parents

CONDITIONS = ('music','snow','rain','night','offhand')


def capabilities():
    item = dict(type='item',namespace='minecraft',exclude=['minecraft:air'])
    number = dict(type='integer',minimum=1,maximum=32)
    events = {}
    for key,event in [('paper','craft'),('dance','press'),('snow','press'),('offhand','press'),
                      ('minecart','held'),('biomes','held'),('explosion','explosion')]:
        fields = {'offhand':dict(item=item),'biomes':dict(count=number),'explosion':dict(radius=number)}
        events[key] = dict(module=1,event=event,fields=fields.get(key,{}))
    events['press'] = dict(module=2,event='press',fields={
        'match':dict(type='enum',values=['all','any']),
        'conditions':dict(type='set',values=CONDITIONS,minimum=1,maximum=len(CONDITIONS)),
        'item':dict(item,requiredWhen={'conditions':'offhand'})})
    labels = {}
    for loc in LOCALES:
        lang = decode((RES/A/'lang'/f'{loc}.json').read_bytes())
        prefix = NS+'.unlock.'
        labels[loc] = {k[len(prefix):]:v for k,v in lang.items() if k.startswith(prefix)}
        labels[loc]['paper'] = lang[NS+'.sew.patternCost']
    return dict(version=1,module='variant_unlocks',supported=[1,2,3],eventRules=EVENTS,events=events,labels=labels,
                defaults=dict(variants='dance',student='paper',base='paper'))


def edit(files, design, rule):
    convert(files)
    parents = family_parents(decode(files['catalog/buffs.json']))
    require(design in parents,'Not a variant: '+design)
    name = 'catalog/variant_unlocks.json'
    doc = decode(files[name])
    manifest = decode(files['content.json'])
    result = files.copy()
    if rule is None:
        doc['rules'].pop(design,None)
    else:
        require(isinstance(rule,dict),'Expected a single rule object')
        minimum = {'press':2,'event':3}.get(rule.get('trigger'),1)
        if doc['version']<minimum:
            doc['version'] = manifest['requires']['variant_unlocks'] = minimum
            result['content.json'] = encode(manifest)
        doc['rules'][design] = rule
    if doc!=decode(files[name]):
        result[name] = encode(doc)
    convert(result)
    return result


if __name__=='__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    commands = cli.add_subparsers(dest='action',required=True)
    commands.add_parser('catalog')
    for action in ('set','reset'):
        parser = commands.add_parser(action)
        parser.add_argument('source',type=Path)
        parser.add_argument('design')
        if action=='set':
            parser.add_argument('rule',type=Path,help='JSON file outside the snapshot')
        parser.add_argument('--out',type=Path,required=True)
    args = cli.parse_args()
    if args.action=='catalog':
        print(json.dumps(capabilities(),ensure_ascii=True))
    else:
        require(not args.out.resolve().is_relative_to(args.source.resolve()),'Output must be outside source')
        rule = None
        if args.action=='set':
            rule = decode(args.rule.read_bytes())
            require(isinstance(rule,dict),'Expected a rule object')
        write_new(args.out,edit(load(args.source),args.design,rule))
