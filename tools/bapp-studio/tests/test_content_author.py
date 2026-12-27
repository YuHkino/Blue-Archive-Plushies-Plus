"""Design creation, relations, lifecycle and model edits inside content workspaces."""
import json
import os
from pathlib import Path
import sys
import tempfile
import unittest
import zipfile
from unittest.mock import patch

os.environ["QT_QPA_PLATFORM"] = "offscreen"
sys.path.insert(0, str(Path(__file__).resolve().parent))
from content_fixture import png, snapshot

import content_author as author
import content_editor
import editor
from content_json import decode, edit
from content_rules import LOCALES, NS, effective, unbumped
from content_store import Workspace, load, write_new
from main import ROOT, QApplication, Window

WORDS = dict(zh_cn="新", en_us="New", ja_jp="新しい", ko_kr="새")


class Base(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.app = QApplication.instance() or QApplication([])

    def setUp(self):
        cache = ROOT / ".dev-cache/studio-tests"
        cache.mkdir(parents=True, exist_ok=True)
        temp = tempfile.TemporaryDirectory(dir=cache, prefix="作者 author ")
        self.addCleanup(temp.cleanup)
        self.home = Path(temp.name)
        write_new(self.home / "source", snapshot())
        self.space = Workspace.create(self.home / "work", self.home / "source")
        self.before = self.space.files

    def model(self, color=(9, 8, 7), slots=("a", "b")):
        folder = self.home / f"import{color[0]}"
        folder.mkdir()
        faces = {s: dict(uv=[0, 0, 16, 16], texture="#" + slots[i % len(slots)]) for i, s in
                 enumerate(("north", "south", "east", "west", "up", "down"))}
        (folder / "doll.json").write_text(json.dumps(dict(
            textures={s: f"item/{s}" for s in slots}, display=dict(gui=dict(rotation=[0, 180, 0])),
            elements=[{"from": [0, 0, 0], "to": [8, 8, 8], "faces": faces}])), "utf8")
        for i, slot in enumerate(slots):
            (folder / f"{slot}.png").write_bytes(png(*color[:2], i))
        return str(folder / "doll.json")

    def row(self, key, **values):
        return dict(dict(id=key, new=True, source="doll", color="#A1B2C3", kind="base", parent="",
                         effect="minecraft:luck", slots="", **WORDS), **values)

    def existing(self, key, **values):
        return dict(author.seed(self.space.draft(), key), **values)

    def plan(self, *rows, bump=()):
        draft = self.space.draft()
        for row in rows:
            author.apply(draft, row)
        if bump:
            author.bump(draft, bump, self.space.history)
        return self.space.plan(draft)

    def valid(self, plan):
        self.assertEqual([str(i) for i in plan.issues], [])
        return plan


class AuthorTests(Base):
    def test_unchanged_form_changes_nothing(self):
        for key in ("alice", "alice-ii", "bob", "carol"):
            with self.subTest(key), self.assertRaisesRegex(ValueError, "No changes"):
                self.plan(self.existing(key))

    def test_import_base_variant_and_independent_design(self):
        file = self.model()
        plan = self.valid(self.plan(
            self.row("dana", file=file, slots="#b", school="arius"),
            self.row("dana-ii", file=file, kind="variant", parent="dana"),
            self.row("dana-solo", copy="alice-ii", slots="#1", kind="student", parent="dana", effect="minecraft:speed")))
        plan.commit()
        files = self.space.files
        view = effective(files)
        self.assertEqual([view[k]["student"] for k in ("dana", "dana-ii", "dana-solo")], ["dana"] * 3)
        self.assertEqual([view[k]["unlock"]["trigger"] for k in ("dana", "dana-ii", "dana-solo")], ["paper", "dance", "paper"])
        self.assertEqual(decode(files["catalog/schools.json"])["dana"], "arius")
        self.assertEqual(decode(files["catalog/materials.json"])["dana"], dict(translucent=["#b"]))
        self.assertEqual(decode(files["locales/en_us.json"])[f"block.{NS}.dana"], "New Plush")
        for part in ("model", "item", "translucent"):
            self.assertEqual(files[f"designs/dana-solo/{part}.json"], files[f"designs/alice-ii/{part}.json"])
        shared = ("catalog/", "locales/")
        self.assertEqual({k: v for k, v in files.items() if k in self.before and not k.startswith(shared)},
                         {k: v for k, v in self.before.items() if not k.startswith(shared)})

    def test_names_follow_the_pattern_until_overridden(self):
        plan = self.plan(self.existing("bob", en_us="Bobby", full_names=dict(ja_jp="特別")))
        table = lambda lang: decode(plan.after[f"locales/{lang}.json"])
        self.assertEqual(table("en_us")[f"{NS}.doll.bob"], "Bobby")
        self.assertEqual(table("en_us")[f"block.{NS}.bob"], "bob plush en_us")  # Already custom, so kept.
        self.assertEqual(table("ja_jp")[f"block.{NS}.bob"], "特別")
        for lang in LOCALES:
            with self.assertRaisesRegex(ValueError, lang):
                self.plan(self.existing("bob", **{lang: " "}))

    def test_relation_changes_keep_the_unlock_rule(self):
        draft = self.space.draft()
        draft.edit("catalog/variant_unlocks.json", lambda d: d.update(rules={}))
        self.space.plan(draft).commit()
        plan = self.valid(self.plan(self.existing("alice-ii", kind="student", effect="minecraft:haste")))
        self.assertEqual(effective(plan.after)["alice-ii"]["unlock"], dict(trigger="dance"))
        self.assertNotIn("variants", decode(plan.after["catalog/buffs.json"])["alice"])
        plan = self.valid(self.plan(self.existing("carol", kind="variant", parent="alice")))
        self.assertEqual(effective(plan.after)["carol"], dict(effective(plan.after)["carol"], student="alice", unlock=dict(trigger="paper")))
        for row in (self.existing("bob", kind="variant", parent="alice"), self.existing("alice-ii", kind="base", parent=""),
                    self.existing("alice-ii", parent="carol"), self.existing("carol", parent="carol")):
            with self.assertRaises(ValueError):
                self.plan(row)

    def test_ids_are_never_reused(self):
        for key in ("bob", "Bad", "gift_box", "con", "a b"):
            with self.subTest(key), self.assertRaises(ValueError):
                self.plan(self.row(key, copy="bob"))
        draft = self.space.draft()
        author.remove(draft, "alice-ii", True)
        self.space.plan(draft).commit()
        with self.assertRaisesRegex(ValueError, "Historic ids"):
            self.plan(self.row("alice-ii", copy="bob"))

    def test_replacing_a_model_needs_a_revision_and_keeps_display(self):
        row = self.existing("alice", file=self.model(), source="doll")
        plan = self.plan(row)
        self.assertEqual(unbumped(plan.after, self.space.history), ["alice"])
        self.assertRegex(str(plan.errors[0]), "revision")
        plan = self.valid(self.plan(row, bump=["alice"]))
        self.assertEqual(decode(plan.after["designs/alice/item.json"])["display"], decode(self.before["designs/alice/item.json"])["display"])
        self.assertNotIn("textures/alice.png", plan.after)
        self.assertIn("textures/glass.png", plan.after)
        plan.commit()
        # A second replacement reuses the revision that is already ahead of the baseline.
        again = self.valid(self.plan(self.existing("alice", file=self.model((5, 5, 5)), source="doll")))
        self.assertEqual({k for k in again.delta}, {"textures/alice_s0.png", "textures/alice_s1.png"})

    def test_part_motions_are_never_rebound(self):
        draft = self.space.draft()
        author.apply(draft, self.existing("bob", slots="#0", file=self.model(slots=("0", "1")), source="doll"))
        author.bump(draft, ["bob"], self.space.history)
        self.assertEqual(author.part_motions(draft, ["bob"]), ["wave"])
        self.assertEqual(draft.files["motions/wave.json"], self.before["motions/wave.json"])
        self.assertTrue(any("motions/wave" in str(e) for e in self.space.plan(draft).errors))

    def test_material_change_splits_faces(self):
        plan = self.valid(self.plan(self.existing("alice-ii", slots=""), bump=["alice-ii"]))
        self.assertNotIn("designs/alice-ii/translucent.json", plan.after)
        self.assertEqual(decode(plan.after["catalog/materials.json"]), {})
        with self.assertRaisesRegex(ValueError, "missing body"):
            self.plan(self.existing("carol", slots="#0"))

    def test_display_transform_edits_one_value(self):
        change = dict(head=dict(translation=[0, 12, 0.5]))
        plan = self.valid(self.plan(self.existing("bob", transforms=change), bump=["bob"]))
        self.assertEqual(set(plan.delta), {"designs/bob/item.json", "catalog/lifecycle.json"})
        self.assertEqual(plan.after["designs/bob/item.json"],
                         self.before["designs/bob/item.json"].replace(b"17.5", b"12"))
        for bad in (dict(head=dict(scale=[9, 1, 1])), dict(shelf=dict(scale=[1, 1, 1]))):
            with self.assertRaises(ValueError):
                self.plan(self.existing("bob", transforms=bad))

    def test_import_from_resource_pack(self):
        loose = Path(self.model())
        pack = self.home / "pack.zip"
        with zipfile.ZipFile(pack, "w") as z:
            z.write(loose, "assets/minecraft/models/item/totem_of_undying/doll.json")
            for slot in "ab":
                z.write(loose.parent / f"{slot}.png", f"assets/minecraft/textures/item/{slot}.png")
        packed = self.valid(self.plan(self.row("dana", file=str(pack))))
        self.assertEqual(packed.after, self.plan(self.row("dana", file=str(loose))).after)

    def test_lifecycle(self):
        self.valid(self.plan(self.existing("bob", state="active"), self.existing("carol", state="hidden")))
        with self.assertRaisesRegex(ValueError, "alice-ii"):
            self.plan(self.existing("alice", state="hidden"))
        self.plan(self.existing("carol", state="retired")).commit()
        with self.assertRaisesRegex(ValueError, "final"):
            self.plan(self.existing("carol", state="active"))

    def test_undo_cannot_reopen_terminal_states(self):
        self.plan(self.existing("carol", state="hidden")).commit()
        self.space.restore(next(self.space.records())).commit()
        self.plan(self.existing("carol", state="retired")).commit()
        with self.assertRaisesRegex(ValueError, "final"):
            self.space.restore(next(self.space.records()))
        work = self.space.draft()
        author.remove(work, "carol", True)
        self.space.plan(work).commit()
        with self.assertRaisesRegex(ValueError, "final"):
            self.space.restore(next(self.space.records()))

    def test_removal(self):
        draft = self.space.draft()
        for key, reason in (("alice", "variants"), ("bob", "variants")):
            with self.assertRaisesRegex(ValueError, reason):
                author.remove(draft, key, True)
        author.remove(draft, "carol", True)
        with self.assertRaisesRegex(ValueError, "motion"):
            author.remove(draft, "bob", True)
        plan = self.valid(self.space.plan(draft))
        self.assertEqual(decode(plan.after["catalog/lifecycle.json"])["roles"]["carol"]["state"], "legacy")
        self.assertFalse([n for n in plan.after if "carol" in n])
        self.plan(self.row("dana", copy="bob")).commit()
        draft = self.space.draft()
        author.remove(draft, "dana", False)
        self.space.plan(draft).commit()
        self.assertEqual(self.space.files, self.before)

    def test_failed_import_leaves_the_workspace_alone(self):
        file = Path(self.model())
        (file.parent / "b.png").unlink()
        with self.assertRaisesRegex(ValueError, "Missing PNG"):
            self.plan(self.row("dana", file=str(file)))
        self.assertEqual(load(self.space.content), self.before)

    def test_location_protects_mod_projects(self):
        (self.home / "mod/src/main/resources/bapp").mkdir(parents=True)
        (self.home / "mod/src/main/resources/bapp/plushies.json").write_text("{}")
        for action in (lambda p: Workspace.create(p, self.home / "source"), self.space.export):
            with self.assertRaisesRegex(ValueError, "outside the Mod project"):
                action(self.home / "mod/content-out")
            action(self.home / "mod/.local" / ("w" + str(id(action))))


class EditorTests(Base):
    def setUp(self):
        super().setUp()
        self.messages = []
        self.w = Window(self.space.root)
        self.w.message = lambda *a: self.messages.append(a)
        self.addCleanup(self.w.close)
        self.addCleanup(lambda: self.w.timer.stop())

    def accept(self, dialog):
        """Press the review button, then confirm the diff."""
        def commit(w, plan, image=None):
            self.shown = plan, image
            plan.commit()
            return w.refresh()
        with patch.object(editor, "confirm", commit):
            dialog.review()
        self.assertEqual(dialog.error.text(), "")

    def test_batch_rows_ignore_system_accent(self):
        from PySide6.QtGui import QColor, QPalette
        from extras import theme
        previous = self.app.palette()
        self.addCleanup(self.app.setPalette, previous)
        palette = QPalette(previous)
        palette.setColor(QPalette.AlternateBase, QColor("#540f17"))
        self.app.setPalette(palette)
        for dark in (False, True):
            self.w.dark = dark
            theme(self.w)
            batch = editor.Batch(self.w)
            batch.show()
            self.app.processEvents()
            grid = batch.grid
            image = grid.viewport().grab().toImage()
            rect = grid.visualItemRect(grid.item(1, 1))
            sample = rect.topRight()
            sample.setX(sample.x() - 5)
            sample.setY(sample.y() + 5)
            self.assertEqual(image.pixelColor(sample * image.devicePixelRatio()).name(),
                             "#21334a" if dark else "#f2f7fb")
            self.assertEqual(batch.rows(), [])
            batch.accept()

    def test_edit_dialog(self):
        w = self.w
        self.assertTrue(w.editable and w.new_btn.isEnabled())
        w.jump("carol")
        form = editor.Editor(w, "edit")
        self.assertTrue(form.own.isChecked() and form.effect.isEnabled())
        form.fields["en_us"].setText("Carol 2")
        form.effect.setCurrentIndex(form.effect.findData("minecraft:haste"))
        self.accept(form)
        self.assertEqual(set(self.shown[0].delta), {"locales/en_us.json", "catalog/buffs.json"})
        self.assertEqual(w.project.dolls["carol"].effect, "minecraft:haste")
        self.assertEqual(w.current.id, "carol")

    def test_new_and_copy_dialogs(self):
        w = self.w
        form = editor.Editor(w, "new")
        form.fields["file"].setText(self.model())
        for key, value in dict(id="dana", source="doll", **WORDS).items():
            form.fields[key].setText(value)
        self.accept(form)
        self.assertEqual(w.current.id, "dana")
        w.jump("alice-ii")
        form = editor.Editor(w, "copy")
        form.fields["id"].setText("alice-iii")
        self.accept(form)
        self.assertEqual(w.project.dolls["alice-iii"].parent, "alice")
        self.assertEqual(set(w.project.dolls["alice-iii"].layers), {"cutout", "translucent"})

    def test_revision_question(self):
        w = self.w
        w.jump("alice")
        form = editor.Editor(w, "edit")
        form.fields["file"].setText(self.model())
        form.fields["source"].setText("doll")
        with patch.object(content_editor, "ask", return_value=False):
            form.review()
        self.assertIn("Revision" if w.locale_id == "en_us" else "修订号", form.error.text())
        self.assertEqual(load(self.space.content), self.before)
        with patch.object(content_editor, "ask", return_value=True):
            self.accept(form)
        self.assertEqual(decode(w.project.workspace.files["catalog/lifecycle.json"])["roles"]["alice"]["revision"], 2)

    def test_batch(self):
        batch = editor.Batch(self.w)
        with patch.object(editor.QFileDialog, "getOpenFileNames", return_value=([self.model()], "")):
            batch.files()
        last = batch.grid.rowCount() - 1
        for column, key in enumerate(batch.keys):
            value = dict(WORDS, id="dana", parent="alice").get(key)
            if value:
                batch.grid.item(last, column).setText(value)
        batch.grid.item(0, batch.keys.index("color")).setText("010203")
        self.accept(batch)
        self.assertEqual(self.w.project.dolls["dana"].parent, "alice")
        self.assertEqual(self.w.project.dolls["alice"].color, "010203")

    def test_removal_dialog_requires_the_id(self):
        plan = content_editor.remove(self.w, "carol")
        self.assertEqual(plan.removed, ["carol"])
        self.assertTrue(plan.warning)
        with patch.object(editor.QDialog, "exec", return_value=1), self.assertRaisesRegex(ValueError, "ID"):
            editor.confirm(self.w, plan)
        self.assertEqual(load(self.space.content), self.before)

    def test_snapshot_without_workspace_stays_read_only(self):
        self.assertTrue(self.w.open_project(self.home / "source"))
        self.assertFalse(self.w.editable or self.w.new_btn.isEnabled() or self.w.edit_btn.isEnabled())


if __name__ == "__main__":
    unittest.main()
