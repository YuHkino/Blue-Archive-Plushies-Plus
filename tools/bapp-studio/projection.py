"""Static orthographic contact sheet. Painter ordering approximates depth, not game lighting."""
from functools import lru_cache
from math import radians, sin, cos, isfinite

from i18n import msg
from PySide6.QtCore import Qt, QRectF, QPointF
from PySide6.QtGui import QImage, QImageReader, QPainter, QTransform, QColor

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


def project(doll, size=640, angle=22, tilt=12, transform=None):
    faces = []
    for elements in doll.layers.values():
        for element in elements:
            points = vertices(element, radians(angle), radians(tilt), transform)
            for side, face in element["faces"].items():
                quad = [points[n] for n in CORNERS[side]]
                a, b, _, d = quad
                if (b[0]-a[0])*(d[1]-a[1]) - (d[0]-a[0])*(b[1]-a[1]) < 1e-7:
                    continue
                shift = face.get("rotation", 0) // 90
                quad = quad[shift:] + quad[:shift]
                faces.append((sum(v[2] for v in quad), quad, side, face))
    if not faces:
        raise ValueError(msg("没有可显示的模型面"))
    bounds = [pt for _, quad, _, _ in faces for pt in quad]
    x, y, _ = zip(*bounds)
    w, h = max(x) - min(x), max(y) - min(y)
    scale = (size - 4) / max(w, h)
    ox, oy = size/2 - (max(x)+min(x))*scale/2, size/2 - (max(y)+min(y))*scale/2
    canvas = QImage(size, size, QImage.Format.Format_ARGB32_Premultiplied)
    canvas.fill(Qt.GlobalColor.transparent)
    with QPainter(canvas) as painter:
        for _, quad, side, face in sorted(faces, key=lambda row: row[0]):
            image = texture(doll.textures[face["texture"][1:]])
            u, v, u1, v1 = face["uv"]
            if not all(isfinite(n) and abs(n) <= 128 for n in (u, v, u1, v1)):
                raise ValueError(msg("无效 UV"))
            if u1 == u or v1 == v:
                continue
            a, b, _, d = [QPointF(px*scale+ox, py*scale+oy) for px, py, _ in quad]
            if u1 < u:
                a, b, d = b, a, b+d-a
            if v1 < v:
                a, b, d = d, b+d-a, a
            dx, dy = b-a, d-a
            src = QRectF(min(u,u1)*image.width()/16, min(v,v1)*image.height()/16,
                         abs(u1-u)*image.width()/16, abs(v1-v)*image.height()/16)
            painter.setTransform(QTransform(dx.x(), dx.y(), dy.x(), dy.y(), a.x(), a.y()))
            painter.drawImage(QRectF(0,0,1,1), image, src)
            if side in ("east", "west", "south"):
                painter.setCompositionMode(QPainter.CompositionMode.CompositionMode_SourceAtop)
                painter.fillRect(QRectF(0,0,1,1), QColor(21,35,56,32))
                painter.setCompositionMode(QPainter.CompositionMode.CompositionMode_SourceOver)
    return canvas
