"""Read both backup formats. All history mutations share the save lock."""
from contextlib import contextmanager
from dataclasses import dataclass
import gzip
import json
from pathlib import Path
import re
from PySide6.QtCore import QLockFile

from project import ASSETS, NS, LANGS, branch, obj
from storage import Plan, Sandbox, PREFIX, check, digest, safe, snapshot, validate

HOME = ".local/bapp-studio/backups"
STAMP = re.compile(r"\d{8}-\d{6}-\d{6}-[a-f0-9]{6}")
COLOR = PREFIX[0]+"bapp/colors.json"
LABELS = {PREFIX[0]+ASSETS+f"/lang/{lang}.json" for lang in LANGS}
CAT = PREFIX[0]+"bapp/plushies.json"


def describe(plan):
    roles = dict.fromkeys(plan.roles)
    fields = {}
    for path,(old,new) in plan.delta.items():
        if path not in LABELS and path != COLOR:
            continue
        a,b = [json.loads(data.decode("utf-8-sig")) for data in (old,new)]
        for k in a.keys() | b.keys():
            if a.get(k)==b.get(k):
                continue
            key = k if path==COLOR else k.removeprefix(NS+".doll.").removeprefix("block."+NS+".")
            roles[key] = None
            if k in a and k in b and isinstance(a[k],str) and isinstance(b[k],str):
                fields.setdefault(key,[]).append([path,k,a[k],b[k]])
    if plan.source:
        kind = "restore"
    elif plan.removed:
        kind = "delete"
    elif len(roles)>1:
        kind = "batch"
    elif plan.added:
        kind = "add"
    elif set(plan.delta)=={COLOR}:
        kind = "color"
    else:
        kind = "edit"
    names = {}
    for lang in LANGS[:2]:
        path = PREFIX[0]+ASSETS+f"/lang/{lang}.json"
        data = plan.delta[path][1] if path in plan.delta and not plan.removed else plan.baseline[path]
        labels = json.loads(data.decode("utf-8-sig"))
        names[lang] = [labels.get(f"{NS}.doll.{key}",key) for key in roles]
    result = dict(version=2,kind=kind,source=plan.source,ids=list(roles),names=names,fields=fields)
    if (plan.root/'.git').exists():
        import access
        result['target'] = list(access.require(plan.root).who)
        from version import VERSION
        result['studio_version'] = VERSION
    return result


@dataclass
class Record:
    path: Path
    meta: dict
    manifest: dict
    size: int
    state: str
    error: str = ""

    def preview(self):
        check(not self.error,self.error)
        diff = safe(self.path,"changes.gz")
        if diff.exists():
            with gzip.open(diff,"rt",encoding="utf8") as stream:
                return stream.read(2_000_000)
        return "\n".join(f"{name}\n{a} → {b}" for name,(a,b) in self.manifest.items())


def read(root,path):
    folder = safe(root,HOME)
    check(path.parent==folder and STAMP.fullmatch(path.name) and path.resolve()==path, "Invalid backup")
    manifest = obj(path,"plan.json")
    check(manifest,"Empty manifest")
    meta = obj(path,"record.json") if safe(path,"record.json").exists() else {"kind":"legacy"}
    check(meta.get("kind") in ("legacy","restore","delete","batch","add","color","edit"),"Unknown format")
    check(all(isinstance(i,str) for i in meta.get("ids",[])),"Invalid IDs")
    check(isinstance(meta.get("names",{}),dict) and isinstance(meta.get("fields",{}),dict),"Invalid record")
    check(all(isinstance(names,list) and all(isinstance(n,str) for n in names)
              for names in meta.get("names",{}).values()),"Invalid names")
    expected = {"plan.json"}
    if meta["kind"]!="legacy":
        check(meta.get("version")==2,"Unknown version")
        expected.update(("record.json","changes.gz"))
    for key,(a,b) in manifest.items():
        check(key.startswith(PREFIX[0]) and Path(key).as_posix()==key and key.endswith((".json",".png")),key)
        safe(path,key)
        check(a!=b and all(x is None or re.fullmatch("[a-f0-9]{64}",x) for x in (a,b)),key)
        if a is not None:
            expected.add(key)
    state = "ready"
    for flag in ("locked","rolled-back","pending"):
        if safe(path,flag).is_file():
            expected.add(flag)
            state = flag
    size = 0
    for name in expected:
        size += safe(path,name).stat().st_size
    return Record(path,meta,manifest,size,state)


def records(root):
    folder = safe(root,HOME)
    if not folder.is_dir():
        return
    for path in sorted(folder.iterdir(),reverse=True):
        if not STAMP.fullmatch(path.name):
            continue
        try:
            yield read(root,path)
        except (OSError,ValueError,TypeError,KeyError,AttributeError) as exc:
            yield Record(path,{}, {},0,"invalid",str(exc))


@contextmanager
def exclusive(root):
    if (root/'.git').exists():
        import access
        access.require(root)
    lock = QLockFile(str(safe(root,HOME+"/saving.lock")))
    lock.setStaleLockTime(0)
    check(lock.tryLock(0),"保存中 / Save in progress")
    try:
        yield
    finally:
        lock.unlock()


def change_lock(root,record):
    with exclusive(root):
        current = read(root,record.path)
        check(current==record and current.state in ("ready","locked"),"记录已变化 / Record changed")
        marker = safe(record.path,"locked")
        if current.state=="locked":
            marker.unlink()
        else:
            marker.touch(exist_ok=False)


def cleanup(root,selected):
    """Delete only verified backup members, never arbitrary contents or linked directories."""
    with exclusive(root):
        jobs = []
        for record in selected:
            path = record.path
            current = read(root,path)
            check(current==record and current.state=="ready","备份受保护或已变化 / Protected or changed")
            expected = {"plan.json"}
            if current.meta["kind"]!="legacy":
                expected.update(("record.json","changes.gz"))
            for name,(before,_) in current.manifest.items():
                if before is not None:
                    check(digest(safe(path,name).read_bytes())==before,name)
                    expected.add(name)
            actual = set()
            for file in path.rglob("*"):
                rel = file.relative_to(path).as_posix()
                safe(path,rel)
                if file.is_dir():
                    check(any(name.startswith(rel+"/") for name in expected),"存在未知目录 / Unexpected folder")
                else:
                    actual.add(rel)
            check(actual==expected,"存在未知文件 / Unexpected files")
            jobs.append((path,expected))
        for path,names in jobs:
            dirs = set()
            for name in sorted(names,key=lambda v:v=="plan.json"):
                file = safe(path,name)
                file.unlink()
                dirs.update(p for p in file.parents if p.is_relative_to(path))
            for directory in sorted(dirs,key=lambda d:-len(d.parts)):
                directory.rmdir()


def partial(root,record,key):
    """Restore only unchanged-after-save color/name fields, never IDs or model files."""
    from author import update
    check(read(root,record.path)==record and record.state in ("ready","locked"),"Invalid backup")
    check(CAT not in record.manifest and key in record.meta["fields"],key)
    baseline = snapshot(root)
    with Sandbox(root,baseline) as stage:
        check(key in validate(stage).dolls,key)
        for path,field,before,saved in record.meta["fields"][key]:
            check((path==COLOR and field==key) or (path in LABELS and
                  field in (f"{NS}.doll.{key}",f"block.{NS}.{key}")),field)
            data = safe(record.path,path).read_bytes()
            check(digest(data)==record.manifest[path][0] and
                  json.loads(data.decode("utf-8-sig"))[field]==before,field)
            check(obj(stage,path).get(field)==saved,"字段冲突 / Field conflict: "+field)
            update(stage,path,{field:before})
        validate(stage)
        plan = Plan(root,baseline,snapshot(stage))
        plan.source = record.path.name
        return plan
