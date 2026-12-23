"""Author only in a temporary resource tree. Import code is from the Studio installation."""
from pathlib import Path
import json
import math
import re
import sys
import zipfile

from project import NS, ASSETS, LANGS, SCHOOL_IDS, obj, unique
from storage import check, safe, Sandbox, Plan, snapshot, validate, RESOURCE
from model_geometry import texture, CORNERS

if not getattr(sys, "frozen", False):
    sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "scripts"))
from plush_model_repairs import repair_model, split_materials

FORMATS = dict(zip(LANGS, ("{}棉花娃娃", "{} Plush", "{}のぬいぐるみ", "{} 인형")))
RESERVED = {"sewing_station", "blank_pattern", "gift_box", "pose_pin", "plush_handbook"}
TAG = f"data/{NS}/tags/item/plushies.json"
BUFFS = "bapp/buffs.json"
MATERIALS = "bapp/materials.json"
SCHOOLS = "bapp/schools.json"


def encode(value):
    return json.dumps(value, ensure_ascii=False, allow_nan=False)


def update(base, name, changes):
    """Splice only changed top-level values, leaving adjacent metadata and line endings intact."""
    file = safe(base, name)
    raw = file.read_bytes().decode("utf8")
    current = obj(base, name)
    add = []
    for key, value in changes.items():
        if key in current:
            if current[key] == value:
                continue
            match = re.search(r'(?m)^[ \t]*' + re.escape(encode(key)) + r'\s*:\s*', raw)
            if not match:
                match = re.search(re.escape(encode(key)) + r'\s*:\s*', raw)
            check(match, name)
            _, stop = json.JSONDecoder().raw_decode(raw, match.end())
            replacement = encode(value)
            original = raw[match.end():stop]
            if name==TAG and key=="values" and "\n" in original and value:
                # Preserve multiline item tags when adding or removing a single design.
                lead = re.match(r"\[\s*",original).group()
                tail = re.search(r"\s*\]$",original).group()
                replacement = lead + (","+lead[1:]).join(map(encode,value)) + tail
            raw = raw[:match.end()] + replacement + raw[stop:]
        else:
            add.append(encode(key) + ": " + encode(value))
        current[key] = value
    if add:
        end = raw.rindex("}")
        prefix = raw[:end].rstrip()
        nl = "\r\n" if "\r\n" in raw else "\n"
        raw = prefix + ("" if prefix.endswith("{") else ",") + nl + "  " + ("," + nl + "  ").join(add) + nl + raw[end:]
    check(json.loads(raw.lstrip("\ufeff"), object_pairs_hook=unique) == current, name)
    file.write_bytes(raw.encode())


def put(base, name, data, replace=False):
    path = safe(base, ASSETS + "/" + name)
    if not isinstance(data, bytes):
        data = (encode(data) + "\n").encode()
    if path.exists() and not replace:
        check(name.endswith(".png") and path.read_bytes() == data, f"资源已存在 / Collision: {name}")
        return
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(data)


def inspect_import(file, source):
    """Read the import and report texture failures per slot for the draft UI."""
    def load(path):
        check(path.stat().st_size <= 8_000_000 and path.is_file(), str(path))
        return path.read_bytes()

    archive = file.suffix.lower() == ".zip"
    def read(name):
        if archive:
            with zipfile.ZipFile(file) as z:
                info = z.getinfo(name)
                check(info.file_size <= 8_000_000 and z.namelist().count(name) == 1, name)
                return z.read(info)
        rel = name.removeprefix("assets/minecraft/textures/")
        for option in (rel, Path(rel).name):
            path = safe(file.parent, option)
            if path.is_file():
                return load(path)
        raise ValueError(f"缺失 PNG / Missing PNG: {rel}")

    model_path = source[8:] if source.startswith("classic/") else "totem_of_undying/" + source
    data = read(f"assets/minecraft/models/item/{model_path}.json") if archive else load(file)
    model = json.loads(data.decode("utf-8-sig"), object_pairs_hook=unique)
    slots = model["textures"]
    check(0 < len(slots) <= 64, "纹理槽 / Texture slots: 1–64")
    images, issues = {}, {}
    for slot, loc in slots.items():
        try:
            seen = set()
            while loc.startswith("#"):
                check(loc not in seen, "循环引用 / Texture cycle")
                seen.add(loc)
                loc = slots[loc[1:]]
            loc = loc.split(":")[-1].removesuffix(".png")
            check(re.fullmatch(r"[\w./-]+", loc) and not loc.startswith("/") and ".." not in loc, loc)
            images[slot] = read("assets/minecraft/textures/" + loc + ".png")
        except (OSError, ValueError, KeyError, AttributeError) as exc:
            issues[slot] = str(exc)
    return model, images, issues


def read_import(file, source):
    model, images, issues = inspect_import(file, source)
    check(not issues, "\n".join(f"#{slot} {error}" for slot, error in issues.items()))
    return model, images


def vector(v, size):
    check(len(v) == size and all(type(x) in (float, int) and math.isfinite(x) for x in v),
          "无效向量 / Invalid vector")


def geometry(model):
    for e in model["elements"]:
        vector(e["from"], 3)
        vector(e["to"], 3)
        if "rotation" in e:
            r = e["rotation"]
            vector(r["origin"], 3)
            check(r["axis"] in ("x","y","z") and r["angle"] in (0, -45, 45, -22.5, 22.5), "rotation")
        check(e["faces"], "Empty faces")
        for side, face in e["faces"].items():
            check(side in CORNERS and face.get("rotation", 0) in (0,90,180,270), side)
            if "uv" in face:
                vector(face["uv"], 4)
    for transform in model.get("display", {}).values():
        for k in ("rotation", "translation", "scale"):
            if k in transform:
                vector(transform[k], 3)


def generate(base, key, row, original, slots):
    fresh = not original
    copy_id = row.get("copy")
    if row.get("file"):
        check(fresh, "Only new IDs can import a model")
        model, images = read_import(Path(row["file"]).resolve(), row["source"])
        textures = {}
        for number, (slot, data) in enumerate(images.items()):
            path = f"block/plush/{key}_s{number}"
            put(base, f"textures/{path}.png", data)
            textures[slot] = f"{NS}:{path}"
        textures.setdefault("particle", next(iter(textures.values())))
        model["textures"] = textures
        display = model.setdefault("display", {})
        display.setdefault("head", {})
        display.setdefault("fixed", {"rotation":[0,180,0], "translation":[0,1.5,0]})
        repair_model(key, model)
        item = dict(parent="minecraft:builtin/entity", gui_light="front", display=display,
                    textures={"particle": textures["particle"]})
    else:
        donor = original or copy_id
        check(donor, "请选择模型 / Select a model")
        item = obj(base, f"{ASSETS}/models/item/{donor}.json")
        model = obj(base, f"{ASSETS}/models/block/{donor}.json")
        if donor in obj(base, MATERIALS):
            layer = obj(base, f"{ASSETS}/models/block/layers/{donor}/translucent.json")
            check(not set(layer) - {"elements","textures","render_type"}, "Unknown layer metadata")
            model["elements"].extend(layer["elements"])
    geometry(model)
    rules = {"translucent": slots} if slots else {}
    parts = split_materials(model, rules)
    layer_name = f"models/block/layers/{key}/translucent.json"
    if fresh:
        put(base, f"models/item/{key}.json", item)
        put(base, f"blockstates/{key}.json", {"variants":{"":{"model":f"{NS}:block/{key}"}}})
    prior = obj(base, MATERIALS)
    for kind, elements in parts.items():
        path = f"models/block/{key}.json" if kind == "cutout" else layer_name
        put(base, path, dict(model, elements=elements, render_type="minecraft:"+kind)
            if kind == "cutout" and not row.get("file") else
            dict(textures=model["textures"], elements=elements, render_type="minecraft:"+kind),
            replace=not fresh and (kind == "cutout" or key in prior))
    if rules:
        update(base, MATERIALS, {key:rules})
    elif key in prior:
        del prior[key]
        safe(base, MATERIALS).write_text(json.dumps(prior, ensure_ascii=False, indent=2)+"\n","utf8")
        safe(base, ASSETS+"/"+layer_name).unlink()


def draft(p, d):
    slots = obj(p.resources, MATERIALS).get(d.id, {}).get("translucent", [])
    return dict(id=d.id, source=d.source, color=d.color, parent=d.parent, effect=d.effect,
                slots=" ".join(slots), **d.names)


def apply_row(p, row, effects):
    base = p.resources
    key = row["id"]
    old = p.dolls.get(key)
    check(bool(old) != bool(row.get("new")), f"ID 重复或不存在 / Duplicate or missing ID: {key}")
    check(re.fullmatch("[a-z0-9_-]+", key) and key not in RESERVED and not os_reserved(key), key)
    color = row["color"].removeprefix("#")
    check(re.fullmatch("[a-fA-F0-9]{6}", color), "主题色 / Color: RRGGBB")
    parent = row.get("parent", "")
    buffs = obj(base, BUFFS)
    if parent:
        check(parent in buffs and parent != key, "基础款无效 / Invalid base")
        if old:
            check(old.parent, "禁止将既有基础款降为变体 / Existing base ID is stable")
        if not old or old.parent != parent:
            if old:
                buffs[old.parent]["variants"].remove(key)
            buffs[parent].setdefault("variants", []).append(key)
    else:
        check(not old or not old.parent, "变体必须有基础款 / Select a base")
        check(row["effect"] in effects, "非法强化 / Invalid buff")
        buffs.setdefault(key, {"amplifier":0})["effect"] = row["effect"]
    check(len({v["effect"] for v in buffs.values()}) <= 14, "Buff limit: 14")
    update(base, BUFFS, buffs)
    if "school" in row:
        check("dev26-writable" in p.capabilities and not p.read_only_reason,
              "当前项目不支持学院配置 / School editing is unavailable for this project")
        check(not parent, "变体继承基础款学院 / Variants inherit their base school")
        check(row["school"] in SCHOOL_IDS, "不支持的学院 / Unsupported school")
        update(base, SCHOOLS, {key:row["school"]})
    if not old:
        source = row["source"]
        check(re.fullmatch(r"[a-z0-9_-]+(?:/[a-z0-9_-]+)*", source), "模型来源 / Source path")
        check(key not in obj(base, "bapp/colors.json"), key)
        if row.get("copy"):
            check(row["copy"] in p.dolls, "Copy ID")
        update(base, "bapp/plushies.json", {key:source})
        update(base, TAG, {"values":obj(base,TAG)["values"] + [NS+":"+key]})
    update(base, "bapp/colors.json", {key:color})
    for lang, fmt in FORMATS.items():
        name = row[lang].strip()
        check(name and not any(x in name for x in "\r\n%"), f"{lang}: 名称无效 / Invalid name")
        file = f"{ASSETS}/lang/{lang}.json"
        short = f"{NS}.doll.{key}"
        full = f"block.{NS}.{key}"
        table = obj(base, file)
        check(old or not ({short, full} & table.keys()), full)
        values = {short:name}
        if lang in row.get("full_names", {}):
            override = row["full_names"][lang].strip()
            check(override and not any(c in override for c in "\r\n%"), lang)
            values[full] = override
        elif not old or table[full] == fmt.format(old.names[lang]):
            values[full] = fmt.format(name)
        update(base, file, values)
    slots = row["slots"].replace(",", " ").split()
    if not old or slots != obj(base, MATERIALS).get(key, {}).get("translucent", []):
        generate(base, key, row, old and key, slots)
    if row.get("transforms"):
        path = f"{ASSETS}/models/item/{key}.json"
        display = obj(base,path)["display"]
        for context, values in row["transforms"].items():
            check(context in display,context)
            for field, vec in values.items():
                vector(vec,3)
                limit = {"rotation":360,"translation":80,"scale":4}[field]
                check(all(abs(n)<=limit for n in vec), f"{field}: ±{limit}")
                display[context][field] = vec
        update(base,path,{"display":display})


def os_reserved(key):
    return bool(re.fullmatch(r"(con|prn|aux|nul|com\d|lpt\d)", key))


def prepare(root, baseline, rows, effects, preview=None):
    check(snapshot(root) == baseline, "资源已变化，请刷新 / Reload changed files")
    with Sandbox(root, baseline) as stage:
        p = validate(stage)
        seen = set()
        for row in rows:
            key = row["id"]
            check(key not in seen, key)
            seen.add(key)
            apply_row(p, row, effects)
        result = validate(stage)
        try:
            for key in seen:
                d = result.dolls[key]
                for path in set(d.textures.values()):
                    texture(path)
                if preview:
                    preview(d)
        finally:
            texture.cache_clear()
        plan = Plan(root, baseline, snapshot(stage))
        plan.roles = [row["id"] for row in rows]
        return plan
