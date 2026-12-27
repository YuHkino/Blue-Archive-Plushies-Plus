"""Shared controls and static, zoomable image canvas for the read-only browser."""
from functools import lru_cache
from pathlib import Path
from PySide6.QtCore import QDir, QEvent, QObject
from i18n import diagnostic

from PySide6.QtCore import Qt, QSize, QPoint, QRectF
from PySide6.QtGui import QColor, QIcon, QPainter, QPixmap
from PySide6.QtSvg import QSvgRenderer
from PySide6.QtWidgets import (
    QFrame, QHBoxLayout, QLabel, QPushButton, QSizePolicy, QVBoxLayout, QWidget,
)

INK = "#18293c"
MUTED = "#627589"
TEAL = "#007f7a"
CENTER = Qt.AlignmentFlag.AlignCenter
ICONS = {
    "folder": "M3 19V5h6l2 3h10v11z M3 11h18",
    "sync": "M20 9A8 8 0 0 0 6 6L4 9m0-5v5h5m-5 6a8 8 0 0 0 14 3l2-3m0 5v-5h-5",
    "check": "M12 2l8 3v6q0 7-8 11-8-4-8-11V5z M8.5 12l2.5 2.5 5-5",
    "ok": "M21 12a9 9 0 1 1-18 0 9 9 0 1 1 18 0 M8 12l3 3 5-6",
    "lock": "M5 10h14v11H5z M8 10V7a4 4 0 1 1 8 0v3m-4 4v3",
    "search": "M17 10a7 7 0 1 1-14 0 7 7 0 1 1 14 0m-2 5 6 6",
    "down": "M6 9l6 6 6-6", "right": "M9 6l6 6-6 6",
    "branch": "M6 4v12m3 3a3 3 0 1 1-6 0 3 3 0 1 1 6 0M6 15c0-6 12-1 12-8m3-3a3 3 0 1 1-6 0 3 3 0 1 1 6 0",
    "minus": "M5 12h14", "plus": "M5 12h14M12 5v14",
    "fit": "M4 9V4h5m6 0h5v5m0 6v5h-5M9 20H4v-5",
    "cube": "M3 7l9-5 9 5v10l-9 5-9-5z M3 7l9 5 9-5m-9 5v10",
    "image": "M3 4h18v16H3z M3 17l5-5 4 4 4-5 5 6 M10 8a1.5 1.5 0 1 1-3 0 1.5 1.5 0 1 1 3 0",
    "copy": "M8 8h12v13H8z M4 16H3V3h12v1",
    "lang": "M3 5h12M9 3v2m3 0Q11 13 3 16m3-8q1 4 6 6m0 7 5-12 5 12m-8-4h6",
    "sliders": "M3 6h4m4 0h10M3 18h10m4 0h4M7 3h4v6H7zm6 12h4v6h-4z",
    "layers": "M2 7l10-5 10 5-10 5zM2 12l10 5 10-5M2 17l10 5 10-5",
    "link": "M9 15l6-6m-5-2 3-3a5 5 0 0 1 7 7l-3 3m-3 3-3 3a5 5 0 0 1-7-7l3-3",
    "child": "M5 4v8q0 3 3 3h11m-4-4 4 4-4 4",
    "face": "M4 5l12-2 5 14-13 4zM4 5l17 12",
    "alert": "M12 3 2 20h20zM12 9v4m0 3v.2",
    "roster": "M15 7a4 4 0 1 1-8 0 4 4 0 1 1 8 0M3 20v-1a8 6 0 0 1 16 0v1",
}
LOGO = """<rect width="32" height="32" rx="9" fill="#008d86"/>
<path fill="#fff" d="M6 13V8h6v3h8V8h6v5h-2v2h3v8H5v-8h3v-2z"/>
<path fill="#065560" d="M10 16h3v3h-3zm9 0h3v3h-3zm-4 3h2v2h-2z"/>
<path fill="#ffaac0" d="M7 19h3v2H7zm15 0h3v2h-3z"/>"""


@lru_cache(maxsize=90)
def icon(name, color=MUTED):
    shape = LOGO if name == "logo" else (
        f'<path stroke="{color}" fill="none" stroke-width="1.85" stroke-linejoin="round" '
        f'stroke-linecap="round" d="{ICONS[name]}"/>')
    size = 32 if name == "logo" else 24
    svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {size} {size}">{shape}</svg>'
    pix = QPixmap(96, 96)
    pix.fill(Qt.GlobalColor.transparent)
    with QPainter(pix) as painter:
        QSvgRenderer(svg.encode()).render(painter)
    return QIcon(pix)


def box(vertical=False, gap=0, margins=(0, 0, 0, 0), name=""):
    widget = QFrame()
    widget.setObjectName(name)
    layout = (QVBoxLayout if vertical else QHBoxLayout)(widget)
    layout.setContentsMargins(*margins)
    layout.setSpacing(gap)
    return widget


def label(text="", size=13, color=INK, weight=400, mono=False):
    widget = QLabel(str(text))
    widget.setTextFormat(Qt.TextFormat.PlainText)
    font = "font-family:Consolas,monospace;" if mono else ""
    widget.setProperty("tone",color)
    widget.setStyleSheet(f"font-size:{size}px;font-weight:{weight};{font}")
    return widget


def glyph(name, size=18, color=MUTED):
    widget = QLabel()
    widget.setPixmap(icon(name, color).pixmap(size, size))
    widget.setFixedSize(size, size)
    return widget


def button(text, action, symbol="", kind="flat", tip=""):
    btn = QPushButton(text)
    btn.setObjectName(kind)
    btn.setCursor(Qt.CursorShape.PointingHandCursor)
    btn.setFixedHeight(34)
    if symbol:
        btn.setIcon(icon(symbol, "white" if kind == "primary" else MUTED))
        btn.setIconSize(QSize(17, 17))
    if tip:
        btn.setToolTip(tip)
        btn.setAccessibleName(tip)
    btn.clicked.connect(action)
    return btn


def stretch_text(widget):
    widget.setMinimumWidth(0)
    widget.setSizePolicy(QSizePolicy.Policy.Ignored, QSizePolicy.Policy.Preferred)
    return widget


def divider(vertical=False):
    line = QFrame()
    line.setStyleSheet("background:#e4eaf0")
    if vertical:
        line.setFixedWidth(1)
    else:
        line.setFixedHeight(1)
    return line


def clear(layout):
    while layout.count():
        item = layout.takeAt(0)
        if item.widget():
            item.widget().hide()
            item.widget().deleteLater()


class Canvas(QWidget):
    def __init__(self, translate=str):
        super().__init__()
        self.translate = translate
        self.image = None
        self.is_model = True
        self.zoom = 1.
        self.pan = QPoint()
        self.anchor = None
        self.note = ""
        self.model = None
        self.model_renderer = None
        self.yaw = 22.0
        self.pitch = 12.0
        self.model_anchor = None
        self.setMinimumSize(240, 160)
        self.setCursor(Qt.CursorShape.OpenHandCursor)

    def present(self, image, is_model, note=""):
        self.model = None
        self.image, self.is_model, self.note = image, is_model, note
        self.reset()

    def present_model(self, model, renderer, note=""):
        changed = self.model is not model
        self.model = model
        self.model_renderer = renderer
        self.image = None
        self.is_model = True
        self.note = note
        if changed:
            self.reset()
        else:
            self.update()

    def reset(self):
        self.model_anchor = None
        self.anchor = None
        self.pan = QPoint()
        self.zoom = 1.
        self.yaw = 22.0
        self.pitch = 12.0
        self.update()

    def magnify(self, factor):
        self.zoom = max(.25, min(8, self.zoom * factor))
        self.update()

    def wheelEvent(self, event):
        delta = event.angleDelta().y() or event.pixelDelta().y()
        if delta:
            self.magnify(1.15 if delta > 0 else 1/1.15)
        event.accept()

    def mousePressEvent(self, event):
        if self.model is not None:
            if event.button() == Qt.MouseButton.LeftButton and not (
                    event.modifiers() & Qt.KeyboardModifier.ShiftModifier):
                self.model_anchor = (event.position().toPoint(), self.yaw, self.pitch)
            elif event.button() in (Qt.MouseButton.RightButton, Qt.MouseButton.MiddleButton) or (
                    event.button() == Qt.MouseButton.LeftButton
                    and event.modifiers() & Qt.KeyboardModifier.ShiftModifier):
                self.anchor = event.position().toPoint() - self.pan
            else:
                return
            self.setCursor(Qt.CursorShape.ClosedHandCursor)
            return
        self.anchor = event.position().toPoint() - self.pan
        self.setCursor(Qt.CursorShape.ClosedHandCursor)

    def mouseMoveEvent(self, event):
        if self.model_anchor is not None:
            origin, yaw, pitch = self.model_anchor
            delta = event.position().toPoint() - origin
            speed = 360 / max(600, min(1200, self.width() + self.height()))
            self.yaw = yaw - delta.x() * speed
            self.pitch = max(-89.9, min(89.9, pitch + delta.y() * speed))
            self.update()
            return
        if self.anchor is not None:
            self.pan = event.position().toPoint() - self.anchor
            self.update()

    def mouseReleaseEvent(self, event):
        self.model_anchor = None
        self.anchor = None
        self.setCursor(Qt.CursorShape.OpenHandCursor)

    def mouseDoubleClickEvent(self, event):
        self.reset()

    def paintEvent(self, _):
        w, h = self.width(), self.height()
        if self.model is not None and self.model_renderer is not None:
            try:
                # Render the entire content rectangle, including high-DPI displays.
                ratio = min(self.devicePixelRatioF(), 4096/max(1, w, h))
                size = QSize(max(1, round(w*ratio)), max(1, round(h*ratio)))
                self.image = self.model_renderer(self.model, size, self.yaw, self.pitch)
            except Exception as exc:
                self.image = None
                self.note = self.translate(diagnostic(exc))
        with QPainter(self) as p:
            night = self.window().property("night")
            p.fillRect(self.rect(), QColor("#172333" if night else "#f1f6fa"))
            p.setPen(QColor("#425264" if night else "#cddce5"))
            for x in range(w//2 % 22, w, 22):
                for y in range(h//2 % 22, h, 22):
                    p.drawPoint(x, y)
            if self.image is None:
                p.setPen(QColor(MUTED))
                p.drawText(self.rect().adjusted(22,0,-22,0), CENTER | Qt.TextFlag.TextWordWrap,
                           self.note)
                return
            iw, ih = self.image.width(), self.image.height()
            if self.model is not None:
                p.drawImage(QRectF(0, 0, w, h), self.image)
                return
            ratio = min(w/iw, h/ih) * self.zoom * .9
            x, y = iw*ratio, ih*ratio
            p.translate(w/2 + (0 if self.model is not None else self.pan.x()),
                        h/2 + (0 if self.model is not None else self.pan.y()))
            tile = QPixmap(24, 24)
            tile.fill(QColor("#fdfdfd"))
            with QPainter(tile) as q:
                q.fillRect(0, 0, 12, 12, QColor("#dee4eb"))
                q.fillRect(12, 12, 12, 12, QColor("#dee4eb"))
            p.fillRect(QRectF(-x/2, -y/2, x, y), tile)
            p.drawImage(QRectF(-x/2, -y/2, x, y), self.image)


QDir.addSearchPath("studio", str(Path(__file__).resolve().parent / "assets"))

class _MenuPosition(QObject):
    # Qt may clamp a scrolling menu using its full, unconstrained height.
    def eventFilter(self, menu, event):
        if event.type() == QEvent.Show:
            menu.move(self.point)
        return False


def open_menu(menu, anchor):
    """Use the roomier side when a menu cannot fit below its button."""
    bounds = anchor.screen().availableGeometry()
    point = anchor.mapToGlobal(QPoint(0, 0))
    below = point.y() + anchor.height() + 3
    down = bounds.bottom() + 1 - below
    up = point.y() - 3 - bounds.top()
    menu.ensurePolished()
    size = menu.sizeHint()
    above = down < size.height() and up > down
    height = min(size.height(), max(1, up if above else down))
    menu.setMaximumHeight(height)
    x = max(bounds.left(), min(point.x(), bounds.right() + 1 - size.width()))
    position = _MenuPosition(menu)
    position.point = QPoint(x, point.y() - 3 - height if above else below)
    menu.installEventFilter(position)
    try:
        return menu.exec(position.point)
    finally:
        menu.deleteLater()


STYLE = """
QCheckBox, QRadioButton {spacing:7px;padding:3px 0;}
QCheckBox::indicator,QRadioButton::indicator {width:14px;height:14px;border:1px solid #91a6b6;border-radius:5px;background:#f4f7fa;}
QRadioButton::indicator {border-radius:8px;}
QCheckBox::indicator:checked,QRadioButton::indicator:checked {background:#008780;border:3px solid #a1dfd5;width:10px;height:10px;}
QCheckBox::indicator:hover,QRadioButton::indicator:hover {border-color:#008780;}
QCheckBox::indicator:disabled,QRadioButton::indicator:disabled {border-color:#bcc9d2;background:#e6eef2;}
QCheckBox::indicator:disabled:checked,QRadioButton::indicator:disabled:checked {background:#699b9a;}
QCheckBox:disabled,QRadioButton:disabled {color:#8395a5;}
QCheckBox:focus,QRadioButton:focus {color:#008780;}
QDialogButtonBox QPushButton,QMessageBox QPushButton,QToolButton {
  min-height:30px;border-radius:7px;border:1px solid #cfdee7;background:#f7fafc;padding:0 12px;color:#265065;}
QDialogButtonBox QPushButton:hover,QMessageBox QPushButton:hover,QToolButton:hover {background:#def4ef;border-color:#80c4ba;}
QDialogButtonBox QPushButton:default,QMessageBox QPushButton:default {background:#008780;color:white;border-color:#008780;}
QSlider::groove:horizontal {height:5px;background:#dce5eb;border-radius:2px;}
QSlider::sub-page:horizontal {background:#008780;border-radius:2px;}
QSlider::handle:horizontal {width:12px;background:#008780;border:2px solid white;border-radius:8px;margin:-5px 0;}
QScrollBar:horizontal {height:8px;background:transparent;}
QScrollBar::handle:horizontal {background:#c6d6df;border-radius:4px;min-width:30px;}
QScrollBar::add-line:horizontal,QScrollBar::sub-line:horizontal {width:0;}
QScrollBar::add-page:horizontal,QScrollBar::sub-page:horizontal {background:transparent;}
QTableWidget, QSpinBox {background:white;color:#18293c;border:1px solid #dce4eb;border-radius:6px;}
QTableWidget {alternate-background-color:#f2f7fb;gridline-color:#dce5ed;selection-background-color:#d6f4ee;selection-color:#00645e;}
QHeaderView,QTableCornerButton::section {background:#f1f6fa;border:0;}
QTableWidget QLineEdit {padding:0 4px;border:1px solid #008780;border-radius:3px;background:white;color:#18293c;}
QMenu {menu-scrollable:1;background:white;color:#18293c;border:1px solid #cfdee7;padding:4px;}
QMenu::item {padding:5px 16px;border-radius:4px;}
QMenu::item:selected {background:#d6f4ee;color:#00645e;}
QMenu::separator {height:1px;margin:3px 8px;background:#dce4eb;}
QSpinBox {padding:5px 8px;min-width:70px;}
QHeaderView::section {background:#f1f6fa;color:#465c73;font-weight:600;padding:8px;border:0;}
QTableWidget::item {padding:4px 6px;}
QTableWidget::item:focus {border:1px solid #008780;}
QTableWidget::item:selected,QTableWidget::item:selected:!active {background:#d6f4ee;color:#00645e;}
QSplitter::handle {background:#e1e8ef;}
QLabel[tone="#627589"] {color:#627589;}
QLabel[tone="#007f7a"] {color:#007f7a;}
QLabel[tone="#bc5a30"],QLabel[tone="#c45a33"] {color:#bc5a30;}
QWidget {font-family:"Segoe UI","Microsoft YaHei UI","Microsoft YaHei"; font-size:13px; color:#18293c;}
QMainWindow,QDialog,QScrollArea,QScrollArea > QWidget > QWidget,QListWidget {background:white; border:0;}
QLabel {background:transparent;}
QFrame#bar {background:white;}
QFrame#preview {background:#f1f6fa;}
QFrame#tabs {background:#eff3f7;border-radius:8px;}
QFrame#tile {background:#f4f7fa;border-radius:9px;}
QPushButton {background:transparent;border:1px solid transparent;border-radius:7px;padding:0 9px;font-weight:500;}
QPushButton:hover {background:#edf3f6;}
QPushButton:pressed {background:#dfe9ed;}
QPushButton:focus {border-color:#89bdbb;}
QPushButton#small {padding:0 3px;}
QPushButton#outline {border:1px solid #dce4eb; background:white;}
QPushButton#outline:hover {border-color:#85baba; background:#f4fcfa;}
QPushButton#primary {background:#008780;color:white; padding:0 15px;font-weight:600;}
QPushButton#primary:hover {background:#00766f;}
QPushButton#seg {color:#617283; padding:0 7px;border-radius:6px;}
QPushButton#seg:checked {color:#006e6a;background:white;border:1px solid #dce5eb;font-weight:600;}
QPushButton#link {text-align:left; background:#f2f7fa;color:#18566a;}
QPushButton#link:hover {background:#ddf3f1;}
QLineEdit {background:#f7f9fb;border:1px solid #dde5eb;border-radius:8px;padding:6px;color:#1a2a3a;}
QLineEdit:focus {border-color:#39aaa4;}
QComboBox, QPlainTextEdit {background:white;color:#18293c;border:1px solid #dce4eb;border-radius:7px;padding:5px 9px;}
/* Use a list below the field. Fusion menu mode centers the active row on it. */
QComboBox {combobox-popup:0;qproperty-maxVisibleItems:10;padding-right:24px;}
QComboBox::drop-down {border:none;width:22px;background:#e6f3f3;border-top-right-radius:6px;border-bottom-right-radius:6px;}
QSpinBox::up-button,QSpinBox::down-button {background:#e6f3f3;border:0;width:18px;}
QSpinBox::up-button {border-top-right-radius:6px;}
QSpinBox::down-button {border-bottom-right-radius:6px;}
QComboBox::drop-down:hover,QSpinBox::up-button:hover,QSpinBox::down-button:hover {background:#b1dfd8;}
QComboBox::down-arrow,QSpinBox::down-arrow {image:url(studio:down.svg);width:12px;height:8px;}
QSpinBox::up-arrow {image:url(studio:up.svg);width:12px;height:8px;}
QComboBox:focus,QSpinBox:focus,QPlainTextEdit:focus {border-color:#39aaa4;}
QComboBox QAbstractItemView {background:white;color:#18293c;border:1px solid #cfdee7;outline:none;selection-background-color:#d6f4ee;selection-color:#006e6a;}
QComboBox QAbstractItemView::item {padding:5px 9px;}
QLineEdit {selection-background-color:#007e79;selection-color:white;}
QListWidget {outline:none;}
QListWidget::item {border:1px solid transparent;border-radius:9px;}
QListWidget::item:hover {background:#f3f7f9;}
QListWidget::item:selected {background:#e3f6f3;border-color:#bbe8e2;color:#00645e;}
QListWidget::item:selected:!active {background:#e3f6f3;color:#00645e;}
QScrollBar:vertical {width:6px;border:0;background:transparent;margin:0;}
QScrollBar::handle:vertical {background:#d6e0e7;border-radius:3px;min-height:30px;}
QScrollBar::add-line:vertical,QScrollBar::sub-line:vertical {height:0;}
QScrollBar::add-page:vertical,QScrollBar::sub-page:vertical {background:transparent;}
QToolTip {background:#172b3b;color:white;padding:5px;border:0;}
"""
