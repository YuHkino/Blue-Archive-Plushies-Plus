"""Run with python -B -m unittest discover -s tools/bapp-studio/tests -v."""
import hashlib
import json
import os
from pathlib import Path
import shutil
import sys
import tempfile
import unittest

os.environ["QT_QPA_PLATFORM"] = "offscreen"
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from main import Window, ROOT, ANGLES, QApplication
from project import load, ProjectError
from model_geometry import texture
from viewport import geometry


def digest(folder):
    return {f.relative_to(folder):hashlib.sha256(f.read_bytes()).digest()
            for f in folder.rglob("*") if f.is_file()}


class BrowserTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.app = QApplication.instance() or QApplication([])
        cls.real = load(ROOT)

    def fixture(self):
        cache = ROOT / ".dev-cache/studio-tests"
        cache.mkdir(parents=True, exist_ok=True)
        temp = tempfile.TemporaryDirectory(dir=cache, prefix="只读 测试 ")
        self.addCleanup(temp.cleanup)
        folder = Path(temp.name)
        for name in ("build.gradle", "gradle.properties"):
            shutil.copyfile(ROOT / name, folder / name)
        shutil.copytree(ROOT / "src/main/resources", folder / "src/main/resources")
        return folder

    def window(self, root):
        w = Window(root)
        w.show()
        self.app.processEvents()
        self.addCleanup(w.close)
        return w

    def test_catalogue(self):
        p = self.real
        src = p.resources
        cat = json.loads((src/"bapp/plushies.json").read_text("utf8"))
        buffs = json.loads((src/"bapp/buffs.json").read_text("utf8"))
        self.assertEqual(list(p.dolls),list(cat))
        self.assertCountEqual([d.id for d in p.ordered()],cat.keys())
        self.assertFalse(p.issues)
        for d in p.ordered():
            with self.subTest(role=d.id):
                self.assertFalse(d.issues, d.issues)
                self.assertTrue(all(d.names.values()))
                self.assertEqual(d.effect, buffs[d.parent or d.id]["effect"])
                if d.parent:
                    self.assertIn(d.id,buffs[d.parent]["variants"])
                self.assertGreater(d.faces,0)
                self.assertEqual(d.source,cat[d.id])

    def test_all_geometry_and_png(self):
        for d in self.real.ordered():
            with self.subTest(role=d.id):
                for path in d.textures.values():
                    self.assertFalse(texture(path).isNull())
                for angle in ANGLES:
                    faces = geometry(d, *angle)
                    self.assertTrue(faces)
                    expected = 0
                    for group in d.layers.values():
                        for element in group:
                            for face in element['faces'].values():
                                u, v, U, V = face.get('uv', [0, 0, 16, 16])
                                expected += u != U and v != V
                    self.assertEqual(len(faces), expected)

    def test_filter_jump_scroll_zoom_and_read_only(self):
        root = self.fixture()
        before = digest(root)
        w = self.window(root)
        d = next(d for d in w.project.ordered() if d.parent)
        w.filter.button(2).click()
        self.assertEqual(w.list.count(),sum(bool(x.parent) for x in w.project.ordered()))
        w.jump(d.id)
        self.assertEqual(w.current.id,d.id)
        for name in d.names.values():
            w.search.setText(name)
            self.assertTrue(w.list.count())
            self.assertEqual(w.current.id,d.id)
        w.show_texture(next(iter(d.textures)))
        self.assertFalse(w.canvas.is_model)
        w.canvas.magnify(2)
        self.assertEqual(w.canvas.zoom,2)
        w.canvas.reset()
        w.section.button(1).click()
        self.app.processEvents()
        w.search.setText("!无结果!")
        self.assertIsNone(w.current)
        self.assertTrue(w.no_results.isVisible())
        w.grab()
        w.jump(d.parent)
        w.toggle(d.parent)
        self.assertLess(w.list.count(),len(w.project.dolls))
        w.message = lambda title, msg: self.assertIn("未发现异常",title)
        w.validate()
        self.assertEqual(w.current.id,d.parent)
        self.assertEqual(before,digest(root))

    def test_language_switch_and_restart(self):
        from PySide6.QtCore import QSettings, QPoint
        root = self.fixture()
        before = digest(root)
        temp = tempfile.TemporaryDirectory(dir=root.parent)
        self.addCleanup(temp.cleanup)
        ini = str(Path(temp.name) / "preferences.ini")
        w = Window(root, QSettings(ini, QSettings.Format.IniFormat))
        self.addCleanup(w.close)
        d = next(x for x in w.project.ordered() if x.parent)
        w.filter.button(2).click()
        w.search.setText(d.names["ja_jp"])
        slot = list(d.textures)[-1]
        w.show_texture(slot)
        w.canvas.magnify(2)
        w.canvas.pan = QPoint(15, 8)
        w.changed(None)
        for lang in ("en_us", "zh_cn", "en_us"):
            w.language.setCurrentIndex(w.language.findData(lang))
            self.assertIs(w.current, d)
            self.assertEqual(w.title.text(), d.names[lang])
            self.assertEqual(w.search.text(), d.names["ja_jp"])
            self.assertEqual(w.filter.checkedId(), 2)
            self.assertFalse(w.canvas.is_model)
            self.assertEqual(w.slots.currentData(), slot)
            self.assertEqual(w.canvas.zoom, 2)
            self.assertEqual(w.canvas.pan, QPoint(15, 8))
            self.assertIn("Files changed" if lang == "en_us" else "文件已变化", w.health.text())
        w.close()
        reopened = Window(root, QSettings(ini, QSettings.Format.IniFormat))
        self.addCleanup(reopened.close)
        self.assertEqual(reopened.language.currentText(), "English")
        self.assertEqual(reopened.filter.button(2).text(), "Variants")
        self.assertEqual(reopened.title.text(), reopened.current.names["en_us"])
        self.assertEqual(before, digest(root))

    def test_english_diagnostics(self):
        root = self.fixture()
        w = self.window(root)
        reports = []
        w.message = lambda *args: reports.append(args)
        path = next(iter(w.current.textures.values()))
        path.rename(path.with_suffix(".missing"))
        w.refresh()
        w.language.setCurrentIndex(w.language.findData("en_us"))
        self.assertIn("Missing texture:", w.t(w.current.issues[0]))
        w.validate()
        self.assertIn("Asset check", reports[-1][0])
        self.assertIn("Missing texture:", reports[-1][1])
        (w.project.resources/"bapp/plushies.json").write_text('{"a":1,"a":2}', encoding="utf8")
        self.assertFalse(w.refresh())
        self.assertIn("Duplicate key: a", reports[-1][1])
        w.language.setCurrentIndex(w.language.findData("zh_cn"))
        self.assertIn("读取失败", w.health.text())

    def test_failure_keeps_old_project(self):
        root = self.fixture()
        w = self.window(root)
        old = w.project
        warnings = []
        w.message = lambda *args: warnings.append(args)
        self.assertFalse(w.open_project(root/"src"))
        self.assertIs(w.project,old)
        self.assertTrue(warnings)
        self.assertTrue(w.open_project(ROOT))
        self.assertEqual(w.project.root,ROOT)
        self.assertEqual(w.search.text(),"")

    def test_bad_catalogue_and_wrong_platform(self):
        root = self.fixture()
        catalogue = root/"src/main/resources/bapp/plushies.json"
        for bad in ('{"a":"a","a":"b"}','{"../escape":"a"}','{'):
            catalogue.write_text(bad, encoding="utf8")
            with self.assertRaises(ProjectError):
                load(root)

    def test_schema_one_project_is_read_only(self):
        root = self.fixture()
        manifest = root / "src/main/resources/bapp/format.json"
        manifest.write_text('{"resource_schema":1}\n', encoding="utf8")
        p = load(root)
        self.assertEqual(p.schema, 1)
        self.assertIn("schema1", p.capabilities)
        self.assertIsNotNone(p.read_only_reason)
        w = self.window(root)
        self.assertIsNone(w.baseline)
        self.assertFalse(w.new_btn.isEnabled())
        self.assertIn("resource schema 1", w.release.text())

    def test_schema_one_project_with_manifests_is_validated(self):
        root = self.fixture()
        base = root / "src/main/resources"
        (base / "bapp/format.json").write_text('{"resource_schema":1}\n', encoding="utf8")
        (base / "bapp/effects.json").write_text('["minecraft:resistance"]\n', encoding="utf8")
        (base / "bapp/schools.json").write_text('{}\n', encoding="utf8")
        (base / "bapp/speakers.json").write_text('{}\n', encoding="utf8")
        (base / "data/blue_archive_plushies_plus").mkdir(parents=True, exist_ok=True)
        (base / "data/blue_archive_plushies_plus/sewing.json").write_text(
            '{"version":1,"default":[{"tag":"minecraft:wool","count":2},'
            '{"item":"minecraft:string","count":4}],"overrides":{}}\n', encoding="utf8")
        p = load(root)
        self.assertIn("dev26-writable", p.capabilities)
        self.assertFalse(p.issues)
        (root/"build.gradle").write_text("different target",encoding="utf8")
        with self.assertRaisesRegex(ProjectError,"目标"):
            load(root)

    def test_missing_png_is_local(self):
        root = self.fixture()
        p = load(root)
        d = next(p.ordered())
        file = next(iter(d.textures.values()))
        file.rename(file.with_suffix(".missing"))
        changed = load(root)
        self.assertIn("缺失贴图",str(changed.dolls[d.id].issues))
        self.assertEqual(set(changed.dolls),set(p.dolls))

    def test_external_change_then_refresh(self):
        from PySide6.QtTest import QTest
        root = self.fixture()
        w = self.window(root)
        key = w.current.id
        path = w.project.resources / "bapp/colors.json"
        data = json.loads(path.read_text("utf8"))
        before = data[key]
        data[key] = "101010" if before != "101010" else "123456"
        path.write_text(json.dumps(data), encoding="utf8")
        for _ in range(30):
            if "F5" in w.health.text():
                break
            QTest.qWait(50)
        self.assertIn("F5", w.health.text())
        self.assertEqual(w.current.color,before)
        self.assertTrue(w.refresh())
        self.assertEqual(w.current.color,data[key])
        self.assertEqual(w.current.id,key)

    def test_variant_before_base_and_repeated_parent(self):
        root = self.fixture()
        baseline = load(root)
        child = next(d for d in baseline.ordered() if d.parent)
        src = baseline.resources/"bapp"
        cat = src/"plushies.json"
        data = json.loads(cat.read_text("utf8"))
        cat.write_text(json.dumps({child.id:data[child.id],**data}),encoding="utf8")
        self.assertEqual(load(root).dolls[child.id].parent,child.parent)
        buffs = src/"buffs.json"
        data = json.loads(buffs.read_text("utf8"))
        data[child.parent]["variants"].append(child.id)
        buffs.write_text(json.dumps(data),encoding="utf8")
        with self.assertRaisesRegex(ProjectError,"变体"):
            load(root)


if __name__ == "__main__":
    unittest.main()
