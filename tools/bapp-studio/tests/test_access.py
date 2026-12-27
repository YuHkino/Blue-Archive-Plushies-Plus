"""Write authorization is enforced below the GUI, with no global Git settings."""
import json
import os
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

    def test_new_layout_blocks_grants_recovery_and_prepared_writes(self):
        access.grant(self.root, ROOT, self.before)
        marker = self.root/'src/main/resources/bapp/lifecycle.json'
        marker.write_bytes(b'{}')
        self.assertIsNotNone(load(self.root).read_only_reason)
        baseline = storage.snapshot(self.root)
        for recovery in (True, False):
            with self.assertRaisesRegex(ValueError, 'Read only'):
                access.grant(self.root, ROOT, baseline, recovery=recovery)
        with self.assertRaisesRegex(ValueError, 'Read only'):
            self.plan.commit()
        with self.assertRaisesRegex(ValueError, 'Read only'):
            storage.restore(self.root, self.root/'backup')
        self.assertEqual(storage.snapshot(self.root), baseline)
        marker.unlink()
        (self.root/'gradle.properties').write_bytes(b'mod_version=0.4.0-beta.5-dev.4\n')
        self.assertIsNotNone(load(self.root).read_only_reason)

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

    @unittest.skipIf(os.name == 'nt', 'A real drive letter decides on Windows')
    def test_drive_rule_applies_only_on_windows(self):
        with patch.object(access,'WINDOWS',True):
            with self.assertRaisesRegex(ValueError,'clone on D'):
                access.eligible(self.root,ROOT)
        with patch.object(access,'WINDOWS',False):
            self.assertEqual(access.eligible(self.root,ROOT)[0],'studio-test/access')

    def test_linked_worktree_is_rejected_on_every_platform(self):
        linked = self.root.parent/(self.root.name+' linked')
        access.git(self.root,'worktree','add','-b','studio-test/linked',str(linked))
        self.addCleanup(access.git,self.root,'worktree','remove','--force',str(linked))
        for windows in (True,False):
            with patch.object(access,'WINDOWS',windows), self.assertRaisesRegex(ValueError,'standalone test clone'):
                access.eligible(linked,ROOT)

    def test_build_launches_wrapper_inside_project_cache(self):
        import sys
        from pathlib import Path
        from types import SimpleNamespace
        from PySide6.QtWidgets import QApplication, QMessageBox, QWidget
        import extras
        app = QApplication.instance() or QApplication([])
        w = QWidget()
        w.project, w.bi = SimpleNamespace(root=self.root), lambda zh,en: en
        with self.assertRaisesRegex(ValueError,'Authorize'):
            extras.build(w,False)
        access.grant(self.root,ROOT,self.before)
        started = []
        def start(proc,program,args):
            started.append((program,args,proc.processEnvironment(),proc.workingDirectory()))
        with patch('extras.java21',return_value=Path(sys.executable)), \
                patch('extras.QMessageBox.question',return_value=QMessageBox.StandardButton.Yes), \
                patch('extras.QProcess.start',start), patch('extras.QDialog.exec'):
            extras.build(w,True)
        (program,args,env,folder), = started
        self.assertEqual(program,str(Path(sys.executable)))
        self.assertEqual(args[-2:],['build','runGameTestServer'])
        self.assertEqual(Path(folder),self.root)
        for key in ('GRADLE_USER_HOME','TEMP','TMP','TMPDIR'):
            self.assertTrue(Path(env.value(key)).is_relative_to(self.root/'.dev-cache'),key)

    @unittest.skipIf(os.name == 'nt', 'Windows keeps the ProgramFiles lookup')
    def test_jdk_lookup_checks_the_release_file(self):
        from pathlib import Path
        import extras
        homes = {}
        for version in ('27','21.0.13','17.0.2'):
            home = self.root/'home/Library/Java/JavaVirtualMachines'/('jdk-'+version)/'Contents/Home'
            (home/'bin').mkdir(parents=True)
            (home/'bin/java').touch()
            (home/'release').write_text(f'IMPLEMENTOR="Test"\nJAVA_VERSION="{version}"\n',encoding='utf8')
            homes[version] = home
        with patch('extras.Path.home',return_value=self.root/'home'), \
                patch.dict(os.environ,JAVA_HOME=str(homes['27'])):
            self.assertEqual(extras.java21(),homes['21.0.13']/'bin/java')
