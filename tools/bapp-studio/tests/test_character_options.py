"""School assignments and texture material choices in isolated resource copies."""
import json
from pathlib import Path
import unittest
from unittest.mock import patch

from PySide6.QtCore import QSettings

import test_author
import test_browser
import author
import editor
import removal
import storage
from main import QApplication, ROOT, Window
from project import load


class CharacterOptionsTest(unittest.TestCase):
    plan = test_author.AuthorTest.plan
    model = test_author.AuthorTest.model
    make_schema_one = test_author.AuthorTest.make_schema_one

    @classmethod
    def setUpClass(cls):
        cls.app = QApplication.instance() or QApplication([])

    def setUp(self):
        self.root = test_browser.BrowserTest.fixture(self)
        self.p = load(self.root)
        self.d = next(d for d in self.p.ordered() if not d.parent)
        self.row = author.draft(self.p, self.d)
        self.before = storage.snapshot(self.root)

    def window(self):
        w = Window(self.root, QSettings(str(self.root / "test.ini"), QSettings.Format.IniFormat))
        self.addCleanup(w.close)
        w.jump(self.d.id)
        return w

    def test_school_save_restore_and_unrelated_entries(self):
        self.make_schema_one()
        path = self.p.resources / author.SCHOOLS
        other = next(d.id for d in self.p.ordered() if not d.parent and d.id != self.d.id)
        path.write_text(json.dumps({other: "millennium"}) + "\n", encoding="utf8")
        self.before = storage.snapshot(self.root)
        self.row["school"] = "abydos"
        plan = self.plan()
        self.assertEqual(set(plan.delta), {"src/main/resources/" + author.SCHOOLS})
        backup = plan.commit()
        result = load(self.root)
        self.assertEqual(result.schools, {other: "millennium", self.d.id: "abydos"})
        storage.restore(self.root, backup).commit()
        self.assertEqual(storage.snapshot(self.root), self.before)

    def test_new_base_school_and_variant_inheritance(self):
        self.make_schema_one()
        row = self.model()
        row.update(parent="", school="arius")
        self.plan(row).commit()
        result = load(self.root)
        self.assertEqual(result.schools[row["id"]], "arius")
        self.assertFalse(result.issues)

    def test_new_base_school_delete_restore(self):
        self.make_schema_one()
        row = self.model()
        row.update(parent="", school="millennium")
        self.plan(row).commit()
        before_delete = storage.snapshot(self.root)
        with patch.object(removal, "protected_ids", return_value=set(self.p.dolls)):
            plan = removal.prepare(self.root, before_delete, row["id"])
            backup = plan.commit()
            self.assertNotIn(row["id"], load(self.root).schools)
            storage.restore(self.root, backup).commit()
        self.assertEqual(storage.snapshot(self.root), before_delete)

    def test_school_rejects_legacy_custom_and_variant_writes(self):
        self.row["school"] = "abydos"
        with self.assertRaisesRegex(ValueError, "unavailable"):
            self.plan()
        self.make_schema_one()
        self.row["school"] = "trinity"
        with self.assertRaisesRegex(ValueError, "Unsupported school"):
            self.plan()
        row = self.model()
        row["school"] = "abydos"
        with self.assertRaisesRegex(ValueError, "Variants inherit"):
            self.plan(row)
        self.assertEqual(storage.snapshot(self.root), self.before)

    def test_school_ui_keeps_default_implicit_and_variant_inherited(self):
        self.make_schema_one()
        w = self.window()
        form = editor.Editor(w, "edit")
        self.assertTrue(form.school.isEnabled())
        self.assertEqual(form.school.currentData(), "other")
        self.assertNotIn("school", form.rows()[0])
        form.school.setCurrentIndex(form.school.findData("gehenna"))
        self.assertEqual(form.rows()[0]["school"], "gehenna")
        self.assertTrue(form.dirty)
        self.addCleanup(form.accept)
        child = next(d for d in w.project.ordered() if d.parent)
        w.project.schools[child.parent] = "arius"
        w.jump(child.id)
        variant = editor.Editor(w, "edit")
        self.addCleanup(variant.accept)
        self.assertFalse(variant.school.isEnabled())
        self.assertEqual(variant.school.currentData(), "arius")
        self.assertNotIn("school", variant.rows()[0])

    def test_legacy_school_disabled_and_material_noop(self):
        w = self.window()
        form = editor.Editor(w, "edit")
        self.addCleanup(form.accept)
        self.assertFalse(form.school.isEnabled())
        self.assertNotIn("school", form.rows()[0])
        self.assertNotIn("slots", form.fields)
        self.assertEqual(form.rows()[0]["slots"], self.row["slots"])
        with self.assertRaisesRegex(ValueError, "No changes"):
            self.plan(form.rows()[0])

    def test_texture_selection_import_and_restore(self):
        row = self.model()
        w = self.window()
        form = editor.Editor(w, "new")
        self.addCleanup(form.accept)
        for key, field in form.fields.items():
            if key in row:
                field.setText(row[key])
        self.assertTrue(form.refresh_materials())
        self.assertEqual(set(form.materials.choices), {"#0", "#1"})
        self.assertFalse(form.materials.cellWidget(0, 0).pixmap().isNull())
        form.materials.choices["#1"].setCurrentIndex(1)
        generated = form.rows()[0]
        self.assertEqual(generated["slots"], "#1")
        self.assertTrue(form.dirty)
        plan = self.plan(generated)
        self.assertEqual(plan.delta, self.plan(generated).delta)
        backup = plan.commit()
        result = load(self.root).dolls[row["id"]]
        self.assertEqual(set(result.layers), {"cutout", "translucent"})
        storage.restore(self.root, backup).commit()
        self.assertEqual(storage.snapshot(self.root), self.before)

    def test_missing_textures_visible_and_strict_import_rejected(self):
        row = self.model()
        Path(row["file"]).with_suffix(".png").unlink()
        model, images, issues = author.inspect_import(Path(row["file"]), row["source"])
        self.assertEqual(set(issues), {"0", "1"})
        self.assertFalse(images)
        w = self.window()
        form = editor.Editor(w, "new")
        self.addCleanup(form.accept)
        form.fields["file"].setText(row["file"])
        form.fields["source"].setText(row["source"])
        self.assertTrue(form.refresh_materials())
        self.assertIn("Missing PNG", form.materials.item(0, 2).text())
        with self.assertRaisesRegex(ValueError, "Missing PNG"):
            self.plan(row)
        self.assertEqual(storage.snapshot(self.root), self.before)

    def test_alias_slots_resolve_and_unused_slots_stay_read_only(self):
        row = self.model()
        path = Path(row["file"])
        model = json.loads(path.read_bytes())
        model["textures"]["1"] = "#0"
        model["textures"]["particle"] = "#0"
        path.write_text(json.dumps(model), encoding="utf8")
        model, images, issues = author.inspect_import(path, row["source"])
        self.assertFalse(issues)
        self.assertEqual(images["0"], images["1"])
        w = self.window()
        form = editor.Editor(w, "new")
        self.addCleanup(form.accept)
        form.materials.load_model(model, images, issues)
        self.assertFalse(form.materials.choices["#particle"].isEnabled())
        form.materials.choices["#1"].setCurrentIndex(1)
        form.materials.load_model(model, images, issues)
        self.assertEqual(form.materials.selected(), ["#1"])
        model["textures"].pop("1")
        form.materials.load_model(model, images)
        self.assertEqual(form.materials.selected(), ["#1"])

    def test_all_translucent_remains_invalid(self):
        row = self.model()
        row["slots"] = "#0 #1"
        with self.assertRaisesRegex(ValueError, "missing body"):
            self.plan(row)
        self.assertEqual(storage.snapshot(self.root), self.before)

    def test_bilingual_dialogs(self):
        self.make_schema_one()
        w = self.window()
        evidence = ROOT / ".dev-cache/character-options" / QApplication.platformName()
        evidence.mkdir(parents=True, exist_ok=True)
        for language, school, header in (("zh_cn", "其他", "槽位"), ("en_us", "Other", "Slot")):
            w.language.setCurrentIndex(w.language.findData(language))
            form = editor.Editor(w, "edit")
            self.addCleanup(form.accept)
            self.assertEqual(form.school.currentText(), school)
            self.assertEqual(form.materials.horizontalHeaderItem(1).text(), header)
            form.resize(830, 740)
            form.show()
            self.app.processEvents()
            self.assertTrue(form.grab().save(str(evidence / (language + ".png"))))
            form.accept()
