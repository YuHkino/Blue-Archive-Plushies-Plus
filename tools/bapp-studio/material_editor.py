"""Draft-only texture slot choices using the current cutout/translucent contract."""
from pathlib import Path

from PySide6.QtCore import QBuffer, QIODevice, QSize, Qt, Signal
from PySide6.QtGui import QImageReader, QPixmap
from PySide6.QtWidgets import QComboBox, QHeaderView, QLabel, QTableWidget, QTableWidgetItem


class MaterialSlots(QTableWidget):
    changed = Signal()

    def __init__(self, translate, selected=(), parent=None):
        super().__init__(0, 4, parent)
        self.t = translate
        self.initial = list(selected)
        self.choices = {}
        self.setHorizontalHeaderLabels([
            self.t("贴图", "Texture"), self.t("槽位", "Slot"),
            self.t("引用与状态", "Reference and status"), self.t("材质", "Material")])
        self.verticalHeader().hide()
        self.setSelectionMode(QTableWidget.SelectionMode.NoSelection)
        self.setEditTriggers(QTableWidget.EditTrigger.NoEditTriggers)
        self.setWordWrap(False)
        self.horizontalHeader().setSectionResizeMode(0, QHeaderView.ResizeMode.ResizeToContents)
        self.horizontalHeader().setSectionResizeMode(1, QHeaderView.ResizeMode.ResizeToContents)
        self.horizontalHeader().setSectionResizeMode(2, QHeaderView.ResizeMode.Stretch)
        self.horizontalHeader().setSectionResizeMode(3, QHeaderView.ResizeMode.ResizeToContents)
        self.setMinimumHeight(175)
        self.setMaximumHeight(270)

    def selected(self):
        chosen = [slot for slot, combo in self.choices.items() if combo.currentData() == "translucent"]
        # Keep the existing material order on a no-op edit.
        return ([slot for slot in self.initial if slot in chosen]
                + [slot for slot in chosen if slot not in self.initial])

    def load_model(self, model, images, issues=None):
        selected = self.selected() if self.choices else self.initial
        self.initial = list(selected)
        self.choices = {}
        textures = model.get("textures", {})
        used = {face.get("texture") for element in model.get("elements", [])
                for face in element.get("faces", {}).values()}
        slots = list(textures)
        slots.extend(slot[1:] for slot in selected if slot[1:] not in textures)
        self.setRowCount(len(slots))
        for row, slot in enumerate(slots):
            ref = "#" + slot
            error = ((issues or {}).get(slot, "") if slot in textures
                     else self.t("模型中不存在此槽位", "Slot missing from model"))
            thumbnail = QLabel()
            thumbnail.setFixedSize(48, 48)
            thumbnail.setAlignment(Qt.AlignmentFlag.AlignCenter)
            source = images.get(slot)
            if source is not None:
                try:
                    if isinstance(source, Path):
                        reader = QImageReader(str(source), b"png")
                    else:
                        buffer = QBuffer()
                        buffer.setData(source)
                        buffer.open(QIODevice.OpenModeFlag.ReadOnly)
                        reader = QImageReader(buffer, b"png")
                    size = reader.size()
                    if size.isEmpty() or max(size.width(), size.height()) > 4096:
                        raise ValueError(self.t("无效或过大的 PNG", "Invalid or oversized PNG"))
                    image = reader.read()
                    if image.isNull():
                        raise ValueError(self.t("PNG 无法解码", "Cannot decode PNG"))
                    thumbnail.setPixmap(QPixmap.fromImage(image).scaled(
                        QSize(44, 44), Qt.AspectRatioMode.KeepAspectRatio,
                        Qt.TransformationMode.FastTransformation))
                except (OSError, ValueError) as exc:
                    error = str(exc)
            else:
                error = error or self.t("缺失贴图或槽位", "Missing texture or slot")
            if error:
                thumbnail.setText("!")
            self.setCellWidget(row, 0, thumbnail)
            self.setItem(row, 1, QTableWidgetItem(ref))
            status = str(textures.get(slot, "—"))
            if error:
                status += "\n" + self.t("错误", "Error") + " · " + error
            if ref not in used:
                status += "\n" + self.t("未用于模型面", "Unused by model faces")
            item = QTableWidgetItem(status)
            item.setToolTip(status + ("\n" + str(source) if isinstance(source, Path) else ""))
            self.setItem(row, 2, item)
            combo = QComboBox()
            combo.addItem(self.t("裁切", "Cutout"), "cutout")
            combo.addItem(self.t("半透明", "Translucent"), "translucent")
            combo.setCurrentIndex(1 if ref in selected else 0)
            # Invalid existing choices remain visible and fail normal plan validation.
            combo.setEnabled(ref in used or ref in selected)
            combo.currentIndexChanged.connect(lambda _index: self.changed.emit())
            self.choices[ref] = combo
            self.setCellWidget(row, 3, combo)
            self.setRowHeight(row, 60)

    def load_doll(self, doll):
        self.load_model({"textures": {slot: path.name for slot, path in doll.textures.items()},
                         "elements": [element for layer in doll.layers.values() for element in layer]},
                        doll.textures)
