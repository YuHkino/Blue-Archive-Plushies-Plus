"""Explicit opt-in integration check on a dedicated D-drive Git clone.

Uses Studio's real authorization, import, save, removal and recovery paths.
Never runs selected-project scripts. --keep-added leaves synthetic resources
for a separate Mod build. All inputs and evidence stay in the target clone.
"""
import argparse
import json
import os
from pathlib import Path
import sys

os.environ.setdefault('QT_QPA_PLATFORM', 'offscreen')
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from PySide6.QtGui import QImage, QColor
from PySide6.QtWidgets import QApplication
import access
import author
import removal
import storage
from main import ROOT, Window
from project import load


def run(root, keep):
    root = root.resolve()
    if not root.is_relative_to(ROOT/'.dev-cache') or not (root/'.git').is_dir():
        raise ValueError('Use a standalone clone under the Studio .dev-cache directory')
    p = storage.validate(root)
    assert p.schema == 1 and 'dev26-writable' in p.capabilities
    before = storage.snapshot(root)
    access.grant(root, ROOT, before)
    cache = root/'.dev-cache/studio-roundtrip'
    cache.mkdir(parents=True, exist_ok=True)
    image = QImage(16,16,QImage.Format.Format_RGBA8888)
    image.fill(QColor(24,160,150,180))
    assert image.save(str(cache/'sample.png'))
    model = dict(textures={'0':'sample','1':'sample'}, elements=[
        {'from':[0,0,0], 'to':[16,16,16], 'faces':{
            side:{'texture':'#1' if side == 'south' else '#0','uv':[0,0,16,16]}
            for side in ('north','south','east','west','up','down')}}])
    source = cache/'sample.json'
    source.write_text(json.dumps(model), encoding='utf8')
    effects = p.effects
    base = dict(new=True,id='studio_integration',source='sample',file=str(source),slots='#1',
                parent='',color='18a096',effect=effects[0],school='abydos',
                zh_cn='编辑器测试',en_us='Studio test',ja_jp='スタジオテスト',ko_kr='스튜디오 테스트')
    child = dict(base,id='studio_integration_variant',parent=base['id'],school='',
                 en_us='Studio variant')
    child.pop('school')
    plan = author.prepare(root,before,[base,child],effects)
    repeated = author.prepare(root,before,[base,child],effects)
    assert plan.delta == repeated.delta
    (cache/'add.diff').write_text(plan.diff(),encoding='utf8')
    backup = plan.commit()
    added = storage.snapshot(root)
    result = storage.validate(root)
    assert len(result.dolls) == len(p.dolls)+2
    assert result.schools[base['id']] == 'abydos'
    assert result.dolls[child['id']].parent == base['id']
    assert set(result.dolls[base['id']].layers) == {'cutout','translucent'}
    row = author.draft(result,result.dolls[base['id']])
    row.update(en_us='Updated studio', color='abcdef',school='millennium')
    edit = author.prepare(root,added,[row],effects).commit()
    assert storage.validate(root).schools[base['id']] == 'millennium'
    storage.restore(root,edit).commit()
    assert storage.snapshot(root) == added
    # Existing registry IDs remain protected even in an authorized test branch.
    try:
        removal.prepare(root,added,next(iter(p.dolls)))
    except ValueError:
        pass
    else:
        raise AssertionError('Published registry ID was deletable')
    child_backup = removal.prepare(root,added,child['id']).commit()
    without_child = storage.snapshot(root)
    base_backup = removal.prepare(root,without_child,base['id']).commit()
    assert storage.snapshot(root) == before
    storage.restore(root,base_backup).commit()
    storage.restore(root,child_backup).commit()
    assert storage.snapshot(root) == added
    assert all(storage.digest(added.get(name)) == storage.digest(data)
               for name,data in before.items() if name not in plan.delta)
    if not keep:
        storage.restore(root,backup).commit()
        assert storage.snapshot(root) == before
    w = Window(root)
    w.timer.stop()
    assert w.baseline is not None
    w.jump(base['id'] if keep else next(iter(p.dolls)))
    assert w.current is not None
    w.close()
    report = dict(mod_head=access.identity(root)[1], schema=p.schema,
                  mod_version=p.version, initial_count=len(p.dolls),
                  final_count=len(load(root).dolls), kept=keep,
                  backup=str(backup), changed_files=len(plan.delta),
                  unchanged_files=len(before)-len(set(before)&set(plan.delta)))
    (cache/'report.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf8')
    print(json.dumps(report,ensure_ascii=False,indent=2))


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--project',required=True,type=Path)
    parser.add_argument('--keep-added',action='store_true')
    parser.add_argument('--restore-added',action='store_true')
    args = parser.parse_args()
    app = QApplication([])
    if args.restore_added:
        root = args.project.resolve()
        if not root.is_relative_to(ROOT/'.dev-cache') or not (root/'.git').is_dir():
            raise ValueError('Use the isolated Studio test clone')
        report = json.loads((root/'.dev-cache/studio-roundtrip/report.json').read_text(encoding='utf8'))
        access.grant(root,ROOT,storage.snapshot(root))
        backup = Path(report['backup'])
        storage.restore(root,backup).commit()
        assert len(load(root).dolls) == report['initial_count']
        print('Restored integration addition')
    else:
        run(args.project,args.keep_added)
