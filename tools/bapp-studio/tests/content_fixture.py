"""A tiny synthetic BAPP Content 1.0 snapshot. No Mod files, artwork or recordings."""
import hashlib
import json
from pathlib import Path
import struct
import sys
import zlib

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from content_json import encode
from content_rules import FILE, LOCALES, MODULES, NS


def png(red, green, blue):
    chunk = lambda kind, body: (struct.pack(">I", len(body)) + kind + body
                                + struct.pack(">I", zlib.crc32(kind + body)))
    rows = b"".join(b"\0" + bytes((red, green, blue, 255)) * 16 for _ in range(16))
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 16, 16, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(rows)) + chunk(b"IEND", b""))


def compact(value):
    return (json.dumps(value, ensure_ascii=False, separators=(",", ":")) + "\n").encode()


def model(texture, slots=("0",), kind="cutout"):
    faces = {side: {"uv": [0, 0, 16, 16], "texture": "#" + slots[i % len(slots)]}
             for i, side in enumerate(("north", "south", "east", "west", "up", "down"))}
    return {"textures": {"0": f"{NS}:block/plush/{texture}", "1": f"{NS}:block/plush/glass"},
            "render_type": "minecraft:" + kind,
            "elements": [{"from": [4, 0, 4], "to": [12, 8, 12], "faces": faces},
                         {"from": [5, 8, 5], "to": [11, 14, 11], "faces": faces}]}


def snapshot():
    """alice with variant alice-ii, bob, and carol, an independent design of student bob."""
    ids = ["alice", "alice-ii", "bob", "carol"]
    files = {"content.json": encode(dict(protocol="bapp-content", major=1, minor=0, requires=MODULES))}
    table = lambda name, value: files.update({f"catalog/{name}.json": value if isinstance(value, bytes) else encode(value)})
    table("plushies", {k: k.replace("-", "_") for k in ids})
    # One row per line, as written by hand in the Mod repository.
    table("buffs", ('{\n  "alice": {"effect": "minecraft:speed", "amplifier": 0, "variants": ["alice-ii"]},\n'
                    '  "bob": {"effect": "minecraft:luck", "amplifier": 0, "note": "保留"},\n'
                    '  "carol": {"effect": "minecraft:luck", "amplifier": 0, "student": "bob"}\n}\n').encode())
    table("lifecycle", ('{\n  "version": 1,\n  "roles": {\n' + ",\n".join(
        f'    "{k}": {{"state":"active","revision":1}}' for k in ids) + "\n  }\n}\n").encode())
    table("colors", dict.fromkeys(ids, "aabbcc"))
    table("materials", b'{\n  "alice-ii": {\n    "translucent": ["#1"]\n  }\n}\n')
    table("schools", dict(alice="millennium", bob="gehenna"))
    table("speakers", dict(carol="bob"))
    table("variant_unlocks", dict(version=1, rules={"alice-ii": dict(trigger="snow"), "carol": dict(trigger="paper")}))
    table("sewing", b'{\n  "version": 1,\n  "default": [\n    {"tag": "minecraft:wool", "count": 2},\n'
                    b'    {"item": "minecraft:string", "count": 4}\n  ],\n  "overrides": {}\n}\n')
    table("motions", compact(dict(version=1, capacity=8, files=["wave"])))
    for i, key in enumerate(ids):
        name = key.replace("-", "_")
        files[f"textures/{name}.png"] = png(40 * i, 90, 120)
        files[f"designs/{key}/model.json"] = compact(model(name))
        files[f"designs/{key}/item.json"] = compact(dict(
            parent="minecraft:builtin/entity", gui_light="front", display=dict(head=dict(translation=[0, 17.5, 0.5]))))
        files[f"designs/{key}/state.json"] = compact(dict(variants={"": dict(model=f"{NS}:block/{key}")}))
    files["textures/glass.png"] = png(200, 220, 255)
    files["designs/alice-ii/translucent.json"] = compact(model("alice_ii", ("1",), "translucent"))
    track = dict(pivot=dict(x=8, y=0, z=8), position=[], scale=[],
                 rotation=[dict(time=0, value=dict(x=0, y=0, z=0)), dict(time=1, value=dict(x=0, y=90, z=0))])
    files["motions/wave.json"] = compact(dict(
        version=1, action=dict(id="wave", targets=["bob"], clip=dict(seconds=1.5, root=track, parts=[dict(first=0, end=1, track=track)])),
        models=dict(bob=hashlib.sha256(files["designs/bob/model.json"]).hexdigest())))
    words = {f"{NS}.motion.action.wave": "wave"}
    for key in ids:
        words.update({f"{NS}.doll.{key}": key, f"block.{NS}.{key}": key + " plush"})
    for key in ("alice", "bob"):
        row = lambda part: dict(id=part, label=FILE + part, value=f"{FILE}{part}.{key}")
        files[f"profiles/{key}.json"] = encode(dict(version=1, fields=[row("club"), row("age")], sections=[row("story")]))
        for part in ("club", "age", "story"):
            words.update({FILE + part: part, f"{FILE}{part}.{key}": f"{part} {key}"})
    for locale in LOCALES:
        files[f"locales/{locale}.json"] = encode({k: f"{v} {locale}" for k, v in words.items()})
    return files


def ogg(length=1.0, channels=1, rate=24000, tag=b""):
    """Only the container fields that the core and Studio inspect. It holds no playable sound."""
    head = b"OggS\0\2" + bytes(20) + b"\1\x1e" + b"\1vorbis" + bytes(4) + bytes([channels]) + rate.to_bytes(4, "little") + bytes(20)
    return head + tag + b"OggS\0\4" + int(length * 24000).to_bytes(8, "little") + bytes(14)


def bbmodel(model, action, target, shift=(3, 0, -2)):
    """A minimal free-format Blockbench project that carries the given motion, moved away from the model by shift."""
    move = lambda values: [a + b for a, b in zip(values, shift)]
    elements = [dict(uuid=f"e{i}", name="cube", **{"from": move(e["from"]), "to": move(e["to"])}) for i, e in enumerate(model["elements"])]
    tracks = {"root": action["clip"]["root"], **{f"p{i}": p["track"] for i, p in enumerate(action["clip"]["parts"])}}
    groups = [dict(uuid=uid, name=target if uid == "root" else uid, origin=move(t["pivot"][k] for k in "xyz")) for uid, t in tracks.items()]
    children, index = [], 0
    for i, part in enumerate(action["clip"]["parts"]):
        children += [f"e{n}" for n in range(index, part["first"])]
        children.append(dict(uuid=f"p{i}", children=[f"e{n}" for n in range(part["first"], part["end"])]))
        index = part["end"]
    children += [f"e{n}" for n in range(index, len(elements))]
    frames = lambda t: [dict(channel=c, time=k["time"], interpolation="linear", data_points=[{a: str(v) for a, v in k["value"].items()}])
                        for c in ("rotation", "position", "scale") for k in t[c]]
    return dict(meta=dict(format_version="5.0", model_format="free"), elements=elements, groups=groups,
                outliner=[dict(uuid="root", children=children)],
                animations=[dict(name="act", loop="once", length=action["clip"]["seconds"],
                                 animators={uid: dict(name=uid, type="bone", keyframes=frames(t)) for uid, t in tracks.items()})])
