"""Build and review a complete import plan before writing. Default: dry-run."""
import argparse
from contextlib import ExitStack
from pathlib import Path
import re
import tempfile
import zipfile
import json
from resource_rules import NS, decode, original, require, safe, sources, validate
from plush_model_repairs import repair_model, split_materials

ROOT=Path(__file__).resolve().parents[1]
ASSETS='assets/'+NS+'/'
TAG='data/'+NS+'/tags/item/plushies.json'
FORMATS={'zh_cn':'{}棉花娃娃','en_us':'{} Plush','ja_jp':'{}のぬいぐるみ','ko_kr':'{} 인형'}

def plan(root, archive, classic):
    resources=safe(root,'src/main/resources')
    changes={}
    def read(path):
        file=safe(resources,path)
        return file.read_bytes() if file.is_file() else None

    def stage(path, value, *, preserve=False):
        old=read(path)
        if isinstance(value,bytes):
            data=value
            require(old is None or old==data,'texture conflict: '+path)
        else:
            if old is not None and decode(old)==value:
                return
            if old is not None and preserve:
                raise ValueError('existing model differs; review source and manual edits: '+path)
            data=(json.dumps(value,ensure_ascii=False,indent=2)+'\n').encode('utf8')
        if old!=data:
            require(path not in changes or changes[path][1]==data,'conflicting output: '+path)
            changes[path]=(old,data)

    ids=validate(read,repair_tag=True)
    materials=decode(read('bapp/materials.json'))
    mapping=sources(root,ids)
    with ExitStack() as stack:
        def opened(path, old):
            needed=any(name not in mapping and source.startswith('classic/')==old for name,source in ids.items())
            if not needed:
                return None
            require(path is not None, 'missing '+('classic' if old else 'main')+' source ZIP')
            return stack.enter_context(zipfile.ZipFile(path))
        main,legacy=opened(archive,False),opened(classic,True)
        for name,source in ids.items():
            model,texture=original(main,legacy,root,mapping,name,source)
            require('head' in model['display'] and 'particle' in model['textures'],'display/particle: '+name)
            for key,loc in list(model['textures'].items()):
                src=loc.removeprefix('minecraft:')
                require(re.fullmatch('[a-z0-9_./-]+',src) and '..' not in src,'unsafe texture: '+src)
                raw=texture(src)
                require(raw.startswith(b'\x89PNG\r\n\x1a\n'),'invalid PNG '+src)
                dest='block/plush/'+src.split('/')[-1]
                stage(ASSETS+'textures/'+dest+'.png',raw)
                model['textures'][key]=NS+':'+dest
            display=model['display']
            display.setdefault('fixed',{'rotation':[0,180,0],'translation':[0,1.5,0]})
            repair_model(name,model)
            for e in model['elements']:
                require(all(-16<=v<=32 for v in e['from']+e['to']) and
                        e.get('rotation',{}).get('angle',0) in (0,22.5,-22.5,45,-45),name+' bounds/rotation')
                for face in e['faces'].values():
                    require(face['texture'].removeprefix('#') in model['textures'],name+' face texture')
            for layer,elements in split_materials(model,materials.get(name,{})).items():
                path=name if layer=='cutout' else f'layers/{name}/{layer}'
                stage(ASSETS+'models/block/'+path+'.json',dict(textures=model['textures'],
                      elements=elements,render_type='minecraft:'+layer),preserve=True)
            stage(ASSETS+'models/item/'+name+'.json',dict(parent='minecraft:builtin/entity',
                  gui_light='front',display=display,textures={'particle':model['textures']['particle']}),preserve=True)
            stage(ASSETS+'blockstates/'+name+'.json',{'variants':{'':{'model':NS+':block/'+name}}},preserve=True)
    tag=decode(read(TAG))
    for name in ids:
        value=NS+':'+name
        if value not in tag['values']:
            tag['values'].append(value)
    stage(TAG,tag)
    for locale,fmt in FORMATS.items():
        path=ASSETS+'lang/'+locale+'.json'
        labels=decode(read(path))
        for name in ids:
            short=labels[f'{NS}.doll.{name}']
            full=labels.setdefault(f'block.{NS}.{name}',fmt.format(short))
            require(full.strip() and short.strip(),locale+': '+name)
        stage(path,labels)
    validate(lambda p: changes[p][1] if p in changes else read(p))
    return changes

def commit(root,changes):
    resources=safe(root,'src/main/resources')
    written=[]
    with tempfile.TemporaryDirectory(dir=resources.parent) as folder:
        for i,(path,(_,data)) in enumerate(changes.items()):
            (Path(folder)/str(i)).write_bytes(data)
        try:
            for i,(path,(old,data)) in enumerate(changes.items()):
                target=safe(resources,path)
                require((target.read_bytes() if target.exists() else None)==old,'changed during import: '+path)
                target.parent.mkdir(parents=True,exist_ok=True)
                (Path(folder)/str(i)).replace(target)
                written.append((target,old,data))
        except Exception:
            for file,old,data in reversed(written):
                if file.read_bytes()!=data:
                    continue
                if old is None:
                    file.unlink()
                else:
                    file.write_bytes(old)
            raise

if __name__=='__main__':
    cli=argparse.ArgumentParser(description=__doc__)
    cli.add_argument('archive',type=Path,nargs='?')
    cli.add_argument('classic',type=Path,nargs='?')
    cli.add_argument('--apply',action='store_true')
    args=cli.parse_args()
    changes=plan(ROOT,args.archive or next(ROOT.glob('*Blue Archive*zip'),None),
                 args.classic or next(ROOT.glob('*BA Takanashi*zip'),None))
    print('Preflight OK:',len(changes),'changes')
    for output in changes:
        print(output)
    if args.apply and changes:
        commit(ROOT,changes)
