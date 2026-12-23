"""Write authorization is enforced below the GUI, with no global Git settings."""
import json
import unittest
from unittest.mock import patch

import test_browser
import access
import storage
import author
from main import ROOT
from project import load


class AccessTest(unittest.TestCase):
    fixture = test_browser.BrowserTest.fixture

    def setUp(self):
        self.root = self.fixture()
        access.git(self.root, 'init', '-b', 'studio-test/access')
        access.git(self.root, 'add', '.')
        access.git(self.root, '-c', 'user.name=Studio Test', '-c', 'user.email=studio@example.invalid',
                   'commit', '-m', 'Isolated fixture')
        self.addCleanup(access.revoke, self.root)
        self.before = storage.snapshot(self.root)
        p = load(self.root)
        row = author.draft(p, next(p.ordered()))
        row['color'] = '123abc'
        self.plan = author.prepare(self.root, self.before, [row], {'minecraft:'+key for key in __import__('main').EFFECTS})

    def test_unauthorized_commit_and_protected_branch(self):
        with self.assertRaisesRegex(ValueError, 'Authorize'):
            self.plan.commit()
        access.git(self.root, 'switch', '-c', 'develop')
        with self.assertRaisesRegex(ValueError, 'Protected'):
            access.grant(self.root, ROOT, self.before)
        self.assertEqual(storage.snapshot(self.root), self.before)

    def test_save_restore_and_identity_expiry(self):
        access.grant(self.root, ROOT, self.before)
        backup = self.plan.commit()
        access.require(self.root)
        storage.restore(self.root, backup).commit()
        self.assertEqual(storage.snapshot(self.root), self.before)
        access.git(self.root, 'switch', '-c', 'studio-test/changed')
        with self.assertRaisesRegex(ValueError, 'expired'):
            self.plan.commit()

    def test_external_change_revokes_grant(self):
        access.grant(self.root, ROOT, self.before)
        path = self.root/'gradle.properties'
        path.write_bytes(path.read_bytes()+b'\n# external edit\n')
        with self.assertRaisesRegex(ValueError, 'expired'):
            self.plan.commit()
        with self.assertRaisesRegex(ValueError, 'Authorize'):
            access.require(self.root)

    def test_unknown_schema_and_shared_worktree_rejected(self):
        (self.root/'src/main/resources/bapp/format.json').write_text('{"resource_schema":999}', encoding='utf8')
        with self.assertRaises(ValueError):
            access.grant(self.root, ROOT, storage.snapshot(self.root))
        with self.assertRaises(ValueError):
            access.eligible(ROOT.parent/'../BAPP-Studio', ROOT.parent)

    def test_root_sources_are_snapshotted_and_read(self):
        folder = self.root/'models'
        folder.mkdir()
        (folder/'plush_sources.json').write_text('{}', encoding='utf8')
        self.assertEqual(load(self.root).manifests['models/plush_sources.json'], {})
        self.assertIn('models/plush_sources.json', storage.snapshot(self.root))
        access.grant(self.root, ROOT, storage.snapshot(self.root))
        (folder/'plush_sources.json').write_text('{"unexpected":{}}', encoding='utf8')
        with self.assertRaisesRegex(ValueError, 'expired'):
            access.require(self.root)

    def test_concurrent_unrelated_edit_is_not_absorbed_by_grant(self):
        access.grant(self.root, ROOT, self.before)
        atomic = storage.atomic
        changed = self.root/'gradle.properties'
        def external(path, old, new):
            atomic(path,old,new)
            changed.write_bytes(self.before['gradle.properties']+b'\n# concurrent\n')
        with patch('storage.atomic', side_effect=external), self.assertRaisesRegex(RuntimeError,'External changes during save'):
            self.plan.commit()
        colors = 'src/main/resources/bapp/colors.json'
        self.assertEqual((self.root/colors).read_bytes(),self.before[colors])
        self.assertTrue(changed.read_bytes().endswith(b'# concurrent\n'))
        with self.assertRaises(ValueError):
            access.require(self.root)

    def test_authorization_dialog_and_project_switch(self):
        from main import QApplication, Window
        from PySide6.QtCore import QTimer
        from PySide6.QtWidgets import QCheckBox, QLineEdit, QPushButton
        app = QApplication.instance() or QApplication([])
        w = Window(self.root)
        self.addCleanup(w.close)
        self.assertIsNone(w.baseline)
        seen = []
        def consent():
            dialog = app.activeModalWidget()
            typed = dialog.findChild(QLineEdit)
            checkbox = dialog.findChild(QCheckBox)
            save = dialog.findChild(QPushButton,'primary')
            seen.append(save.isEnabled())
            typed.setText(self.root.name)
            seen.append(save.isEnabled())
            checkbox.setChecked(True)
            seen.append(save.isEnabled())
            save.click()
        QTimer.singleShot(50,consent)
        access.authorize(w)
        self.assertEqual(seen,[False,False,True])
        self.assertEqual(w.baseline,self.before)
        self.assertTrue(w.new_btn.isEnabled())
        w.open_project(ROOT)
        with self.assertRaisesRegex(ValueError,'Authorize'):
            access.require(self.root)

        w.open_project(self.root)
        def changed_identity():
            dialog = app.activeModalWidget()
            dialog.findChild(QLineEdit).setText(self.root.name)
            dialog.findChild(QCheckBox).setChecked(True)
            access.git(self.root,'switch','-c','studio-test/during-confirmation')
            dialog.accept()
        QTimer.singleShot(50,changed_identity)
        with self.assertRaisesRegex(ValueError,'during confirmation'):
            access.authorize(w)
        with self.assertRaisesRegex(ValueError,'Authorize'):
            access.require(self.root)
