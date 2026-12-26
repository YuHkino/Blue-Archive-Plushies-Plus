"""Private voice material of a workspace: recordings, pools, gallery lines and captions.

private/
  selection.json           speaker -> direct pool -> recordings, as the core's packer reads it
  selection.library.json   design -> gallery manifest with four captions per line
  notes.json               Studio only: where a recording came from, captions waiting for a recheck
  sources.json             Studio only: origin of imported models and motions
  <speaker>/<name>.ogg     mono 24 kHz Vorbis
  .studio/                 journal and replaced versions of the files above

Nothing here is read by content exports. Rules follow the core's voice_pack and voice_library.
"""
from dataclasses import dataclass, field
import json
import os
from pathlib import Path
import re
import shutil
import tempfile

from content_json import decode
from content_rules import FAILURES, KEY, LOCALES, Issue, parents
from content_store import Store, check, exclusive, linked

DIRECT = ("chat", "hold", "release", "rescue")
AUTOMATIC = ("idle", "encounter", "eat", "eat_moving")
SELECTION, LIBRARY, NOTES = "selection.json", "selection.library.json", "notes.json"
SOURCES, SOURCE_KIND = "sources.json", "source"  # See content_sources.
RATE, SHORTEST, LONGEST = 24000, .3, 12
MAX_LINES, MAX_CAPTION, MAX_MANIFEST = 30, 240, 128 * 1024
MODES = ("inherit", "extend", "replace")
ACTOR = re.compile(r"[a-z0-9_]{1,128}")
SOUND = re.compile(r"[a-z0-9_/]+")
LOCAL = (".local", ".dev-cache")


def sound_key(actor, stem):
    return f"voice/{actor}/{stem}"


def seconds(data):
    """Duration of a recording the game accepts. Raises ValueError for any other format."""
    check(len(data) > 58 and data.startswith(b"OggS") and data[29:35] == b"vorbis", "不是 Ogg Vorbis / Not Ogg Vorbis")
    check(data[39] == 1 and int.from_bytes(data[40:44], "little") == RATE, "需要单声道 24 kHz / Mono 24 kHz required")
    end = data.rfind(b"OggS") + 6
    length = int.from_bytes(data[end:end + 8], "little") / RATE
    check(SHORTEST < length < LONGEST, f"时长 {length:.2f} 秒，须在 0.3 与 12 秒之间 / Duration must be between 0.3 and 12 s")
    return length


def units(text):
    return len(text.encode("utf-16-le", "surrogatepass")) // 2


def valid_name(name):
    if name in (SELECTION, LIBRARY, NOTES, SOURCES):
        return True
    parts = name.split("/")
    return (2 <= len(parts) <= 5 and name.endswith(".ogg") and "\\" not in name and ":" not in name
            and all(p and not p.startswith(".") for p in parts))


def outside_git(folder):
    """Recordings may only be written to a Git checkout below its ignored local folders."""
    folder = Path(folder).resolve()
    for root in folder.parents:
        if (root / ".git").exists():
            check(folder.relative_to(root).parts[0] in LOCAL,
                  f"私有语音不能放进 Git 仓库 / Keep private voices out of Git repositories: {root}")
        check(not (root / "content.json").exists(), "私有语音不能放进内容目录 / Keep private voices out of content folders")


@dataclass
class Clip:
    key: str
    actor: str
    event: str
    file: str


def table(files, name):
    return decode(files[name]) if name in files else {}


def clips(files):
    return [Clip(sound_key(actor, Path(rel).stem), actor, event, rel)
            for actor, groups in table(files, SELECTION).items() for event, rels in groups.items() for rel in rels]


def actors(content):
    """Names that may own recordings: mapped speakers and designs whose id fits a sound path."""
    names = dict.fromkeys(decode(content["catalog/speakers.json"]).values())
    names.update(dict.fromkeys(k for k in decode(content["catalog/plushies.json"]) if ACTOR.fullmatch(k)))
    return list(names)


def order(content, key):
    """Whose recordings a design plays, most specific first."""
    speakers = decode(content["catalog/speakers.json"])
    base = parents(decode(content["catalog/buffs.json"])).get(key)
    return list(dict.fromkeys(k for k in (key, speakers.get(key), base, speakers.get(base)) if k))


def actions(row):
    triggers, category = row.get("triggers", []), row["category"]
    check(isinstance(triggers, list) and all(isinstance(t, str) and t in AUTOMATIC for t in triggers)
          and len(set(triggers)) == len(triggers) and category not in triggers, "自动场景无效或重复 / Invalid automatic scenes")
    return ([category] if category in DIRECT + AUTOMATIC else []) + triggers


def resolve(doc, inherited, sounds):
    """Gallery rows by id after inheritance. Raises ValueError with the row at fault."""
    check(isinstance(doc, dict) and type(doc.get("version")) is int and doc["version"] == 1, "鉴赏版本未支持 / Unsupported gallery version")
    check(type(doc.get("syncPools", False)) is bool and doc.get("mode", "replace") in MODES[1:], "鉴赏模式无效 / Invalid gallery mode")
    entries = doc.get("entries", [])
    check(isinstance(entries, list) and len(entries) <= MAX_LINES, f"最多 {MAX_LINES} 条 / At most {MAX_LINES} lines")
    check(len(compact(doc)) <= MAX_MANIFEST, "鉴赏清单过大 / Gallery is too large")
    result, seen = dict(inherited) if doc.get("mode") == "extend" else {}, set()
    for row in entries:
        check(isinstance(row, dict) and type(row.get("remove", False)) is bool, "条目无效 / Invalid line")
        key = row.get("id")
        check(isinstance(key, str) and KEY.fullmatch(key) and key not in seen, f"条目 ID 无效或重复 / Invalid or duplicate line: {key}")
        seen.add(key)
        if row.get("remove"):
            check(key in result, f"移除了不存在的继承条目 / Removes an unknown inherited line: {key}")
            del result[key]
            continue
        check(all(isinstance(v, str) and KEY.fullmatch(v) for v in (row.get("category"), row.get("title", "default"))),
              f"{key}: 分类或标题无效 / Invalid category or title")
        check(isinstance(row.get("sound"), str) and row["sound"] in sounds, f"{key}: 缺少录音 / Missing recording")
        captions = row.get("captions")
        check(isinstance(captions, dict), f"{key}: 缺少字幕 / Missing captions")
        for lang in LOCALES:
            text = captions.get(lang)
            check(isinstance(text, str) and text.strip(), f"{key}: 缺少字幕 / Missing caption: {lang}")
            check(units(text) <= MAX_CAPTION, f"{key}: 字幕超过 {MAX_CAPTION} 字 / Caption too long: {lang}")
        actions(row)
        result[key] = row
    check(len(result) <= MAX_LINES, f"继承后超过 {MAX_LINES} 条 / Over {MAX_LINES} lines after inheritance")
    check(len({r["sound"] for r in result.values()}) == len(result), "同一录音出现多次 / The same recording appears twice")
    return result


def compact(value):
    return json.dumps(value, ensure_ascii=False, separators=(",", ":")).encode("utf8", "surrogatepass")


def sounds_of(files):
    return {c.key for c in clips(files)}


def lines(content, files, key):
    """Effective gallery of one design."""
    books, sounds = table(files, LIBRARY), sounds_of(files)
    base = parents(decode(content["catalog/buffs.json"])).get(key)
    inherited = resolve(books[base], {}, sounds) if base in books else {}
    return resolve(books[key], inherited, sounds) if key in books else inherited


def pools(content, files, key):
    """What the game plays for one design: event -> sounds."""
    if table(files, LIBRARY).get(key, {}).get("syncPools") is True:
        result = {}
        for row in lines(content, files, key).values():
            for event in actions(row):
                result.setdefault(event, []).append(row["sound"])
        return result
    owned = {}
    for clip in clips(files):
        owned.setdefault(clip.actor, {}).setdefault(clip.event, []).append(clip.key)
    result = {}
    for event in DIRECT:
        for actor in order(content, key):
            if owned.get(actor, {}).get(event):
                result[event] = owned[actor][event]
                break
    return result


def examine(content, files):
    """Same verdict as the core's private check. Warnings point at settings without any effect."""
    issues = []
    if SELECTION not in files:
        return [Issue(LIBRARY, "缺少 selection.json / Missing selection.json")] if LIBRARY in files else []
    designs = decode(content["catalog/plushies.json"])
    known = set(designs) | set(decode(content["catalog/speakers.json"]).values())
    try:
        selection, seen = table(files, SELECTION), set()
        for actor, groups in selection.items():
            check(actor in known, f"未知说话人 / Unknown speaker: {actor}")
            check(isinstance(groups, dict) and groups and set(groups) <= set(DIRECT), f"{actor}: 互动分组无效 / Invalid event groups")
            for event, rels in groups.items():
                check(isinstance(rels, list) and rels, f"{actor}.{event}: 分组为空 / Empty group")
                for rel in rels:
                    check(isinstance(rel, str) and valid_name(rel) and ".." not in rel.split("/")
                          and rel.split("/")[-2] == actor, f"路径无效 / Invalid path: {rel}")
                    key = sound_key(actor, Path(rel).stem)
                    check(SOUND.fullmatch(key) and len(key) <= 192 and key not in seen, f"录音名无效或重复 / Invalid or duplicate name: {key}")
                    seen.add(key)
                    check(rel in files, f"缺少录音 / Missing recording: {rel}")
                    try:
                        seconds(files[rel])
                    except ValueError as exc:
                        raise ValueError(f"{rel}: {exc}") from exc
    except FAILURES as exc:
        return [Issue(SELECTION, str(exc))]
    try:
        books = table(files, LIBRARY)
        check(isinstance(books, dict), "鉴赏清单无效 / Invalid gallery file")
    except FAILURES as exc:
        return [Issue(LIBRARY, str(exc))]
    for key, doc in books.items():
        try:
            check(key in designs, "款式不存在 / Unknown design")
            rows = lines(content, files, key)
            check(len(compact(pools(content, files, key))) <= MAX_MANIFEST, "播放池过大 / Voice pool is too large")
        except FAILURES as exc:
            issues.append(Issue(f"{LIBRARY} · {key}", str(exc)))
            continue
        idle = [k for k, r in rows.items() if r["category"] in AUTOMATIC or r.get("triggers")]
        if idle and doc.get("syncPools") is not True:
            issues.append(Issue(f"{LIBRARY} · {key}", "未启用“按鉴赏生成播放池”，自动场景不会播放 / Automatic scenes stay silent until pools are generated: "
                                + ", ".join(idle), "warning"))
    return issues


class Vault(Store):
    """The private folder of one workspace, with its own history so nothing private reaches the content history."""
    limit = 256 << 20
    valid = staticmethod(valid_name)

    def __init__(self, space):
        self.space = space
        self.root = space.root
        self.folder = space.root / "private"
        self.state = self.folder / ".studio"
        for path in (self.folder, self.state):
            check(not os.path.lexists(path) or not linked(path), "不接受链接 / Links are not allowed: private")
        self.interrupted = (self.state / "pending.json").exists()
        self.files, self.issues = {}, []
        self.reasons = ["上次语音保存中断，请先恢复 / Recover the interrupted voice save first"]
        if not self.interrupted:
            self.reload()

    def read(self):
        """Known files only. Originals and other material kept here are neither read nor touched."""
        files, total = {}, 0
        stack = [self.folder] if self.folder.is_dir() else []
        while stack:
            for path in stack.pop().iterdir():
                name = path.relative_to(self.folder).as_posix()
                if path.name.startswith("."):
                    continue
                if path.is_dir() and not linked(path):
                    if len(name.split("/")) < 5:
                        stack.append(path)
                elif valid_name(name):
                    check(not linked(path) and path.is_file(), f"不接受链接 / Links are not allowed: {name}")
                    size = path.stat().st_size
                    total += size
                    check(size <= 8 << 20 and total <= self.limit, f"超过大小上限 / Size limit exceeded: {name}")
                    files[name] = path.read_bytes()
        return files

    def reload(self):
        self.files = self.read()
        self.reasons = list(self.space.reasons)
        ignore = self.root / ".gitignore"
        if not ignore.is_file() or "/private/" not in ignore.read_text("utf8", "replace").splitlines():
            self.reasons.append("工作区 .gitignore 缺少 /private/ / The workspace .gitignore must list /private/")
        self.issues = self.examine(self.files)

    def examine(self, files):
        return examine(self.space.files, files) if self.space.files else []

    def compare(self, before, after):
        return [], []

    def purge(self):
        """Forget replaced and removed recordings. Current files stay."""
        with exclusive(self.state / "lock"):
            check(not (self.state / "pending.json").exists(), "请先恢复中断的保存 / Recover the interrupted save first")
            for name in ("history", "objects"):
                if (self.state / name).is_dir():
                    shutil.rmtree(self.state / name)

    def export(self, folder):
        """Copy the selection, gallery and used recordings for the local packer. Notes and history stay here."""
        check(self.files.get(SELECTION), "没有录音 / No recordings")
        check(self.read() == self.files, "外部修改，请重新加载 / External changes: reload")
        bad = [str(i) for i in self.examine(self.files) if i.level == "error"]
        check(not bad, "\n".join(bad))
        folder = Path(folder).resolve()
        check(not folder.is_relative_to(self.root), "请导出到工作区之外 / Export outside the workspace")
        check(not os.path.lexists(folder), f"目标已存在 / Target already exists: {folder}")
        outside_git(folder)
        wanted = {c.file for c in clips(self.files)} | {SELECTION, LIBRARY}
        folder.parent.mkdir(parents=True, exist_ok=True)
        with tempfile.TemporaryDirectory(dir=folder.parent, prefix=".studio-new-") as tmp:
            root = Path(tmp) / "voice"
            for name, data in self.files.items():
                if name in wanted:
                    (root / name).parent.mkdir(parents=True, exist_ok=True)
                    (root / name).write_bytes(data)
            root.rename(folder)
        return folder / SELECTION


# Recordings

def slug(text, taken=()):
    base = re.sub(r"[^a-z0-9]+", "_", Path(text).stem.lower()).strip("_")[:48] or "line"
    name, serial = base, 1
    while name in taken:
        serial += 1
        name = f"{base}_{serial}"
    return name


def names(files, actor):
    return {Path(name).stem for name in files if name.endswith(".ogg") and name.split("/")[-2] == actor}


def change(draft, name, edit):
    """Edit or create a JSON file. An empty result removes it."""
    if name not in draft.files:
        draft.put(name, {})
    draft.edit(name, edit)
    if not draft.json(name):
        draft.drop(name)


def add(draft, content, actor, event, name, data, source=""):
    check(actor in actors(content), f"未知说话人 / Unknown speaker: {actor}")
    check(event in DIRECT and ACTOR.fullmatch(name), f"分组或录音名无效 / Invalid group or name: {name}")
    check(name not in names(draft.files, actor), f"录音名已存在 / Recording exists: {name}")
    seconds(data)
    rel = f"{actor}/{name}.ogg"
    draft.put(rel, data)
    change(draft, SELECTION, lambda d: d.setdefault(actor, {}).setdefault(event, []).append(rel))
    if source:
        note(draft, sound_key(actor, name), source=source)
    return sound_key(actor, name)


def find(files, key):
    clip = next((c for c in clips(files) if c.key == key), None)
    check(clip, f"找不到录音 / Unknown recording: {key}")
    return clip


def unlist(draft, clip):
    def edit(d):
        d[clip.actor][clip.event].remove(clip.file)
        if not d[clip.actor][clip.event]:
            del d[clip.actor][clip.event]
        if not d[clip.actor]:
            del d[clip.actor]
    change(draft, SELECTION, edit)


def move(draft, key, event):
    clip = find(draft.files, key)
    check(event in DIRECT, f"分组无效 / Invalid group: {event}")
    if event != clip.event:
        def edit(d):
            groups = d[clip.actor]
            groups[clip.event].remove(clip.file)
            if not groups[clip.event]:
                del groups[clip.event]
            groups.setdefault(event, []).append(clip.file)
        change(draft, SELECTION, edit)


def users(files, key):
    return [k for k, doc in table(files, LIBRARY).items() if any(r.get("sound") == key for r in doc.get("entries", []))]


def remove(draft, key):
    clip, used = find(draft.files, key), users(draft.files, key)
    check(not used, "鉴赏仍在使用 / Still used in the gallery of: " + ", ".join(used))
    unlist(draft, clip)
    if clip.file in draft.files:  # The file may have been deleted by hand.
        draft.drop(clip.file)
    note(draft, key, source=None, recheck=None)


def swap(draft, key, data, source=None):
    """New audio under the same event. Existing captions are flagged for another look."""
    clip = find(draft.files, key)
    seconds(data)
    if data == draft.files[clip.file]:
        return
    draft.put(clip.file, data)
    note(draft, key, recheck=True if users(draft.files, key) else None, **({"source": source} if source else {}))


def note(draft, key, **values):
    """Local remarks of one recording. None removes a value."""
    def edit(d):
        d.setdefault("version", 1)
        row = d.setdefault("recordings", {}).setdefault(key, {})
        for name, value in values.items():
            if value is None:
                row.pop(name, None)
            else:
                row[name] = value
        if not row:
            del d["recordings"][key]
        if not d["recordings"]:
            d.clear()
    change(draft, NOTES, edit)


def notes(files, key):
    return table(files, NOTES).get("recordings", {}).get(key, {})


def bring(draft, content, path):
    """Copy an existing selection.json with its gallery and recordings. Conflicts are refused, never merged."""
    path = Path(path)
    check(path.is_file() and not linked(path), f"需要普通文件 / A plain file is required: {path.name}")
    home, incoming = path.parent.resolve(), {}
    for actor, groups in decode(path.read_bytes()).items():
        for event, rels in groups.items():
            for rel in rels:
                check(isinstance(rel, str) and valid_name(rel) and ".." not in rel.split("/") and rel.split("/")[-2] == actor,
                      f"路径无效 / Invalid path: {rel}")
                file = home / rel
                check(file.is_file() and file.resolve() == file and file.stat().st_size <= 8 << 20, f"缺少录音或为链接 / Missing or linked recording: {rel}")
                incoming[sound_key(actor, file.stem)] = (actor, event, file.stem, file.read_bytes())
    present = {c.key: c for c in clips(draft.files)}
    count = 0
    for key, (actor, event, stem, data) in incoming.items():
        if key in present:
            check(draft.files[present[key].file] == data and present[key].event == event, f"同名录音不同 / Different recording with this name: {key}")
            continue
        add(draft, content, actor, event, stem, data)
        count += 1
    library = path.with_suffix(".library.json")
    if library.is_file():
        check(not linked(library), "不接受链接 / Links are not allowed")
        books = decode(library.read_bytes())
        own = table(draft.files, LIBRARY)
        for key, doc in books.items():
            check(key not in own or own[key] == doc, f"已有不同的鉴赏清单 / A different gallery exists: {key}")
        fresh = {k: v for k, v in books.items() if k not in own}
        if fresh:
            change(draft, LIBRARY, lambda d: d.update(fresh))
    return count


# Gallery

@dataclass
class Line:
    id: str
    category: str = "chat"
    sound: str = ""
    captions: dict = field(default_factory=lambda: dict.fromkeys(LOCALES, ""))
    triggers: list = field(default_factory=list)
    title: str = ""
    raw: dict = field(default_factory=dict)  # Stored row, so that unknown fields survive an edit.
    own: bool = True

    def row(self):
        result = dict(self.raw, id=self.id, category=self.category, sound=self.sound)
        result["captions"] = dict(self.raw.get("captions", {}), **{k: v.strip() if v != self.raw.get("captions", {}).get(k) else v
                                                                   for k, v in self.captions.items()})
        if self.triggers or "triggers" in self.raw:
            result["triggers"] = list(self.triggers)
        if self.title:
            result["title"] = self.title
        else:
            result.pop("title", None)
        return result


def mode(content, files, key):
    base = parents(decode(content["catalog/buffs.json"])).get(key)
    doc = table(files, LIBRARY).get(key)
    if doc is None:
        return "inherit"
    return doc.get("mode", "replace") if base else "replace"


def synced(files, key):
    return table(files, LIBRARY).get(key, {}).get("syncPools", False)


def gallery(content, files, key):
    own = {r["id"] for r in table(files, LIBRARY).get(key, {}).get("entries", [])}
    return [Line(k, r["category"], r["sound"], {lang: r["captions"].get(lang, "") for lang in LOCALES},
                 list(r.get("triggers", [])), r.get("title", ""), r, k in own)
            for k, r in lines(content, files, key).items()]


def save_gallery(draft, content, key, target, wanted, sync=False):
    """Store the complete visible list. Extend keeps only differences from the base design."""
    base = parents(decode(content["catalog/buffs.json"])).get(key)
    books = table(draft.files, LIBRARY)
    check(target in MODES and (base or target != "extend"), "鉴赏继承方式无效 / Invalid gallery mode")
    if target == "inherit":
        if key in books:
            change(draft, LIBRARY, lambda d: d.pop(key))
        return
    inherited = lines(content, draft.files, base) if base else {}
    doc = books.get(key, {})
    stored = {r["id"]: r for r in doc.get("entries", [])}
    rows = [line.row() for line in wanted]
    ids = [r["id"] for r in rows]
    check(len(set(ids)) == len(ids), "条目 ID 重复 / Duplicate line id")
    if target == "extend":
        kept = [i for i in inherited if i in ids]
        check(ids == kept + [i for i in ids if i not in inherited],
              "增改模式不能调整继承条目的顺序 / Inherited lines keep their order. Use an independent gallery")
        entries = [stored.get(i) if stored.get(i, {}).get("remove") else dict(id=i, remove=True) for i in inherited if i not in ids]
        entries += [r for r in rows if r["id"] in stored and not stored[r["id"]].get("remove") or r != inherited.get(r["id"])]
        place = {ident: n for n, ident in enumerate(stored)}
        entries.sort(key=lambda e: place.get(e["id"], len(place)))
        added = iter([r for r in rows if r["id"] not in inherited])  # Additions follow the visible order.
        entries = [e if e["id"] in inherited else next(added) for e in entries]
    else:
        entries = rows

    def edit(d):
        value = d.setdefault(key, dict(version=1))
        if target != value.get("mode", "replace"):
            value["mode"] = target
        if sync != value.get("syncPools", False):
            value["syncPools"] = sync
        value["entries"] = entries
    change(draft, LIBRARY, edit)


def orphans(content, files):
    """Galleries of designs that are gone from the content."""
    return sorted(table(files, LIBRARY).keys() - decode(content["catalog/plushies.json"]).keys())


def drop_orphans(draft, content):
    gone = orphans(content, draft.files)
    if gone:
        change(draft, LIBRARY, lambda d: [d.pop(k) for k in gone])
    return gone


def set_speaker(draft, key, actor):
    """Public content edit: whose recordings a design uses in addition to its own id."""
    check(not actor or ACTOR.fullmatch(actor), "说话人只能用小写字母、数字和下划线 / Use a-z, 0-9 and underscore")
    current = draft.json("catalog/speakers.json")
    if actor and current.get(key) != actor:
        draft.edit("catalog/speakers.json", lambda d: d.update({key: actor}))
    elif not actor and key in current:
        draft.edit("catalog/speakers.json", lambda d: d.pop(key))
