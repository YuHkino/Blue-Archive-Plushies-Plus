"""Portable unlock editor regression. No target code or real workspace needed."""
import json
from unittest.mock import patch

from test_content_author import Base
from content_acquire import set_rule
from content_forms import AcquireForm
from content_json import decode
from content_rules import LOCALES, unlock_error
from main import Window
from unlock_catalog import CAT, EVENT, allowed, hint
from unlock_ui import Events, SAMPLES

TABLE = "catalog/variant_unlocks.json"
RIDE = dict(trigger="event", action="ride", value="watercraft", match="all",
            conditions=dict(time="night", weather="rain", biome_tag="minecraft:is_ocean"))


def sample(spec):
    kind = spec["type"]
    if kind == "integer":
        return spec["minimum"]
    if kind == "enum":
        return spec["values"][0]
    if kind == "flag":
        return True
    return "minecraft:" + SAMPLES[kind].split()[0]


class EventTests(Base):
    def test_catalog_and_controls(self):
        for action, spec in EVENT["actions"].items():
            row = dict(trigger="event", action=action)
            if "value" in spec:
                row.update(value=sample(spec["value"]))
            self.assertFalse(unlock_error(row))
            for key, field in allowed(action).items():
                rule = dict(row, match="any", conditions={key: sample(field)})
                self.assertFalse(unlock_error(rule))
                for lang in LOCALES:
                    self.assertNotIn("%s", hint(rule, lang, "Base"))
            panel = Events(lambda zh, en: en, row, lambda *_: None)
            self.assertEqual(panel.rule(), row)
            self.assertEqual({panel.pick.itemData(i) for i in range(panel.pick.count())}, set(allowed(action)))
            panel.deleteLater()
        for mount in EVENT["actions"]["ride"]["value"]["values"]:
            self.assertFalse(unlock_error(dict(RIDE, value=mount)))
        for lang in LOCALES:
            for key in CAT["events"]:
                self.assertTrue(CAT["labels"][lang]["press_all" if key == "press" else key])

    def test_negative(self):
        for version in (1, 2, 4, True, 3.0):
            self.assertTrue(unlock_error(RIDE, version))
        for bad in [dict(action="unknown"), dict(action="fish"), dict(match="none"),
                    dict(value="train"), dict(unknown=True), dict(conditions=[]),
                    dict(conditions={}), dict(conditions=dict(time="unknown")),
                    dict(conditions=dict(moon=True)), dict(conditions=dict(min_y=1.5)),
                    dict(conditions=dict(moon=8)), dict(conditions=dict(max_light=16)),
                    dict(conditions=dict(max_y=1, min_y=2)), dict(conditions=dict(min_light=4, max_light=3)),
                    dict(conditions=dict(moving=False)), dict(conditions=dict(driver=1)),
                    dict(conditions=dict(biome_tag="#minecraft:is_ocean")),
                    dict(conditions=dict(below="minecraft:air")),
                    dict(conditions=dict(time="day", moon=0, moving=True, powder=True, driver=True, passenger=True))]:
            self.assertTrue(unlock_error(RIDE | bad), bad)
        for action in EVENT["actions"]:
            for key in EVENT["filters"].keys() - allowed(action).keys():
                row = dict(trigger="event", action=action, match="all",
                           conditions={key: sample(EVENT["filters"][key])})
                if "value" in EVENT["actions"][action]:
                    row["value"] = sample(EVENT["actions"][action]["value"])
                self.assertTrue(unlock_error(row), row)
        with self.assertRaises(ValueError):
            decode(b'{"conditions":{"time":"night","time":"day"}}')

    def test_dynamic_form(self):
        panel = Events(lambda zh, en: zh, RIDE, lambda *_: None)
        self.assertEqual(panel.rule(), RIDE)
        panel.remove("weather")
        for key in ("driver", "moving", "passenger"):
            panel.pick.setCurrentIndex(panel.pick.findData(key))
            panel.append()
            self.assertEqual(panel.pick.findData(key), -1)
        self.assertFalse(panel.add.isEnabled())
        panel.match.setCurrentIndex(panel.match.findData("any"))
        original = panel.rule()
        self.assertEqual(original["match"], "any")
        panel.action.setCurrentIndex(panel.action.findData("press"))
        self.assertNotIn("conditions", panel.rule())
        panel.action.setCurrentIndex(panel.action.findData("ride"))
        self.assertEqual(panel.rule(), original)

    def test_legacy_material_and_upgrade(self):
        w = Window(self.space.root)
        self.addCleanup(w.close)
        w.timer.stop()
        space = w.project.workspace
        for key in w.project.dolls:
            form = AcquireForm(w, key)
            draft = space.draft()
            form.edit(draft)
            self.assertEqual(draft.files, space.files)
        form = AcquireForm(w, "carol")
        form.cost_default.setChecked(False)
        form.cost.rows[0][2].setValue(7)
        draft = space.draft()
        form.edit(draft)
        self.assertEqual(set(space.plan(draft).delta), {"catalog/sewing.json"})
        form.trigger.setCurrentIndex(form.trigger.findData("event"))
        form.events.action.setCurrentIndex(form.events.action.findData("ride"))
        form.events.value.setCurrentIndex(form.events.value.findData("minecart"))
        form.events.pick.setCurrentIndex(form.events.pick.findData("time"))
        form.events.append()
        time = form.events.rows["time"][1]
        time.setCurrentIndex(time.findData("night"))
        self.assertEqual(json.loads(form.raw.toPlainText()), form.rule())
        with patch("editor.confirm", return_value=False) as confirm:
            form.review()
            confirm.assert_called_once()
        self.assertEqual(space.read(), self.before)
        draft = space.draft()
        form.edit(draft)
        space.plan(draft).commit()
        self.assertEqual(AcquireForm(w, "carol").rule(), form.rule())
        self.assertEqual(space.draft().json("content.json")["requires"]["variant_unlocks"], 3)

    def test_add_variant_and_reset(self):
        model = self.model()
        self.valid(self.plan(self.row("dana", file=model, school="arius"),
                             self.row("dana-ii", file=model, kind="variant", parent="dana"))).commit()
        draft = self.space.draft()
        with self.assertRaises(ValueError):
            set_rule(draft, "dana", RIDE)
        self.assertNotIn("dana-ii", draft.json(TABLE)["rules"])
        other = draft.json(TABLE)["rules"].copy()
        for rule in (dict(trigger="press", match="any", conditions=["night", "snow"]), RIDE, None):
            draft = self.space.draft()
            set_rule(draft, "dana-ii", rule)
            self.valid(self.space.plan(draft)).commit()
        self.assertEqual(self.space.draft().json(TABLE), dict(version=3, rules=other))

    def test_external_unknown_semantics(self):
        for update in (dict(version=4), dict(rules={"carol": RIDE | {"extra": True}}, version=3),
                       dict(rules={"carol": dict(trigger="unknown")})):
            raw = decode(self.before[TABLE]) | update
            manifest = decode(self.before["content.json"])
            manifest["requires"]["variant_unlocks"] = raw["version"]
            (self.space.content / "content.json").write_text(json.dumps(manifest), "utf8")
            (self.space.content / TABLE).write_text(json.dumps(raw), "utf8")
            self.space.reload()
            self.assertFalse(self.space.writable)
            with self.assertRaises(ValueError):
                self.space.export(self.home / "blocked")

    def test_v3_material_only_and_inherited_reset(self):
        draft = self.space.draft()
        set_rule(draft, "carol", RIDE)
        set_rule(draft, "alice-ii", None)
        self.valid(self.space.plan(draft)).commit()
        window = Window(self.space.root)
        self.addCleanup(window.close)
        window.timer.stop()
        for key in ("carol", "alice-ii"):
            form = AcquireForm(window, key)
            form.cost_default.setChecked(False)
            form.cost.rows[0][2].setValue(11)
            draft = self.space.draft()
            form.edit(draft)
            self.assertEqual(set(self.space.plan(draft).delta), {"catalog/sewing.json"})
            self.assertEqual(draft.files[TABLE], self.space.files[TABLE])
            if key == "carol":
                form.rule_default.setChecked(True)
                form.edit(draft)
                self.assertNotIn(key, draft.json(TABLE)["rules"])
                self.assertEqual(draft.json(TABLE)["version"], 3)
            form.dirty = False
            form.close()
