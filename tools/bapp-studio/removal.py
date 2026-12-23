"""Remove an unpublished design only after checking its registration and dependencies."""
import json
import re
import subprocess
from pathlib import Path

from author import BUFFS, MATERIALS, SCHOOLS, TAG, update
from project import ASSETS, NS, LANGS, obj, unique, branch
from storage import RESOURCE, Plan, Sandbox, check, safe, snapshot, validate, digest
from journal import records

CAT = "bapp/plushies.json"
COLORS = "bapp/colors.json"
PREFIX = RESOURCE.as_posix() + "/"


def protected_ids(root):
    """Never use the Mod version or a list of hard-coded IDs as evidence of publication."""
    def git(*args):
        proc = subprocess.run(["git", "--no-optional-locks", "--no-replace-objects", *args],
                              cwd=root, capture_output=True, timeout=15,
                              creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
        check(proc.returncode == 0, "Git 历史无法核验 / Cannot verify Git history")
        return proc.stdout.decode("utf8").strip()

    check(branch(root) == "feature/bapp-studio" and
          Path(git("rev-parse", "--show-toplevel")).resolve() == root and
          git("rev-parse","--is-shallow-repository") == "false",
          "需要完整的 Studio 工作树 / Full Studio checkout required")
    file = PREFIX + CAT
    commits = git("rev-list","--full-history","refs/heads/main","refs/heads/develop",
                  "--tags","--remotes","--",file).splitlines()
    ids = set()
    for commit in commits:
        if git("ls-tree",commit,"--",file):
            table = json.loads(git("show",commit+":"+file),object_pairs_hook=unique)
            check(isinstance(table,dict), "未知历史格式 / Unknown catalogue format")
            ids.update(table)
    check(ids,"缺少发行基线 / No release baseline")
    return ids


def references(root, files, keys):
    """Return literal references outside managed entries and all other asset references."""
    hits, textures = set(), set()
    literals = {v for key in keys for v in (key, f"{NS}:{key}", f"block.{NS}.{key}",
                f"{NS}.doll.{key}", f"{NS}:block/{key}", f"{NS}:item/{key}")}
    for name,data in files.items():
        if not name.startswith(PREFIX) or not name.endswith(".json"):
            continue
        rel = name[len(PREFIX):]
        if any(rel == f"{ASSETS}/voices/{key}.json" for key in keys):
            hits.add(rel)
        # Decode JSON strings, including escaped slashes and unicode, not substring matches.
        values = {json.loads(token) if "\\" in token else token[1:-1]
                  for token in set(re.findall(r'"(?:[^"\\]|\\.)*"',data.decode("utf-8-sig")))}
        textures.update(s for s in values if s.startswith(NS+":"))
        if rel not in (CAT, COLORS, MATERIALS, BUFFS, TAG) and literals & values:
            hits.add(rel)
        if any(f"{NS}:voice/{key}/" in value or value.startswith("voice/"+key+"/")
               for key in keys for value in values if "voice/" in value):
            hits.add(rel)
    pattern = re.compile(r"""["'](?:[a-z0-9_]+:)?(?:block/|item/)?(?:""" +
                         "|".join(map(re.escape,keys)) + r""")["']""")
    for base in ("common","neoforge","src","scripts"):
        folder = safe(root,base)
        for ext in ("*.java","*.py"):
            for file in folder.rglob(ext):
                rel = file.relative_to(root)
                source = safe(root,rel).read_text("utf8")
                textures.update(NS+":"+s for s in re.findall(r"block/plush/[a-z0-9_/-]+",source))
                if pattern.search(source):
                    hits.add(rel.as_posix())
    return sorted(hits), textures


def guard(root, keys, remaining, deleted):
    blocked = protected_ids(root).intersection(keys)
    check(not blocked, "受保护的注册 ID / Protected registry ID: "+", ".join(sorted(blocked)))
    hits, used = references(root,remaining,keys)
    check(not hits,"仍有引用 / References remain:\n"+"\n".join(hits))
    for path in deleted:
        if path.endswith(".png"):
            check(location(path) not in used and path+".mcmeta" not in remaining,
                  "共享或附带元数据的贴图 / Shared texture or metadata: "+path)


def location(path):
    prefix = PREFIX+ASSETS+"/textures/"
    check(path.startswith(prefix),path)
    return NS+":"+path[len(prefix):-4]


def drop(base, name, key):
    """Splice one top-level member, preserving unrelated text and unknown values."""
    table = obj(base,name)
    if key not in table:
        return
    del table[key]
    file = safe(base,name)
    text = file.read_bytes().decode("utf8")
    decoder = json.JSONDecoder()
    pos = text.index("{")+1
    previous = None
    while True:
        start = pos + len(text[pos:]) - len(text[pos:].lstrip())
        field, end = decoder.raw_decode(text,start)
        pos = text.index(":",end)+1
        pos += len(text[pos:])-len(text[pos:].lstrip())
        _,end = decoder.raw_decode(text,pos)
        comma = end + len(text[end:])-len(text[end:].lstrip())
        if field == key:
            if previous is not None:
                start = previous
            elif text[comma] == ",":
                end = comma+1
            result = text[:start]+text[end:]
            check(json.loads(result.lstrip("\ufeff"),object_pairs_hook=unique)==table,name)
            file.write_bytes(result.encode())
            return
        check(text[comma] == ",",name)
        previous, pos = comma, comma+1


def prepare(root, baseline, key):
    check(snapshot(root)==baseline,"外部修改，请重新加载 / External changes: reload")
    with Sandbox(root,baseline) as stage:
        p = validate(stage)
        d = p.dolls[key]
        check(not d.children,"请先处理关联变体 / Resolve variants first: "+", ".join(d.children))
        check(len(p.dolls)>1,"不能移除最后一款 / Cannot remove the last character")
        check(key not in protected_ids(root),"受保护的注册 ID / Protected registry ID: "+key)
        base = p.resources
        for name in (CAT, COLORS, MATERIALS):
            drop(base,name,key)
        if key in p.schools:
            drop(base,SCHOOLS,key)
        if d.parent:
            row = obj(base,BUFFS)[d.parent]
            row["variants"].remove(key)
            if not row["variants"]:
                del row["variants"]
            update(base,BUFFS,{d.parent:row})
        else:
            drop(base,BUFFS,key)
        update(base,TAG,{"values":[v for v in obj(base,TAG)["values"] if v != NS+":"+key]})
        for lang in LANGS:
            name = f"{ASSETS}/lang/{lang}.json"
            drop(base,name,f"{NS}.doll.{key}")
            drop(base,name,f"block.{NS}.{key}")
        for rel in d.files:
            if rel.endswith(".json"):
                safe(base,rel).unlink()
        hits,used = references(root,snapshot(stage),[key])
        check(not hits,"仍有依赖，无法删除 / Blocking references:\n"+"\n".join(hits))
        # A filename is not proof of ownership: imports can reuse identical files.
        owned = set()
        for rec in records(root):
            if rec.state not in ("ready","locked") or PREFIX+CAT not in rec.manifest:
                continue
            for path,(before,after) in rec.manifest.items():
                if before is None and path.endswith(".png") and path in baseline and digest(baseline[path])==after:
                    owned.add(path)
        kept = []
        for file in sorted(set(d.textures.values())):
            rel = file.relative_to(stage).as_posix()
            named = re.fullmatch(re.escape(PREFIX+ASSETS+"/textures/block/plush/"+key)+r"_s\d+\.png",rel)
            if not named or rel not in owned or location(rel) in used or Path(str(file)+".mcmeta").exists():
                kept.append(file.name)
            else:
                file.unlink()
        validate(stage)
        result = Plan(root,baseline,snapshot(stage))
        result.kept = kept
        return result
