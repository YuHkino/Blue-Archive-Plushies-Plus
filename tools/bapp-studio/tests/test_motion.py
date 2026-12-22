import unittest
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from motion import root_transform, transform_point


class MotionTest(unittest.TestCase):
    def test_interpolates_root_track(self):
        action = {"clip": {"root": {
            "pivot": {"x": 8, "y": 8, "z": 8},
            "position": [{"time": 0, "value": {"x": 0, "y": 0, "z": 0}},
                         {"time": 2, "value": {"x": 2, "y": 4, "z": 6}}],
            "rotation": [], "scale": []
        }}}
        frame = root_transform(action, 1)
        self.assertEqual(frame["position"], {"x": 1, "y": 2, "z": 3})

    def test_transform_keeps_pivot_for_identity(self):
        transform = {"pivot": {"x": 8, "y": 8, "z": 8},
                     "position": {"x": 0, "y": 0, "z": 0},
                     "rotation": {"x": 0, "y": 0, "z": 0},
                     "scale": {"x": 1, "y": 1, "z": 1}}
        self.assertEqual(transform_point((1, 2, 3), transform), (1, 2, 3))
