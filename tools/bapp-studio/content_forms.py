"""Dialogs for student files, unlock rules and sewing costs in a content workspace."""
import copy
import json
from unlock_ui import Events
from unlock_catalog import CAT, hint

from PySide6.QtWidgets import (
    QCheckBox, QComboBox, QFormLayout, QHBoxLayout, QInputDialog, QLineEdit, QListWidget, QListWidgetItem,
    QMenu, QPlainTextEdit, QScrollArea, QSpinBox, QVBoxLayout,
)

import content_acquire as acquire
import content_editor
import content_profile as profile
from content_json import decode
from content_rules import KEY, LOCALES, PROFILE_ROWS, TRIGGERS, parents
from editor import DraftDialog
from widgets import MUTED, box, button, label, open_menu

LANGUAGE = dict(zh_cn="简体中文", en_us="English", ja_jp="日本語", ko_kr="한국어")


def note(text):
    widget = label(text, 12, MUTED)
    widget.setWordWrap(True)
    return widget


class Form(DraftDialog):
    """A dialog that turns into one validated plan for the whole workspace."""
    def __init__(self, w, title, key):
        super().__init__(w, title)
        self.space = w.project.workspace
        self.key = key

    def edit(self, draft):
        raise NotImplementedError

    def plan(self):
        draft = self.space.draft()
        self.edit(draft)
        return content_editor.finish(self.w, self.space, draft), None, self.key


class ProfileForm(Form):
    def __init__(self, w, key):
        name = w.project.dolls[key].title(w.locale_id)
        super().__init__(w, w.bi("学生档案", "Student file") + " · " + name, key)
        t, self.loading = self.t, False
        self.resize(min(960, w.width()), 700)
        files = self.space.files
        self.base = profile.student(files, key)
        self.mode = QComboBox()
        for value, title in (("inherit", t("共用本体资料", "Share the student's file")),
                             ("extend", t("在本体资料上增改", "Share, with changes")),
                             ("replace", t("独立资料，不再跟随本体", "Independent file"))):
            if self.base or value == "replace":
                self.mode.addItem(title, value)
        self.stored = profile.mode(files, key)
        self.mode.setCurrentIndex(self.mode.findData(self.stored))
        if self.base:
            self.col.addWidget(self.mode)
        viewers = profile.affected(files, key)
        if viewers:
            self.col.addWidget(note(t("以下款式共用这份资料，会一起变化：", "These designs share this file and will change too: ")
                                    + ", ".join(viewers)))
        self.users = profile.usage(files)
        body = QHBoxLayout()
        self.col.addLayout(body, 1)
        left = QVBoxLayout()
        body.addLayout(left, 2)
        self.list = QListWidget()
        self.list.currentRowChanged.connect(self.show_row)
        left.addWidget(self.list, 1)
        tools = QHBoxLayout()
        self.add_btn = button(t("添加", "Add"), self.add_menu, kind="outline")
        self.remove_btn = button(t("移除", "Remove"), self.remove_row, kind="outline")
        self.up_btn = button("↑", lambda: self.move_row(-1), kind="outline", tip=t("上移", "Move up"))
        self.down_btn = button("↓", lambda: self.move_row(1), kind="outline", tip=t("下移", "Move down"))
        for item in (self.add_btn, self.remove_btn, self.up_btn, self.down_btn):
            tools.addWidget(item)
        left.addLayout(tools)
        area = QScrollArea()
        area.setWidgetResizable(True)
        pane = box(True, 8, (4, 0, 10, 0))
        area.setWidget(pane)
        body.addWidget(area, 5)
        self.info = note("")
        pane.layout().addWidget(self.info)
        self.everyone = QCheckBox()
        self.everyone.toggled.connect(self.store)
        pane.layout().addWidget(self.everyone)
        self.texts, self.titles = {}, {}
        for lang in LOCALES:
            pane.layout().addWidget(label(LANGUAGE[lang], 13, MUTED))
            title = QLineEdit()
            title.setPlaceholderText(t("条目标题", "Row title"))
            title.textEdited.connect(self.store)
            self.titles[lang] = title
            pane.layout().addWidget(title)
            text = QPlainTextEdit()
            text.setTabChangesFocus(True)
            text.setFixedHeight(76)
            text.textChanged.connect(self.store)
            self.texts[lang] = text
            pane.layout().addWidget(text)
        pane.layout().addStretch()
        self.footer()
        self.rows = profile.rows(files, key)
        if not self.rows and not self.base:
            self.rows = profile.template(files)  # Blank standard rows for a student without a file.
        self.parked = None  # Edits set aside while the shared file is being previewed.
        self.mode.currentIndexChanged.connect(self.mode_changed)
        self.fill(0)
        self.dirty = False

    @property
    def target(self):
        return self.mode.currentData()

    def title_of(self, row):
        return row.titles.get(self.w.locale_id) or row.titles["zh_cn"] or row.id

    def fill(self, index):
        self.loading = True
        self.list.clear()
        for row in self.rows:
            mark = "" if row.own or not self.base else self.t("  · 继承", "  · inherited")
            if row.blank:
                mark = self.t("  · 未填写", "  · empty")
            QListWidgetItem(self.title_of(row) + mark, self.list)
        self.loading = False
        self.list.setCurrentRow(min(index, len(self.rows) - 1))
        self.show_row(self.list.currentRow())

    def show_row(self, index):
        if self.loading:
            return
        self.loading = True
        row = self.rows[index] if 0 <= index < len(self.rows) else None
        editable = self.target != "inherit"
        custom = bool(row) and (not row.label or profile.dedicated(row.label, self.key))
        others = sorted(self.users.get(row.value, set()) - {self.key}) if row and row.value else []
        for lang in LOCALES:
            self.texts[lang].setPlainText(row.texts[lang] if row else "")
            self.texts[lang].setEnabled(editable and bool(row))
            self.titles[lang].setText(row.titles[lang] if row else "")
            self.titles[lang].setVisible(custom)
            self.titles[lang].setEnabled(editable)
        self.info.setText((row.id + ("  ·  " + self.t("段落", "section") if row.section == "sections" else "")) if row else "")
        self.everyone.setVisible(bool(others) and editable)
        self.everyone.setText(self.t(f"同时修改共用此词条的 {len(others)} 位学生。不勾选则只改这一位。",
                                     f"Also change the {len(others)} students sharing this wording. Otherwise only this one."))
        self.everyone.setToolTip(", ".join(others))
        self.everyone.setChecked(bool(row) and row.everyone)
        for item in (self.add_btn, self.remove_btn):
            item.setEnabled(editable)
        free = self.target == "replace"
        self.up_btn.setEnabled(free)
        self.down_btn.setEnabled(free)
        self.loading = False

    def store(self, *_):
        index = self.list.currentRow()
        if self.loading or not 0 <= index < len(self.rows):
            return
        row = self.rows[index]
        for lang in LOCALES:
            row.texts[lang] = self.texts[lang].toPlainText()
            row.titles[lang] = self.titles[lang].text()
        row.everyone = self.everyone.isChecked()
        self.changed()

    def mode_changed(self, *_):
        if self.target != "inherit" and self.parked is not None:
            self.rows, self.parked = self.parked, None
        elif self.target == "inherit" and self.parked is None:
            self.parked = self.rows
            draft = self.space.draft()
            profile.save(draft, self.key, "inherit", [])
            self.rows = profile.rows(draft.files, self.key)  # Preview what the shared file shows.
        self.changed()
        self.fill(self.list.currentRow())

    def add_menu(self):
        menu = QMenu(self)
        for row in profile.template(self.space.files, self.rows):
            menu.addAction(self.title_of(row)).triggered.connect(lambda _=False, row=row: self.add_row(row))
        menu.addSeparator()
        for section, title in (("fields", self.t("自定义条目…", "Custom row…")), ("sections", self.t("自定义段落…", "Custom section…"))):
            menu.addAction(title).triggered.connect(lambda _=False, section=section: self.add_custom(section))
        open_menu(menu, self.add_btn)

    def add_custom(self, section):
        text, ok = QInputDialog.getText(self, self.t("自定义条目", "Custom row"),
                                        self.t("条目 ID（小写字母、数字、点、短横线、下划线）", "Row id (a-z, 0-9, dot, dash, underscore)"))
        ident = text.strip()
        if ok and KEY.fullmatch(ident) and ident != "cv" and (section, ident) not in {(r.section, r.id) for r in self.rows}:
            self.add_row(profile.Row(section, ident))
        elif ok:
            self.error.setText(self.t("条目 ID 无效或已存在", "Invalid or existing row id"))

    def add_row(self, row):
        count = sum(r.section == row.section for r in self.rows)
        if count >= PROFILE_ROWS[row.section]:
            self.error.setText(self.t("条目已达上限", "Row limit reached"))
            return
        at = count if row.section == "fields" else len(self.rows)
        self.rows.insert(at, row)
        self.changed()
        self.fill(at)

    def remove_row(self):
        index = self.list.currentRow()
        if index >= 0:
            self.rows.pop(index)
            self.changed()
            self.fill(index)

    def move_row(self, step):
        a = self.list.currentRow()
        b = a + step
        if 0 <= a < len(self.rows) and 0 <= b < len(self.rows) and self.rows[a].section == self.rows[b].section:
            self.rows[a], self.rows[b] = self.rows[b], self.rows[a]
            self.changed()
            self.fill(b)

    def edit(self, draft):
        profile.save(draft, self.key, self.target, copy.deepcopy(self.rows))


class CostEditor(QFormLayout):
    def __init__(self, t, cost, changed):
        super().__init__()
        self.rows = []
        for number, need in enumerate(cost, 1):
            kind, name, count = QComboBox(), QLineEdit(need.get("item", need.get("tag"))), QSpinBox()
            kind.addItem(t("物品", "Item"), "item")
            kind.addItem(t("标签", "Tag"), "tag")
            kind.setCurrentIndex(kind.findData("tag" if "tag" in need else "item"))
            count.setRange(1, 64)
            count.setValue(need["count"])
            name.setPlaceholderText("minecraft:string")
            line = QHBoxLayout()
            line.addWidget(kind)
            line.addWidget(name, 1)
            line.addWidget(label("×", 14, MUTED))
            line.addWidget(count)
            self.addRow(t(f"材料 {number}", f"Ingredient {number}"), line)
            self.rows.append((kind, name, count))
            kind.currentIndexChanged.connect(changed)
            name.textEdited.connect(changed)
            count.valueChanged.connect(changed)

    def value(self):
        return [{kind.currentData(): acquire.identifier(name.text()), "count": count.value()} for kind, name, count in self.rows]

    def enable(self, on):
        for row in self.rows:
            for widget in row:
                widget.setEnabled(on)


class AcquireForm(Form):
    """Unlock rule and cost of one design."""
    def __init__(self, w, key):
        super().__init__(w, w.bi("获取方式与材料", "Unlock and materials") + " · " + w.project.dolls[key].title(w.locale_id), key)
        t = self.t
        area_size = w.screen().availableGeometry()
        self.resize(min(980, area_size.width() - 32), min(730, area_size.height() - 72))
        draft = self.space.draft()
        buffs = draft.json("catalog/buffs.json")
        self.variant = key in parents(buffs)
        self.stored_rule = draft.json("catalog/variant_unlocks.json")["rules"].get(key)
        self.default_rule = acquire.default_rule(buffs, key)
        costs = draft.json("catalog/sewing.json")
        self.stored_cost, self.default_cost = costs["overrides"].get(key), costs["default"]

        self.version = draft.json("catalog/variant_unlocks.json")["version"]
        self.base = w.project.dolls[parents(buffs).get(key, key)]
        body = QHBoxLayout()
        self.col.addLayout(body, 1)

        def panel(style):
            area = QScrollArea()
            area.setWidgetResizable(True)
            frame = box(True, gap=10, margins=(14, 14, 14, 14), name=style)
            area.setWidget(frame)
            body.addWidget(area, 1)
            return frame.layout()

        left = panel("")
        right = panel("tile")
        left.addWidget(label(t("纸样解锁", "Pattern unlock"), 15, weight=600))
        self.rule_default = QCheckBox(t("使用默认条件", "Use default unlock"))
        self.rule_default.setToolTip(acquire.describe_rule(self.default_rule, t))
        self.trigger = QComboBox()
        self.trigger.addItem(t("自定义事件", "Custom event"), "event")
        for name in TRIGGERS:
            text = acquire.describe_rule({"trigger": name, TRIGGERS[name]: "…"}, t)
            self.trigger.addItem(text, name)
        self.trigger.addItem(t("兼容按压 · v2", "Legacy press · v2"), "press")
        self.number, self.item = QSpinBox(), QLineEdit()
        self.number.setRange(1, 32)
        self.item.setPlaceholderText("minecraft:map")
        rule = self.stored_rule or self.default_rule
        self.match = QComboBox()
        self.match.addItem(t("全部满足", "Match all"), "all")
        self.match.addItem(t("任一满足", "Match any"), "any")
        self.match.setCurrentIndex(self.match.findData(rule.get("match", "all")))
        self.options = {}
        choices = QVBoxLayout()
        for key_id, text in acquire.conditions(t).items():
            option = QCheckBox(text)
            option.setChecked(rule["trigger"] == "press" and key_id in rule["conditions"])
            self.options[key_id] = option
            choices.addWidget(option)
            option.toggled.connect(self.update_state)
        self.match.currentIndexChanged.connect(self.update_state)
        self.trigger.setCurrentIndex(self.trigger.findData(rule["trigger"]) if self.stored_rule else 0)
        self.number.setValue(rule.get("count", rule.get("radius", 3)))
        self.item.setText(rule.get("item", ""))
        self.rule_default.setChecked(self.stored_rule is None)
        self.events = Events(t, rule, self.update_state)
        self.meaning = note("")
        self.legacy = QCheckBox(t("显示旧版规则", "Show legacy rules"))
        self.legacy.toggled.connect(self.update_state)
        if self.variant:
            for widget in (self.rule_default, self.trigger, self.legacy, self.events, self.match):
                left.addWidget(widget)
            left.addLayout(choices)
            for widget in (self.number, self.item):
                left.addWidget(widget)
        else:
            left.addWidget(note(t("学生本体固定消耗一张空白纸样。", "Base students always use one blank pattern.")))
        right.addWidget(label(t("解锁提示预览", "Unlock preview"), 15, weight=600))
        self.hints = {}
        for locale, title in LANGUAGE.items():
            right.addWidget(label(title, 12, MUTED))
            self.hints[locale] = label()
            self.hints[locale].setWordWrap(True)
            right.addWidget(self.hints[locale])
        right.addWidget(self.meaning)
        self.json_toggle = QCheckBox(t("高级 · 查看 JSON", "Advanced · Show JSON"))
        self.raw = QPlainTextEdit()
        self.raw.setReadOnly(True)
        self.raw.setMinimumHeight(170)
        self.raw.hide()
        self.json_toggle.toggled.connect(self.raw.setVisible)
        right.addWidget(self.json_toggle)
        right.addWidget(self.raw)
        right.addWidget(note(t("仅检查格式。注册 ID 为可搜索示例，未验证存在性和玩法可达性。僵尸马等可能无法在生存中获取。",
                               "IDs are searchable examples. Registry existence and reachability are unverified. Zombie horses may be unavailable in survival.")))
        right.addStretch()
        left.addWidget(label(t("缝纫材料", "Sewing materials"), 15, weight=600))
        self.cost_default = QCheckBox(t("使用默认材料", "Use default materials"))
        self.cost_default.setChecked(self.stored_cost is None)
        left.addWidget(self.cost_default)
        left.addWidget(note(acquire.describe_cost(self.default_cost)))
        self.cost = CostEditor(t, self.stored_cost or self.default_cost, self.update_state)
        left.addLayout(self.cost)
        left.addWidget(note(t("此处只检查格式。物品和标签是否存在、标签是否含玩偶，由游戏读取时判断。",
                                  "Only the format is checked here. The game decides whether items and tags exist and whether a tag contains plushies.")))
        left.addStretch()
        self.footer()
        self.trigger.currentIndexChanged.connect(self.update_state)
        self.number.valueChanged.connect(self.update_state)
        self.item.textChanged.connect(self.update_state)
        self.rule_default.toggled.connect(self.update_state)
        self.cost_default.toggled.connect(self.update_state)
        self.update_state()
        self.dirty = False

    def rule(self):
        if self.rule_default.isChecked():
            return None
        name = self.trigger.currentData()
        if name == "event":
            return self.events.rule()
        if name == "press":
            original = self.stored_rule["conditions"] if (self.stored_rule or {}).get("trigger") == "press" else []
            keys = [k for k in dict.fromkeys([*original, *self.options]) if self.options[k].isChecked()]
            result = dict(trigger=name, match=self.match.currentData(), conditions=keys)
            if "offhand" in keys:
                result["item"] = acquire.identifier(self.item.text())
            return result
        param = TRIGGERS[name]
        value = {"trigger": name}
        if param:
            value[param] = acquire.identifier(self.item.text()) if param == "item" else self.number.value()
        return value

    def update_state(self, *_):
        custom = not self.rule_default.isChecked()
        advanced = self.variant and custom and self.trigger.currentData() == "press"
        for widget in (self.match, *self.options.values()):
            widget.setVisible(advanced)
        param = TRIGGERS.get(self.trigger.currentData()) if custom else None
        self.trigger.setEnabled(custom)
        self.number.setVisible(self.variant and param in ("count", "radius"))
        self.item.setVisible(self.variant and (param == "item" or advanced and self.options["offhand"].isChecked()))
        self.events.setVisible(self.variant and custom and self.trigger.currentData() == "event")
        self.legacy.setVisible(self.variant and custom)
        self.trigger.setVisible(self.variant and custom)
        for i in range(self.trigger.count()):
            visible = self.legacy.isChecked() or self.trigger.itemData(i) in ("event", "paper", "biomes", self.trigger.currentData())
            self.trigger.view().setRowHidden(i, not visible)
        rule = self.rule() or self.default_rule
        self.raw.setPlainText(json.dumps(rule, ensure_ascii=False, indent=2) if custom else
                              self.t("无覆盖条目（使用默认规则）", "No override entry (using default)"))
        event = rule["trigger"] == "event"
        problem = acquire.unlock_error(rule)
        self.error.setText(problem)
        minimum = CAT["eventRules"]["module"] if event else CAT["events"][rule["trigger"]]["module"]
        for locale, text in self.hints.items():
            text.setText("—" if problem else hint(rule, locale, self.base.title(locale)))
        if not custom:
            status = self.t("默认条件 · 无覆盖", "Default · no override")
        elif minimum > self.version:
            status = self.t("确认后同步升级两份声明", "Upgrade both declarations on confirmation")
            status += f" · v{self.version} → v{minimum}"
        else:
            status = f"variant_unlocks · v{self.version}"
        if event and rule.get("match") == "any":
            status += self.t(" · 上下界分别参与任一匹配，区间请选全部满足。",
                             " · Bounds are independent. Use All for an interval.")
        self.meaning.setText(status)
        self.cost.enable(not self.cost_default.isChecked())
        self.changed()

    def edit(self, draft):
        if self.variant:
            acquire.set_rule(draft, self.key, self.rule())
        acquire.set_cost(draft, self.key, None if self.cost_default.isChecked() else self.cost.value())


class DefaultCostForm(Form):
    def __init__(self, w):
        super().__init__(w, w.bi("默认缝纫材料", "Default sewing materials"), None)
        self.resize(600, 380)
        draft = self.space.draft()
        users = acquire.default_users(draft)
        self.col.addWidget(note(self.t(f"影响 {len(users)} 款没有单独设置材料的角色。", f"Applies to {len(users)} designs without their own materials.")))
        self.cost = CostEditor(self.t, draft.json("catalog/sewing.json")["default"], self.changed)
        self.col.addLayout(self.cost)
        self.col.addStretch()
        self.footer()
        self.dirty = False

    def edit(self, draft):
        acquire.set_cost(draft, None, self.cost.value())


def summary(project, key, t, language):
    """Lines for the inspector: student file rows, unlock text, cost text."""
    files = project.files
    rows = [(r.titles.get(language) or r.titles["zh_cn"], r.texts.get(language) or r.texts["zh_cn"]) for r in profile.rows(files, key)]
    buffs, rules = decode(files["catalog/buffs.json"]), decode(files["catalog/variant_unlocks.json"])["rules"]
    costs = decode(files["catalog/sewing.json"])
    mark = t("（默认）", " (default)")
    unlock = acquire.describe_rule(rules.get(key) or acquire.default_rule(buffs, key), t) + ("" if key in rules else mark)
    cost = acquire.describe_cost(costs["overrides"].get(key, costs["default"])) + ("" if key in costs["overrides"] else mark)
    return rows, unlock, cost
