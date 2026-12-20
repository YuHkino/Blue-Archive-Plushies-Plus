"""Offline importer. The game and the build only use checked-in assets."""
from pathlib import Path
import json, sys, zipfile

root = Path(__file__).resolve().parents[1]
ns = 'blue_archive_plushies_plus'
assets = root / 'src/main/resources/assets' / ns
archive = Path(sys.argv[1]) if len(sys.argv) > 1 else next(root.glob('*Blue Archive*zip'))

def save(path, value):
    path.parent.mkdir(exist_ok=True, parents=True)
    path.write_text(json.dumps(value, ensure_ascii=False, separators=(',', ':'))+'\n', 'utf8')

with zipfile.ZipFile(archive) as pack:
    for name, source in json.loads((root/'src/main/resources/bapp/plushies.json').read_text()).items():
        model = json.loads(pack.read('assets/minecraft/models/item/totem_of_undying/'+source+'.json'))
        for key, location in list(model['textures'].items()):
            raw = pack.read('assets/minecraft/textures/'+location+'.png')
            dest = 'block/plush/'+location.split('/')[-1]
            path = assets/'textures'/(dest+'.png')
            path.parent.mkdir(exist_ok=True, parents=True)
            path.write_bytes(raw)
            model['textures'][key]=ns+':'+dest
        display=model['display']
        for hand in ['right','left']:
            display['firstperson_'+hand+'hand']={'rotation':[-12,160,0],'translation':[0,5,0],'scale':[.72]*3}
            display['thirdperson_'+hand+'hand']={'rotation':[0,180,0],'translation':[0,5,0],'scale':[.68]*3}
        display['head']={'translation':[0,16,0],'scale':[1.1]*3}
        display['fixed']={'rotation':[0,180,0],'translation':[0,1.5,0],'scale':[.9]*3}
        save(assets/'models/block'/(name+'.json'),dict(textures=model['textures'],elements=model['elements'],render_type='minecraft:cutout'))
        save(assets/'models/item'/(name+'.json'),dict(parent='minecraft:builtin/entity',display=display,textures={'particle':model['textures']['particle']}))
        save(assets/'blockstates'/(name+'.json'),{'variants':{'':{'model':ns+':block/'+name}}})
        print(name,len(model['elements']))

formats = {'zh_cn':'{}棉花娃娃', 'en_us':'{} Plush', 'ja_jp':'{}のぬいぐるみ', 'ko_kr':'{} 인형'}
for locale, fmt in formats.items():
    path = assets/'lang'/(locale+'.json')
    labels = json.loads(path.read_text('utf8'))
    for name in json.loads((root/'src/main/resources/bapp/plushies.json').read_text('utf8')):
        labels[f'block.{ns}.{name}'] = fmt.format(labels[f'{ns}.doll.{name}'])
    path.write_text(json.dumps(labels, ensure_ascii=False, indent=2)+'\n', 'utf8')

