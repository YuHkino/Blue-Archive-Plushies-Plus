"""Run separately with QT_QPA_PLATFORM=windows and the local graphics driver.

python -B tools/bapp-studio/tests/check_viewport_gl.py [--project PATH]
Optional --evidence DIR writes contact sheets and an application screenshot.
No selected project resources are modified.
"""
import argparse
import copy
import hashlib
from pathlib import Path
import sys
import tempfile
from types import SimpleNamespace
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from PySide6.QtCore import QPoint, Qt, QSize
from PySide6.QtGui import QColor, QImage, QPainter
from PySide6.QtTest import QTest
from PySide6.QtWidgets import QApplication
import motion
from project import load, ASSETS
from main import ROOT, Window
from viewport import Renderer

parser = argparse.ArgumentParser()
parser.add_argument("--project", type=Path, default=ROOT)
parser.add_argument("--evidence", type=Path)
options, remaining = parser.parse_known_args()


def digest(image):
    return hashlib.sha256(image.constBits()).digest()


class OpenGLTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.app = QApplication.instance() or QApplication([])
        cls.renderer = Renderer()
        cls.project = load(options.project)
        cls.cache = ROOT / ".dev-cache/studio-tests"
        cls.cache.mkdir(parents=True, exist_ok=True)

    @classmethod
    def tearDownClass(cls):
        cls.renderer.close()

    def fixture(self, hole=False, glass=False):
        temp = tempfile.TemporaryDirectory(dir=self.cache)
        self.addCleanup(temp.cleanup)
        folder = Path(temp.name)
        for name, color in (("front", QColor(255, 0, 0, 128 if glass else 255)),
                            ("back", QColor(0, 0, 255))):
            image = QImage(16, 16, QImage.Format.Format_RGBA8888)
            image.fill(color)
            if hole and name == "front":
                for x in range(8, 16):
                    for y in range(16):
                        image.setPixelColor(x, y, QColor(0, 0, 0, 0))
            image.save(str(folder/f"{name}.png"))

        def plane(z, slot):
            return {"from": [0, 0, z], "to": [16, 16, z], "shade": False,
                    "faces": {"north": {"texture": "#"+slot, "uv": [0, 0, 16, 16]}}}

        front, back = plane(0, "front"), plane(8, "back")
        layers = {"cutout": [back], "translucent": [front]} if glass else {"cutout": [front, back]}
        return SimpleNamespace(layers=layers, textures={"front": folder/"front.png", "back": folder/"back.png"})

    def test_depth_is_independent_of_face_submission_order(self):
        d = self.fixture()
        first = self.renderer.render(d, 160, 0, 0)
        d.layers["cutout"].reverse()
        second = self.renderer.render(d, 160, 0, 0)
        self.assertEqual(digest(first), digest(second))
        self.assertEqual(first.pixelColor(80, 80).getRgb(), (255, 0, 0, 255))
        back = self.renderer.render(d, 160, 180, 0)
        self.assertEqual(back.pixelColor(80, 80).getRgb(), (0, 0, 255, 255))

    def test_intersecting_faces_have_per_pixel_occlusion(self):
        d = self.fixture()
        front, back = d.layers["cutout"]
        front["from"][2] = front["to"][2] = 8
        front["rotation"] = {"axis": "y", "angle": 45, "origin": [8, 8, 8]}
        image = self.renderer.render(d, 200, 0, 0)
        colors = [image.pixelColor(x, 100).getRgb() for x in (85, 115)]
        self.assertCountEqual(colors, [(255, 0, 0, 255), (0, 0, 255, 255)])

    def test_cutout_holes_and_double_sided_planes(self):
        d = self.fixture(hole=True)
        image = self.renderer.render(d, 160, 0, 0)
        self.assertEqual(image.pixelColor(55, 80).getRgb(), (255, 0, 0, 255))
        self.assertEqual(image.pixelColor(105, 80).getRgb(), (0, 0, 255, 255))
        d.layers["cutout"].pop()
        for yaw in (0, 45, 135, 180, 225, 315):
            image = self.renderer.render(d, 160, yaw, 12)
            self.assertTrue(any(image.pixelColor(x, y).alpha() for x in range(20, 140, 5)
                                for y in range(20, 140, 5)))

    def test_translucency_obeys_opaque_depth(self):
        d = self.fixture(glass=True)
        image = self.renderer.render(d, 160, 0, 0)
        r, g, b, a = image.pixelColor(80, 80).getRgb()
        self.assertAlmostEqual(r, 128, delta=1)
        self.assertEqual(g, 0)
        self.assertAlmostEqual(b, 127, delta=1)
        self.assertEqual(a, 255)
        back = self.renderer.render(d, 160, 180, 0)
        self.assertEqual(back.pixelColor(80, 80).getRgb(), (0, 0, 255, 255))

    def test_zoom_out_reveals_translated_geometry(self):
        d = self.fixture()
        a = {"clip": {"root": {"position": [
            {"time": 0, "value": {"x": 40, "y": 0, "z": 0}}]}}}
        cropped = self.renderer.render(d, 160, 0, 0, a)
        recovered = self.renderer.render(d, 160, 0, 0, a, zoom=.25)
        visible = lambda im: sum(im.pixelColor(x, y).alpha() > 0
                                 for x in range(160) for y in range(160))
        self.assertEqual(visible(cropped), 0)
        self.assertGreater(visible(recovered), 10)

    def test_all_characters_at_multiple_angles(self):
        for doll in self.project.ordered():
            for angle in range(0, 360, 45):
                with self.subTest(doll=doll.id, angle=angle):
                    image = self.renderer.render(doll, 128, angle, 15)
                    self.assertTrue(any(image.pixelColor(x, y).alpha() for x in range(12, 116, 7)
                                        for y in range(12, 116, 7)))

    def test_rectangular_view_uses_edges_and_preserves_aspect(self):
        d = self.fixture()
        def bounds(image):
            points = [(x,y) for x in range(image.width()) for y in range(image.height())
                      if image.pixelColor(x,y).alpha()]
            return min(x for x,y in points), min(y for x,y in points), max(x for x,y in points), max(y for x,y in points)
        square = bounds(self.renderer.render(d, 160, 0, 0))
        for size, pan in ((QSize(640,160),(2.5,0)), (QSize(160,640),(0,2.5))):
            image = self.renderer.render(d, size, 0, 0, pan=pan)
            self.assertEqual(image.size(), size)
            x,y,X,Y = bounds(image)
            self.assertAlmostEqual(X-x, square[2]-square[0], delta=1)
            self.assertAlmostEqual(Y-y, square[3]-square[1], delta=1)
            if size.width() > size.height():
                self.assertGreater(x, (size.width()+size.height())//2)
            else:
                self.assertLess(Y, (size.height()-size.width())//2)

    def test_unified_presets_keep_camera_and_playback(self):
        from main import ANGLES
        from viewport import thumbnail
        w = Window(options.project)
        self.addCleanup(w.close)
        w.timer.stop()
        w.canvas.zoom, w.canvas.pan = 1.3, QPoint(15,7)
        time = w.motion_time
        for index, angle in enumerate(ANGLES):
            w.angle.button(index).click()
            self.assertEqual((w.canvas.yaw,w.canvas.pitch), angle)
            self.assertEqual((w.canvas.zoom,w.canvas.pan,w.motion_time),(1.3,QPoint(15,7),time))
        self.assertEqual(digest(thumbnail(w.current,160,0,6)),
                         digest(self.renderer.render(w.current,160,0,6)))
        w.show()
        self.app.processEvents()
        w.canvas.grab()
        self.assertAlmostEqual(w.canvas.image.width()/w.canvas.image.height(),
                               w.canvas.width()/w.canvas.height(), delta=.01)
        if options.evidence:
            options.evidence.mkdir(parents=True,exist_ok=True)
            w.grab().save(str(options.evidence/'rectangular-canvas.png'))

    def test_actual_motions_and_timer_change_pixels(self):
        for key, action in self.project.motion_actions.items():
            for target in action["targets"]:
                if target == "*":
                    continue
                with self.subTest(action=key, target=target):
                    doll = self.project.dolls[target]
                    model = self.project.resources / ASSETS / f"models/block/{target}.json"
                    motion.validate(action, doll, self.project.motion_models.get(key, {}).get(target), model.read_bytes())
                    initial = self.renderer.render(doll, 240, action=action, time=0)
                    moved = self.renderer.render(doll, 240, action=action, time=1.3)
                    self.assertNotEqual(digest(initial), digest(moved))
                    if action["clip"].get("parts"):
                        parts_only = copy.deepcopy(action)
                        parts_only["clip"]["root"].update(position=[], rotation=[], scale=[])
                        a = self.renderer.render(doll, 240, action=parts_only, time=0)
                        b = self.renderer.render(doll, 240, action=parts_only, time=1.3)
                        self.assertNotEqual(digest(a), digest(b))
        w = Window(options.project)
        self.addCleanup(w.close)
        w.timer.stop()
        if not self.project.motion_actions:
            return
        action_id, action = next(iter(self.project.motion_actions.items()))
        target = action["targets"][0]
        w.jump(target)
        w.motion_select.setCurrentIndex(w.motion_select.findData(action_id))
        w.canvas.yaw = 39
        w.canvas.pan = QPoint(8, 4)
        w.canvas.zoom = 1.2
        renderer = w.canvas.model_renderer
        before = digest(renderer(w.current, 240, 39, 12))
        w.toggle_motion()
        QTest.qWait(1400)
        after = digest(renderer(w.current, 240, 39, 12))
        self.assertGreater(w.motion_time, 1)
        self.assertNotEqual(before, after)
        self.assertEqual((w.canvas.yaw, w.canvas.pan, w.canvas.zoom), (39, QPoint(8, 4), 1.2))
        w.stop_motion()
        if options.evidence:
            options.evidence.mkdir(parents=True, exist_ok=True)
            sheet = QImage(4*240, 2*270, QImage.Format.Format_ARGB32_Premultiplied)
            sheet.fill(QColor("#eff4f8"))
            with QPainter(sheet) as painter:
                for i, angle in enumerate(range(0, 360, 45)):
                    x, y = i%4*240, i//4*270
                    painter.drawImage(x, y, self.renderer.render(w.current, 240, angle, 15))
                    painter.drawText(x+12, y+260, f"yaw {angle}")
            sheet.save(str(options.evidence/"angles.png"))
            with QPainter(sheet) as painter:
                painter.fillRect(sheet.rect(), QColor("#eff4f8"))
                for i, time in enumerate((0, .25, .45, .75, 1.3, 2.0, 4.3, 8.3)):
                    x, y = i%4*240, i//4*270
                    painter.drawImage(x, y, self.renderer.render(w.current, 240, action=action, time=time))
                    painter.drawText(x+12, y+260, f"{time:.2f}s")
            sheet.save(str(options.evidence/"motion.png"))
            w.show()
            QTest.qWait(150)
            w.grab().save(str(options.evidence/"window-zh.png"))
            w.language.setCurrentIndex(w.language.findData("en_us"))
            QTest.qWait(150)
            w.grab().save(str(options.evidence/"window-en.png"))


if __name__ == "__main__":
    unittest.main(argv=[sys.argv[0], *remaining])
