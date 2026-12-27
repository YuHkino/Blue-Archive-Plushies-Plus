"""Browse content snapshots in the real window, without any Mod project around them."""
import os
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch

os.environ["QT_QPA_PLATFORM"] = "offscreen"
sys.path.insert(0, str(Path(__file__).resolve().parent))
from content_fixture import snapshot

import content_ui
from content_json import edit
from content_store import Workspace, load, write_new
from content_view import open_content
from main import ROOT, QApplication, Window


class ContentWindowTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.app = QApplication.instance() or QApplication([])

    def setUp(self):
        cache = ROOT / ".dev-cache/studio-tests"
        cache.mkdir(parents=True, exist_ok=True)
        temp = tempfile.TemporaryDirectory(dir=cache, prefix="content ui ")
        self.addCleanup(temp.cleanup)
        self.home = Path(temp.name)
        self.source = self.home / "source"
        write_new(self.source, snapshot())
        self.messages = []

    def window(self, root):
        with patch.object(Window, "message", lambda w, *a: self.messages.append(a)):
            w = Window(root)
        w.message = lambda *a: self.messages.append(a)
        w.timer.stop()
        self.addCleanup(w.close)
        return w

    def test_snapshot_browses_without_git_or_gradle(self):
        w = self.window(self.source)
        self.assertEqual(self.messages, [])
        self.assertEqual(list(w.project.dolls), ["alice", "alice-ii", "bob", "carol"])
        self.assertEqual(w.project.dolls["carol"].parent, "bob")
        self.assertEqual(set(w.project.dolls["alice-ii"].layers), {"cutout", "translucent"})
        self.assertFalse(w.new_btn.isEnabled() or w.edit_btn.isEnabled())
        w.jump("bob")
        self.assertGreaterEqual(w.motion_select.findData("wave"), 0)
        w.section.button(1).click()
        for index in (1, 0):
            w.switch_language(index)
        w.validate()
        self.assertIn(w.project.sha256, self.messages[-1][1])
        self.assertEqual(load(self.source), snapshot())

    def test_beta4_dashboards(self):
        from build_center import Center
        from voice_overview import Overview
        from content_editor import impact
        w = self.window(Workspace.create(self.home / "work", self.source).root)
        w.jump("bob")
        self.assertIn("carol", impact(w.project.workspace, ["bob"], w.bi))
        for index in (0, 1):
            w.switch_language(index)
            center = Center(w, True)
            self.assertEqual(center.mode.currentData(), "dependencies")
            self.assertEqual(center.key, "bob")
            center.close()
            overview = Overview(w)
            overview.query.setText("nobody")
            self.assertFalse(overview.go.isEnabled())
            overview.query.setText("bob")
            overview.filter.setCurrentIndex(1)
            self.assertTrue(overview.go.isEnabled())
            overview.close()

    def test_workspace_menu_flow(self):
        w = self.window(self.source)
        with patch.object(content_ui, "new_folder", lambda *a: self.home / "work"):
            content_ui.create_workspace(w)
        self.assertEqual(w.project.root, (self.home / "work").resolve())
        space = w.project.workspace
        draft = space.draft()
        draft.edit("catalog/colors.json", lambda d: d.update(bob="112233"))
        space.plan(draft).commit()
        w.refresh()
        self.assertEqual(w.project.dolls["bob"].color, "112233")
        with patch.object(content_ui, "confirm", return_value=True):
            content_ui.undo_last(w)
        self.assertEqual(w.project.dolls["bob"].color, "aabbcc")
        with patch.object(content_ui, "new_folder", lambda *a: self.home / "export"):
            content_ui.export_snapshot(w)
        self.assertEqual(load(self.home / "export"), snapshot())

    def test_review_older_record_without_overwriting_newer_edits(self):
        from PySide6.QtWidgets import QPushButton
        space = Workspace.create(self.home / "work", self.source)
        draft = space.draft()
        draft.edit("catalog/colors.json", lambda d: d.update(bob="112233"))
        space.plan(draft).commit()
        draft = space.draft()
        draft.edit("locales/en_us.json", lambda d: d.update({next(iter(d)): "Updated"}))
        space.plan(draft).commit()
        w = self.window(space.root)

        def choose(dialog):
            listing = dialog.findChild(content_ui.QListWidget)
            self.assertEqual(listing.count(), 2)
            listing.setCurrentRow(1)
            review = w.bi("预览恢复差异", "Review restore diff")
            next(b for b in dialog.findChildren(QPushButton) if b.text() == review).click()

        with patch.object(content_ui.QDialog, "exec", choose), patch("editor.confirm", return_value=False) as confirm:
            content_ui.history(w)
        confirm.assert_called_once()
        plan = confirm.call_args.args[1]
        self.assertEqual(set(plan.delta), {"catalog/colors.json"})
        self.assertEqual(load(space.content), space.files)
        plan.commit()
        self.assertEqual(load(space.content), snapshot() | {"locales/en_us.json": draft.files["locales/en_us.json"]})

    def test_only_external_changes_are_announced(self):
        w = self.window(Workspace.create(self.home / "work", self.source).root)
        w.changed("")  # What a late system notice about an own save looks like.
        self.assertNotIn("文件已变化", w.health.text())
        path = w.project.folder / "catalog/colors.json"
        path.write_bytes(path.read_bytes() + b"\n")
        w.changed("")
        self.assertIn("文件已变化", w.health.text())
        self.assertTrue(w.editable)
        w.refresh()
        self.assertNotIn("文件已变化", w.health.text())

    def test_unsupported_protocol_is_browsable_but_read_only(self):
        files = snapshot()
        files["content.json"] = edit(files["content.json"], lambda d: d["requires"].update(profiles=2))
        write_new(self.home / "future", files)
        w = self.window(self.home / "future")
        self.assertEqual(len(w.project.dolls), 4)
        self.assertIsNotNone(w.project.read_only_reason)
        self.assertIn("profiles 2", str(w.project.reasons))

    def test_interrupted_workspace_asks_before_rollback(self):
        space = Workspace.create(self.home / "work", self.source)
        draft = space.draft()
        draft.edit("catalog/colors.json", lambda d: d.update(bob="112233"))
        import content_store
        real = content_store.replace

        def die(path, old, new):
            real(path, old, new)
            if path.name == "colors.json":
                raise KeyboardInterrupt
        with patch("content_store.replace", die), self.assertRaises(KeyboardInterrupt):
            space.plan(draft).commit()
        w = self.window(self.source)
        with patch.object(content_ui, "confirm", return_value=False):
            self.assertFalse(w.open_project(space.root))
        self.assertTrue(Workspace(space.root).interrupted)
        with patch.object(content_ui, "confirm", return_value=True):
            self.assertTrue(w.open_project(space.root))
        self.assertEqual(open_content(space.root).workspace.files, snapshot())


if __name__ == "__main__":
    unittest.main()
