"""BAPP Content 1.0 semantics. Pure data checks, independent of Minecraft, loaders, Java and Gradle."""
from dataclasses import dataclass
import hashlib
import json
import re
import struct
import zlib
from types import SimpleNamespace

from content_json import decode
from unlock_catalog import CAT, SUPPORTED, event_error
import motion

PROTOCOL, MAJOR = "bapp-content", 1
MODULES = dict(catalog=1, elements=1, profiles=1, motions=1, variant_unlocks=1, sewing=1)
NS = "blue_archive_plushies_plus"
LOCALES = ("zh_cn", "en_us", "ja_jp", "ko_kr")
TABLES = ("plushies", "buffs", "lifecycle", "colors", "materials", "schools", "speakers",
          "variant_unlocks", "motions", "sewing")
FILE = NS + ".album.file."
KEY = re.compile(r"[a-z0-9_.-]{1,160}")
ID = re.compile(r"[a-z0-9_-]{1,128}")
STATES = ("active", "hidden", "retired", "legacy")
TRIGGERS = {k: next(iter(v["fields"]), None) for k, v in CAT["events"].items() if v["module"] == 1}
PRESS = tuple(CAT["events"]["press"]["fields"]["conditions"]["values"])
PROFILE_ROWS = dict(fields=16, sections=12)
# Owned by the Mod core and absent from the snapshot. Unknown values only warn (see CONTENT_INTERFACE_REQUESTS).
SCHOOLS = ("abydos", "gehenna", "millennium", "arius", "other")
EFFECTS = tuple("minecraft:" + e for e in (
    "resistance speed strength invisibility haste fire_resistance luck night_vision absorption "
    "regeneration jump_boost health_boost water_breathing slow_falling").split())
RESERVED = {"sewing_station", "blank_pattern", "gift_box", "pose_pin", "plush_handbook", "bond_test_plus",
            "bond_test_minus", "action_controller", "legacy_parcel"}
FAILURES = (KeyError, TypeError, ValueError, AttributeError, IndexError)


@dataclass(frozen=True)
class Issue:
    path: str
    text: str
    level: str = "error"

    def __str__(self):
        return f"{self.path} · {self.text}"


def require(ok, text):
    if not ok:
        raise ValueError(text)


def integer(value, low, high):
    return type(value) is int and low <= value <= high


def compatibility(files):
    """Reasons that make a snapshot read only. An empty list means Studio understands all semantics."""
    reasons = []
    try:
        data = decode(files["content.json"])
        if data.get("protocol") != PROTOCOL:
            return ["不是 BAPP 内容协议 / Not a BAPP content protocol"]
        major, minor = data.get("major"), data.get("minor")
        if type(major) is not int or major != MAJOR:
            reasons.append(f"协议主版本未支持 / Unsupported major version: {major}")
        if type(minor) is not int or minor < 0:
            reasons.append(f"协议次版本无效 / Invalid minor version: {minor}")
        needs = data["requires"]
        for name in sorted(MODULES.keys() | needs.keys()):
            value = needs.get(name)
            if value is None:
                reasons.append(f"缺少必需模块 / Missing module: {name}")
            elif name not in MODULES:
                reasons.append(f"未知模块 / Unknown module: {name}")
            elif name == "variant_unlocks" and type(value) is int and value in SUPPORTED:
                version = decode(files["catalog/variant_unlocks.json"]).get("version")
                if type(version) is not int or version != value:
                    reasons.append("解锁声明与文件版本不符 / Unlock module version mismatch")
            elif type(value) is not int or value != MODULES[name]:
                reasons.append(f"模块版本未支持 / Unsupported module version: {name} {value}")
    except FAILURES as exc:
        reasons.append(f"content.json 无效 / Invalid content.json: {exc}")
    return reasons


def parents(buffs):
    """Student of each variant. Never inferred from names, speakers or file prefixes."""
    result = {child: key for key, row in buffs.items() for child in row.get("variants", [])}
    result.update({key: row["student"] for key, row in buffs.items() if "student" in row})
    return result


def name_keys(ids, motions):
    keys = {f"{NS}.motion.action.{name}" for name in motions}
    for key in ids:
        keys.update((f"{NS}.doll.{key}", f"block.{NS}.{key}"))
    return keys


def merge_profile(name, doc, inherited, used):
    """Ordered inheritance: a missing file inherits, replace is the default, extend merges by id."""
    mode = doc.get("mode", "replace")
    require(type(doc.get("version")) is int and doc["version"] == 1 and mode in ("replace", "extend"),
            "版本或模式未支持 / Unsupported version or mode")
    result = {}
    for section, limit in PROFILE_ROWS.items():
        rows = doc.get(section, [])
        require(isinstance(rows, list) and len(rows) <= limit, f"{section}: 最多 {limit} 行 / limit {limit}")
        merged = dict(inherited.get(section, {})) if mode == "extend" else {}
        seen = set()
        for row in rows:
            ident = row.get("id")
            require(isinstance(ident, str) and KEY.fullmatch(ident) and ident not in seen and ident != "cv",
                    f"{section}: ID 无效或重复 / invalid or duplicate id: {ident}")
            seen.add(ident)
            require(type(row.get("remove", False)) is bool, f"{section}.{ident}: remove")
            if row.get("remove"):
                require(ident in merged, f"{section}.{ident}: 没有可移除的继承行 / nothing inherited to remove")
                del merged[ident]
                continue
            for part in ("label", "value"):
                value = row.get(part)
                require(isinstance(value, str) and KEY.fullmatch(value) and value.startswith(FILE),
                        f"{section}.{ident}.{part}: 语言键无效 / invalid language key")
                used.add(value)
            merged[ident] = row
        require(len(merged) <= limit, f"{section}: 继承后超过 {limit} 行 / over {limit} rows after inheritance")
        result[section] = merged
    return result


def unlock_error(rule, version=max(SUPPORTED)):
    trigger = rule.get("trigger") if isinstance(rule, dict) else None
    if type(version) is not int or version not in SUPPORTED:
        return "不支持的解锁版本 / Unsupported unlock version"
    if trigger == "event":
        return event_error(rule, version)
    if trigger == "press":
        choices = rule.get("conditions")
        if (version < 2 or rule.get("match") not in ("all", "any") or not isinstance(choices, list)
                or not choices or not all(x in PRESS for x in choices) or len(set(choices)) != len(choices)):
            return "需要 v2、匹配方式和不重复的按压条件 / Choose v2, match mode and unique conditions"
        hand = "offhand" in choices
        if set(rule) != ({"trigger", "match", "conditions"} | ({"item"} if hand else set())):
            return "副手条件与物品不匹配 / Offhand condition and item mismatch"
        return unlock_error(dict(trigger="offhand", item=rule["item"])) if hand else ""
    if not isinstance(trigger, str) or trigger not in TRIGGERS:
        return "未知触发器 / Unknown trigger"
    field = TRIGGERS[trigger]
    if set(rule) != ({"trigger", field} if field else {"trigger"}):
        return "参数缺失或多余 / Missing or extra parameter"
    if field == "item" and not (isinstance(rule[field], str) and rule[field] != "minecraft:air"
                                and re.fullmatch(r"minecraft:[a-z0-9_.-]+", rule[field])):
        return "需要非空气的原版物品 ID / Vanilla item id required"
    if field in ("count", "radius") and not integer(rule[field], 1, 32):
        return f"{field}: 1–32"
    return ""


def cost_error(cost, roles):
    if not isinstance(cost, list) or len(cost) != 2:
        return "必须恰好两项材料 / Exactly two ingredients required"
    for need in cost:
        if not isinstance(need, dict) or set(need) not in ({"item", "count"}, {"tag", "count"}):
            return "每项为 item 或 tag 加 count / Use item or tag, plus count"
        if not integer(need["count"], 1, 64):
            return "count: 1–64"
        name = need.get("item", need.get("tag"))
        if not isinstance(name, str) or not re.fullmatch(r"[a-z0-9_.-]+:[a-z0-9_/.-]+", name):
            return "物品或标签 ID 无效 / Invalid item or tag id"
        if need.get("item") == "minecraft:air":
            return "不能使用空气 / Air is not allowed"
        if (need.get("tag") == NS + ":plushies"
                or "item" in need and name.startswith(NS + ":") and name.split(":", 1)[1] in roles):
            return "不能消耗玩偶 / Plushies are protected"
    return ""


def design_files(files, key):
    prefix = f"designs/{key}/"
    names = [prefix + part + ".json" for part in ("state", "item", "model")]
    layer = prefix + "translucent.json"
    return names + ([layer] if key in decode(files["catalog/materials.json"]) else [])


def check_png(data):
    """Conservative Studio decode budget, not a new Content module version."""
    from PySide6.QtGui import QImage
    require(len(data) >= 45 and data.startswith(b"\x89PNG\r\n\x1a\n\0\0\0\rIHDR"),
            "无效贴图 / Invalid PNG header")
    width, height = struct.unpack_from(">II", data, 16)
    require(0 < width <= 4096 and 0 < height <= 4096 and width * height <= 8388608,
            f"贴图超限 / PNG size limit (4096 per side, 8 Mi pixels): {width}x{height}")
    offset = 8
    while offset + 12 <= len(data):
        size = int.from_bytes(data[offset:offset+4], "big")
        end = offset + 8 + size
        require(end + 4 <= len(data) and zlib.crc32(data[offset+4:end]) == int.from_bytes(data[end:end+4], "big"),
                "贴图损坏 / Invalid PNG chunk")
        if data[offset+4:offset+8] == b"IEND":
            require(size == 0 and end+4 == len(data), "无效贴图结尾 / Invalid PNG end")
            image = QImage.fromData(data)
            require(not image.isNull() and (image.width(), image.height()) == (width, height),
                    "贴图解码失败 / PNG decode failed")
            return
        offset = end+4
    raise ValueError("贴图不完整 / Truncated PNG")


def texture_path(ref):
    match = re.fullmatch(NS + r":block/plush/([a-z0-9_-]+)", ref) if isinstance(ref, str) else None
    require(match, f"纹理引用无效 / Invalid texture reference: {ref}")
    return f"textures/{match[1]}.png"


def fingerprints(files, key):
    """Visual identity used to demand a revision bump. The base value equals the core history lock."""
    base = hashlib.sha256()

    def add(runtime, name):
        raw = files[name]
        if name.endswith(".json"):
            raw = raw.replace(b"\r\n", b"\n")
        base.update(runtime.encode() + b"\0" + raw)

    prefix = f"designs/{key}/"
    add(f"blockstates/{key}.json", prefix + "state.json")
    add(f"models/item/{key}.json", prefix + "item.json")
    add(f"models/block/{key}.json", prefix + "model.json")
    for ref in sorted(set(decode(files[prefix + "model.json"])["textures"].values())):
        name = texture_path(ref)
        add("textures/block/plush/" + name.split("/")[1], name)
    extra = decode(files["catalog/materials.json"]).get(key)
    if extra is None:
        return dict(visual=base.hexdigest(), layer=None)
    layer = decode(files[prefix + "translucent.json"])
    parts = [json.dumps([extra, layer], sort_keys=True).encode()]
    parts += [files[texture_path(ref)] for ref in sorted(set(layer["textures"].values()))]
    return dict(visual=base.hexdigest(), layer=hashlib.sha256(b"".join(
        hashlib.sha256(p).digest() for p in parts)).hexdigest())


def history(files):
    """Identity facts a later version of the same snapshot must stay compatible with."""
    ids = decode(files["catalog/plushies.json"])
    return {key: dict(state=row["state"], revision=row["revision"],
                      **(fingerprints(files, key) if key in ids else {}))
            for key, row in decode(files["catalog/lifecycle.json"])["roles"].items()}


def unbumped(files, previous):
    """Designs whose picture changed since previous while their revision did not."""
    return [key for key, row in history(files).items()
            if row["state"] != "legacy" and key in previous and previous[key]["state"] != "legacy"
            and row["revision"] == previous[key]["revision"]
            and any(row.get(k) != previous[key].get(k) for k in ("visual", "layer"))]


def validate(files, previous=None):
    """Collect every problem. previous is history() of the last accepted snapshot."""
    issues = []

    def report(path, text, level="error"):
        issues.append(Issue(path, str(text), level))

    def guard(path, fn):
        try:
            fn()
        except FAILURES as exc:
            text = "缺少字段或文件 / Missing: " if isinstance(exc, KeyError) else ""
            report(path, text + str(exc))

    for reason in compatibility(files):
        report("content.json", reason)
    docs = {}
    for name, data in files.items():
        if name.endswith(".json"):
            guard(name, lambda name=name, data=data: docs.update({name: decode(data)}))
    tables = {}
    for name in TABLES:
        path = f"catalog/{name}.json"
        if path not in files:
            report(path, "缺少必需文件 / Missing required file")
        elif path in docs and not isinstance(docs[path], dict):
            report(path, "需要 JSON 对象 / Object required")
        else:
            tables[name] = docs.get(path)
    if issues:
        return issues  # Later checks depend on every table being readable.

    ids, buffs, roles = tables["plushies"], tables["buffs"], tables["lifecycle"].get("roles")
    motions, family = tables["motions"].get("files"), {}
    expected = {"content.json", *(f"catalog/{t}.json" for t in TABLES), *(f"locales/{l}.json" for l in LOCALES)}
    active = set()

    def catalogue():
        require(ids and len(ids) <= 1000, "需要 1–1000 款 / 1–1000 designs required")
        for key, source in ids.items():
            require(ID.fullmatch(key) and key not in RESERVED, f"ID 无效或被保留 / Invalid or reserved id: {key}")
            require(isinstance(source, str) and re.fullmatch(r"[a-z0-9_-]+(?:/[a-z0-9_-]+)*", source),
                    f"来源无效 / Invalid source: {key}")
    guard("catalog/plushies.json", catalogue)

    def lifecycle():
        require(type(tables["lifecycle"].get("version")) is int and tables["lifecycle"]["version"] == 1,
                "版本未支持 / Unsupported version")
        require(isinstance(roles, dict) and ids.keys() <= roles.keys() and not RESERVED & roles.keys(),
                "须包含全部款式且不含保留 ID / Must cover every design without reserved ids")
        for key, row in roles.items():
            require(ID.fullmatch(key) and integer(row.get("revision"), 1, 2**31 - 1), f"revision: {key}")
            require(row.get("state") in STATES and (key in ids) != (row["state"] == "legacy"), f"state: {key}")
            if row["state"] == "active":
                active.add(key)
        require(active, "至少保留一款开放角色 / At least one active design required")
    guard("catalog/lifecycle.json", lifecycle)

    def families():
        covered = set(buffs)
        for key, row in buffs.items():
            require(isinstance(row, dict) and isinstance(row.get("effect"), str)
                    and type(row.get("amplifier")) is int and row["amplifier"] == 0, f"effect / amplifier: {key}")
            if row["effect"] not in EFFECTS:
                report("catalog/buffs.json", f"{key}: 本体效果池中未知 / Unknown to the core: {row['effect']}", "warning")
            if "student" in row:
                base = row["student"]
                require(isinstance(base, str) and base in buffs and base != key and "student" not in buffs[base]
                        and "variants" not in row, f"学生关联只允许一层 / One-level student link only: {key}")
            variants = row.get("variants", [])
            require(isinstance(variants, list), f"variants: {key}")
            for child in variants:
                require(isinstance(child, str) and child in ids and child not in covered,
                        f"变体重复或不存在 / Duplicate or unknown variant: {child}")
                require(child not in active or key in active, f"开放变体需要开放基础款 / Inactive base: {key}")
                covered.add(child)
        require(covered == ids.keys(), "款式与家族不一致 / Families must cover every design exactly once: "
                + ", ".join(sorted(covered ^ ids.keys())[:5]))
        family.update(parents(buffs))
    guard("catalog/buffs.json", families)

    def colors():
        require(tables["colors"].keys() == ids.keys(), "每款需要一个颜色 / One colour per design required")
        for key, value in tables["colors"].items():
            require(isinstance(value, str) and re.fullmatch("[0-9a-fA-F]{6}", value), f"RRGGBB: {key}")
    guard("catalog/colors.json", colors)

    def schools():
        for key, value in tables["schools"].items():
            require(key in buffs and isinstance(value, str), f"需要基础款 / Base design required: {key}")
            if value not in SCHOOLS:
                report("catalog/schools.json", f"{key}: 本体学院中未知 / Unknown to the core: {value}", "warning")
    guard("catalog/schools.json", schools)

    def speakers():
        for key, value in tables["speakers"].items():
            require(key in ids and isinstance(value, str) and re.fullmatch("[a-z0-9_]+", value), key)
    guard("catalog/speakers.json", speakers)

    def unlocks():
        data = tables["variant_unlocks"]
        require(set(data) == {"version", "rules"} and isinstance(data["rules"], dict)
                and type(data["version"]) is int and data["version"] in SUPPORTED
                and data["version"] == decode(files["content.json"])["requires"]["variant_unlocks"],
                "版本或字段未支持 / Unsupported version or fields")
        for key, rule in data["rules"].items():
            require(key in family, f"只有变体可设条件 / Only variants may have rules: {key}")
            require(not unlock_error(rule, data["version"]), f"{key}: {unlock_error(rule, data['version'])}")
            require(rule["trigger"] == "paper" or key not in active or family[key] in active,
                    f"事件解锁需要开放基础款 / Active base required: {key}")
    guard("catalog/variant_unlocks.json", unlocks)

    def sewing():
        data = tables["sewing"]
        require(set(data) == {"version", "default", "overrides"} and type(data["version"]) is int
                and data["version"] == 1, "版本或字段未支持 / Unsupported version or fields")
        require(data["overrides"].keys() <= ids.keys(), "未知款式 / Unknown design")
        for key, cost in [("default", data["default"]), *data["overrides"].items()]:
            require(not cost_error(cost, roles), f"{key}: {cost_error(cost, roles)}")
    guard("catalog/sewing.json", sewing)

    geometry = {}
    checked_images = set()

    def design(key):
        prefix, rule = f"designs/{key}/", tables["materials"].get(key)
        layers = {"cutout": prefix + "model.json"}
        if rule is not None:
            slots = rule.get("translucent")
            require(set(rule) == {"translucent"} and isinstance(slots, list) and slots
                    and all(isinstance(s, str) and s.startswith("#") for s in slots)
                    and len(set(slots)) == len(slots), "半透明槽无效 / Invalid translucent slots")
            layers["translucent"] = prefix + "translucent.json"
        expected.update((prefix + "state.json", prefix + "item.json", *layers.values()))
        require(docs[prefix + "state.json"]["variants"][""]["model"] == f"{NS}:block/{key}",
                "方块状态未指向本款 / Block state must reference this design")
        require(docs[prefix + "item.json"]["parent"] == "minecraft:builtin/entity", "item parent")
        for path in layers.values():
            model = docs[path]
            require(isinstance(model["elements"], list) and model["elements"], "模型没有元素 / Empty model")
            for ref in model["textures"].values():
                name = texture_path(ref)
                expected.add(name)
                require(name in files, f"缺少 PNG / Missing PNG: {name}")
                if name not in checked_images:
                    guard(name, lambda: check_png(files[name]))
                    checked_images.add(name)
            for element in model["elements"]:
                for face in element["faces"].values():
                    require(face["texture"].startswith("#") and face["texture"][1:] in model["textures"],
                            f"纹理槽不存在 / Missing texture slot: {face['texture']}")
        geometry[key] = len(docs[prefix + "model.json"]["elements"]), layers
    for key in ids:
        guard(f"designs/{key}", lambda key=key: design(key))
    guard("catalog/materials.json", lambda: require(tables["materials"].keys() <= ids.keys(), "未知款式 / Unknown design"))

    used, profiles = set(), {}

    def profile(key):
        path = f"profiles/{key}.json"
        inherited = profiles.get(family.get(key), {})
        profiles[key] = inherited
        if path in files:
            expected.add(path)
            require(len(files[path]) <= 128 * 1024, "超过 128 KiB / Over 128 KiB")
            profiles[key] = merge_profile(path, docs[path], inherited, used)
    for key in sorted(ids, key=family.__contains__):
        guard(f"profiles/{key}.json", lambda key=key: profile(key))

    def actions():
        table = tables["motions"]
        require(type(table.get("version")) is int and table["version"] == 1
                and integer(table.get("capacity", 8), 2, 12), "version / capacity")
        require(isinstance(motions, list) and all(isinstance(n, str) and ID.fullmatch(n) for n in motions)
                and len(set(motions)) == len(motions) <= 256 and "default" not in motions, "files")
        for name in motions:
            expected.add(f"motions/{name}.json")
            guard(f"motions/{name}.json", lambda name=name: action(name))

    def action(name):
        path = f"motions/{name}.json"
        require(len(files[path]) <= 262144, "超过 256 KiB / Over 256 KiB")
        data = docs[path]
        require(type(data["version"]) is int and data["version"] == 1, "version")
        row = data["action"]
        require(row["id"] == name, "动作 ID 与文件名不同 / Action id must match the file name")
        tracks = [row["clip"]["root"], *(p["track"] for p in row["clip"]["parts"])]
        for track in tracks:
            for vector in [track["pivot"], *(k["value"] for c in ("position", "rotation", "scale") for k in track[c])]:
                require(set(vector) == set("xyz"), "向量须恰有 x/y/z / Vectors need exactly x, y and z")
        for target in row["targets"]:
            require(target in ids or row["targets"] == ["*"], f"未知目标 / Unknown target: {target}")
            count, layers = geometry[target] if target != "*" else (0, {"cutout": ""})
            motion.validate(row, SimpleNamespace(id=target, elements=count, layers=layers),
                            data.get("models", {}).get(target), files.get(f"designs/{target}/model.json"))
    guard("catalog/motions.json", actions)

    def languages():
        names = name_keys(ids, motions if isinstance(motions, list) else [])
        reference = None
        for locale in LOCALES:
            path = f"locales/{locale}.json"
            if path not in docs:
                report(path, "缺少语言文件 / Missing language file")
                continue
            table = docs[path]
            for key, value in table.items():
                if key not in names and not key.startswith(FILE):
                    report(path, f"不属于角色内容 / Not role content: {key}")
                if not isinstance(value, str) or not value.strip():
                    report(path, f"译文为空 / Empty translation: {key}")
            for key in sorted((names | used) - table.keys()):
                report(path, f"缺少译文 / Missing translation: {key}")
            if reference is not None and reference != table.keys():
                report(path, "四语键不一致 / Locale keys differ: " + ", ".join(sorted(reference ^ table.keys())[:3]))
            reference = table.keys() if reference is None else reference
    guard("locales", languages)

    for name in sorted(files.keys() - expected):
        report(name, "未被引用，已原样保留，本体构建会拒绝 / Unreferenced. Preserved, but the core build rejects it", "warning")

    if previous is not None and not any(i.level == "error" for i in issues):
        now = history(files)
        for key, old in previous.items():
            row = now.get(key)
            if row is None:
                report("catalog/lifecycle.json", f"历史 ID 不能移除 / Historic id removed: {key}")
                continue
            if (row["revision"] < old["revision"] or old["state"] == "legacy" != row["state"]
                    or old["state"] == "retired" and row["state"] not in ("retired", "legacy")):
                report("catalog/lifecycle.json", f"状态或修订回退 / State or revision went backwards: {key}")
        for key in unbumped(files, previous):
            report("catalog/lifecycle.json", f"外观已变，需要提升 revision / Visual change needs a revision bump: {key}")
    return issues


def errors(issues):
    return [i for i in issues if i.level == "error"]


def effective(files):
    """Resolved per-design view. For display and cross-checks only, never written back."""
    table = {name: decode(files[f"catalog/{name}.json"]) for name in TABLES}
    family, result, profiles = parents(table["buffs"]), {}, {}
    for key in sorted(table["plushies"], key=family.__contains__):
        inherited, path = profiles.get(family.get(key), {}), f"profiles/{key}.json"
        profiles[key] = merge_profile(path, decode(files[path]), inherited, set()) if path in files else inherited
    for key in table["plushies"]:
        rules, costs = table["variant_unlocks"]["rules"], table["sewing"]
        result[key] = dict(student=family.get(key, key),
                           profile={k: list(v) for k, v in profiles[key].items()},
                           unlock=rules.get(key, dict(trigger="paper" if key in table["buffs"] else "dance")),
                           explicitUnlock=key in rules,
                           sewing=costs["overrides"].get(key, costs["default"]),
                           explicitSewing=key in costs["overrides"])
    return result
