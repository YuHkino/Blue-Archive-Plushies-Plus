"""Schema 1 build checks. Data only: never execute modules from a selected project."""
import json
import re
import role_history
from pathlib import Path

NS = 'blue_archive_plushies_plus'
BASELINE = Path(__file__).parent / 'compat/dev21.json'
RESERVED = {'sewing_station','blank_pattern','gift_box','pose_pin','schale_tablet',
            'bond_test_plus','bond_test_minus','action_controller','legacy_parcel'}

def require(condition, field):
    if not condition:
        raise ValueError(field)

def decode(data):
    def unique(pairs):
        result = {}
        for k, v in pairs:
            require(k not in result, 'duplicate JSON key: ' + k)
            result[k] = v
        return result
    return json.loads(data, object_pairs_hook=unique)

EVENTS = decode((Path(__file__).resolve().parents[1]/'src/main/resources/bapp/unlock_events.json').read_bytes())


def event_value(spec, value, label):
    kind = spec['type']
    if kind=='flag':
        require(value is True,label)
    elif kind=='integer':
        require(type(value) is int and spec['minimum']<=value<=spec['maximum'],label)
    elif kind=='enum':
        require(value in spec['values'],label)
    elif kind in ('item','block','entity'):
        require(isinstance(value,str) and value!='minecraft:air'
                and re.fullmatch('minecraft:[a-z0-9_.-]+',value),label)
    elif kind in ('biome','biome_tag','dimension'):
        require(isinstance(value,str) and re.fullmatch('[a-z0-9_.-]+:[a-z0-9_./-]+',value),label)
    else:
        raise ValueError(label)


def validate_event(row,label):
    action = row.get('action')
    require(isinstance(action,str) and action in EVENTS['actions'],label+'.action')
    fields = {'trigger','action'}
    spec = EVENTS['actions'][action]
    if 'value' in spec:
        fields.add('value')
        event_value(spec['value'],row.get('value'),label+'.value')
    if 'conditions' in row:
        fields.update(('conditions','match'))
        conditions = row['conditions']
        require(row.get('match') in EVENTS['match'] and isinstance(conditions,dict)
                and 1<=len(conditions)<=EVENTS['maxConditions'],label+'.conditions')
        for name,value in conditions.items():
            rule = EVENTS['filters'].get(name)
            require(rule and action in rule.get('actions',[action]),label+'.'+name)
            event_value(rule,value,label+'.'+name)
        for low,high in EVENTS['ranges']:
            require(low not in conditions or high not in conditions or conditions[low]<=conditions[high],label+'.'+low)
    require(set(row)==fields,label)


FIXED_TRIGGERS = {'dance':None,'paper':None,'snow':None,'minecart':None,
                  'offhand':'item','explosion':'radius','biomes':'count'}
PRESS_CONDITIONS = ('music','snow','rain','night','offhand')


def validate_unlocks(data,buffs,active):
    require(isinstance(data,dict) and set(data)=={'version','rules'}
            and type(data['version']) is int and data['version'] in (1,2,3)
            and isinstance(data['rules'],dict),'variant_unlocks.version')
    bases={v:k for k,row in buffs.items() for v in row.get('variants',[])}
    bases.update({k:row['student'] for k,row in buffs.items() if 'student' in row})
    fields = FIXED_TRIGGERS
    for key,r in data['rules'].items():
        label='variant_unlocks.'+key
        require(key in bases and isinstance(r,dict),label)
        trigger=r.get('trigger')
        if trigger=='event':
            require(data['version']==3 and (key not in active or bases[key] in active),label)
            validate_event(r,label)
            continue
        if trigger=='press':
            conditions=r.get('conditions')
            require(data['version']>=2 and r.get('match') in ('all','any')
                    and isinstance(conditions,list) and 1<=len(conditions)<=5
                    and all(c in PRESS_CONDITIONS for c in conditions)
                    and len(set(conditions))==len(conditions),label)
            require(key not in active or bases[key] in active,label)
            required={'trigger','match','conditions'}
            if 'offhand' in conditions:
                required.add('item')
                require(isinstance(r.get('item'),str) and r['item']!='minecraft:air'
                        and re.fullmatch('minecraft:[a-z0-9_.-]+',r['item']),label)
            require(set(r)==required,label)
            continue
        require(isinstance(trigger,str) and trigger in fields,label)
        require(trigger=='paper' or key not in active or bases[key] in active,label)
        field=fields[trigger]
        require(set(r)==({'trigger',field} if field else {'trigger'}),label)
        if field=='item':
            require(isinstance(r[field],str) and r[field]!='minecraft:air'
                    and re.fullmatch('minecraft:[a-z0-9_.-]+',r[field]),label)
        elif field:
            require(type(r[field]) is int and 1<=r[field]<=32,label)

ACADEMY_FILE = 'catalog/academies.json'
ACADEMY_PREFIX = 'academy.'+NS+'.'
DEFAULT_ACADEMIES = decode((BASELINE.parents[2]/'src/main/resources/bapp/academy_defaults.json').read_bytes())
SCHOOLS = {row['id'] for row in DEFAULT_ACADEMIES['academies']}
MAX_ACADEMIES = 128


def academy_errors(data):
    """Report row locations without interpreting untrusted IDs as keys or resource paths."""
    if (not isinstance(data,dict) or set(data)!={'version','academies'}
            or type(data.get('version')) is not int or data['version']!=1
            or not isinstance(data.get('academies'),list) or len(data['academies'])>MAX_ACADEMIES):
        yield 'academy.format','academies'
        return
    seen = SCHOOLS | {'any'}
    for i,row in enumerate(data['academies']):
        field = f'academies[{i}]'
        if not isinstance(row,dict) or row.keys()-{'id','name','order','color'}:
            yield 'academy.row',field
            continue
        key = row.get('id')
        if not isinstance(key,str) or not re.fullmatch('[a-z][a-z0-9_]{0,47}',key):
            yield 'academy.id',field+'.id'
            continue
        if key in seen:
            yield 'academy.duplicate',field+'.id'
        seen.add(key)
        if row.get('name')!=ACADEMY_PREFIX+key:
            yield 'academy.name',field+'.name'
        order = row.get('order',500)
        if type(order) is not int or not 0<=order<=9999:
            yield 'academy.order',field+'.order'
        color = row.get('color','#000000')
        if not isinstance(color,str) or not re.fullmatch('#[0-9a-fA-F]{6}',color):
            yield 'academy.color',field+'.color'


def academy_rows(data):
    for code,field in academy_errors(data):
        raise ValueError(ACADEMY_FILE+': '+field+' '+code)
    return data['academies']


def academy_label(value):
    return isinstance(value,str) and bool(value.strip()) and len(value.splitlines())==1 and value==value.strip()


def validate(read, *, repair_tag=False):
    """read(relative path) returns bytes or None. Missing format means legacy layout."""
    def load(name, fallback=None):
        raw = read('bapp/'+name+'.json')
        return decode(raw) if raw is not None else fallback
    has_format = read('bapp/format.json') is not None
    fmt = load('format')
    if has_format:
        require(isinstance(fmt,dict) and type(fmt.get('resource_schema')) is int
                and fmt['resource_schema']==1, 'format.resource_schema')
    ids, buffs, colors = load('plushies'), load('buffs'), load('colors')
    required = decode(BASELINE.read_bytes())
    for data in [ids,buffs,colors,load('materials')]:
        require(isinstance(data,dict), 'required bapp tables')
    require(not RESERVED.intersection(ids), 'reserved registry ID')
    life=load('lifecycle')
    history=decode(role_history.BASE.read_bytes())
    require(set(required['ids']) <= history.keys(),'retired dev.21 ID')
    active=role_history.check(read,life,ids,history,RESERVED)
    for key in life['roles']:
        require(re.fullmatch('[a-z0-9_-]{1,128}',key),'invalid historic ID')
    require(len(ids)<=1000, 'menu action range')
    require(ids.keys()==colors.keys(), 'colors coverage')
    for k, source in ids.items():
        require(re.fullmatch('[a-z0-9_-]{1,128}',k) and isinstance(source,str)
                and re.fullmatch('[a-z0-9_-]+(?:/[a-z0-9_-]+)*',source), 'plushies.'+k)
        require(isinstance(colors[k],str) and re.fullmatch('[a-fA-F0-9]{6}',colors[k]), 'colors.'+k)
    covered = set(buffs)
    for key, row in buffs.items():
        require(isinstance(row,dict) and row.get('effect') in required['effects'] and type(row.get('amplifier')) is int
                and row['amplifier']==0, 'buffs.'+key)
        if 'student' in row:
            parent=row['student']
            require(isinstance(parent,str) and parent in buffs and key!=parent and 'student' not in buffs[parent]
                    and 'variants' not in row, 'student.'+key)
        variants=row.get('variants',[])
        require(isinstance(variants,list), 'variants.'+key)
        for x in variants:
            require(isinstance(x,str) and x not in covered and x in ids,'invalid family: '+str(x))
            require(x not in active or key in active,'inactive base: '+key)
            covered.add(x)
    require(covered==ids.keys(), 'family coverage')
    if read('bapp/variant_unlocks.json') is not None:
        validate_unlocks(load('variant_unlocks'),buffs,active)
    effects = load('effects')
    if has_format:
        require(read('bapp/effects.json') is not None, 'effects required for schema 1')
    if read('bapp/effects.json') is None:
        effects = list(dict.fromkeys(row['effect'] for row in buffs.values()))
    require(effects==required['effects'], 'effects: preserve dev.21 order and capacity')
    schools, speakers = load('schools',{}), load('speakers',{})
    require(isinstance(schools,dict), 'schools: expected object')
    require(isinstance(speakers,dict), 'speakers: expected object')
    allowed = set(SCHOOLS)
    if read('bapp/academies.json') is not None:
        rows = academy_rows(load('academies'))
        allowed.update(row['id'] for row in rows)
        for loc in ('zh_cn','en_us','ja_jp','ko_kr'):
            lang = decode(read(f'assets/{NS}/lang/{loc}.json') or b'{}')
            for row in rows:
                require(academy_label(lang.get(row['name'])),loc+': '+row['name'])
    for k, school in schools.items():
        require(k in buffs and 'student' not in buffs[k] and isinstance(school,str)
                and school in allowed, 'schools.'+k)
    for k, speaker in speakers.items():
        require(k in ids and isinstance(speaker,str) and re.fullmatch('[a-z0-9_]+',speaker), 'speakers.'+k)
    for k, row in load('materials').items():
        require(k in ids and isinstance(row,dict) and set(row)=={'translucent'}, 'materials.'+k)
        slots=row['translucent']
        require(isinstance(slots,list) and slots and all(isinstance(s,str) and s.startswith('#') for s in slots)
                and len(slots)==len(set(slots)), 'materials.'+k+'.translucent')
    raw_tag=read(f'data/{NS}/tags/item/plushies.json')
    tag=decode(raw_tag) if raw_tag is not None else None
    require(isinstance(tag,dict) and isinstance(tag.get('values'),list)
            and all(isinstance(x,str) for x in tag['values']), 'tags/item/plushies.values')
    tag=tag['values']
    allowed={NS+':'+k for k in life['roles']}
    require(len(tag)==len(set(tag)) and set(tag)<=allowed and (repair_tag or set(tag)==allowed),
            'tags/item/plushies: duplicate, extra or missing IDs')
    raw_costs=read(f'data/{NS}/sewing.json')
    if raw_costs is not None:
        costs=decode(raw_costs)
        require(isinstance(costs,dict) and set(costs)=={'version','default','overrides'} and type(costs['version']) is int
                and costs['version']==1,'sewing.version')
        require(isinstance(costs['overrides'],dict) and costs['overrides'].keys()<=ids.keys(),'sewing.overrides')
        for spec in [costs['default'],*costs['overrides'].values()]:
            require(isinstance(spec,list) and len(spec)==2,'sewing.ingredients')
            for need in spec:
                require(isinstance(need,dict) and set(need) in ({'item','count'},{'tag','count'}) and type(need['count']) is int
                        and 1<=need['count']<=64, 'sewing.ingredient')
                item=need.get('item',need.get('tag'))
                require(isinstance(item,str) and re.fullmatch('[a-z0-9_.-]+:[a-z0-9_/.-]+',item),'sewing.ingredient')
                require(not ('item' in need and item=='minecraft:air'), 'sewing: air')
                require(not ('item' in need and item.startswith(NS+':') and item.split(':',1)[1] in life['roles'])
                        and not ('tag' in need and item==NS+':plushies'), 'sewing: protected plush')
    return ids

def safe(root, path):
    require(isinstance(path,str) and re.fullmatch(r'[a-zA-Z0-9_./-]+',path)
            and all(p not in ('','.','..') for p in path.split('/')), 'unsafe path '+str(path))
    target=(root/path).resolve()
    require(target.is_relative_to(root.resolve()), 'outside source root')
    return target

def sources(root, ids):
    file=safe(root,'models/plush_sources.json')
    mapping=decode(file.read_bytes()) if file.exists() else {}
    require(isinstance(mapping,dict) and mapping.keys()<=ids.keys(), 'plush_sources IDs')
    for key,row in mapping.items():
        require(isinstance(row,dict) and set(row)=={'type','model','textures'} and row['type']=='local_model','source '+key)
    return mapping

def original(main,classic,root,mapping,name,source):
    if name in mapping:
        row=mapping[name]
        base=safe(root,'models/sources')
        model=safe(base,row['model'])
        textures=safe(base,row['textures'])
        require(model.suffix=='.json' and model.is_file(), 'missing source: '+name)
        return decode(model.read_bytes()), lambda path: safe(textures,path+'.png').read_bytes()
    old=source.startswith('classic/')
    archive=classic if old else main
    path=source.removeprefix('classic/') if old else 'totem_of_undying/'+source
    model=decode(archive.read('assets/minecraft/models/item/'+path+'.json'))
    if source=='hakari_atsuko':
        model['textures']['particle']=model['textures']['3']
    return model, lambda texture: archive.read('assets/minecraft/textures/'+texture+'.png')
