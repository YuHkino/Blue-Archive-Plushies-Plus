"""Motions of a content workspace: import, targets, order and the binding of part tracks to a model.

Studio does not edit keyframes. Imported files keep their bytes unless an id, target or binding changes.
A fingerprint is only written by rebind(), after a person compared the motion with the model.
"""
import copy
from dataclasses import dataclass
import hashlib
import math
from pathlib import Path
from types import SimpleNamespace

from content_author import compact
from content_json import decode
from content_rules import FAILURES, ID, LOCALES, NS
from content_store import check
import motion

INDEX = "catalog/motions.json"
MAX_MOTION, MAX_PROJECT, MAX_FILES = 256 * 1024, 64 << 20, 256
CAPACITY = (2, 12)
TOLERANCE = .005


def path(name):
    return f"motions/{name}.json"


def title_key(name):
    return f"{NS}.motion.action.{name}"


def names(files):
    return list(decode(files[INDEX])["files"])


def action(files, name):
    return decode(files[path(name)])["action"]


def fingerprint(data):
    return hashlib.sha256(data.replace(b"\r\n", b"\n")).hexdigest()


def model_name(target):
    return f"designs/{target}/model.json"


def elements(files, target):
    return decode(files[model_name(target)])["elements"]


def titles(files, name):
    return {lang: decode(files[f"locales/{lang}.json"]).get(title_key(name), "") for lang in LOCALES}


def problem(files, name, target, bound=True):
    """Why a motion cannot play on one design. Empty when it can. bound=False ignores the fingerprint."""
    try:
        doc = decode(files[path(name)])
        row = doc["action"]
        if target == "*":
            check(not row["clip"].get("parts"), "部件动作须指定款式 / Part motions need explicit targets")
            motion.validate(row, SimpleNamespace(id="*", elements=0, layers={"cutout": ""}))
            return ""
        check(model_name(target) in files, f"款式不存在 / Unknown design: {target}")
        raw = files[model_name(target)]
        layers = {"cutout": "", **({"translucent": ""} if target in decode(files["catalog/materials.json"]) else {})}
        expected = doc.get("models", {}).get(target) if bound else fingerprint(raw)
        motion.validate(row, SimpleNamespace(id=target, elements=len(decode(raw)["elements"]), layers=layers), expected, raw)
    except FAILURES as exc:
        return str(exc) or type(exc).__name__
    return ""


def broken(files):
    """Part motions whose binding no longer matches the model: (motion, design)."""
    result = []
    for name in names(files):
        row = action(files, name)
        if row["clip"].get("parts"):
            result += [(name, target) for target in row["targets"] if problem(files, name, target)]
    return result


def compare(old, new, row):
    """Per part: did its elements keep their geometry? None when the earlier model is unknown."""
    if old is None:
        return None
    shape = lambda e: (e["from"], e["to"], e.get("rotation"))
    before, after = ([shape(e) for e in model] for model in (old, new))
    return [before[p["first"]:p["end"]] == after[p["first"]:p["end"]] and p["end"] <= len(after) for p in row["clip"]["parts"]]


def isolate(doll, row, index):
    """The same doll and motion reduced to one part, for a look at what a track really moves."""
    part = row["clip"]["parts"][index]
    single = copy.copy(doll)
    single.layers = {"cutout": doll.layers["cutout"][part["first"]:part["end"]]}
    return single, dict(row, clip=dict(row["clip"], parts=[dict(part, first=0, end=part["end"] - part["first"])]))


# Import

@dataclass
class Incoming:
    name: str
    data: bytes
    file: str
    sha256: str
    converted: bool = False  # Taken from a Blockbench project instead of an exported motion.


def read(file, files):
    """Read a motion file as inert data. Nothing in it is executed or followed."""
    file = Path(file)
    check(file.is_file() and file.stat().st_size <= MAX_PROJECT, f"文件无效或过大 / Invalid or oversized file: {file.name}")
    raw = file.read_bytes()
    digest = hashlib.sha256(raw).hexdigest()
    try:
        doc = decode(raw)
        if file.suffix.lower() == ".bbmodel":
            target = project_target(doc, decode(files["catalog/plushies.json"]))
            name = "".join(c if c.isascii() and (c.isalnum() or c in "_-") else "_" for c in file.stem.lower()).strip("_") or target
            row = extract(doc, decode(files[model_name(target)]), target, name)
            row["models"] = {target: fingerprint(files[model_name(target)])}
            return Incoming(name, compact(row), file.name, digest, True)
        check(len(raw) <= MAX_MOTION, "超过 256 KiB / Over 256 KiB")
        check(type(doc["version"]) is int and doc["version"] == 1, "动作版本未支持 / Unsupported motion version")
        check(isinstance(doc["action"]["id"], str) and isinstance(doc["action"]["clip"]["parts"], list), "不是动作文件 / Not a motion file")
        return Incoming(doc["action"]["id"], raw, file.name, digest)
    except KeyError as exc:
        raise ValueError(f"{file.name}: 缺少字段 / Missing field {exc}") from exc
    except (TypeError, AttributeError, IndexError) as exc:
        raise ValueError(f"{file.name}: 结构无效 / Invalid structure") from exc


def project_target(doc, designs):
    """The group named after a design is the whole doll, as the core's extraction expects."""
    found = [g["name"] for g in doc["groups"] if g["name"] in designs]
    check(len(found) == 1, "工程中需要恰好一个以款式 ID 命名的根组 / Name exactly one root group after a design id: " + ", ".join(found))
    return found[0]


def extract(doc, model, target, name):
    """A single linear animation of a free-format Blockbench project whose geometry matches the model.

    Same rules and result as the core's preview_motion.py. Anything it cannot represent is refused, not simplified.
    """
    def vector(values):
        values = [float(v) for v in values]
        check(len(values) == 3 and all(map(math.isfinite, values)), "向量无效 / Invalid vector")
        return dict(zip("xyz", values))

    check(len(doc["animations"]) == 1, "工程中需要恰好一个动画 / Exactly one animation is required")
    animation = doc["animations"][0]
    check(animation["loop"] == "once" and doc["meta"]["model_format"] == "free",
          "需要 free 格式且单次播放的动画 / A free-format project with a single-play animation is required")
    groups = {g["uuid"]: g for g in doc["groups"]}
    root = next(uid for uid, g in groups.items() if g["name"] == target)
    animated = {uid: a["keyframes"] for uid, a in animation["animators"].items() if a.get("keyframes")}
    check(root in animated, "根组没有关键帧，请在根组添加静止关键帧 / Add a resting keyframe to the root group")
    members = {}

    def visit(nodes, trail):
        for node in nodes:
            if isinstance(node, str):
                members[node] = trail
            else:
                visit(node["children"], trail + [node["uuid"]])
    visit(doc["outliner"], [])
    source = [e for e in doc["elements"] if members.get(e["uuid"], [])[:1] == [root]]
    check(source and len(source) == len(model["elements"]),
          f"元素数量与当前模型不同 / Element count differs from the current model: {len(source)} · {len(model['elements'])}")
    offset = [b - a for a, b in zip(source[0]["from"], model["elements"][0]["from"])]
    ranges = {}
    for index, (mine, theirs) in enumerate(zip(source, model["elements"])):
        check(all(abs(a + d - b) <= TOLERANCE for side in ("from", "to") for a, b, d in zip(mine[side], theirs[side], offset)),
              f"元素 {index} 的几何或顺序与当前模型不同 / Geometry or order differs at element {index}")
        trail = members[mine["uuid"]]
        check(not any(any(groups[g].get("rotation", [])) for g in trail), "组带有初始旋转，无法转换 / Groups with a bind rotation are not supported")
        moving = [g for g in trail[1:] if g in animated]
        check(len(moving) <= 1, "同一部件有多层动画，无法转换 / Nested part animations are not supported")
        if moving:
            ranges.setdefault(moving[0], []).append(index)
    check(set(animated) == {root, *ranges}, "目标之外的对象带有动画 / Something outside the target is animated")

    def track(uid):
        channels = dict(position=[], rotation=[], scale=[])
        for frame in sorted(animated[uid], key=lambda k: k["time"]):
            check(frame["interpolation"] == "linear", "仅支持线性插值 / Only linear interpolation is supported")
            check(len(frame["data_points"]) == 1 and frame["channel"] in channels, "关键帧无效 / Unsupported keyframe")
            channels[frame["channel"]].append(dict(time=frame["time"], value=vector(frame["data_points"][0][k] for k in "xyz")))
        return dict(pivot=vector(a + d for a, d in zip(groups[uid]["origin"], offset)), **channels)

    parts = []
    for uid, indices in ranges.items():
        check(indices == list(range(indices[0], indices[-1] + 1)),
              f"部件元素不连续 / Elements of a part must be consecutive: {groups[uid]['name']}")
        parts.append(dict(first=indices[0], end=indices[-1] + 1, track=track(uid)))
    clip = dict(seconds=animation["length"], root=track(root), parts=parts)
    return dict(version=1, action=dict(id=name, targets=[target], playback="ONCE", clip=clip))


def put(draft, incoming, name, replace=False):
    """Add or update one motion. Returns designs whose binding needs a review."""
    check(ID.fullmatch(name) and name != "default", f"动作 ID 无效 / Invalid motion id: {name}")
    known = names(draft.files)
    check((name in known) == replace, f"动作 ID 已存在或不存在 / Motion id exists or is unknown: {name}")
    draft.put(path(name), incoming.data)
    if incoming.name != name:
        draft.edit(path(name), lambda d: d["action"].update(id=name))
    if not replace:
        check(len(known) < MAX_FILES, f"最多 {MAX_FILES} 个动作 / At most {MAX_FILES} motions")
        draft.edit(INDEX, lambda d: d["files"].append(name))
    row = action(draft.files, name)
    for target in row["targets"]:
        fault = problem(draft.files, name, target, bound=False)
        check(not fault, f"{target}: {fault}")
    if not row["clip"]["parts"]:
        return []
    return [t for t in row["targets"] if incoming.converted or problem(draft.files, name, t)]


def rebind(draft, name, target):
    """Record the current model as reviewed for this motion. Call only after a person confirmed the mapping."""
    fault = problem(draft.files, name, target, bound=False)
    check(not fault, f"{name} · {target}: {fault}")
    value = fingerprint(draft.files[model_name(target)])
    draft.edit(path(name), lambda d: d.setdefault("models", {}).update({target: value}))


def set_targets(draft, name, targets):
    """Change where a motion applies. Returns designs whose binding needs a review."""
    row = action(draft.files, name)
    check(targets and (targets == ["*"] or "*" not in targets), "至少选择一款 / Choose at least one design")
    check(targets != ["*"] or not row["clip"]["parts"], "部件动作不能用于全部款式 / Part motions need explicit designs")
    gone = set(row["targets"]) - set(targets)
    kept = [t for t in row["targets"] if t in targets]
    ordered = kept + [t for t in targets if t not in kept]
    if ordered != row["targets"]:
        def edit(d):
            d["action"]["targets"] = ordered
            for target in gone & set(d.get("models", {})):
                del d["models"][target]
        draft.edit(path(name), edit)
    for target in ordered:
        fault = problem(draft.files, name, target, bound=False)
        check(not fault, f"{target}: {fault}")
    return [t for t in ordered if row["clip"]["parts"] and problem(draft.files, name, t)]


def remove(draft, name):
    draft.edit(INDEX, lambda d: d["files"].remove(name))
    draft.drop(path(name))
    for lang in LOCALES:
        draft.edit(f"locales/{lang}.json", lambda d: d.pop(title_key(name), None))


def move(draft, name, step):
    def edit(d):
        files = d["files"]
        a = files.index(name)
        b = a + step
        if 0 <= b < len(files):
            files[a], files[b] = files[b], files[a]
    draft.edit(INDEX, edit)


def set_titles(draft, name, texts):
    for lang in LOCALES:
        text = texts[lang].strip()
        check(text and not any(ord(c) < 32 for c in text), f"{name}: 缺少动作名称 / Missing motion title: {lang}")
        if decode(draft.files[f"locales/{lang}.json"]).get(title_key(name)) != text:
            draft.edit(f"locales/{lang}.json", lambda d: d.update({title_key(name): text}))


def set_capacity(draft, value):
    check(CAPACITY[0] <= value <= CAPACITY[1], "2–12")
    if decode(draft.files[INDEX]).get("capacity", 8) != value:
        draft.edit(INDEX, lambda d: d.update(capacity=value))
