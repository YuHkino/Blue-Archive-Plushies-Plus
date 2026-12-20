"""Offline importer. The game and the build only use checked-in assets."""
from pathlib import Path
import json, sys, zipfile
from plush_model_repairs import repair_model, split_materials

root = Path(__file__).resolve().parents[1]
ns = 'blue_archive_plushies_plus'
assets = root / 'src/main/resources/assets' / ns
materials = json.loads((root/'src/main/resources/bapp/materials.json').read_text('utf8'))
archive = Path(sys.argv[1]) if len(sys.argv) > 1 else next(root.glob('*Blue Archive*zip'))

def save(path, value):
    path.parent.mkdir(exist_ok=True, parents=True)
    path.write_text(json.dumps(value, ensure_ascii=False, separators=(',', ':'))+'\n', 'utf8')

classic = Path(sys.argv[2]) if len(sys.argv) > 2 else next(root.glob('*BA Takanashi*zip'))
with zipfile.ZipFile(archive) as main, zipfile.ZipFile(classic) as legacy:
    for name, source in json.loads((root/'src/main/resources/bapp/plushies.json').read_text()).items():
        old = source.startswith('classic/')
        pack = legacy if old else main
        path = source.removeprefix('classic/') if old else 'totem_of_undying/'+source
        model = json.loads(pack.read('assets/minecraft/models/item/'+path+'.json'))
        if source == 'hakari_atsuko':
            model['textures']['particle'] = model['textures']['3']
        for key, location in list(model['textures'].items()):
            raw = pack.read('assets/minecraft/textures/'+location.removeprefix('minecraft:')+'.png')
            dest = 'block/plush/'+location.split('/')[-1]
            path = assets/'textures'/(dest+'.png')
            path.parent.mkdir(exist_ok=True, parents=True)
            path.write_bytes(raw)
            model['textures'][key]=ns+':'+dest
        display=model['display']
        # Preserve each character's original hand and head transforms.
        display.setdefault('fixed', {'rotation':[0,180,0],'translation':[0,1.5,0]})
        repair_model(name, model)
        for layer, elements in split_materials(model, materials.get(name, {})).items():
            path = name if layer == 'cutout' else f'layers/{name}/{layer}'
            save(assets/'models/block'/(path+'.json'),dict(textures=model['textures'],elements=elements,render_type='minecraft:'+layer))
        save(assets/'models/item'/(name+'.json'),dict(parent='minecraft:builtin/entity',
             gui_light='front', display=display, textures={'particle':model['textures']['particle']}))
        save(assets/'blockstates'/(name+'.json'),{'variants':{'':{'model':ns+':block/'+name}}})
        print(name,len(model['elements']))

formats = {'zh_cn':'{}棉花娃娃', 'en_us':'{} Plush', 'ja_jp':'{}のぬいぐるみ', 'ko_kr':'{} 인형'}
for locale, fmt in formats.items():
    path = assets/'lang'/(locale+'.json')
    labels = json.loads(path.read_text('utf8'))
    for name in json.loads((root/'src/main/resources/bapp/plushies.json').read_text('utf8')):
        labels[f'block.{ns}.{name}'] = fmt.format(labels[f'{ns}.doll.{name}'])
    path.write_text(json.dumps(labels, ensure_ascii=False, indent=2)+'\n', 'utf8')
