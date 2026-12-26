"""Edit designs inside a content draft. Reuses the existing importer, geometry checks and material split."""
from contextlib import contextmanager
import json
from pathlib import Path
import tempfile

import content_profile as profile
from author import FORMATS, geometry, os_reserved, read_import, split_materials, vector
from content_json import decode
from content_rules import EFFECTS, ID, LOCALES, NS, RESERVED, SCHOOLS, STATES, parents, texture_path
from content_store import check
from model_geometry import texture
from project import Doll

LIMITS = {"rotation": 360, "translation": 80, "scale": 4}
KINDS = ("base", "variant", "student")


def compact(value):
    return (json.dumps(value, ensure_ascii=False, separators=(",", ":"), allow_nan=False) + "\n").encode()


def table(draft, name):
    return draft.json(f"catalog/{name}.json")


def relation(buffs, key):
    """base owns a student, variant shares its base's buff, student is an independent design of another student."""
    if key in buffs:
        return ("student", buffs[key]["student"]) if "student" in buffs[key] else ("base", "")
    return "variant", parents(buffs).get(key, "")


def seed(draft, key):
    """Current values of one design in the form the editor dialogs use."""
    buffs = table(draft, "buffs")
    kind, parent = relation(buffs, key)
    labels = {lang: draft.json(f"locales/{lang}.json") for lang in LOCALES}
    return dict(id=key, source=table(draft, "plushies")[key], color=table(draft, "colors")[key], kind=kind,
                parent=parent, effect=buffs[parent if kind == "variant" else key]["effect"],
                school=table(draft, "schools").get(parent or key, "other"),
                state=table(draft, "lifecycle")["roles"][key]["state"],
                slots=" ".join(table(draft, "materials").get(key, {}).get("translucent", [])),
                full={lang: labels[lang][f"block.{NS}.{key}"] for lang in LOCALES},
                display=draft.json(f"designs/{key}/item.json").get("display", {}),
                **{lang: labels[lang][f"{NS}.doll.{key}"] for lang in LOCALES})


def references(draft):
    """Texture file -> designs that use it."""
    users = {}
    for key in table(draft, "plushies"):
        for part in ("model", "translucent"):
            data = draft.files.get(f"designs/{key}/{part}.json")
            for ref in decode(data)["textures"].values() if data else ():
                users.setdefault(texture_path(ref), set()).add(key)
    return users


def drop_unused(draft, before):
    """Remove textures orphaned by this edit. Files that were unreferenced already are not ours to delete."""
    for name in before.keys() - references(draft).keys():
        draft.files.pop(name, None)


def write_model(draft, key, model, slots):
    """Split materials and store the layers. Unknown top-level model fields stay on the cutout body."""
    geometry(model)
    parts = split_materials(model, {"translucent": slots} if slots else {})
    layer = f"designs/{key}/translucent.json"
    draft.files[f"designs/{key}/model.json"] = compact(
        dict(model, elements=parts["cutout"], render_type="minecraft:cutout"))
    if slots:
        draft.files[layer] = compact(dict(textures=model["textures"], elements=parts["translucent"],
                                          render_type="minecraft:translucent"))
        draft.edit("catalog/materials.json", lambda d: d.setdefault(key, {}).update(translucent=slots))
    elif key in table(draft, "materials"):
        draft.edit("catalog/materials.json", lambda d: d.pop(key))
        draft.files.pop(layer, None)


def whole_model(draft, key):
    model = draft.json(f"designs/{key}/model.json")
    data = draft.files.get(f"designs/{key}/translucent.json")
    if data:
        layer = decode(data)
        check(not set(layer) - {"elements", "textures", "render_type"}, "未知材质层字段 / Unknown layer metadata")
        model["elements"].extend(layer["elements"])
    return model


def import_model(draft, key, file, source, slots, fresh):
    model, images = read_import(Path(file).resolve(), source)
    for data in images.values():
        check(data.startswith(b"\x89PNG\r\n\x1a\n"), "需要 PNG 贴图 / PNG textures required")
    before = references(draft)
    display = model.pop("display", None)
    refs = {}
    for number, (slot, data) in enumerate(images.items()):
        name = f"{key}_s{number}"
        serial = 1
        # Never overwrite a texture another design also shows, nor an unreferenced file of unknown origin.
        while (f"textures/{name}.png" in draft.files and draft.files[f"textures/{name}.png"] != data
               and before.get(f"textures/{name}.png") != {key}):
            serial += 1
            name = f"{key}_s{number}_{serial}"
        draft.files[f"textures/{name}.png"] = data
        refs[slot] = f"{NS}:block/plush/{name}"
    refs.setdefault("particle", next(iter(refs.values())))
    write_model(draft, key, dict(textures=refs, elements=model["elements"]), slots)
    item = f"designs/{key}/item.json"
    if fresh:
        display = display or {}
        display.setdefault("head", {})
        display.setdefault("fixed", {"rotation": [0, 180, 0], "translation": [0, 1.5, 0]})
        draft.files[item] = compact(dict(parent="minecraft:builtin/entity", gui_light="front", display=display,
                                         textures={"particle": refs["particle"]}))
    else:
        # A replacement keeps the tuned item display. Only the particle reference follows the new textures.
        draft.edit(item, lambda d: d.setdefault("textures", {}).update(particle=refs["particle"]))
    drop_unused(draft, before)


def set_family(draft, key, row, old):
    kind, parent = row["kind"], row.get("parent", "")
    check(kind in KINDS and bool(parent) == (kind != "base"), "归属无效 / Invalid relation")
    buffs = table(draft, "buffs")
    if old:
        check((kind == "base") == (old["kind"] == "base"),
              "既有学生不能改为变体，变体也不能改为学生 / A student and a variant cannot swap roles")
    if kind != "base":
        check(parent != key and relation(buffs, parent)[0] == "base" and parent in buffs,
              "请选择基础学生 / Select a base student")
    if kind != "variant":
        check(row["effect"] in EFFECTS or old and row["effect"] == old["effect"], "推荐增益无效 / Invalid buff")

    def change(data):
        if old and (old["kind"], old["parent"]) != (kind, parent):
            if old["kind"] == "variant":
                siblings = data[old["parent"]]["variants"]
                siblings.remove(key)
                if not siblings:
                    del data[old["parent"]]["variants"]
        if kind == "variant":
            data.pop(key, None)
            if key not in data[parent].setdefault("variants", []):
                data[parent]["variants"].append(key)
            return
        entry = data.setdefault(key, {"effect": row["effect"], "amplifier": 0})
        entry["effect"] = row["effect"]
        if kind == "student":
            entry["student"] = parent
    if kind == "student":
        check(not old or not buffs.get(key, {}).get("variants"), "该款仍有变体 / This design still has variants")
    draft.edit("catalog/buffs.json", change)
    if old and old["kind"] != kind and key not in table(draft, "variant_unlocks")["rules"]:
        # The protocol default differs between the two relations. Keep what players had.
        rule = dict(trigger="dance" if old["kind"] == "variant" else "paper")
        draft.edit("catalog/variant_unlocks.json", lambda d: d["rules"].update({key: rule}))


def set_names(draft, key, row, old):
    for lang, pattern in FORMATS.items():
        name = row[lang].strip()
        full = row.get("full_names", {}).get(lang, "").strip()
        check(name and not any(c in name + full for c in "\r\n%"), f"{lang}: 名称无效 / Invalid name")
        if not full:
            # Follow the short name only while the full name still follows the standard pattern.
            follows = not old or old["full"][lang] == pattern.format(old[lang])
            full = pattern.format(name) if follows else old["full"][lang]
        draft.edit(f"locales/{lang}.json", lambda d: d.update({f"{NS}.doll.{key}": name, f"block.{NS}.{key}": full}))


def set_state(draft, key, state):
    roles = table(draft, "lifecycle")["roles"]
    now = roles[key]["state"]
    if state == now:
        return
    check(state in STATES[:3] and now != "legacy", "封存请使用移除操作 / Use removal to archive a design")
    check(now != "retired", "退役不可撤销 / Retirement is final")
    buffs = table(draft, "buffs")
    if state != "active":
        users = [k for k, base in parents(buffs).items() if base == key and roles[k]["state"] == "active"]
        check(not users, "先处理仍开放的变体 / Close these variants first: " + ", ".join(users))
    draft.edit("catalog/lifecycle.json", lambda d: d["roles"][key].update(state=state))


def apply(draft, row):
    """Create or edit one design. The draft is only valid as a whole after Workspace.plan()."""
    key = row["id"]
    exists = key in table(draft, "plushies")
    check(bool(row.get("new")) != exists, f"ID 重复或不存在 / Duplicate or missing id: {key}")
    old = seed(draft, key) if exists else None
    color = row["color"].removeprefix("#")
    if not exists:
        check(ID.fullmatch(key) and key not in RESERVED and not os_reserved(key), f"ID 无效或被保留 / Invalid or reserved id: {key}")
        check(key not in table(draft, "lifecycle")["roles"], f"历史 ID 不能重用 / Historic ids cannot be reused: {key}")
        draft.edit("catalog/plushies.json", lambda d: d.update({key: row["source"]}))
        draft.edit("catalog/lifecycle.json", lambda d: d["roles"].update({key: dict(state="active", revision=1)}))
    draft.edit("catalog/colors.json", lambda d: d.update({key: color}))
    set_family(draft, key, row, old)
    if row["kind"] == "base" and "school" in row:
        check(row["school"] in SCHOOLS or old and row["school"] == old["school"], "学院无效 / Invalid school")
        if table(draft, "schools").get(key, "other") != row["school"] or not exists:
            draft.edit("catalog/schools.json", lambda d: d.update({key: row["school"]}))
    set_names(draft, key, row, old)
    slots = row.get("slots", "").replace(",", " ").split()
    if row.get("file"):
        import_model(draft, key, row["file"], row["source"], slots, fresh=not exists)
        if exists and row["source"] != old["source"]:
            draft.edit("catalog/plushies.json", lambda d: d.update({key: row["source"]}))
    elif not exists:
        donor = row.get("copy")
        check(donor in table(draft, "plushies"), "请选择模型 / Select a model")
        copied = table(draft, "materials").get(donor, {}).get("translucent", [])
        for part in ("item", "model"):
            draft.files[f"designs/{key}/{part}.json"] = draft.files[f"designs/{donor}/{part}.json"]
        if slots == copied:
            if copied:  # Same materials: keep both layers byte for byte.
                draft.files[f"designs/{key}/translucent.json"] = draft.files[f"designs/{donor}/translucent.json"]
                draft.edit("catalog/materials.json", lambda d: d.update({key: dict(translucent=copied)}))
        else:
            write_model(draft, key, whole_model(draft, donor), slots)
    elif slots != old["slots"].split():
        write_model(draft, key, whole_model(draft, key), slots)
    if not exists:
        draft.files[f"designs/{key}/state.json"] = compact({"variants": {"": {"model": f"{NS}:block/{key}"}}})
    if row.get("transforms"):
        def transform(item):
            for context, values in row["transforms"].items():
                check(context in item["display"], context)
                for field, value in values.items():
                    vector(value, 3)
                    check(all(abs(n) <= LIMITS[field] for n in value), f"{field}: ±{LIMITS[field]}")
                    item["display"][context][field] = value
        draft.edit(f"designs/{key}/item.json", transform)
    if row.get("state"):
        set_state(draft, key, row["state"])


def remove(draft, key, published):
    """Delete an unpublished design, or archive a published id so that existing saves keep it."""
    buffs = table(draft, "buffs")
    users = [k for k, base in parents(buffs).items() if base == key]
    check(not users, "先移除或改绑它的变体 / Remove or reassign its variants first: " + ", ".join(users))
    for name in table(draft, "motions")["files"]:
        check(key not in draft.json(f"motions/{name}.json")["action"]["targets"],
              f"动作仍在引用 / Still used by motion: {name}")
    speakers = [k for k, who in table(draft, "speakers").items() if who == key and k != key]
    check(not speakers, "说话人映射仍在引用 / Still used as speaker by: " + ", ".join(speakers))
    before = references(draft)
    wording = profile.referenced(draft.files, key)
    parent = parents(buffs).get(key)

    def leave(data):
        if data.pop(key, None) is None:
            data[parent]["variants"].remove(key)
            if not data[parent]["variants"]:
                del data[parent]["variants"]
    draft.edit("catalog/buffs.json", leave)
    for name in ("plushies", "colors", "materials", "schools", "speakers"):
        if key in table(draft, name):
            draft.edit(f"catalog/{name}.json", lambda d: d.pop(key))
    for name, part in (("variant_unlocks", "rules"), ("sewing", "overrides")):
        if key in table(draft, name)[part]:
            draft.edit(f"catalog/{name}.json", lambda d: d[part].pop(key))
    draft.edit("catalog/lifecycle.json", lambda d: d["roles"][key].update(state="legacy") if published
               else d["roles"].pop(key))
    for lang in LOCALES:
        draft.edit(f"locales/{lang}.json", lambda d: [d.pop(f"{NS}.doll.{key}"), d.pop(f"block.{NS}.{key}")])
    for name in [n for n in draft.files if n.startswith(f"designs/{key}/") or n == f"profiles/{key}.json"]:
        draft.drop(name)
    profile.drop_texts(draft, wording, key)
    drop_unused(draft, before)


def bump(draft, keys, history):
    """Raise the revision of visually changed designs, only after the user agreed."""
    draft.edit("catalog/lifecycle.json", lambda d: [
        d["roles"][k].update(revision=max(d["roles"][k]["revision"], history[k]["revision"] + 1)) for k in keys])


def part_motions(draft, keys):
    """Part motions bound to these models. Their fingerprints must be reviewed, never rewritten here."""
    result = []
    for name in table(draft, "motions")["files"]:
        action = draft.json(f"motions/{name}.json")["action"]
        if action["clip"]["parts"] and set(keys) & set(action["targets"]):
            result.append(name)
    return result


@contextmanager
def preview(draft, key, folder):
    """A Doll for the renderer. Only this design's textures are written, not the whole snapshot."""
    folder.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=folder) as tmp:
        data = seed(draft, key)
        doll = Doll(key, data["source"], {lang: data[lang] for lang in LOCALES}, data["color"], data["effect"], data["parent"])
        try:
            for part, layer in (("model", "cutout"), ("translucent", "translucent")):
                raw = draft.files.get(f"designs/{key}/{part}.json")
                if raw:
                    model = decode(raw)
                    doll.layers[layer] = model["elements"]
                    for slot, ref in model["textures"].items():
                        path = Path(tmp) / texture_path(ref).split("/")[1]
                        path.write_bytes(draft.files[texture_path(ref)])
                        doll.textures[slot] = path
            for path in set(doll.textures.values()):
                texture(path)
            yield doll
        finally:
            texture.cache_clear()
