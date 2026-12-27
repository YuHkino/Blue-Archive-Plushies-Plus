"""Student files, unlock rules and sewing costs."""
from pathlib import Path
import sys
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parent))
from test_content_author import Base, EditorTests as _EditorTests

import content_acquire as acquire
import content_author as author
import content_forms as forms
import content_profile as profile
import editor
from content_json import decode
from content_rules import FILE, LOCALES, effective
from main import Window

TEXTS = {lang: "text " + lang for lang in LOCALES}


class ProfileTests(Base):
    def setUp(self):
        super().setUp()
        # Both students share one club wording, as most real students do, plus one interface string.
        draft = self.space.draft()
        for key in ("alice", "bob"):
            draft.edit(f"profiles/{key}.json", lambda d: d["fields"][0].update(value=FILE + "same", future=1))
        for lang in LOCALES:
            draft.edit(f"locales/{lang}.json", lambda d: d.update({FILE + "same": "Same " + lang, FILE + "play": "Play"}))
        self.space.plan(draft).commit()
        self.before = self.space.files

    def save(self, key, mode, change=lambda rows: None):
        draft = self.space.draft()
        rows = profile.rows(draft.files, key)
        rows = change(rows) or rows
        profile.save(draft, key, mode, rows)
        return self.valid(self.space.plan(draft))

    def table(self, plan, lang="ko_kr"):
        return decode(plan.after[f"locales/{lang}.json"])

    def test_unchanged_rows_change_nothing(self):
        for key in ("alice", "alice-ii", "bob", "carol"):
            with self.subTest(key), self.assertRaisesRegex(ValueError, "No changes"):
                self.save(key, profile.mode(self.space.files, key))

    def test_shared_wording_is_split_for_one_student(self):
        plan = self.save("bob", "replace", lambda rows: rows[0].texts.update(TEXTS))
        self.assertEqual(set(plan.delta), {"profiles/bob.json", *(f"locales/{lang}.json" for lang in LOCALES)})
        row = decode(plan.after["profiles/bob.json"])["fields"][0]
        self.assertEqual(row["future"], 1)
        for lang in LOCALES:
            self.assertEqual(self.table(plan, lang)[row["value"]], TEXTS[lang])
            self.assertEqual(self.table(plan, lang)[FILE + "same"], "Same " + lang)
        self.assertEqual(profile.rows(plan.after, "alice"), profile.rows(self.before, "alice"))

    def test_shared_wording_can_change_for_everyone(self):
        def change(rows):
            rows[0].texts.update(TEXTS)
            rows[0].everyone = True
        plan = self.save("bob", "replace", change)
        self.assertNotIn("profiles/bob.json", plan.delta)
        self.assertEqual(profile.rows(plan.after, "alice")[0].texts, TEXTS)

    def test_own_wording_is_edited_in_place_and_removed_with_its_row(self):
        plan = self.save("bob", "replace", lambda rows: rows[1].texts.update(TEXTS))
        self.assertNotIn("profiles/bob.json", plan.delta)
        plan = self.save("bob", "replace", lambda rows: [rows[0], rows[2]])
        for lang in LOCALES:
            gone = decode(self.before[f"locales/{lang}.json"]).keys() - self.table(plan, lang).keys()
            self.assertEqual(gone, {FILE + "age.bob"})  # Interface text and shared titles stay.

    def test_missing_or_unsafe_text_is_refused(self):
        for value, reason in (("", "Missing translation: ja_jp"), ("a\nb", "single line")):
            with self.assertRaisesRegex(ValueError, reason):
                self.save("bob", "replace", lambda rows: rows[1].texts.update(ja_jp=value))
        for row in (profile.Row("fields", "cv", texts=TEXTS, titles=TEXTS), profile.Row("fields", "age", texts=TEXTS, titles=TEXTS),
                    profile.Row("fields", "extra", texts=TEXTS)):
            with self.assertRaises(ValueError):
                self.save("bob", "replace", lambda rows: rows + [row])

    def test_variant_extends_without_copying(self):
        def change(rows):
            rows[1].texts.update(TEXTS)
            return rows[:2] + [profile.Row("fields", "extra", texts=dict(TEXTS), titles=dict(TEXTS))]
        plan = self.save("alice-ii", "extend", change)
        doc = decode(plan.after["profiles/alice-ii.json"])
        self.assertEqual([r["id"] for r in doc["fields"]], ["age", "extra"])
        self.assertEqual(doc["sections"], [dict(id="story", remove=True)])
        self.assertEqual(profile.rows(plan.after, "alice"), profile.rows(self.before, "alice"))
        self.assertEqual(effective(plan.after)["alice-ii"]["profile"], dict(fields=["club", "age", "extra"], sections=[]))
        plan.commit()
        with self.assertRaisesRegex(ValueError, "order"):
            self.save("alice-ii", "extend", lambda rows: rows[1::-1] + rows[2:])
        with self.assertRaisesRegex(ValueError, "No changes"):
            self.save("alice-ii", "extend")
        self.assertEqual(self.save("alice-ii", "inherit").after, self.before)

    def test_new_student_starts_blank(self):
        self.plan(self.row("dana", copy="bob")).commit()
        rows = profile.template(self.space.files)
        self.assertTrue(rows and all(r.blank for r in rows))
        draft = self.space.draft()
        rows[1].texts = dict(TEXTS)
        profile.save(draft, "dana", "replace", rows)
        plan = self.valid(self.space.plan(draft))
        self.assertEqual([r["id"] for r in decode(plan.after["profiles/dana.json"])["fields"]], [rows[1].id])
        plan.commit()
        draft = self.space.draft()
        author.remove(draft, "dana", False)
        self.assertEqual(self.space.plan(draft).after, self.before)  # Its own wording leaves with it.


class AcquireTests(Base):
    def test_rules(self):
        cases = [dict(trigger=t) for t in ("paper", "dance", "snow", "minecart")]
        cases += [dict(trigger="offhand", item="minecraft:map"), dict(trigger="biomes", count=32), dict(trigger="explosion", radius=1)]
        for rule in cases:
            draft = self.space.draft()
            acquire.set_rule(draft, "carol", rule)
            if draft.files != self.before:
                self.assertEqual(effective(self.valid(self.space.plan(draft)).after)["carol"]["unlock"], rule)
        draft = self.space.draft()
        acquire.set_rule(draft, "alice-ii", None)
        view = effective(self.valid(self.space.plan(draft)).after)["alice-ii"]
        self.assertEqual((view["unlock"], view["explicitUnlock"]), (dict(trigger="dance"), False))
        for key, rule in (("bob", dict(trigger="paper")), ("carol", dict(trigger="biomes", count=0)),
                          ("carol", dict(trigger="offhand", item="minecraft:air")), ("carol", dict(trigger="offhand", item="mod:x"))):
            with self.assertRaises(ValueError):
                acquire.set_rule(self.space.draft(), key, rule)

    def test_press_rules_fail_closed(self):
        rule = dict(trigger="press", match="any", conditions=["music", "snow", "rain", "night"])
        for invalid in (dict(match="one"), dict(conditions=[]), dict(conditions=["rain", "rain"]),
                        dict(conditions=["sun"]), dict(conditions=["offhand"]), dict(item="minecraft:map"),
                        dict(conditions=["offhand"], item="minecraft:air"), dict(extra="unexpected")):
            with self.assertRaises(ValueError):
                acquire.set_rule(self.space.draft(), "carol", rule | invalid)
        draft = self.space.draft()
        acquire.set_rule(draft, "carol", rule)
        self.assertEqual(set(self.space.plan(draft).delta), {"content.json", "catalog/variant_unlocks.json"})
        acquire.set_rule(draft, "carol", None)
        self.assertEqual(draft.json("content.json")["requires"]["variant_unlocks"], 2)
        self.assertEqual(draft.json("catalog/variant_unlocks.json")["version"], 2)

    def test_costs(self):
        cost = [dict(item="minecraft:diamond", count=1), dict(tag="minecraft:wool", count=64)]
        draft = self.space.draft()
        acquire.set_cost(draft, "bob", cost)
        plan = self.valid(self.space.plan(draft))
        self.assertEqual(effective(plan.after)["bob"]["sewing"], cost)
        self.assertEqual(effective(plan.after)["carol"], effective(self.before)["carol"])
        plan.commit()
        draft = self.space.draft()
        self.assertNotIn("bob", acquire.default_users(draft))
        acquire.set_cost(draft, None, cost[::-1])
        self.assertEqual(effective(self.space.plan(draft).after)["alice"]["sewing"], cost[::-1])
        draft = self.space.draft()
        acquire.set_cost(draft, "bob", None)
        self.assertFalse(effective(self.space.plan(draft).after)["bob"]["explicitSewing"])
        for bad in (cost[:1], [cost[0], dict(item="minecraft:air", count=1)], [cost[0], dict(item="Bad Name", count=1)]):
            with self.assertRaises(ValueError):
                acquire.set_cost(self.space.draft(), "bob", bad)
        self.assertEqual([acquire.identifier(v) for v in ("map", " #minecraft:wool ", "a:b", "")], ["minecraft:map", "minecraft:wool", "a:b", ""])


class FormTests(Base):
    accept = _EditorTests.accept

    def setUp(self):
        super().setUp()
        self.w = Window(self.space.root)
        self.w.message = lambda *a: None
        self.addCleanup(self.w.close)
        self.addCleanup(lambda: self.w.timer.stop())

    def files(self):
        return self.w.project.workspace.files

    def test_profile_form(self):
        form = forms.ProfileForm(self.w, "bob")
        self.assertFalse(form.dirty)
        form.list.setCurrentRow(1)
        for lang in LOCALES:
            form.texts[lang].setPlainText(TEXTS[lang])
        form.move_row(-1)
        self.accept(form)
        self.assertEqual([r.id for r in profile.rows(self.files(), "bob")], ["age", "club", "story"])
        self.assertEqual(profile.rows(self.files(), "carol")[0].texts, TEXTS)
        self.assertEqual(self.w.current.id, "bob")

    def test_variant_form_modes(self):
        form = forms.ProfileForm(self.w, "alice-ii")
        self.assertEqual(form.target, "inherit")
        self.assertFalse(form.texts["zh_cn"].isEnabled() or form.add_btn.isEnabled())
        form.mode.setCurrentIndex(form.mode.findData("extend"))
        form.list.setCurrentRow(1)
        for lang in LOCALES:
            form.texts[lang].setPlainText(TEXTS[lang])
        for mode in ("inherit", "extend"):
            form.mode.setCurrentIndex(form.mode.findData(mode))
        self.assertEqual(form.rows[1].texts, TEXTS)  # Previewing the shared file does not lose edits.
        self.accept(form)
        self.assertEqual(profile.rows(self.files(), "alice-ii")[1].texts, TEXTS)
        self.assertNotEqual(profile.rows(self.files(), "alice")[1].texts, TEXTS)

    def test_custom_row_and_limits(self):
        form = forms.ProfileForm(self.w, "bob")
        with patch.object(forms.QInputDialog, "getText", return_value=("likes", True)):
            form.add_custom("fields")
            self.assertEqual(form.rows[2].id, "likes")
            form.add_custom("fields")
        self.assertTrue(form.error.text())
        for lang in LOCALES:
            form.titles[lang].setText("Likes")
            form.texts[lang].setPlainText(TEXTS[lang])
        self.accept(form)
        self.assertEqual(profile.rows(self.files(), "bob")[2].titles["en_us"], "Likes")

    def test_press_controls_roundtrip(self):
        form = forms.AcquireForm(self.w, "carol")
        form.trigger.setCurrentIndex(form.trigger.findData("press"))
        form.options["night"].setChecked(True)
        form.options["offhand"].setChecked(True)
        form.item.setText("map")
        self.accept(form)
        rule = dict(trigger="press", match="all", conditions=["night", "offhand"], item="minecraft:map")
        self.assertEqual(effective(self.files())["carol"]["unlock"], rule)
        self.assertEqual(forms.AcquireForm(self.w, "carol").rule(), rule)

    def test_acquire_form(self):
        form = forms.AcquireForm(self.w, "carol")
        self.assertFalse(form.rule_default.isChecked())
        form.trigger.setCurrentIndex(form.trigger.findData("offhand"))
        form.item.setText("map")
        form.cost_default.setChecked(False)
        form.cost.rows[0][1].setText("white_wool")
        form.cost.rows[0][0].setCurrentIndex(0)
        self.accept(form)
        view = effective(self.files())["carol"]
        self.assertEqual(view["unlock"], dict(trigger="offhand", item="minecraft:map"))
        self.assertEqual(view["sewing"][0], dict(item="minecraft:white_wool", count=2))
        form = forms.AcquireForm(self.w, "carol")
        form.rule_default.setChecked(True)
        form.cost_default.setChecked(True)
        self.accept(form)
        view = effective(self.files())["carol"]
        self.assertFalse(view["explicitUnlock"] or view["explicitSewing"])
        self.assertFalse(forms.AcquireForm(self.w, "bob").variant)

    def test_default_cost_form(self):
        form = forms.DefaultCostForm(self.w)
        form.cost.rows[0][2].setValue(5)
        self.accept(form)
        self.assertEqual(effective(self.files())["alice"]["sewing"][0]["count"], 5)

    def test_cancel_and_invalid_input_write_nothing(self):
        form = forms.AcquireForm(self.w, "carol")
        form.trigger.setCurrentIndex(form.trigger.findData("offhand"))
        form.item.setText("air")
        form.review()
        self.assertTrue(form.error.text())
        form.item.setText("map")
        with patch.object(editor, "confirm", return_value=False):
            form.review()
        self.w.refresh()
        self.assertEqual(self.files(), self.before)

    def test_inspector_shows_and_translates(self):
        for language in (1, 0):
            self.w.switch_language(language)
            self.w.jump("carol")
            rows, unlock, cost = forms.summary(self.w.project, "carol", self.w.bi, self.w.locale_id)
            self.assertEqual(len(rows), 3)
            self.assertIn("minecraft:string", cost)
            self.assertTrue(unlock)


del _EditorTests  # Avoid running the imported class twice.

if __name__ == "__main__":
    unittest.main()
