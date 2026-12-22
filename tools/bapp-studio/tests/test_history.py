"""No changes to the developer's resources or real backup folders."""
import json
import unittest
from unittest.mock import patch

import test_author
from test_author import EFFECTS
import test_browser
from main import QApplication, Window
from PySide6.QtCore import QTimer
from PySide6.QtWidgets import QLineEdit, QPushButton
import author
import editor
import journal
import removal
import storage
from history_ui import History
from project import load, ASSETS

class HistoryTest(unittest.TestCase):
    fixture = test_browser.BrowserTest.fixture
    model = test_author.AuthorTest.model

    @classmethod
    def setUpClass(cls):
        cls.app = QApplication.instance() or QApplication([])

    def setUp(self):
        self.root = self.fixture()
        self.p = load(self.root)
        self.d = next(x for x in self.p.ordered() if not x.parent)
        self.row = author.draft(self.p,self.d)
        self.home = self.root/journal.HOME
        self.before = storage.snapshot(self.root)
        for module,name,value in [(removal,"protected_ids",set(self.p.dolls)),
                                  (journal,"branch","feature/bapp-studio"),
                                  (editor,"branch","feature/bapp-studio")]:
            mock = patch.object(module,name,return_value=value)
            mock.start()
            self.addCleanup(mock.stop)

    def commit(self,*rows):
        return author.prepare(self.root,storage.snapshot(self.root),rows,EFFECTS).commit()

    def remove(self,key):
        return removal.prepare(self.root,storage.snapshot(self.root),key)

    def test_legacy_and_cleanup(self):
        backup = self.commit(dict(self.row,color="123abc"))
        (backup/"record.json").unlink()
        (backup/"changes.gz").unlink()
        legacy = journal.read(self.root,backup)
        self.assertEqual(legacy.meta["kind"],"legacy")
        reverse = storage.restore(self.root,backup).commit()
        self.assertEqual(storage.snapshot(self.root),self.before)
        rec = journal.read(self.root,reverse)
        self.assertEqual(rec.meta["source"],backup.name)
        self.assertEqual(rec.meta["kind"],"restore")
        self.assertIn("123abc",rec.preview())
        journal.change_lock(self.root,rec)
        with self.assertRaises(ValueError):
            journal.cleanup(self.root,[legacy,rec])
        self.assertTrue(backup.exists())
        journal.change_lock(self.root,journal.read(self.root,reverse))
        (backup/"pending").touch()
        with self.assertRaises(ValueError):
            journal.cleanup(self.root,[legacy])
        (backup/"pending").unlink()
        (backup/"unmanaged.txt").touch()
        with self.assertRaises(ValueError):
            journal.cleanup(self.root,[legacy])
        (backup/"unmanaged.txt").unlink()
        journal.cleanup(self.root,[legacy,rec])
        self.assertFalse(reverse.exists())
        self.assertFalse(backup.exists())
        self.assertEqual(self.before,storage.snapshot(self.root))

    def test_delete_variant_roundtrip(self):
        row = self.model()
        tag = self.p.resources/author.TAG
        data = json.loads(tag.read_bytes())
        before = (json.dumps(data,indent=2)+"\n").encode()
        tag.write_bytes(before)
        self.commit(row)
        initial = storage.snapshot(self.root)
        plan = self.remove(row["id"])
        self.assertEqual(plan.removed,[row["id"]])
        self.assertEqual(sum(k.endswith(".png") for k in plan.delta),2)
        self.assertTrue(any("layers/" in k for k in plan.delta))
        self.assertEqual(initial,storage.snapshot(self.root))
        backup = plan.commit()
        self.assertEqual(tag.read_bytes(),before)
        rec = journal.read(self.root,backup)
        self.assertEqual(rec.state,"locked")
        self.assertEqual(rec.meta["kind"],"delete")
        self.assertNotIn(row["id"],load(self.root).dolls)
        for path,old in self.before.items():
            if path.endswith(".json"):
                self.assertEqual(json.loads(old),json.loads((self.root/path).read_bytes()),path)
        undo = storage.restore(self.root,backup).commit()
        self.assertEqual(initial,storage.snapshot(self.root))
        redo = storage.restore(self.root,undo)
        self.assertEqual(redo.removed,[row["id"]])
        self.assertEqual(journal.read(self.root,redo.commit()).state,"locked")

    def test_shared_and_references(self):
        row = dict(self.model(),parent="")
        self.commit(row)
        d = load(self.root).dolls[row["id"]]
        copy = dict(author.draft(load(self.root),d),new=True,id="another_copy",copy=d.id)
        self.commit(copy)
        source = self.root/"common/src/Example.java"
        source.parent.mkdir(parents=True)
        source.write_text('String ref="studio_test";',"utf8")
        with self.assertRaisesRegex(ValueError,"Example.java"):
            self.remove(d.id)
        source.unlink()
        voice = self.p.resources/ASSETS/"voices/studio_test.json"
        voice.parent.mkdir(exist_ok=True)
        voice.write_text("{}","utf8")
        with self.assertRaisesRegex(ValueError,"voices"):
            self.remove(d.id)
        voice.unlink()
        plan = self.remove(d.id)
        self.assertEqual(len(plan.kept),2)
        self.assertFalse(any(p.endswith(".png") for p in plan.delta))
        plan.commit()
        survivor = storage.validate(self.root).dolls[copy["id"]]
        self.assertTrue(all(f.exists() for f in survivor.textures.values()))

    def test_preexisting_texture_and_restore_guard(self):
        row = self.model()
        existing = self.p.resources/ASSETS/"textures/block/plush/studio_test_s0.png"
        existing.write_bytes((self.root/"sample.png").read_bytes())
        backup = self.commit(row)
        plan = self.remove(row["id"])
        self.assertIn(existing.name,plan.kept)
        self.assertNotIn(existing.relative_to(self.root).as_posix(),plan.delta)
        undo = storage.restore(self.root,backup)
        with patch.object(removal,"protected_ids",return_value={row["id"]}):
            with self.assertRaisesRegex(ValueError,"Protected"):
                undo.verify_removal()
        self.assertTrue(existing.is_file())

    def test_protected_and_children(self):
        with self.assertRaisesRegex(ValueError,"Protected"):
            self.remove(next(d.id for d in self.p.ordered() if not d.children))
        with self.assertRaisesRegex(ValueError,"variants"):
            self.remove(next(d.id for d in self.p.ordered() if d.children))
        self.assertEqual(self.before,storage.snapshot(self.root))

    def test_field_conflicts(self):
        a,b = list(self.p.ordered())[:2]
        backup = self.commit(dict(author.draft(self.p,a),color="111111"),
                             dict(author.draft(self.p,b),color="222222"))
        rec = journal.read(self.root,backup)
        self.assertEqual(rec.meta["kind"],"batch")
        journal.partial(self.root,rec,a.id).commit()
        p = load(self.root)
        self.assertEqual(p.dolls[a.id].color,a.color)
        self.assertEqual(p.dolls[b.id].color,"222222")
        with self.assertRaisesRegex(ValueError,"Field conflict"):
            journal.partial(self.root,rec,a.id)
        with self.assertRaisesRegex(ValueError,"Restore conflict"):
            storage.restore(self.root,backup)

    def test_ui_confirmation_and_history(self):
        row = self.model()
        self.commit(row)
        w = Window(self.root)
        self.addCleanup(w.close)
        w.message = lambda *args:None
        plan = self.remove(row["id"])
        seen = []
        def type_id():
            dialog = self.app.activeModalWidget()
            save = dialog.findChild(QPushButton,"primary")
            field = dialog.findChild(QLineEdit)
            seen.append(save.isEnabled())
            field.setText("wrong")
            seen.append(save.isEnabled())
            field.setText(row["id"])
            seen.append(save.isEnabled())
            dialog.accept()
        QTimer.singleShot(50,type_id)
        self.assertTrue(editor.confirm(w,plan))
        self.assertEqual(seen,[False,False,True])
        for lang in (0,1):
            w.language.setCurrentIndex(lang)
            h = History(w)
            self.assertEqual(h.table.rowCount(),2)
            self.assertFalse(h.clean.isEnabled())
            self.assertTrue(h.undo.isEnabled())
            h.keep.setValue(1)
            h.older()
            self.assertEqual(len(h.selected()),1)
            self.assertEqual(h.selected()[0].state,"ready")
            h.close()
