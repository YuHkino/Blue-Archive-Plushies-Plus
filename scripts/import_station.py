"""Use the saved Java export and match its texture by name inside the Blockbench project."""
import base64, json
from pathlib import Path
root = Path(__file__).resolve().parents[1]
assets = root/'src/main/resources/assets/blue_archive_plushies_plus'
model = json.loads((root/'models/sewing_station.json').read_text('utf8'))
project = json.loads((root/'models/sewing_station.bbmodel').read_text('utf8'))
assert len(model['elements']) == len(project['elements'])
textures = {Path(t['name']).stem:t for t in project['textures']}
for key, original in model['textures'].items():
    name = Path(original).stem
    assert name.isidentifier()
    data = base64.b64decode(textures[name]['source'].split(',',1)[1],validate=True)
    assert data.startswith(b'\x89PNG')
    (assets/'textures/block'/(name+'.png')).write_bytes(data)
    model['textures'][key] = 'blue_archive_plushies_plus:block/'+name
block = {k:model[k] for k in ('textures','elements','display')}
block['render_type'] = 'minecraft:cutout'
(assets/'models/block/sewing_station.json').write_text(json.dumps(block,separators=(',',':'))+'\n','utf8')
# Keep the artist's saved geometry and item display intact. Shift every world-space pivot with its cube.
for cube in block['elements']:
    for key in ('from','to'):
        cube[key][1]-=8
    if 'rotation' in cube:
        cube['rotation']['origin'][1]-=8
(assets/'models/block/sewing_station_lowered.json').write_text(json.dumps(block,separators=(',',':'))+'\n','utf8')
variants={f'facing={face},lowered={str(low).lower()}':dict(
    model='blue_archive_plushies_plus:block/sewing_station'+('_lowered' if low else ''),y=i*90)
    for i,face in enumerate(('south','west','north','east')) for low in (False,True)}
(assets/'blockstates/sewing_station.json').write_text(json.dumps({'variants':variants},indent=2)+'\n','utf8')
print(len(block['elements']),block['textures'])
