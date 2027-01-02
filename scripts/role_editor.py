"""Plan a lifecycle operation and export a reviewed copy; never mutate a source or a lock."""
import argparse
import json
from pathlib import Path

from content import role_history, LOCALES, NS, decode, digest, encode, load, require, strings, write_new
from role_impact import Index, TARGET, TRANSITIONS, compare, table

FIELDS = ('names','itemNames','color','school','effect','parent','speaker','profile','revision')
ACTIONS = (*TARGET,'edit','delete')


def put(files, name, value):
    if name not in files or decode(files[name])!=value:
        files[name] = encode(value)


def remove_assets(old, key, files, tables):
    # External references were checked before entering this function.
    parent = old.parents.get(key)
    if parent and key not in old.buffs:
        variants = tables['buffs'][parent]['variants']
        variants.remove(key)
        if not variants:
            del tables['buffs'][parent]['variants']
    for name in ('plushies','colors','materials','schools','speakers','buffs'):
        tables[name].pop(key,None)
    tables['variant_unlocks']['rules'].pop(key,None)
    tables['sewing']['overrides'].pop(key,None)
    for name in list(files):
        if name.startswith('designs/'+key+'/') or name=='profiles/'+key+'.json':
            del files[name]
    for name,users in old.textures.items():
        if users=={key}:
            del files[name]
    # Profile label keys may also be UI keys. Only prune private, role-suffixed values.
    discard = strings([key],[])
    for section in old.profiles[key].values():
        for row in section.values():
            value = row['value']
            if value.endswith('.'+key) and old.words[value]=={key}:
                discard.add(value)
    for locale in LOCALES:
        name = f'locales/{locale}.json'
        lang = decode(files[name])
        for word in discard:
            lang.pop(word,None)
        put(files,name,lang)


def update(old, key, files, tables, patch):
    require(isinstance(patch,dict) and patch and patch.keys()<=set(FIELDS),
            'Unknown edit field or empty patch')
    buffs = tables['buffs']
    for field,prefix in [('names',NS+'.doll.'),('itemNames','block.'+NS+'.')]:
        if field in patch:
            require(isinstance(patch[field],dict) and set(patch[field])==set(LOCALES),field+': four locales required')
            for locale,value in patch[field].items():
                path = f'locales/{locale}.json'
                lang = decode(files[path])
                lang[prefix+key] = value
                put(files,path,lang)
    for field,name in [('color','colors'),('school','schools'),('speaker','speakers')]:
        if field in patch:
            if field=='school' and patch[field] is None:
                tables[name].pop(key,None)
            else:
                tables[name][key] = patch[field]
    if 'effect' in patch:
        require(key in buffs,'Inherited recommendation: edit the base')
        buffs[key]['effect'] = patch['effect']
    if 'parent' in patch:
        base = patch['parent']
        require(key in old.parents and base in buffs and base not in old.parents,'Expected an existing base')
        if key in buffs:
            buffs[key]['student'] = base
        elif base!=old.parents[key]:
            prior = buffs[old.parents[key]]
            prior['variants'].remove(key)
            if not prior['variants']:
                del prior['variants']
            buffs[base].setdefault('variants',[]).append(key)
    if 'revision' in patch:
        require(type(patch['revision']) is int and patch['revision']>0,'Expected positive integer revision')
        tables['lifecycle']['roles'][key]['revision'] = patch['revision']
    if 'profile' in patch:
        path = 'profiles/'+key+'.json'
        doc = decode(files[path]) if path in files else {'version':1,'mode':'extend'}
        values = patch['profile']
        require(isinstance(values,dict) and values,'Expected profile row IDs')
        for ident,text in values.items():
            require(isinstance(text,dict) and set(text)==set(LOCALES),'Four translations required: '+ident)
            hits = [(section,rows[ident]) for section,rows in old.profiles[key].items() if ident in rows]
            require(len(hits)==1,'Missing or ambiguous profile ID: '+ident)
            section,source = hits[0]
            value = NS+'.album.file.custom.'+ident+'.'+key
            prior = source['value']
            if prior.endswith('.'+key) and old.direct[prior]==[(key,section,ident,'value')]:
                value = prior
            else:
                require(not old.direct[value],'Shared translation: '+value)
            row = dict(source,value=value)
            rows = doc.setdefault(section,[])
            index = next((i for i,r in enumerate(rows) if r['id']==ident),len(rows))
            rows[index:index+1] = [row]
            for locale,translation in text.items():
                name = f'locales/{locale}.json'
                lang = decode(files[name])
                require(value not in lang or source['value']==value,'Existing translation: '+value)
                lang[value] = translation
                put(files,name,lang)
        put(files,path,doc)


def plan(old, action, key, patch=None, *, unpublished=False):
    require(action in ACTIONS,'Unknown operation')
    report = old.report(key)
    files = old.files.copy()
    tables = {name:table(files,name) for name in
              ('lifecycle','plushies','buffs','colors','schools','speakers','materials','variant_unlocks','sewing')}
    roles = tables['lifecycle']['roles']
    state = report['state']
    if action=='edit':
        require(state!='legacy','Archived ID')
        update(old,key,files,tables,patch)
    else:
        require(patch is None,'Patch only supported for edits')
        if action=='delete':
            require(unpublished and not report['deleteBlockers'],'Protected ID or unpublished status not confirmed')
            del roles[key]
        else:
            require(action in TRANSITIONS[state],state+' cannot '+action)
            roles[key]['state'] = TARGET[action]
            if action in ('hide','retire'):
                require(not report['activeDependents'],'Resolve active dependents: '+str(report['activeDependents']))
        if action in ('archive','delete'):
            blockers = set(report['deleteBlockers'])-{'historical-id','terminal-state'}
            require(not blockers,'Resolve dependencies: '+str(sorted(blockers)))
            remove_assets(old,key,files,tables)
    for name,value in tables.items():
        put(files,'catalog/'+name+'.json',value)
    new = Index(files)
    result = compare(old,new,unpublished=key if action=='delete' else None)
    result.update(action=action,before=report,after=new.report(key) if key in new.rows else None)
    result['approval'] = digest({'plan':encode(result),'history':encode(old.history)})
    return files,result


def publish_copy(source, output, old, files, report, approved):
    require(not output.resolve().is_relative_to(source.resolve()),'Output must be outside source')
    require(approved==report['approval'] and digest(files)==report['result'],'Plan changed: confirm approval')
    require(decode(role_history.BASE.read_bytes())==old.history,'History changed since preview')
    require(load(source)==old.files,'Source changed since preview')
    write_new(output,files)


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cmds = cli.add_subparsers(dest='command',required=True)
    cmds.add_parser('catalog')
    for name in ('dependencies','can-delete','diff','plan'):
        p = cmds.add_parser(name)
        p.add_argument('source',type=Path)
        if name=='diff':
            p.add_argument('candidate',type=Path)
            continue
        if name=='plan':
            p.add_argument('action',choices=ACTIONS)
            p.add_argument('--patch',type=Path)
            p.add_argument('--confirm-unpublished',action='store_true')
            p.add_argument('--out',type=Path)
            p.add_argument('--approve',help='reviewed approval SHA-256')
        p.add_argument('design')
    args = cli.parse_args()
    if args.command=='catalog':
        report = dict(version=1,actions=ACTIONS,editFields=FIELDS,locales=LOCALES,transitions=TRANSITIONS,states=TARGET,
                      draft='workspace-only',deletion='unlocked-unpublished-only',privateAudioChecked=False)
    else:
        old = Index(load(args.source))
        if args.command=='diff':
            report = compare(old,Index(load(args.candidate)))
        elif args.command=='plan':
            patch = decode(args.patch.read_bytes()) if args.patch else None
            files,report = plan(old,args.action,args.design,patch,unpublished=args.confirm_unpublished)
            if args.out or args.approve:
                require(args.out and args.approve,'Both --out and --approve required')
                publish_copy(args.source,args.out,old,files,report,args.approve)
        else:
            report = old.report(args.design)
    print(json.dumps(report,ensure_ascii=True,indent=2))


if __name__=='__main__':
    main()
