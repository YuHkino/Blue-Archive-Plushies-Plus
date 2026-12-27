"""Run on a public export in a fresh directory. Does not import target scripts."""
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from content_acquire import set_rule
from content_forms import AcquireForm
from content_json import decode
from content_store import Workspace, load
from main import QApplication, Window, theme
from PySide6.QtWidgets import QScrollArea
from unlock_catalog import CAT

TABLE = "catalog/variant_unlocks.json"


def event(action, value=None, mode="all", **filters):
    rule = dict(trigger="event", action=action)
    if value is not None:
        rule["value"] = value
    if filters:
        rule.update(match=mode, conditions=filters)
    return rule


CASES = [
    event("ride", "minecart", time="night"),
    event("ride", "watercraft", time="night", weather="rain", biome_tag="minecraft:is_ocean",
          moving=True, passenger=True),
    event("ride", "strider", dimension="minecraft:the_nether"),
    event("glide", min_y=120, max_y=300),
    event("eat", "minecraft:apple"),
    event("drink", "minecraft:milk_bucket"),
    event("tame", "minecraft:wolf"),
    event("press", disc="minecraft:music_disc_cat", neighbor=True, pinned=True),
    event("bond", 4, "any", time="night", weather="rain"),
    event("rescue", sky="open"),
]


def run(source, out):
    app = QApplication([])
    app.setStyle("Fusion")
    out.mkdir(parents=True)
    space = Workspace.create(out / "work", source)
    keys = list(space.draft().json(TABLE)["rules"])
    assert space.writable and len(keys) >= 2
    window = Window(space.root)
    window.timer.stop()
    for key in keys:
        form = AcquireForm(window, key)
        draft = space.draft()
        form.edit(draft)
        assert draft.files == space.files
        form.close()
    space.export(out / "v1")
    assert load(out / "v1") == load(source)
    draft = space.draft()
    old = dict(trigger="press", match="any", conditions=["night", "music"])
    set_rule(draft, keys[-1], old)
    space.plan(draft).commit()
    space.export(out / "v2")
    assert space.draft().json(TABLE)["version"] == 2
    for index in range(0, len(CASES), len(keys) - 1):
        group = CASES[index:index + len(keys) - 1]
        draft = space.draft()
        for key, row in zip(keys, group):
            set_rule(draft, key, row)
        plan = space.plan(draft)
        assert set(plan.delta) == ({TABLE} if index else {TABLE, "content.json"})
        plan.commit()
        assert space.draft().json(TABLE)["rules"][keys[-1]] == old
        space.export(out / f"events{index}")
        assert window.open_project(space.root)
        window.timer.stop()
        for key, row in zip(keys, group):
            form = AcquireForm(window, key)
            assert form.rule() == row
            assert all(h.text() and "%s" not in h.text() for h in form.hints.values())
            draft = space.draft()
            form.edit(draft)
            assert draft.files == space.files
            form.close()
        if index == 0:
            for lang in (0, 1):
                window.language.setCurrentIndex(lang)
                for dark in (False, True):
                    if window.dark != dark:
                        theme(window, True)
                    form = AcquireForm(window, keys[1])
                    form.json_toggle.setChecked(True)
                    form.show()
                    app.processEvents()
                    assert all(not area.horizontalScrollBar().maximum() for area in form.findChildren(QScrollArea))
                    assert form.grab().save(str(out / f"preview-{lang}-{dark}.png"))
                    form.close()
    draft = space.draft()
    before = draft.json(TABLE)["rules"].copy()
    set_rule(draft, keys[0], None)
    space.plan(draft).commit()
    before.pop(keys[0])
    assert space.draft().json(TABLE) == dict(version=3, rules=before)
    space.export(out / "reset")
    window.close()
    print("OK", len(CASES), "events", len(CAT["labels"]), "languages", out)


if __name__ == "__main__":
    run(*(Path(s).resolve() for s in sys.argv[1:]))
