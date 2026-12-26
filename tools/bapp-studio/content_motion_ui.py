"""Motion manager, preview player and binding review for content workspaces. There is no keyframe editor."""
from pathlib import Path
from time import monotonic

from PySide6.QtCore import Qt, QTimer
from PySide6.QtWidgets import (
    QCheckBox, QComboBox, QDialog, QFileDialog, QFormLayout, QHBoxLayout, QInputDialog, QLineEdit, QListWidget,
    QListWidgetItem, QSlider, QSpinBox, QTableWidget, QTableWidgetItem, QHeaderView, QVBoxLayout, QWidget,
)

import content_author as author
import content_editor
import content_motion as motions
import content_sources as sources
import viewport
from content_editor import ask
from content_forms import LANGUAGE, Form, note
from content_json import decode
from content_rules import FAILURES, LOCALES
from content_store import Draft, check
from editor import DraftDialog
from widgets import Canvas, MUTED, box, button, label

FORMATS = "Motion (*.json *.bbmodel)"
STEPS = 1000


class Player(QWidget):
    """Plays one motion of a draft on one design, whole or reduced to a single part."""
    def __init__(self, w, height=300):
        super().__init__()
        self.w, self.t = w, w.bi
        self.context = self.doll = self.action = self.shown = None
        self.time, self.last = 0., None
        col = QVBoxLayout(self)
        col.setContentsMargins(0, 0, 0, 0)
        self.canvas = Canvas(w.t)
        self.canvas.setMinimumHeight(height)
        col.addWidget(self.canvas, 1)
        row = QHBoxLayout()
        self.play_btn = button(self.t("播放", "Play"), self.toggle, kind="outline")
        self.slider = QSlider(Qt.Orientation.Horizontal)
        self.slider.setRange(0, STEPS)
        self.slider.valueChanged.connect(self.seek)
        self.clock = label("", 12, MUTED)
        self.part = QComboBox()
        self.part.currentIndexChanged.connect(self.choose_part)
        for item in (self.play_btn, self.slider, self.clock, self.part):
            row.addWidget(item, 1 if item is self.slider else 0)
        col.addLayout(row)
        self.timer = QTimer(self)
        self.timer.setInterval(33)
        self.timer.timeout.connect(self.advance)

    def load(self, files, action, target):
        """target None clears the preview."""
        self.close_preview()
        self.action = action
        self.part.blockSignals(True)
        self.part.clear()
        self.part.addItem(self.t("完整模型", "Whole model"), None)
        if target:
            context = author.preview(Draft(files), target, self.w.project.workspace.state / "preview")
            self.doll = context.__enter__()
            self.context = context
            self.frame = viewport.camera_frame(self.doll)
            for index, part in enumerate(action["clip"]["parts"] if action else ()):
                self.part.addItem(self.t(f"部件 {index + 1} · 元素 {part['first']}–{part['end'] - 1}",
                                         f"Part {index + 1} · elements {part['first']}–{part['end'] - 1}"), index)
        self.part.blockSignals(False)
        self.part.setVisible(self.part.count() > 1)
        for item in (self.play_btn, self.slider):
            item.setEnabled(bool(target and action))
        self.choose_part()
        self.slider.setValue(0)
        self.seek(0)

    def choose_part(self, *_):
        if self.doll is None:
            self.canvas.present(None, True, self.t("没有可预览的动作", "Nothing to preview"))
            return
        self.shown = self.doll, self.action
        index = self.part.currentData()
        if index is not None and self.action["clip"]["parts"][index]["end"] <= len(self.doll.layers["cutout"]):
            self.shown = motions.isolate(self.doll, self.action, index)
        self.canvas.present_model(self.doll, self.draw, self.t("无法显示三维预览", "3D preview unavailable"))

    def draw(self, _, size, yaw, pitch):
        side = min(self.canvas.width(), self.canvas.height())
        pan = self.canvas.pan.x() * 2 / side, -self.canvas.pan.y() * 2 / side
        doll, action = self.shown
        return viewport.render(doll, size, yaw, pitch, action, self.time, self.frame, self.canvas.zoom, pan)

    @property
    def seconds(self):
        return self.action["clip"]["seconds"] if self.action else 0

    def seek(self, value):
        self.time = self.seconds * value / STEPS
        self.clock.setText(f"{self.time:.1f} / {self.seconds:.1f} s")
        self.canvas.update()

    def toggle(self):
        if self.timer.isActive():
            self.stop()
            return
        if self.slider.value() >= STEPS:
            self.slider.setValue(0)
        self.last = monotonic()
        self.timer.start()
        self.play_btn.setText(self.t("暂停", "Pause"))

    def stop(self):
        self.timer.stop()
        self.play_btn.setText(self.t("播放", "Play"))

    def advance(self):
        now = monotonic()
        moment, self.last = self.time + now - self.last, now
        if moment >= self.seconds and self.action.get("playback", "ONCE") == "MUSIC_LOOP":
            moment %= self.seconds
        self.slider.blockSignals(True)
        self.slider.setValue(min(STEPS, int(moment / self.seconds * STEPS)))
        self.slider.blockSignals(False)
        self.time = min(moment, self.seconds)
        self.clock.setText(f"{self.time:.1f} / {self.seconds:.1f} s")
        self.canvas.update()
        if self.time >= self.seconds:
            self.stop()

    def close_preview(self):
        self.stop()
        self.canvas.present(None, True)
        if self.context:
            self.context.__exit__(None, None, None)
        self.context = self.doll = self.shown = None


def choose_file(w, files, title):
    file, _ = QFileDialog.getOpenFileName(w, title, str(Path.home()), FORMATS)
    return (motions.read(file, files), file) if file else (None, None)


class BindingReview(QDialog):
    """Show a part motion on the current model. Only an explicit confirmation records the new fingerprint."""
    def __init__(self, w, draft, name, target, earlier=None):
        super().__init__(w)
        self.w, self.t, self.draft, self.name, self.target = w, w.bi, draft, name, target
        t = self.t
        self.imported = {}
        self.setWindowTitle(t("复核动作绑定", "Review motion binding"))
        self.resize(min(860, w.width()), 720)
        col = QVBoxLayout(self)
        col.setContentsMargins(24, 18, 24, 20)
        col.setSpacing(10)
        col.addWidget(label(f"{name}  →  {target}", 20, weight=650))
        col.addWidget(note(t("部件动作按元素序号绑定。请播放动作，并在右下角逐个切换部件，确认每段轨道移动的仍是正确的部位。",
                             "Part motions address elements by number. Play the motion and step through the parts at the lower right to confirm that every track still moves the right piece.")))
        self.report = note("")
        col.addWidget(self.report)
        self.player = Player(w, 360)
        col.addWidget(self.player, 1)
        self.agreed = QCheckBox(t("已逐段核对，部件与动作对应正确", "I checked every part. The mapping is correct"))
        col.addWidget(self.agreed)
        self.error = label("", 12, "#c45a33")
        self.error.setWordWrap(True)
        col.addWidget(self.error)
        row = QHBoxLayout()
        row.addWidget(button(t("返回", "Back"), self.reject, kind="outline"))
        row.addWidget(button(t("改用新的动作文件…", "Use a new motion file…"), self.replace, kind="outline"))
        row.addWidget(button(t("不再用于本款", "Stop using it here"), self.detach, kind="outline"))
        row.addStretch()
        self.confirm_btn = button(t("确认绑定", "Confirm binding"), self.confirm, kind="primary")
        self.confirm_btn.setAutoDefault(False)
        row.addWidget(self.confirm_btn)
        col.addLayout(row)
        self.agreed.toggled.connect(self.confirm_btn.setEnabled)
        self.finished.connect(lambda _: self.player.close_preview())
        self.earlier = earlier
        self.show_motion()

    def show_motion(self):
        t, files = self.t, self.draft.files
        row = motions.action(files, self.name)
        fault = motions.problem(files, self.name, self.target, bound=False)
        old = None
        if self.earlier and motions.model_name(self.target) in self.earlier:
            stored = decode(files[motions.path(self.name)]).get("models", {}).get(self.target)
            # Only a model that the motion was really bound to is a meaningful comparison.
            if stored == motions.fingerprint(self.earlier[motions.model_name(self.target)]):
                old = motions.elements(self.earlier, self.target)
        same = motions.compare(old, motions.elements(files, self.target), row) if not fault else None
        if fault:
            text = t("这个动作无法用于当前模型：", "This motion cannot be used with the current model: ") + fault
        elif same is None:
            text = t("没有可比较的旧模型，请仔细核对每个部件。", "There is no earlier model to compare with. Check every part closely.")
        elif all(same):
            text = t("与旧模型相比，所有部件的几何都没有变化。", "Compared with the earlier model, the geometry of every part is unchanged.")
        else:
            text = t("几何有变化的部件：", "Parts with changed geometry: ") + ", ".join(str(i + 1) for i, ok in enumerate(same) if not ok)
        self.report.setText(text)
        self.agreed.setChecked(False)
        self.agreed.setEnabled(not fault)
        self.confirm_btn.setEnabled(False)
        self.player.load(files, row, self.target)

    def attempt(self, action):
        self.error.setText("")
        try:
            action()
        except Exception as exc:
            self.error.setText(str(exc)[:240])

    def confirm(self):
        def action():
            check(self.agreed.isChecked(), self.t("请先核对", "Review it first"))
            motions.rebind(self.draft, self.name, self.target)
            self.accept()
        self.attempt(action)

    def replace(self):
        def action():
            incoming, file = choose_file(self, self.draft.files, self.t("更新动作", "Update motion"))
            if incoming:
                trial = Draft(self.draft.files)
                motions.put(trial, incoming, self.name, True)
                check(self.target in motions.action(trial.files, self.name)["targets"],
                      self.t("新动作不适用于本款", "The new motion does not apply to this design"))
                self.draft.files = trial.files
                self.imported[sources.key("motion", self.name)] = sources.entry(file)
                self.earlier = None
                self.show_motion()
        self.attempt(action)

    def detach(self):
        def action():
            rest = [k for k in motions.action(self.draft.files, self.name)["targets"] if k != self.target]
            if rest:
                drop_target(self.draft, self.name, self.target)
            else:
                check(ask(self, self.t("移除动作", "Remove motion"),
                          self.t("这是它唯一适用的款式，将移除整个动作。继续？", "This is its only design. The whole motion will be removed. Continue?")),
                      self.t("未移除", "Not removed"))
                motions.remove(self.draft, self.name)
            self.accept()
        self.attempt(action)


def drop_target(draft, name, target):
    """Leave one design without judging the bindings of the others, which are reviewed one by one."""
    def edit(d):
        d["action"]["targets"].remove(target)
        d.get("models", {}).pop(target, None)
    draft.edit(motions.path(name), edit)


def review(w, draft, name, target, earlier=None):
    """True when the binding was settled in the draft. Returns imported file notes as second value."""
    dialog = BindingReview(w, draft, name, target, earlier)
    try:
        return bool(dialog.exec()), dialog.imported
    finally:
        dialog.player.close_preview()
        dialog.deleteLater()


def settle(w, draft, earlier):
    """Review every broken binding of a draft. Refuses the draft as soon as one stays open."""
    imported = {}
    while True:
        try:
            pending = motions.broken(draft.files)
        except FAILURES:
            return imported  # The plan reports the damaged file.
        if not pending:
            return imported
        name, target = pending[0]
        done, files = review(w, draft, name, target, earlier)
        check(done, w.bi(f"动作“{name}”的绑定尚未复核，草稿未保存", f"The binding of motion {name} was not reviewed. The draft was not saved"))
        imported.update(files)


def keep_sources(w, plan, rows):
    """Attach local origin notes to a plan. They are written after the content was saved."""
    def hook():
        try:
            sources.record(w.project.workspace, rows)
        except Exception as exc:  # The content is already saved and stays valid.
            w.message(w.bi("内容已保存，来源记录未写入", "Content saved, origin note not written"), str(exc))
    if rows:
        plan.hooks.append(hook)


class TargetDialog(QDialog):
    def __init__(self, w, chosen, whole):
        super().__init__(w)
        t = w.bi
        self.setWindowTitle(t("适用款式", "Designs"))
        self.resize(420, 560)
        col = QVBoxLayout(self)
        self.everyone = QCheckBox(t("全部款式", "All designs"))
        self.everyone.setChecked(chosen == ["*"])
        self.everyone.setEnabled(whole)
        if not whole:
            col.addWidget(note(t("部件动作须指定款式，新增的款式需要逐个复核绑定。", "Part motions need explicit designs. Added designs are reviewed one by one.")))
        col.addWidget(self.everyone)
        self.list = QListWidget()
        for key, doll in w.project.dolls.items():
            item = QListWidgetItem(f"{doll.title(w.locale_id)}  ·  {key}", self.list)
            item.setData(Qt.ItemDataRole.UserRole, key)
            item.setCheckState(Qt.CheckState.Checked if key in chosen else Qt.CheckState.Unchecked)
        self.everyone.toggled.connect(lambda on: self.list.setEnabled(not on))
        self.list.setEnabled(chosen != ["*"])
        col.addWidget(self.list, 1)
        row = QHBoxLayout()
        row.addWidget(button(t("返回", "Back"), self.reject, kind="outline"))
        row.addStretch()
        row.addWidget(button(t("确定", "OK"), self.accept, kind="primary"))
        col.addLayout(row)

    def value(self):
        if self.everyone.isChecked():
            return ["*"]
        items = [self.list.item(i) for i in range(self.list.count())]
        return [i.data(Qt.ItemDataRole.UserRole) for i in items if i.checkState() == Qt.CheckState.Checked]


class MotionForm(Form):
    def __init__(self, w, name=None):
        super().__init__(w, w.bi("动作管理", "Motions"), None)
        t = self.t
        self.draft, self.imported, self.titles, self.loading = self.space.draft(), {}, {}, False
        self.resize(min(1040, w.width()), 780)
        body = QHBoxLayout()
        self.col.addLayout(body, 1)
        left = QVBoxLayout()
        body.addLayout(left, 2)
        self.list = QListWidget()
        self.list.currentRowChanged.connect(self.show_motion)
        left.addWidget(self.list, 1)
        row = QHBoxLayout()
        row.addWidget(button(t("导入动作…", "Import motion…"), lambda: self.attempt(self.import_motion), kind="outline"))
        self.tools = [button(t("移除", "Remove"), lambda: self.attempt(self.remove_motion), kind="outline"),
                      button("↑", lambda: self.shift(-1), kind="outline", tip=t("上移", "Move up")),
                      button("↓", lambda: self.shift(1), kind="outline", tip=t("下移", "Move down"))]
        for item in self.tools:
            row.addWidget(item)
        left.addLayout(row)
        row = QHBoxLayout()
        row.addWidget(label(t("轮盘格数", "Wheel slots"), 13, MUTED))
        self.capacity = QSpinBox()
        self.capacity.setRange(*motions.CAPACITY)
        self.capacity.setValue(decode(self.draft.files[motions.INDEX]).get("capacity", 8))
        self.capacity.valueChanged.connect(self.changed)
        row.addWidget(self.capacity)
        row.addStretch()
        left.addLayout(row)
        side = box(True, 8)
        body.addWidget(side, 5)
        col = side.layout()
        self.player = Player(w, 280)
        col.addWidget(self.player, 1)
        self.info = note("")
        col.addWidget(self.info)
        row = QHBoxLayout()
        row.addWidget(label(t("预览款式", "Preview on"), 13, MUTED))
        self.target = QComboBox()
        self.target.currentIndexChanged.connect(self.show_target)
        row.addWidget(self.target)
        row.addStretch()
        self.actions = [button(t("适用款式…", "Designs…"), lambda: self.attempt(self.edit_targets), kind="outline"),
                        button(t("更新动作…", "Update motion…"), lambda: self.attempt(self.update_motion), kind="outline")]
        self.review_btn = button(t("复核绑定…", "Review binding…"), lambda: self.attempt(self.review_binding), kind="outline")
        for item in (*self.actions, self.review_btn):
            row.addWidget(item)
        col.addLayout(row)
        form = QFormLayout()
        form.setFieldGrowthPolicy(QFormLayout.FieldGrowthPolicy.ExpandingFieldsGrow)
        self.fields = {}
        for lang in LOCALES:
            self.fields[lang] = QLineEdit()
            self.fields[lang].setPlaceholderText(t("动作名称", "Motion title"))
            self.fields[lang].textEdited.connect(self.store_titles)
            form.addRow(LANGUAGE[lang], self.fields[lang])
        col.addLayout(form)
        self.footer()
        self.finished.connect(lambda _: self.player.close_preview())
        self.fill(name)
        self.dirty = False

    def attempt(self, action):
        self.error.setText("")
        self.error.setToolTip("")
        try:
            action()
        except Exception as exc:
            self.error.setText(str(exc)[:240])
            self.error.setToolTip(str(exc))

    @property
    def name(self):
        item = self.list.currentItem()
        return item.data(Qt.ItemDataRole.UserRole) if item else None

    def texts(self, name):
        return self.titles.get(name) or motions.titles(self.draft.files, name)

    def fill(self, name=None):
        self.loading = True
        self.list.clear()
        bad = {n for n, _ in motions.broken(self.draft.files)}
        for key in motions.names(self.draft.files):
            item = QListWidgetItem((self.texts(key).get(self.w.locale_id) or key)
                                   + (self.t("  · 需复核", "  · review") if key in bad else ""), self.list)
            item.setData(Qt.ItemDataRole.UserRole, key)
            if key == name:
                self.list.setCurrentItem(item)
        self.loading = False
        if self.list.currentRow() < 0 and self.list.count():
            self.list.setCurrentRow(0)
        else:
            self.show_motion()

    def show_motion(self, *_):
        if self.loading:
            return
        name = self.name
        self.loading = True
        self.target.clear()
        for item in (*self.tools, *self.actions, self.review_btn, self.target, *self.fields.values()):
            item.setEnabled(bool(name))
        for lang in LOCALES:
            self.fields[lang].setText(self.texts(name)[lang] if name else "")
        if name:
            targets = motions.action(self.draft.files, name)["targets"]
            for key in (list(self.w.project.dolls) if targets == ["*"] else targets):
                self.target.addItem(key, key)
            current = self.w.current.id if self.w.current else None
            self.target.setCurrentIndex(max(0, self.target.findData(current)))
        self.loading = False
        self.show_target()

    def show_target(self, *_):
        if self.loading:
            return
        name, target = self.name, self.target.currentData()
        if not name:
            self.info.setText(self.t("还没有动作", "No motions yet"))
            self.player.load(self.draft.files, None, None)
            return
        t, row = self.t, motions.action(self.draft.files, name)
        whole = not row["clip"]["parts"]
        fault = motions.problem(self.draft.files, name, "*" if row["targets"] == ["*"] else target)
        self.info.setText("  ·  ".join((
            name, f"{row['clip']['seconds']:.1f} s",
            t("随音乐循环", "Loops with music") if row.get("playback", "ONCE") == "MUSIC_LOOP" else t("单次播放", "Plays once"),
            t("整体动作", "Whole-model motion") if whole else t(f"{len(row['clip']['parts'])} 个部件", f"{len(row['clip']['parts'])} parts"),
            t("全部款式", "All designs") if row["targets"] == ["*"] else t(f"适用 {len(row['targets'])} 款", f"{len(row['targets'])} designs"),
            (t("绑定有效", "Binding valid") if not whole else t("可用", "Available")) if not fault else t("不可用：", "Unavailable: ") + fault)))
        self.review_btn.setEnabled(bool(fault) and not whole)
        self.player.load(self.draft.files, row, target)

    def store_titles(self, *_):
        if self.name:
            self.titles[self.name] = {lang: self.fields[lang].text() for lang in LOCALES}
            self.changed()

    def settle(self, trial, name, targets, imported):
        """Review each target on a trial draft. Backing out leaves the dialog's draft untouched."""
        for target in targets:
            done, files = review(self.w, trial, name, target)
            check(done, self.t("绑定未复核，未做更改", "Binding not reviewed. Nothing was changed"))
            imported.update(files)
            if name not in motions.names(trial.files):
                break
        self.draft = trial
        self.imported.update(imported)
        self.changed()
        self.fill(name)

    def import_motion(self):
        incoming, file = choose_file(self, self.draft.files, self.t("导入动作", "Import motion"))
        if not incoming:
            return
        name, ok = QInputDialog.getText(self, self.t("动作 ID", "Motion id"),
                                        self.t("小写字母、数字、下划线或短横线。保存后请勿更改，玩家的选择按它保存。",
                                               "a-z, 0-9, underscore or dash. Keep it once saved. Player choices are stored under it."), text=incoming.name)
        if ok:
            trial = Draft(self.draft.files)
            pending = motions.put(trial, incoming, name.strip())
            self.settle(trial, name.strip(), pending, {sources.key("motion", name.strip()): sources.entry(file)})

    def update_motion(self):
        incoming, file = choose_file(self, self.draft.files, self.t("更新动作", "Update motion"))
        if incoming:
            trial = Draft(self.draft.files)
            pending = motions.put(trial, incoming, self.name, True)
            self.settle(trial, self.name, pending, {sources.key("motion", self.name): sources.entry(file)})

    def edit_targets(self):
        row = motions.action(self.draft.files, self.name)
        dialog = TargetDialog(self.w, row["targets"], not row["clip"]["parts"])
        if dialog.exec():
            trial = Draft(self.draft.files)
            pending = motions.set_targets(trial, self.name, dialog.value())
            self.settle(trial, self.name, pending, {})

    def review_binding(self):
        self.settle(Draft(self.draft.files), self.name, [self.target.currentData()], {})

    def remove_motion(self):
        name = self.name
        if ask(self, self.t("移除动作", "Remove motion"),
               self.t(f"移除“{name}”？已选择它的娃娃会改用默认舞蹈。", f"Remove {name}? Dolls that use it fall back to the default dance.")):
            motions.remove(self.draft, name)
            self.titles.pop(name, None)
            self.imported.pop(sources.key("motion", name), None)
            self.changed()
            self.fill()

    def shift(self, step):
        name = self.name
        if name:
            motions.move(self.draft, name, step)
            self.changed()
            self.fill(name)

    def plan(self):
        self.player.stop()
        work = Draft(self.draft.files)
        for name in motions.names(work.files):
            if name in self.titles or not all(motions.titles(work.files, name).values()):
                motions.set_titles(work, name, self.texts(name))
        motions.set_capacity(work, self.capacity.value())
        plan = content_editor.finish(self.w, self.space, work)
        keep_sources(self.w, plan, self.imported)
        return plan, None, None


class SourcesForm(DraftDialog):
    """Origin and licence remarks of models and motions. Local only."""
    def __init__(self, w):
        from content_voice_ui import open_vault
        super().__init__(w, w.bi("素材来源 · 仅本地", "Material origins · Local only"))
        t = self.t
        self.vault = open_vault(w)
        self.resize(min(980, w.width()), 680)
        self.col.addWidget(note(t("导入模型或动作时自动记录文件名和日期，作者与授权请自行填写。这些备注不会进入内容导出，也不能代替授权审查。",
                                  "File name and date are recorded on import. Fill in author and licence yourself. These notes are never exported and do not replace a licence review.")))
        rows = [(t("模型", "Model"), doll.title(w.locale_id), sources.key("design", key)) for key, doll in w.project.dolls.items()]
        rows += [(t("动作", "Motion"), name, sources.key("motion", name)) for name in w.project.motion_actions]
        items = sources.read(self.vault)
        self.table = QTableWidget(len(rows), 5)
        self.table.setHorizontalHeaderLabels([t("类型", "Type"), t("名称", "Name"), t("导入文件", "Imported file"), t("日期", "Date"),
                                              t("作者与授权", "Author and licence")])
        self.table.verticalHeader().hide()
        self.table.horizontalHeader().setSectionResizeMode(QHeaderView.ResizeMode.Stretch)
        self.keys, self.before = [r[2] for r in rows], []
        for index, (kind, name, key) in enumerate(rows):
            item = items.get(key, {})
            self.before.append(item.get("note", ""))
            for column, value in enumerate((kind, name, item.get("file", "—"), item.get("imported", "—"), item.get("note", ""))):
                cell = QTableWidgetItem(value)
                if column < 4:
                    cell.setFlags(cell.flags() & ~Qt.ItemFlag.ItemIsEditable)
                self.table.setItem(index, column, cell)
        self.table.itemChanged.connect(self.changed)
        self.col.addWidget(self.table, 1)
        self.footer()
        self.dirty = False

    def plan(self):
        draft = self.vault.draft()
        texts = [self.table.item(i, 4).text().strip() for i in range(self.table.rowCount())]
        sources.update(draft, {k: dict(note=new) for k, old, new in zip(self.keys, self.before, texts) if old != new})
        from content_voice import SOURCE_KIND
        return self.vault.plan(draft, SOURCE_KIND), None, None


def summary(project, key, t):
    """Motions of one design with their state."""
    result = []
    for name, row in project.motion_actions.items():
        targets = row.get("targets")
        if isinstance(targets, list) and (key in targets or "*" in targets):
            fault = motions.problem(project.files, name, "*" if targets == ["*"] else key)
            result.append((motions.titles(project.files, name), name, fault or t("可用", "Available")))
    return result


def add_actions(w, add):
    add(w.bi("动作管理…", "Motions…"), lambda: MotionForm(w).exec())
    add(w.bi("素材来源（本地）…", "Material origins (local)…"), lambda: SourcesForm(w).exec())
