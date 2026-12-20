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
print(len(block['elements']),block['textures'])
