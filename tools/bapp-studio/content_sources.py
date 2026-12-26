"""Where models and motions came from. Local notes in the private folder, never part of the content."""
from datetime import date
import hashlib
from pathlib import Path

import content_voice as voice
from content_voice import SOURCES, Vault, change, table


def key(kind, name):
    return f"{kind}/{name}"


def entry(file):
    """File name only. The folder it came from is nobody's business."""
    file = Path(file)
    return dict(file=file.name, sha256=hashlib.sha256(file.read_bytes()).hexdigest(), imported=date.today().isoformat())


def read(vault):
    return table(vault.files, SOURCES).get("items", {})


def update(draft, rows):
    """rows: key -> changed values. Empty values are removed, other remarks stay."""
    def edit(d):
        d.setdefault("version", 1)
        items = d.setdefault("items", {})
        for name, values in rows.items():
            item = items.setdefault(name, {})
            item.update({k: v for k, v in values.items() if v})
            for k in [k for k, v in values.items() if not v]:
                item.pop(k, None)
            if not item:
                del items[name]
        if not items:
            d.clear()
    change(draft, SOURCES, edit)


def record(space, rows):
    """Remember imported files right after their content was saved."""
    vault = Vault(space)
    draft = vault.draft()
    update(draft, rows)
    if draft.files != vault.files:
        vault.plan(draft, voice.SOURCE_KIND).commit()
