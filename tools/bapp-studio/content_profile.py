"""Student files in four languages. Shared wording is split before one student is changed."""
from dataclasses import dataclass, field

from content_json import decode
from content_rules import FILE, KEY, LOCALES, PROFILE_ROWS, merge_profile, parents
from content_store import check

FIELDS = ("club", "job", "year", "age", "birthday", "height", "hobby")
SECTIONS = ("story", "sensei")
STANDARD = [("fields", k) for k in FIELDS] + [("sections", k) for k in SECTIONS]
MODES = ("inherit", "extend", "replace")
BLANK = dict.fromkeys(LOCALES, "")


@dataclass
class Row:
    section: str
    id: str
    label: str = ""            # Language key. Empty for a new custom row.
    value: str = ""            # Language key. Empty until the row is saved.
    texts: dict = field(default_factory=lambda: dict(BLANK))
    titles: dict = field(default_factory=lambda: dict(BLANK))
    own: bool = True           # Stored in this design's file, not inherited.
    everyone: bool = False     # Change the shared wording for all of its users.

    @property
    def blank(self):
        return not any(t.strip() for t in self.texts.values())


def path(key):
    return f"profiles/{key}.json"


def student(files, key):
    return parents(decode(files["catalog/buffs.json"])).get(key, "")


def merged(files, key):
    """Effective rows by section and id, exactly as the game resolves them."""
    base = student(files, key)
    inherited = merged(files, base) if base else {}
    return merge_profile(path(key), decode(files[path(key)]), inherited, set()) if path(key) in files else inherited


def usage(files):
    """Language key -> designs whose own file refers to it, as value or label."""
    users = {}
    for name, data in files.items():
        if name.startswith("profiles/"):
            doc = decode(data)
            for section in PROFILE_ROWS:
                for row in doc.get(section, []):
                    for part in ("label", "value"):
                        if part in row:
                            users.setdefault(row[part], set()).add(name[9:-5])
    return users


def mode(files, key):
    if path(key) not in files:
        return "inherit" if student(files, key) else "replace"
    return decode(files[path(key)]).get("mode", "replace") if student(files, key) else "replace"


def rows(files, key):
    labels = {lang: decode(files[f"locales/{lang}.json"]) for lang in LOCALES}
    doc = decode(files[path(key)]) if path(key) in files else {}
    own = {(s, r["id"]) for s in PROFILE_ROWS for r in doc.get(s, [])}
    text = lambda name: {lang: labels[lang].get(name, "") for lang in LOCALES}
    return [Row(section, ident, row["label"], row["value"], text(row["value"]), text(row["label"]),
                (section, ident) in own)
            for section, entries in merged(files, key).items() for ident, row in entries.items()]


def template(files, present=()):
    """Blank standard rows. Studio never fills in facts about a student."""
    labels = {lang: decode(files[f"locales/{lang}.json"]) for lang in LOCALES}
    taken = {(r.section, r.id) for r in present}
    return [Row(section, ident, FILE + ident, titles={lang: labels[lang].get(FILE + ident, ident) for lang in LOCALES})
            for section, ident in STANDARD if (section, ident) not in taken
            and all(FILE + ident in table for table in labels.values())]


def dedicated(name, key):
    """Only keys named after the design are its own. Others may also serve the Mod's interface."""
    return name.startswith(FILE) and name.endswith("." + key) and len(name) > len(FILE) + len(key) + 1


def new_key(labels, stem, key):
    name, serial = f"{FILE}{stem}.{key}", 1
    while any(name in table for table in labels.values()):
        serial += 1
        name = f"{FILE}{stem}{serial}.{key}"
    check(KEY.fullmatch(name), f"语言键过长或无效 / Invalid language key: {name}")
    return name


def clean(texts, where):
    result = {lang: texts.get(lang, "").strip() for lang in LOCALES}
    for lang, text in result.items():
        check(text, f"{where}: 缺少译文 / Missing translation: {lang}")
        check(not any(ord(c) < 32 for c in text), f"{where}: 请写成一行 / Use a single line: {lang}")
    return result


def write_texts(draft, name, texts):
    for lang in LOCALES:
        draft.edit(f"locales/{lang}.json", lambda d: d.update({name: texts[lang]}))


def drop_texts(draft, names, key):
    """Remove wording that belonged to this design alone and is referenced by no student file any more."""
    used = usage(draft.files)
    gone = [n for n in names if dedicated(n, key) and n not in used]
    for lang in LOCALES if gone else ():
        draft.edit(f"locales/{lang}.json", lambda d: [d.pop(n, None) for n in gone])


def referenced(files, key):
    if path(key) not in files:
        return set()
    doc = decode(files[path(key)])
    return {row[part] for s in PROFILE_ROWS for row in doc.get(s, []) for part in ("label", "value") if part in row}


def save(draft, key, target, wanted):
    """Store the wanted rows of one design. target is one of MODES, wanted the complete visible list."""
    files, base = draft.files, student(draft.files, key)
    check(target in MODES and (base or target == "replace"), "资料继承方式无效 / Invalid inheritance mode")
    before = referenced(files, key)
    if target == "inherit":
        if path(key) in files:
            draft.drop(path(key))
            drop_texts(draft, before, key)
        return
    doc = decode(files[path(key)]) if path(key) in files else dict(version=1)
    current = {(r.section, r.id): r for r in rows(files, key)}
    inherited = merged(files, base) if base else {}
    users = usage(files)
    wanted = [r for r in wanted if not (r.blank and not r.value)]
    seen = set()
    for row in wanted:
        where = f"{key} · {row.id}"
        check(row.section in PROFILE_ROWS and KEY.fullmatch(row.id) and row.id != "cv", f"条目 ID 无效 / Invalid row id: {row.id}")
        check((row.section, row.id) not in seen, f"条目 ID 重复 / Duplicate row id: {row.id}")
        seen.add((row.section, row.id))
        old = current.get((row.section, row.id))
        labels = {lang: draft.json(f"locales/{lang}.json") for lang in LOCALES}
        if not old or row.texts != old.texts or not row.value:
            texts = clean(row.texts, where)
            alone = dedicated(row.value, key) and users.get(row.value, set()) <= {key}
            if not row.value or not (alone or row.everyone):
                row.value = new_key(labels, "bio" if row.id == "story" else row.id, key)
            write_texts(draft, row.value, texts)
        if not row.label or old and row.titles != old.titles:
            titles = clean(row.titles, where)
            check(not row.label or dedicated(row.label, key), f"{where}: 标准标题不能单独改写 / Standard titles are shared")
            row.label = row.label or new_key(labels, "label." + row.id, key)
            write_texts(draft, row.label, titles)

    result = {}
    for section, limit in PROFILE_ROWS.items():
        stored = {r["id"]: r for r in doc.get(section, [])}
        entries, visible = [], [r for r in wanted if r.section == section]
        parent = inherited.get(section, {})
        if target == "extend":
            kept = {r.id for r in visible}
            order = [i for i in parent if i in kept] + [r.id for r in visible if r.id not in parent]
            check(order == [r.id for r in visible], "增改模式不能调整继承条目的顺序 / Inherited rows keep their order. Use an independent file")
            entries = [dict(id=i, remove=True) for i in parent if i not in kept]
        for row in visible:
            same = target == "extend" and row.id in parent and (
                parent[row.id]["label"], parent[row.id]["value"]) == (row.label, row.value)
            if same and row.id not in stored:
                continue
            entry = {k: v for k, v in stored.get(row.id, {}).items() if k != "remove"}
            entry.update(id=row.id, label=row.label, value=row.value)
            entries.append(entry)
        if target == "extend":
            # Keep the stored order so that an untouched file stays byte for byte the same.
            place = {ident: n for n, ident in enumerate(stored)}
            entries.sort(key=lambda e: place.get(e["id"], len(place)))
            shown = {e["id"]: e for e in entries}
            added = iter([shown[r.id] for r in visible if r.id not in parent])  # Additions follow the visible order.
            entries = [e if e["id"] in parent else next(added) for e in entries]
        check(len(entries) <= limit, f"{section}: 最多 {limit} 行 / limit {limit}")
        result[section] = entries

    def change(value):
        if target != value.get("mode", "replace"):
            value["mode"] = target
        for section, entries in result.items():
            if entries or section in value:
                value[section] = entries
    if path(key) in files:
        draft.edit(path(key), change)
    else:
        change(doc)
        draft.put(path(key), doc)
    drop_texts(draft, before, key)


def affected(files, key):
    """Designs that show this design's file through inheritance."""
    family = parents(decode(files["catalog/buffs.json"]))
    return [k for k, base in family.items() if base == key and mode(files, k) != "replace"]
