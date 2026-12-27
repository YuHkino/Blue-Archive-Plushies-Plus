"""Schema-driven editor for one event. Draft state stays local until review."""
from PySide6.QtCore import Qt
from PySide6.QtWidgets import QComboBox, QHBoxLayout, QSpinBox, QVBoxLayout, QWidget

from unlock_catalog import CAT, EVENT, allowed
from widgets import button, label

# Suggestions, not an authoritative registry. Other valid IDs can be typed.
SAMPLES = {
    "item": "map stick iron_ingot firework_rocket diamond",
    "entity": "wolf cat horse parrot cow sheep pig chicken zombie",
    "block": "stone dirt grass_block snow_block sand obsidian",
    "biome": "plains forest ocean deep_ocean snowy_plains",
    "biome_tag": "is_ocean is_forest is_mountain is_river",
    "dimension": "overworld the_nether the_end",
    "disc": "music_disc_13 music_disc_cat music_disc_blocks music_disc_otherside music_disc_pigstep",
    "eat": "apple bread golden_carrot cooked_beef",
    "drink": "milk_bucket potion honey_bottle",
    "tame": "wolf cat parrot",
}


def selector():
    combo = QComboBox()
    combo.setSizeAdjustPolicy(QComboBox.AdjustToMinimumContentsLengthWithIcon)
    combo.setMinimumContentsLength(8)
    return combo


def read(widget):
    if isinstance(widget, QSpinBox):
        return widget.value()
    if isinstance(widget, QComboBox):
        return widget.currentText().strip() if widget.isEditable() else widget.currentData()
    return True


class Events(QWidget):
    def __init__(self, t, rule, changed):
        super().__init__()
        self.t, self.changed = t, changed
        self.labels = CAT["labels"][t("zh_cn", "en_us")]
        self.cache = {}
        if rule["trigger"] == "event":
            self.cache[rule["action"]] = rule
        self.action, self.match, self.pick = selector(), selector(), selector()
        self.action.setAccessibleName(t("触发行为", "Action"))
        self.pick.setAccessibleName(t("附加条件", "Filter"))
        self.match.setAccessibleName(t("匹配方式", "Matching"))
        self.layout_ = QVBoxLayout(self)
        self.layout_.setContentsMargins(0, 0, 0, 0)
        self.layout_.setSpacing(9)
        self.layout_.addWidget(label(t("触发行为", "Action"), 14, weight=600))
        # Categories are presentation only. Availability always comes from the catalog.
        groups = [
            (t("互动", "Interaction"), "press squeeze place pin retrieve rescue wear bond"),
            (t("载具", "Vehicle"), "ride"),
            (t("移动与状态", "Movement"), "hold swim dive glide sprint crouch climb burning freezing levitating"),
            (t("环境与探索", "World"), "explosion travel"),
            (t("原版交互", "Vanilla"), "trade fish craft smelt eat drink tame breed kill mine"),
        ]
        categories = {key: title for title, keys in groups for key in keys.split()}
        for key in dict.fromkeys([*categories, *EVENT["actions"]]):
            if key not in EVENT["actions"]:
                continue
            text = categories.get(key, t("其他", "Other")) + " · " + self.labels["action." + key].replace("%s", "…")
            self.action.addItem(text, key)
        self.action.setCurrentIndex(self.action.findData(rule.get("action", "press")))
        self.layout_.addWidget(self.action)
        self.params = QHBoxLayout()
        self.layout_.addLayout(self.params)
        self.layout_.addWidget(label(t("附加条件", "Filters"), 14, weight=600))
        self.lines = QVBoxLayout()
        self.layout_.addLayout(self.lines)
        controls = QHBoxLayout()
        self.add = button(t("＋ 添加", "+ Add"), self.append, kind="outline")
        controls.addWidget(self.pick, 1)
        controls.addWidget(self.add)
        self.layout_.addLayout(controls)
        for mode in EVENT["match"]:
            self.match.addItem(self.labels[mode].strip(), mode)
        self.layout_.addWidget(self.match)
        self.rows = {}
        self.current = None
        self.switch()
        self.action.currentIndexChanged.connect(self.switch)
        self.action.currentIndexChanged.connect(changed)
        self.match.currentIndexChanged.connect(changed)

    def caption(self, key):
        names = {"time": ("时间", "Time"), "weather": ("天气", "Weather"),
                 "disc": ("唱片", "Music disc"), "below": ("脚下方块", "Block below"),
                 "biome_tag": ("群系标签", "Biome tag"), "offhand": ("副手物品", "Offhand item"),
                 "fluid": ("流体", "Fluid"), "sky": ("天空", "Sky"),
                 "ride": ("载具", "Vehicle"), "explosion": ("半径", "Radius"),
                 "bond": ("羁绊等级", "Bond level")}
        if key in names:
            return self.t(*names[key])
        prefix = "action." if key in EVENT["actions"] else "filter."
        return self.labels[prefix + key].replace("%s", "").strip()

    def field(self, key, spec, value):
        kind = spec["type"]
        title = self.caption(key)
        if kind == "flag":
            return label("✓ " + title, 13, weight=600)
        if kind == "integer":
            edit = QSpinBox()
            low, high = spec["minimum"], spec["maximum"]
            edit.setRange(low, high)
            edit.setValue(value if value is not None else max(0, low))
            edit.setSuffix(f"   [{low} … {high}]")
            edit.valueChanged.connect(self.changed)
        else:
            edit = selector()
            if kind == "enum":
                for item in spec["values"]:
                    edit.addItem(self.labels["option." + item], item)
                if value is not None:
                    edit.setCurrentIndex(edit.findData(value))
                edit.currentIndexChanged.connect(self.changed)
            else:
                edit.setEditable(True)
                edit.setInsertPolicy(QComboBox.NoInsert)
                for sample in SAMPLES.get(key, SAMPLES[kind]).split():
                    edit.addItem("minecraft:" + sample)
                edit.setCurrentIndex(-1)
                edit.lineEdit().setPlaceholderText(edit.itemText(0))
                edit.setToolTip(self.t("输入完整 ID，标签不带 #", "Enter a namespaced ID without #"))
                edit.setEditText(value or "")
                edit.completer().setFilterMode(Qt.MatchContains)
                edit.editTextChanged.connect(self.changed)
        edit.setAccessibleName(title)
        return edit

    def switch(self, *_):
        if self.current:
            self.cache[self.current] = self.rule()
        self.current = self.action.currentData()
        rule = self.cache.get(self.current, {})
        self.match.blockSignals(True)
        self.match.setCurrentIndex(self.match.findData(rule.get("match", "all")))
        self.match.blockSignals(False)
        for layout in (self.params, self.lines):
            while layout.count():
                old = layout.takeAt(0).widget()
                old.hide()
                old.deleteLater()
        self.rows.clear()
        self.value = None
        spec = EVENT["actions"][self.current].get("value")
        if spec:
            self.value = self.field(self.current, spec, rule.get("value"))
            self.params.addWidget(label(self.caption(self.current)))
            self.params.addWidget(self.value, 1)
        for key, value in rule.get("conditions", {}).items():
            self.insert(key, value)
        self.refresh()

    def insert(self, key, value):
        spec = allowed(self.current)[key]
        line = QWidget()
        row = QHBoxLayout(line)
        row.setContentsMargins(0, 0, 0, 0)
        if spec["type"] != "flag":
            row.addWidget(label(self.caption(key)))
        field = self.field(key, spec, value)
        row.addWidget(field, 1)
        remove = button("×", lambda: self.remove(key), kind="outline")
        remove.setAccessibleName(self.t("移除 ", "Remove ") + self.caption(key))
        row.addWidget(remove)
        self.lines.addWidget(line)
        self.rows[key] = (line, field)

    def append(self):
        if self.add.isEnabled():
            self.insert(self.pick.currentData(), None)
            self.refresh()
            self.changed()

    def remove(self, key):
        line, _ = self.rows.pop(key)
        self.lines.removeWidget(line)
        line.hide()
        line.deleteLater()
        self.refresh()
        self.changed()

    def refresh(self):
        self.pick.clear()
        for key in allowed(self.current):
            if key not in self.rows:
                self.pick.addItem(self.caption(key), key)
        limit = EVENT["maxConditions"]
        self.add.setEnabled(len(self.rows) < limit and self.pick.count() > 0)
        self.pick.setEnabled(self.add.isEnabled())
        self.add.setText(self.t("＋ 添加", "+ Add") + f"  {len(self.rows)}/{limit}")
        self.match.setVisible(bool(self.rows))

    def rule(self):
        row = dict(trigger="event", action=self.current)
        if self.value is not None:
            row["value"] = read(self.value)
        if self.rows:
            row.update(match=self.match.currentData(),
                       conditions={k: read(field) for k, (_, field) in self.rows.items()})
        return row
