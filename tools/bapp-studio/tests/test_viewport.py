"""Camera, motion and controls regressions without a graphics driver."""
import copy
from pathlib import Path
import sys
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from PySide6.QtCore import QPoint, Qt
from PySide6.QtWidgets import QApplication
from PySide6.QtTest import QTest
import motion
from main import ROOT, Window
from project import load
from viewport import camera_frame, geometry
from widgets import Canvas
from i18n import msg


def track(position=None):
    return {"pivot": {"x": 8, "y": 8, "z": 8}, "position": position or [],
            "rotation": [], "scale": []}


def action():
    return {"targets": ["*"], "playback": "ONCE", "clip": {
        "seconds": 2, "root": track([
            {"time": 0, "value": {"x": 0, "y": 0, "z": 0}},
            {"time": 2, "value": {"x": 8, "y": 4, "z": 0}}]), "parts": []}}


class ViewportTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.app = QApplication.instance() or QApplication([])
        cls.doll = next(load(ROOT).ordered())

    def test_camera_fits_rotation_and_keeps_translation(self):
        doll = self.doll
        frame = camera_frame(doll)
        for yaw in range(0, 360, 15):
            faces = geometry(doll, yaw, 33, frame=frame)
            self.assertTrue(faces)
            for _, _, _, data in faces:
                self.assertTrue(all(abs(v) < 1 for i, v in enumerate(data) if i % 6 < 2))
        initial = geometry(doll, 0, 0, action(), 0, frame)
        moved = geometry(doll, 0, 0, action(), 1, frame)
        self.assertNotEqual(initial[0][3][:3], moved[0][3][:3])

    def test_before_first_key_uses_identity(self):
        a = action()
        a["clip"]["root"]["position"] = [{"time": 1, "value": {"x": 8, "y": 0, "z": 0}}]
        self.assertEqual(motion.root_transform(a, .5)["position"]["x"], 0)
        self.assertEqual(motion.root_transform(a, 1)["position"]["x"], 8)

    def test_part_binding_and_transform_order(self):
        from hashlib import sha256
        a = action()
        a["targets"] = [self.doll.id]
        a["clip"]["parts"] = [{"first": 0, "end": 1, "track": track([
            {"time": 0, "value": {"x": 1, "y": 2, "z": 3}}])}]
        data = b'model\r\n'
        expected = sha256(b'model\n').hexdigest()
        single = copy.copy(self.doll)
        single.layers = {"cutout": self.doll.layers["cutout"]}
        motion.validate(a, single, expected, data)
        with self.assertRaisesRegex(ValueError, "fingerprint"):
            motion.validate(a, single, expected, b'model changed\n')
        a["clip"]["root"]["rotation"] = [{"time": 0, "value": {"x": 0, "y": 0, "z": 90}}]
        root, parts = motion.sample(a, 0)
        point = motion.transform_point(motion.transform_point((8, 8, 8), parts[0][2]), root)
        self.assertAlmostEqual(point[0], 6)
        self.assertAlmostEqual(point[1], 9)
        self.assertAlmostEqual(point[2], 11)
        original = geometry(single, 0, 0)
        posed = geometry(single, 0, 0, a)
        self.assertNotEqual(original[0][3], posed[0][3])

    def test_invalid_motion_input(self):
        edits = [lambda a: a["clip"].update(seconds=float("nan")),
                 lambda a: a["clip"].update(seconds=True),
                 lambda a: a["clip"]["root"]["position"][0]["value"].pop("x"),
                 lambda a: a["clip"]["root"]["position"][1].update(time=0),
                 lambda a: a["clip"]["root"]["position"][0].update(time=-.5),
                 lambda a: a.update(targets=["*", self.doll.id]),
                 lambda a: a.update(playback="unknown"),
                 lambda a: a["clip"].update(parts=[{"first": 0, "end": 999999, "track": track()}])]
        for edit in edits:
            a = action()
            edit(a)
            with self.assertRaises(ValueError):
                motion.validate(a, self.doll)

    def test_mouse_controls_and_camera_preservation(self):
        canvas = Canvas()
        self.addCleanup(canvas.close)
        canvas.resize(640, 480)
        canvas.present_model(self.doll, lambda *a: None)
        origin = QPoint(100, 100)
        end = QPoint(140, 120)
        for mouse in (Qt.MouseButton.RightButton, Qt.MouseButton.MiddleButton):
            canvas.reset()
            QTest.mousePress(canvas, mouse, pos=origin)
            QTest.mouseMove(canvas, end)
            QTest.mouseRelease(canvas, mouse, pos=end)
            self.assertEqual(canvas.pan, QPoint(40, 20))
            self.assertEqual(canvas.yaw, 22)
        canvas.reset()
        QTest.mousePress(canvas, Qt.MouseButton.LeftButton, pos=origin)
        QTest.mouseMove(canvas, end)
        QTest.mouseRelease(canvas, Qt.MouseButton.LeftButton, pos=end)
        self.assertLess(canvas.yaw, 22)
        self.assertGreater(canvas.pitch, 12)
        self.assertEqual(canvas.pan, QPoint())
        before = canvas.yaw, canvas.pitch
        canvas.present_model(self.doll, lambda *a: None)
        self.assertEqual((canvas.yaw, canvas.pitch), before)
        canvas.reset()
        QTest.mousePress(canvas, Qt.MouseButton.LeftButton, Qt.KeyboardModifier.ShiftModifier, origin)
        QTest.mouseMove(canvas, end)
        QTest.mouseRelease(canvas, Qt.MouseButton.LeftButton, pos=end)
        self.assertEqual(canvas.pan, QPoint(40, 20))

    def test_playback_updates_pose_without_resetting_camera(self):
        w = Window(ROOT)
        self.addCleanup(w.close)
        w.timer.stop()
        w.project.motion_actions["test"] = action()
        w.populate_motions(w.current)
        w.motion_select.setCurrentIndex(w.motion_select.findData("test"))
        w.canvas.yaw = 71
        w.canvas.zoom = 2
        w.canvas.pan = QPoint(8, 5)
        seen = []
        with patch("viewport.render", side_effect=lambda *args: seen.append(args[5])):
            w.canvas.model_renderer(w.current, 240, 71, 12)
            w.motion_last_tick = None
            w.advance_motion()
            w.canvas.model_renderer(w.current, 240, 71, 12)
        self.assertGreater(seen[1], seen[0])
        self.assertEqual((w.canvas.yaw, w.canvas.zoom, w.canvas.pan), (71, 2, QPoint(8, 5)))
        w.motion_time = 1.99
        w.motion_last_tick = None
        w.advance_motion()
        self.assertTrue(w.motion_finished)
        self.assertFalse(w.motion_timer.isActive())
        w.project.motion_actions["test"]["playback"] = "MUSIC_LOOP"
        w.toggle_motion()
        w.motion_time = 1.99
        w.motion_last_tick = None
        w.advance_motion()
        self.assertLess(w.motion_time, .04)
        self.assertTrue(w.motion_timer.isActive())
        w.select(w.list.currentItem())
        self.assertFalse(w.motion_timer.isActive())
        self.assertEqual(w.motion_time, 0)

    def test_language_change_keeps_selected_motion_and_camera(self):
        w = Window(ROOT)
        self.addCleanup(w.close)
        w.timer.stop()
        w.project.motion_actions["test"] = action()
        w.populate_motions(w.current)
        w.motion_select.setCurrentIndex(w.motion_select.findData("test"))
        w.toggle_motion()
        w.motion_time = .5
        w.canvas.yaw, w.canvas.pitch = 100, 33
        w.canvas.zoom, w.canvas.pan = 2, QPoint(3, 4)
        w.language.setCurrentIndex(w.language.findData("en_us"))
        self.assertEqual(w.motion_select.currentData(), "test")
        self.assertEqual(w.motion_time, .5)
        self.assertTrue(w.motion_timer.isActive())
        self.assertEqual(w.motion_button.text(), "Stop action")
        self.assertEqual((w.canvas.yaw, w.canvas.pitch, w.canvas.zoom, w.canvas.pan),
                         (100, 33, 2, QPoint(3, 4)))

    def test_invalid_motion_is_visible_but_cannot_be_played(self):
        w = Window(ROOT)
        self.addCleanup(w.close)
        w.timer.stop()
        a = action()
        a["clip"]["seconds"] = -1
        w.project.motion_actions["invalid"] = a
        w.populate_motions(w.current)
        item = w.motion_select.model().item(1)
        self.assertIn("invalid", item.text())
        self.assertFalse(item.isEnabled())
        self.assertIn("duration", item.toolTip())
        w.toggle_motion()
        self.assertFalse(w.motion_timer.isActive())

    def test_graphics_failure_has_translated_error_and_texture_view_remains_available(self):
        w = Window(ROOT)
        self.addCleanup(w.close)
        w.timer.stop()
        w.language.setCurrentIndex(w.language.findData("en_us"))
        with patch("viewport.render", side_effect=RuntimeError(msg("无法初始化 OpenGL 三维预览"))):
            w.canvas.grab()
        self.assertIsNone(w.canvas.image)
        self.assertIn("Unable to initialize", w.canvas.note)
        from viewport import thumbnail
        with patch('viewport.render', side_effect=RuntimeError('no GPU')):
            self.assertIsNone(thumbnail(w.current))
        w.view.button(1).click()
        self.assertIsNone(w.canvas.model)
        self.assertIsNotNone(w.canvas.image)

    def test_review_can_save_without_opengl(self):
        import test_browser
        import editor
        import storage
        root = test_browser.BrowserTest.fixture(self)
        w = Window(root)
        self.addCleanup(w.close)
        w.baseline = storage.snapshot(root)
        form = editor.Editor(w,'edit')
        self.addCleanup(form.close)
        form.fields['en_us'].setText('No GPU test')
        seen = []
        def confirm(window,plan,image):
            seen.append(image)
            plan.commit()
            window.refresh()
            return True
        with patch('viewport.render',side_effect=RuntimeError('No GPU')), patch('editor.confirm',side_effect=confirm):
            form.review()
        self.assertEqual(seen,[None])
        self.assertEqual(w.current.names['en_us'],'No GPU test',form.error.text())

    def test_bad_geometry_does_not_break_character_selection(self):
        w = Window(ROOT)
        self.addCleanup(w.close)
        w.timer.stop()
        layer = next(iter(w.current.layers))
        broken = copy.deepcopy(w.current.layers[layer][0])
        broken["rotation"] = {"axis": "invalid", "angle": 22.5}
        w.current.layers[layer] = [broken]
        w.select(w.list.currentItem())
        self.assertIsNone(w.preview_frame)
        w.canvas.grab()
        self.assertIsNone(w.canvas.image)
        self.assertTrue(w.canvas.note)


if __name__ == "__main__":
    unittest.main()
