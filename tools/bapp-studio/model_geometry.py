"""Shared element geometry and PNG decoding for import and depth-tested preview."""
from functools import lru_cache
from math import radians, sin, cos

from i18n import msg
from PySide6.QtGui import QImageReader

# Local box corner bits: X=1, Y=2, Z=4. Order TL, TR, BR, BL viewed from outside.
CORNERS = {
    "north": (3, 2, 0, 1), "south": (6, 7, 5, 4),
    "west": (2, 6, 4, 0), "east": (7, 3, 1, 5),
    "up": (2, 3, 7, 6), "down": (4, 5, 1, 0),
}


@lru_cache(maxsize=48)
def texture(path):
    reader = QImageReader(str(path), b"png")
    size = reader.size()
    if size.isEmpty() or max(size.width(), size.height()) > 4096:
        raise ValueError(msg("无效或过大的 PNG：{}", path.name))
    image = reader.read()
    if image.isNull():
        raise ValueError(msg("PNG 无法解码：{}", path.name))
    return image


def vertices(element, yaw, pitch, transform=None, part_transform=None):
    rotation = element.get("rotation", {})
    angle = radians(rotation.get("angle", 0))
    pivot = rotation.get("origin", (0, 0, 0))
    axis = "xyz".index(rotation.get("axis", "y"))
    i, j = (axis + 1) % 3, (axis + 2) % 3
    c, s = cos(angle), sin(angle)
    rescale = 1 / abs(c) if rotation.get("rescale") else 1
    points = []
    for k in range(8):
        v = [element["to" if k & (1 << n) else "from"][n] for n in range(3)]
        if angle:
            a, b = v[i] - pivot[i], v[j] - pivot[j]
            v[i], v[j] = pivot[i] + (a*c - b*s)*rescale, pivot[j] + (a*s + b*c)*rescale
        if part_transform is not None:
            from motion import transform_point
            v = transform_point(v, part_transform)
        if transform is not None:
            from motion import transform_point
            v = transform_point(v, transform)
        x, y, z = v
        depth = -x*sin(yaw) - z*cos(yaw)
        points.append((z*sin(yaw) - x*cos(yaw), depth*sin(pitch) - y*cos(pitch),
                       depth*cos(pitch) + y*sin(pitch)))
    return points


