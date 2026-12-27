"""Windows visual regression. Pass a public snapshot and a fresh evidence directory."""
import sys
import tempfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from PySide6.QtCore import QPoint, QRect, Qt, QTimer, QObject, QEvent
from PySide6.QtTest import QTest
from PySide6.QtGui import QPainter, QPixmap
from PySide6.QtWidgets import (QApplication, QMenu, QComboBox, QInputDialog,
                               QColorDialog, QMessageBox, QStyle)
from main import Window, actions, theme
from content_store import Workspace
from content_forms import ProfileForm
from content_voice_ui import VoiceForm
from editor import character_menu
from widgets import open_menu


def capture(widget, anchor=None):
    assert widget.isVisible(), (widget, app.activePopupWidget())
    pic = widget.grab()
    if isinstance(widget, QMenu) or anchor:
        frame = pic.toImage()
        for y in (0, frame.height() - 1):
            edge = frame.pixelColor(frame.width() // 2, y)
            if edge.alpha() != 255 or edge.value() < 16:
                errors.append((name, "unexpected popup edge", edge.name()))
    if anchor:
        a = QRect(anchor.mapToGlobal(QPoint()), anchor.size())
        b = QRect(widget.mapToGlobal(QPoint()), widget.size())
        overlap = a.intersected(b).height()
        if overlap > 1 or not anchor.screen().availableGeometry().adjusted(-1, -1, 1, 1).contains(b):
            errors.append((name, a, b))
        area = a.united(b)
        scale = pic.devicePixelRatio()
        pair = QPixmap(area.size() * scale)
        pair.setDevicePixelRatio(scale)
        pair.fill(Qt.lightGray)
        painter = QPainter(pair)
        painter.drawPixmap(a.topLeft() - area.topLeft(), anchor.grab())
        painter.drawPixmap(b.topLeft() - area.topLeft(), pic)
        painter.end()
        pic = pair
    shots.append(pic)


class MenuProbe(QObject):
    def eventFilter(self, popup, event):
        if event.type() == QEvent.Show and isinstance(popup, QMenu):
            QTimer.singleShot(30, popup.close)
            popup.setActiveAction(popup.actions()[0])
            QTimer.singleShot(0, lambda: capture(popup, self.anchor))
        return False


def menu(call, anchor=None):
    probe = MenuProbe()
    probe.anchor = anchor
    app.installEventFilter(probe)
    try:
        call()
    finally:
        app.removeEventFilter(probe)


def combo(box):
    box.window().activateWindow()
    QTest.qWait(180)
    box.showPopup()
    assert not box.style().styleHint(QStyle.SH_ComboBox_Popup, None, box)
    capture(box.view().window(), box)
    box.hidePopup()


def run(w):
    combo(w.language)
    menu(lambda: actions(w), w.more)
    w.list.scrollToTop()
    menu(lambda: character_menu(w, w.list.visualItemRect(w.list.item(0)).center()))
    for cls in (ProfileForm, VoiceForm):
        form = cls(w, w.current.id)
        if cls is VoiceForm:
            form.turn(1)
        form.show()
        app.processEvents()
        menu(form.add_menu, form.add_btn)
        form.close()
    prompt = QInputDialog(w)
    prompt.setLabelText(w.bi("选择角色", "Choose character"))
    prompt.setComboBoxItems([str(i) for i in range(40)])
    prompt.show()
    app.processEvents()
    bounds = prompt.screen().availableGeometry()
    prompt.move(bounds.left() + 50, bounds.bottom() - prompt.height() - 40)
    app.processEvents()
    box = prompt.findChild(QComboBox)
    box.setCurrentIndex(36)
    box.setMaxVisibleItems(5)
    combo(box)
    capture(prompt)
    bottom = QMenu(prompt)
    for i in range(6):
        bottom.addAction(str(i))
    menu(lambda: open_menu(bottom, box), box)
    prompt.close()
    msg = QMessageBox(QMessageBox.Question, "", w.bi("确认修改？", "Apply changes?"),
                      QMessageBox.Yes | QMessageBox.No, w)
    color = QColorDialog(w)
    color.setOption(QColorDialog.DontUseNativeDialog)
    for dlg in (msg, color):
        dlg.show()
        capture(dlg)
        dlg.close()
    long = QMenu(w)
    for i in range(60):
        long.addAction(str(i))
    menu(lambda: open_menu(long, w.more), w.more)


if __name__ == "__main__":
    app = QApplication([])
    app.setStyle("Fusion")
    app.setEffectEnabled(Qt.UI_AnimateCombo, False)
    app.setEffectEnabled(Qt.UI_AnimateMenu, False)
    app.setEffectEnabled(Qt.UI_FadeMenu, False)
    app.setQuitOnLastWindowClosed(False)
    scale = round(app.primaryScreen().devicePixelRatio() * 100)
    directory = Path(sys.argv[2]) / str(scale)
    directory.mkdir(parents=True, exist_ok=True)
    errors, columns = [], []
    with tempfile.TemporaryDirectory() as tmp:
        space = Workspace.create(Path(tmp) / "work", Path(sys.argv[1]).resolve())
        w = Window(space.root)
        w.timer.stop()
        w.show()
        for dark in (False, True):
            if dark != w.dark:
                theme(w, True)
            for index in (0, 1):
                w.language.setCurrentIndex(index)
                name = f"{w.locale_id}-{dark}"
                app.processEvents()
                shots = []
                print(name, flush=True)
                run(w)
                assert len(shots) == 11, (len(shots), errors, [s.size() for s in shots])
                for i, pic in enumerate(shots):
                    assert pic.save(str(directory / f"{name}-{i}.png"))
                columns.append(shots)
        w.watcher.removePaths(w.watcher.files() + w.watcher.directories())
        w.close()
    sheet = QPixmap(1200, 1700)
    sheet.fill(Qt.lightGray)
    painter = QPainter(sheet)
    for j, column in enumerate(columns):
        y = 0
        for pic, height in zip(column, (100, 420, 90, 155, 70, 145, 115, 180, 95, 200, 130)):
            thumb = pic.scaled(296, height - 4, Qt.KeepAspectRatio, Qt.SmoothTransformation)
            thumb.setDevicePixelRatio(1)
            painter.drawPixmap(j * 300, y, thumb)
            y += height
    painter.end()
    assert sheet.save(str(directory / "overview.png"))
    print(scale, errors)
    assert not errors
