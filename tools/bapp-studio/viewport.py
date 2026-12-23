"""Depth-tested Minecraft element preview using Qt's bundled OpenGL bindings.

No project code is executed. The camera is fitted to rest geometry once, so
animation translation and scale stay visible. Translucent faces use sorted
alpha blending, with the usual intersecting-transparency limitations.
"""
from array import array
from collections import defaultdict
from math import radians, sqrt, isfinite

from PySide6.QtCore import QSize
from PySide6.QtGui import QOffscreenSurface, QOpenGLContext, QSurfaceFormat
from PySide6.QtOpenGL import (
    QOpenGLBuffer, QOpenGLFramebufferObject, QOpenGLFramebufferObjectFormat,
    QOpenGLShader, QOpenGLShaderProgram, QOpenGLTexture,
)

from i18n import msg
from model_geometry import CORNERS, texture, vertices
from motion import sample


def camera_frame(doll):
    points = [tuple(-v for v in p) for group in doll.layers.values() for element in group
              for p in vertices(element, 0, 0)]
    if not points:
        raise ValueError(msg("没有可显示的模型面"))
    center = tuple((min(p[i] for p in points) + max(p[i] for p in points))/2 for i in range(3))
    radius = max(sqrt(sum((p[i]-center[i])**2 for i in range(3))) for p in points)
    return center, max(radius * 1.12, 1)


def default_uv(element, side):
    x, y, z = element["from"]
    X, Y, Z = element["to"]
    return {
        "north": (16-X, 16-Y, 16-x, 16-y), "south": (x, 16-Y, X, 16-y),
        "west": (z, 16-Y, Z, 16-y), "east": (16-Z, 16-Y, 16-z, 16-y),
        "up": (x, z, X, Z), "down": (x, 16-Z, X, 16-z),
    }[side]


def geometry(doll, yaw, pitch, action=None, time=0, frame=None, zoom=1., pan=(0., 0.), aspect=1.):
    center, radius = frame or camera_frame(doll)
    # vertices() maps world +X to camera -X and world +Z to camera -depth.
    cx, cy, cz = center
    camera_center = vertices({"from": [cx, cy, cz], "to": [cx, cy, cz]},
                             radians(yaw), radians(pitch))[0]
    root, parts = sample(action, time) if action else (None, [])
    faces = []
    for layer, elements in doll.layers.items():
        for index, element in enumerate(elements):
            part = next((pose for first, end, pose in parts if first <= index < end), None)
            points = vertices(element, radians(yaw), radians(pitch), root, part)
            for side, face in element["faces"].items():
                quad = [points[i] for i in CORNERS[side]]
                u, v, U, V = face.get("uv", default_uv(element, side))
                if not all(isfinite(n) and abs(n) <= 128 for n in (u, v, U, V)):
                    raise ValueError(msg("无效 UV"))
                if u == U or v == V:
                    continue
                uv = [(u/16, v/16), (U/16, v/16), (U/16, V/16), (u/16, V/16)]
                shift = face.get("rotation", 0)//90
                quad = quad[shift:] + quad[:shift]
                shade = {"up": 1., "down": .65, "north": .9, "south": .9,
                         "east": .8, "west": .8}[side] if element.get("shade", True) else 1.
                data = []
                for i in (0, 1, 2, 0, 2, 3):
                    x, y, z = (quad[i][n]-camera_center[n] for n in range(3))
                    data.extend(((x/radius*zoom+pan[0])/max(1., aspect),
                                 (-y/radius*zoom+pan[1])*min(1., aspect), -z/4096, *uv[i], shade))
                faces.append((sum(p[2] for p in quad), layer,
                              doll.textures[face["texture"][1:]], data))
    return faces


class Renderer:
    def __init__(self):
        fmt = QSurfaceFormat()
        fmt.setVersion(2, 1)
        fmt.setDepthBufferSize(24)
        self.context = QOpenGLContext()
        self.context.setFormat(fmt)
        if not self.context.create():
            raise RuntimeError(msg("无法初始化 OpenGL 三维预览"))
        self.surface = QOffscreenSurface()
        self.surface.setFormat(self.context.format())
        self.surface.create()
        if not self.context.makeCurrent(self.surface):
            raise RuntimeError(msg("无法初始化 OpenGL 三维预览"))
        self.gl = self.context.functions()
        self.gl.initializeOpenGLFunctions()
        self.program = QOpenGLShaderProgram()
        vertex = """#version 120
attribute vec3 position;
attribute vec2 uv;
attribute float shade;
varying vec2 texcoord;
varying float lighting;
void main() { gl_Position = vec4(position, 1.0); texcoord = uv; lighting = shade; }
"""
        fragment = """#version 120
uniform sampler2D image;
uniform bool cutout;
varying vec2 texcoord;
varying float lighting;
void main() {
    vec4 c = texture2D(image, texcoord);
    if (c.a < (cutout ? 0.1 : 0.001)) discard;
    float a = cutout ? 1.0 : c.a;
    gl_FragColor = vec4(c.rgb * lighting * a, a);
}
"""
        if not (self.program.addShaderFromSourceCode(QOpenGLShader.ShaderTypeBit.Vertex, vertex)
                and self.program.addShaderFromSourceCode(QOpenGLShader.ShaderTypeBit.Fragment, fragment)
                and self.program.link()):
            raise RuntimeError(self.program.log())
        self.buffer = QOpenGLBuffer()
        self.buffer.create()
        self.textures = {}
        self.fbo = None
        self.context.doneCurrent()

    def render(self, doll, size=640, yaw=22, pitch=12, action=None, time=0, frame=None,
               zoom=1., pan=(0., 0.)):
        width, height = (size.width(), size.height()) if isinstance(size, QSize) else (size, size)
        if not (1 <= width <= 4096 and 1 <= height <= 4096):
            raise ValueError('Invalid viewport size')
        faces = geometry(doll, yaw, pitch, action, time, frame, zoom, pan, width/height)
        if not self.context.makeCurrent(self.surface):
            raise RuntimeError(msg("无法初始化 OpenGL 三维预览"))
        try:
            if self.fbo is None or self.fbo.size() != QSize(width, height):
                self.fbo = None
                fmt = QOpenGLFramebufferObjectFormat()
                fmt.setAttachment(QOpenGLFramebufferObject.Attachment.Depth)
                self.fbo = QOpenGLFramebufferObject(width, height, fmt)
                if not self.fbo.isValid():
                    raise RuntimeError(msg("无法初始化 OpenGL 三维预览"))
            self.fbo.bind()
            gl = self.gl
            gl.glViewport(0, 0, width, height)
            gl.glEnable(0x0B71)  # GL_DEPTH_TEST
            gl.glDepthFunc(0x0203)  # GL_LEQUAL
            gl.glDepthMask(True)
            gl.glDisable(0x0B44)  # double-sided, including zero-thickness elements
            gl.glDisable(0x0BE2)  # GL_BLEND
            gl.glClearColor(0., 0., 0., 0.)
            gl.glClearDepthf(1.)
            gl.glClear(0x00004000 | 0x00000100)
            self.program.bind()
            gl.glUniform1i(self.program.uniformLocation("image"), 0)
            opaque = defaultdict(list)
            translucent = []
            for depth, layer, path, data in faces:
                if layer == "translucent":
                    translucent.append((depth, path, data))
                else:
                    opaque[path].extend(data)
            gl.glUniform1i(self.program.uniformLocation("cutout"), 1)
            for path, data in opaque.items():
                self._draw(path, data)
            gl.glEnable(0x0BE2)
            gl.glBlendFunc(1, 0x0303)  # premultiplied alpha
            gl.glDepthMask(False)
            gl.glUniform1i(self.program.uniformLocation("cutout"), 0)
            for _, path, data in sorted(translucent, key=lambda row: row[0]):
                self._draw(path, data)
            gl.glDepthMask(True)
            self.buffer.release()
            self.program.release()
            return self.fbo.toImage()
        finally:
            if self.fbo:
                self.fbo.release()
            self.context.doneCurrent()

    def _draw(self, path, data):
        stamp = (path.stat().st_mtime_ns, path.stat().st_size)
        cached = self.textures.get(path)
        if cached is None or cached[0] != stamp:
            if cached:
                cached[1].destroy()
            # Release GPU allocations in a current context and bound cache growth.
            if len(self.textures) >= 48 and path not in self.textures:
                old = next(iter(self.textures))
                self.textures.pop(old)[1].destroy()
            texture.cache_clear()
            tex = QOpenGLTexture(texture(path))
            tex.setMinMagFilters(QOpenGLTexture.Filter.Nearest, QOpenGLTexture.Filter.Nearest)
            tex.setWrapMode(QOpenGLTexture.WrapMode.Repeat)
            self.textures[path] = stamp, tex
        tex = self.textures[path][1]
        tex.bind(0)
        self.buffer.bind()
        raw = array("f", data).tobytes()
        self.buffer.allocate(raw, len(raw))
        for name, count, offset in (("position", 3, 0), ("uv", 2, 12), ("shade", 1, 20)):
            self.program.enableAttributeArray(name)
            self.program.setAttributeBuffer(name, 0x1406, offset, count, 24)
        self.gl.glDrawArrays(0x0004, 0, len(data)//6)
        tex.release()

    def close(self):
        if self.context.makeCurrent(self.surface):
            for _, tex in self.textures.values():
                tex.destroy()
            self.textures.clear()
            self.fbo = None
            self.buffer.destroy()
            self.program.removeAllShaders()
            self.context.doneCurrent()


_renderer = None


def render(doll, size=640, yaw=22, pitch=12, action=None, time=0, frame=None,
           zoom=1., pan=(0., 0.)):
    global _renderer
    if _renderer is None:
        from PySide6.QtWidgets import QApplication
        _renderer = Renderer()
        QApplication.instance().aboutToQuit.connect(_renderer.close)
    return _renderer.render(doll, size, yaw, pitch, action, time, frame, zoom, pan)


def thumbnail(doll, size=220, yaw=22, pitch=12):
    """A preview failure must never prevent resource validation or saving."""
    try:
        return render(doll, size, yaw, pitch)
    except Exception:
        return None
