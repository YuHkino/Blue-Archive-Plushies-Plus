"""Voice dialog of a content workspace. Everything it writes stays in the private folder."""
from pathlib import Path
import tempfile

from PySide6.QtCore import Qt
from PySide6.QtWidgets import (
    QApplication, QCheckBox, QComboBox, QFileDialog, QHBoxLayout, QHeaderView, QListWidget, QMenu, QPlainTextEdit,
    QScrollArea, QStackedWidget, QTableWidget, QTableWidgetItem, QVBoxLayout,
)

import audio_tools as audio
import content_voice as voice
from content_editor import ask
from content_forms import LANGUAGE, Form, note
from content_json import decode
from content_rules import FAILURES, LOCALES, parents
from content_store import check
from editor import DraftDialog
from widgets import MUTED, box, button, label

FORMATS = "Audio (*.wav *.ogg *.flac *.mp3 *.m4a)"


def event_name(event, t):
    names = dict(chat=t("对话", "Chat"), hold=t("抱起", "Hold"), release=t("放下", "Release"), rescue=t("救援", "Rescue"),
                 idle=t("随行闲聊", "Idle"), encounter=t("遇敌", "Encounter"), eat=t("进食", "Eat"),
                 eat_moving=t("移动中进食", "Eat while moving"))
    return names.get(event, event)


def describe(pools, t):
    return "  ·  ".join(f"{event_name(e, t)} {len(s)}" for e, s in pools.items()) or t("静默", "Silent")


def open_vault(w):
    """The private folder, after offering to roll an interrupted voice save back."""
    vault = voice.Vault(w.project.workspace)
    if vault.interrupted:
        check(ask(w, w.bi("需要恢复", "Recovery required"),
                  w.bi("上次语音保存没有完成。是否回退到保存前？", "The last voice save did not finish. Roll back?")),
              w.bi("语音保存未恢复", "Voice save not recovered"))
        vault.recover()
    return vault


class VoiceForm(DraftDialog):
    def __init__(self, w, key):
        super().__init__(w, w.bi("语音与鉴赏 · 仅本地", "Voices and gallery · Local only") + " · " + w.project.dolls[key].title(w.locale_id))
        t = self.t
        self.key, self.vault = key, open_vault(w)
        self.draft = self.vault.draft()
        self.content = self.vault.space.files
        self.base = parents(decode(self.content["catalog/buffs.json"])).get(key)
        self.loading, self.player, self.allowed, self.rechecked = False, None, False, set()
        self.temp = tempfile.TemporaryDirectory(prefix="bapp-voice-")
        self.finished.connect(self.close_player)
        self.resize(min(1000, w.width()), 740)
        head = QHBoxLayout()
        self.pages = QStackedWidget()
        self.tabs = []
        for index, title in enumerate((t("录音", "Recordings"), t("鉴赏与字幕", "Gallery and captions"))):
            tab = button(title, lambda _=False, index=index: self.turn(index), kind="seg")
            tab.setCheckable(True)
            head.addWidget(tab)
            self.tabs.append(tab)
        head.addStretch()
        self.playing = note("")
        self.col.addLayout(head)
        self.col.addWidget(self.pages, 1)
        self.col.addWidget(self.playing)
        self.pages.addWidget(self.recordings_page())
        self.pages.addWidget(self.gallery_page())
        self.footer()
        self.rows = voice.gallery(self.content, self.draft.files, key)
        self.fill_clips()
        self.fill_lines(0)
        self.turn(0)
        self.dirty = False

    # Shared

    def turn(self, index):
        self.pages.setCurrentIndex(index)
        for i, tab in enumerate(self.tabs):
            tab.setChecked(i == index)
        if index:
            self.fill_lines(self.list.currentRow())
        else:
            self.sync_rows()
            self.fill_clips()
        self.show_pools()

    def attempt(self, action):
        """Run one button action. Problems appear in the dialog instead of ending it."""
        self.error.setText("")
        self.error.setToolTip("")
        try:
            action()
        except Exception as exc:
            self.error.setText(str(exc)[:240])
            self.error.setToolTip(str(exc))

    def sync_rows(self):
        voice.save_gallery(self.draft, self.content, self.key, self.target, self.rows, self.sync.isChecked())

    def show_pools(self):
        try:
            self.sync_rows()
            text = describe(voice.pools(self.content, self.draft.files, self.key), self.t)
        except FAILURES as exc:
            text = str(exc)
        self.playing.setText(self.t("本款实际播放：", "This design plays: ") + text)

    def close_player(self, *_):
        self.stop()
        self.temp.cleanup()

    def stop(self):
        if self.player and self.player.poll() is None:
            self.player.terminate()
            self.player.wait(3)
        self.player = None

    def play(self, key):
        self.stop()
        file = Path(self.temp.name) / "preview.ogg"
        file.write_bytes(self.draft.files[voice.find(self.draft.files, key).file])
        self.player = audio.listen(file)

    # Recordings

    def recordings_page(self):
        t = self.t
        page = box(True, 10)
        col = page.layout()
        order = voice.order(self.content, self.key)
        col.addWidget(note(t("仅使用你有权处理的录音。它们只保存在工作区的 private 文件夹，不会进入内容导出。",
                             "Only use recordings you may process. They stay in the workspace's private folder and never enter content exports.")))
        col.addWidget(note(t("本款按此顺序查找录音：", "This design looks for recordings in this order: ") + " → ".join(order)))
        row = QHBoxLayout()
        self.actor = QComboBox()
        for name in voice.actors(self.content):
            self.actor.addItem(name, name)
        owned = {c.actor for c in voice.clips(self.draft.files)}
        known = [a for a in order if self.actor.findData(a) >= 0]
        self.actor.setCurrentIndex(self.actor.findData(next((a for a in known if a in owned), known[0] if known else None)))
        self.actor.currentIndexChanged.connect(self.fill_clips)
        self.event = QComboBox()
        for name in voice.DIRECT:
            self.event.addItem(event_name(name, t), name)
        row.addWidget(label(t("说话人", "Speaker"), 13, MUTED))
        row.addWidget(self.actor)
        row.addSpacing(12)
        row.addWidget(label(t("导入到", "Import into"), 13, MUTED))
        row.addWidget(self.event)
        row.addWidget(button(t("导入音频…", "Import audio…"), lambda: self.attempt(self.import_audio), kind="outline"))
        row.addStretch()
        row.addWidget(button(t("导入已有清单…", "Import selection…"), lambda: self.attempt(self.import_selection), kind="outline"))
        col.addLayout(row)
        self.table = QTableWidget(0, 5)
        self.table.setHorizontalHeaderLabels([t("录音", "Recording"), t("分组", "Group"), t("时长", "Length"),
                                              t("用于鉴赏", "Gallery"), t("来源备注", "Source note")])
        self.table.verticalHeader().hide()
        self.table.verticalHeader().setDefaultSectionSize(42)
        self.table.setSelectionBehavior(QTableWidget.SelectionBehavior.SelectRows)
        self.table.setSelectionMode(QTableWidget.SelectionMode.SingleSelection)
        self.table.horizontalHeader().setSectionResizeMode(QHeaderView.ResizeMode.Stretch)
        self.table.itemChanged.connect(self.edit_note)
        col.addWidget(self.table, 1)
        row = QHBoxLayout()
        for title, action in ((t("试听", "Play"), lambda: self.play(self.selected())), (t("停止", "Stop"), self.stop),
                              (t("替换音频…", "Replace audio…"), self.replace_audio), (t("移除", "Remove"), self.remove_clip)):
            row.addWidget(button(title, lambda _=False, action=action: self.attempt(action), kind="outline"))
        row.addStretch()
        col.addLayout(row)
        return page

    def clips(self):
        return [c for c in voice.clips(self.draft.files) if c.actor == self.actor.currentData()]

    def selected(self):
        index = self.table.currentRow()
        check(index >= 0, self.t("请先选择一条录音", "Select a recording first"))
        return self.clips()[index].key

    def fill_clips(self, *_):
        self.loading = True
        clips, keep = self.clips(), self.table.currentRow()
        self.table.setRowCount(0)
        self.table.setRowCount(len(clips))
        for index, clip in enumerate(clips):
            try:
                length = f"{voice.seconds(self.draft.files.get(clip.file, b'')):.2f} s"
            except ValueError:
                length = self.t("无效", "Invalid")
            values = (Path(clip.file).stem, "", length, ", ".join(voice.users(self.draft.files, clip.key)) or "—",
                      voice.notes(self.draft.files, clip.key).get("source", ""))
            for column, value in enumerate(values):
                item = QTableWidgetItem(value)
                if column != 4:
                    item.setFlags(item.flags() & ~Qt.ItemFlag.ItemIsEditable)
                self.table.setItem(index, column, item)
            group = QComboBox()
            for name in voice.DIRECT:
                group.addItem(event_name(name, self.t), name)
            group.setCurrentIndex(group.findData(clip.event))
            group.currentIndexChanged.connect(lambda _, key=clip.key, group=group: self.regroup(key, group.currentData()))
            self.table.setCellWidget(index, 1, group)
        if clips:
            self.table.selectRow(max(0, min(keep, len(clips) - 1)))
        self.loading = False

    def regroup(self, key, event):
        def action():
            voice.move(self.draft, key, event)
            self.changed()
            self.show_pools()
        if not self.loading:
            self.attempt(action)

    def edit_note(self, item):
        if not self.loading and item.column() == 4:
            voice.note(self.draft, self.clips()[item.row()].key, source=item.text().strip() or None)
            self.changed()

    def permit(self):
        self.allowed = self.allowed or ask(self, self.t("使用权", "Usage rights"),
                                           self.t("确认你有权在本地使用这些录音？", "Do you have the right to use these recordings locally?"))
        return self.allowed

    def load(self, path):
        QApplication.setOverrideCursor(Qt.CursorShape.WaitCursor)
        try:
            return audio.recording(path, Path(self.temp.name))
        finally:
            QApplication.restoreOverrideCursor()

    def import_audio(self):
        paths, _ = QFileDialog.getOpenFileNames(self, self.t("导入音频", "Import audio"), str(Path.home()), FORMATS)
        if not paths or not self.permit():
            return
        actor, failed = self.actor.currentData(), []
        for path in paths:
            try:
                name = voice.slug(path, voice.names(self.draft.files, actor))
                voice.add(self.draft, self.content, actor, self.event.currentData(), name, self.load(path), Path(path).name)
                self.changed()
            except Exception as exc:  # One bad file does not discard the others.
                failed.append(f"{Path(path).name}: {exc}")
        self.fill_clips()
        self.show_pools()
        check(not failed, "\n".join(failed))

    def import_selection(self):
        path, _ = QFileDialog.getOpenFileName(self, "selection.json", str(Path.home()), "JSON (*.json)")
        if not path or not self.permit():
            return
        self.sync_rows()
        trial = self.vault.draft()
        trial.files = dict(self.draft.files)
        voice.bring(trial, self.content, path)
        self.draft = trial
        self.reload_rows()
        self.changed()

    def reload_rows(self):
        self.rows = voice.gallery(self.content, self.draft.files, self.key)
        self.loading = True
        self.mode.setCurrentIndex(self.mode.findData(voice.mode(self.content, self.draft.files, self.key)))
        self.sync.setChecked(voice.synced(self.draft.files, self.key))
        self.loading = False
        self.fill_clips()
        self.fill_lines(0)
        self.show_pools()

    def replace_audio(self):
        key = self.selected()
        path, _ = QFileDialog.getOpenFileName(self, self.t("替换音频", "Replace audio"), str(Path.home()), FORMATS)
        if path and self.permit():
            self.sync_rows()
            voice.swap(self.draft, key, self.load(path), Path(path).name)
            self.rechecked.discard(key)
            self.changed()
            self.fill_clips()

    def remove_clip(self):
        key = self.selected()
        self.sync_rows()
        voice.remove(self.draft, key)
        self.changed()
        self.fill_clips()
        self.show_pools()

    # Gallery

    def gallery_page(self):
        t = self.t
        page = box(True, 10)
        col = page.layout()
        top = QHBoxLayout()
        self.mode = QComboBox()
        for value, title in (("inherit", t("共用本体鉴赏", "Share the student's gallery") if self.base else t("不设鉴赏", "No gallery")),
                             ("extend", t("在本体鉴赏上增改", "Share, with changes")),
                             ("replace", t("独立鉴赏", "Own gallery"))):
            if self.base or value != "extend":
                self.mode.addItem(title, value)
        self.mode.setCurrentIndex(self.mode.findData(voice.mode(self.content, self.draft.files, self.key)))
        self.mode.currentIndexChanged.connect(self.mode_changed)
        self.sync = QCheckBox(t("按鉴赏生成播放池（自动场景需要）", "Generate voice pools from the gallery (needed for automatic scenes)"))
        self.sync.setChecked(voice.synced(self.draft.files, self.key))
        self.sync.toggled.connect(self.store)
        top.addWidget(self.mode)
        top.addSpacing(12)
        top.addWidget(self.sync, 1)
        col.addLayout(top)
        body = QHBoxLayout()
        col.addLayout(body, 1)
        left = QVBoxLayout()
        body.addLayout(left, 2)
        self.list = QListWidget()
        self.list.currentRowChanged.connect(self.show_line)
        left.addWidget(self.list, 1)
        tools = QHBoxLayout()
        self.add_btn = button(t("添加", "Add"), self.add_menu, kind="outline")
        self.remove_btn = button(t("移除", "Remove"), self.remove_line, kind="outline")
        self.up_btn = button("↑", lambda: self.shift(-1), kind="outline", tip=t("上移", "Move up"))
        self.down_btn = button("↓", lambda: self.shift(1), kind="outline", tip=t("下移", "Move down"))
        for item in (self.add_btn, self.remove_btn, self.up_btn, self.down_btn):
            tools.addWidget(item)
        left.addLayout(tools)
        area = QScrollArea()
        area.setWidgetResizable(True)
        self.pane = box(True, 7, (4, 0, 10, 0))
        area.setWidget(self.pane)
        body.addWidget(area, 5)
        side = self.pane.layout()
        self.info = note("")
        side.addWidget(self.info)
        self.recheck = QCheckBox(t("音频已替换，字幕已重新核对", "Audio was replaced. Captions are checked again"))
        self.recheck.toggled.connect(self.store)
        side.addWidget(self.recheck)
        row = QHBoxLayout()
        self.sound, self.category = QComboBox(), QComboBox()
        for combo, title in ((self.sound, t("录音", "Recording")), (self.category, t("分类", "Category"))):
            row.addWidget(label(title, 13, MUTED))
            row.addWidget(combo, 1)
            combo.currentIndexChanged.connect(self.store)
        row.addWidget(button(t("试听", "Play"), lambda: self.attempt(lambda: self.play(self.sound.currentData())), kind="outline"))
        side.addLayout(row)
        row = QHBoxLayout()
        row.addWidget(label(t("同时用于", "Also in"), 13, MUTED))
        self.triggers = {}
        for name in voice.AUTOMATIC:
            self.triggers[name] = QCheckBox(event_name(name, t))
            self.triggers[name].toggled.connect(self.store)
            row.addWidget(self.triggers[name])
        row.addStretch()
        side.addLayout(row)
        self.captions, self.counts = {}, {}
        for lang in LOCALES:
            row = QHBoxLayout()
            row.addWidget(label(LANGUAGE[lang], 13, MUTED))
            row.addStretch()
            self.counts[lang] = label("", 12, MUTED)
            row.addWidget(self.counts[lang])
            side.addLayout(row)
            text = QPlainTextEdit()
            text.setTabChangesFocus(True)
            text.setFixedHeight(62)
            text.textChanged.connect(self.store)
            self.captions[lang] = text
            side.addWidget(text)
        side.addStretch()
        return page

    @property
    def target(self):
        return self.mode.currentData()

    def fill_lines(self, index):
        self.loading = True
        self.list.clear()
        for line in self.rows:
            text = line.captions.get(self.w.locale_id, "").strip() or line.id
            self.list.addItem((text if len(text) < 24 else text[:23] + "…")
                              + ("" if line.own or not self.base else self.t("  · 继承", "  · inherited")))
        self.loading = False
        self.list.setCurrentRow(max(0, min(index, len(self.rows) - 1)) if self.rows else -1)
        self.show_line(self.list.currentRow())

    def show_line(self, index):
        if self.loading:
            return
        self.loading = True
        line = self.rows[index] if 0 <= index < len(self.rows) else None
        editable = self.target != "inherit"
        self.pane.setEnabled(editable and bool(line))
        self.info.setText(line.id if line else self.t("还没有鉴赏条目", "No gallery lines yet"))
        self.sound.clear()
        for clip in voice.clips(self.draft.files):
            self.sound.addItem(clip.key.removeprefix("voice/"), clip.key)
        self.category.clear()
        names = voice.DIRECT + voice.AUTOMATIC
        for name in names + ((line.category,) if line and line.category not in names else ()):
            self.category.addItem(event_name(name, self.t), name)
        flagged = bool(line) and bool(voice.notes(self.draft.files, line.sound).get("recheck"))
        self.recheck.setVisible(flagged)
        self.recheck.setChecked(flagged and line.sound in self.rechecked)
        if line:
            self.sound.setCurrentIndex(self.sound.findData(line.sound))
            self.category.setCurrentIndex(self.category.findData(line.category))
        for name, tick in self.triggers.items():
            tick.setChecked(bool(line) and name in line.triggers)
            tick.setEnabled(not line or name != line.category)
        for lang in LOCALES:
            self.captions[lang].setPlainText(line.captions[lang] if line else "")
        self.count_units()
        for item in (self.add_btn, self.remove_btn):
            item.setEnabled(editable)
        for item in (self.up_btn, self.down_btn):
            item.setEnabled(self.target == "replace")
        self.sync.setEnabled(editable)
        self.loading = False

    def count_units(self):
        for lang in LOCALES:
            self.counts[lang].setText(f"{voice.units(self.captions[lang].toPlainText())} / {voice.MAX_CAPTION}")

    def store(self, *_):
        if self.loading:
            return
        index = self.list.currentRow()
        if 0 <= index < len(self.rows):
            line = self.rows[index]
            line.sound, line.category = self.sound.currentData() or line.sound, self.category.currentData()
            line.triggers = ([n for n in line.triggers if n != line.category and self.triggers[n].isChecked()]
                             + [n for n, tick in self.triggers.items() if tick.isChecked() and n not in line.triggers and n != line.category])
            line.captions = {lang: self.captions[lang].toPlainText() for lang in LOCALES}
            (self.rechecked.add if self.recheck.isChecked() else self.rechecked.discard)(line.sound)
            for name, tick in self.triggers.items():
                tick.setEnabled(name != line.category)
        self.count_units()
        self.changed()
        self.show_pools()

    def mode_changed(self, *_):
        if self.loading:
            return
        if self.target == "inherit":
            self.sync_rows()
            self.rows = voice.gallery(self.content, self.draft.files, self.key)
        self.changed()
        self.fill_lines(self.list.currentRow())
        self.show_pools()

    def unlisted(self):
        used = {line.sound for line in self.rows}
        near = voice.order(self.content, self.key)
        return [c for c in voice.clips(self.draft.files) if c.key not in used and c.actor in near]

    def add_menu(self):
        menu = QMenu(self)
        clips = self.unlisted()
        if clips:
            menu.addAction(self.t(f"全部加入（{len(clips)}）", f"Add all ({len(clips)})")).triggered.connect(lambda: self.add_lines(clips))
            menu.addSeparator()
        else:
            menu.addAction(self.t("没有未收录的录音", "No recordings left")).setEnabled(False)
        for clip in clips:
            menu.addAction(clip.key.removeprefix("voice/")).triggered.connect(lambda _=False, clip=clip: self.add_lines([clip]))
        menu.exec(self.add_btn.mapToGlobal(self.add_btn.rect().bottomLeft()))
        menu.deleteLater()

    def add_lines(self, clips):
        def action():
            check(len(self.rows) + len(clips) <= voice.MAX_LINES,
                  self.t(f"最多 {voice.MAX_LINES} 条", f"At most {voice.MAX_LINES} lines"))
            for clip in clips:
                self.rows.append(voice.Line(voice.slug(Path(clip.file).stem, {r.id for r in self.rows}), clip.event, clip.key))
            self.changed()
            self.fill_lines(len(self.rows) - 1)
            self.show_pools()
        self.attempt(action)

    def remove_line(self):
        index = self.list.currentRow()
        if index >= 0:
            self.rows.pop(index)
            self.changed()
            self.fill_lines(index)
            self.show_pools()

    def shift(self, step):
        a = self.list.currentRow()
        b = a + step
        if 0 <= a < len(self.rows) and 0 <= b < len(self.rows):
            self.rows[a], self.rows[b] = self.rows[b], self.rows[a]
            self.changed()
            self.fill_lines(b)

    def plan(self):
        self.stop()
        self.sync_rows()
        for key in self.rechecked:
            voice.note(self.draft, key, recheck=None)
        gone = voice.drop_orphans(self.draft, self.content)
        plan = self.vault.plan(self.draft)
        check(not plan.errors, "\n".join(map(str, plan.errors)))
        plan.source = self.t("同时清理已不存在款式的鉴赏：", "Also removes galleries of deleted designs: ") + ", ".join(gone) if gone else ""
        return plan, None, None


class SpeakerForm(Form):
    """Public mapping from a design to the name that owns its recordings."""
    def __init__(self, w, key):
        super().__init__(w, w.bi("说话人", "Speaker") + " · " + w.project.dolls[key].title(w.locale_id), key)
        self.resize(560, 330)
        t = self.t
        current = decode(self.space.files["catalog/speakers.json"]).get(key, "")
        self.col.addWidget(note(t("指定本款额外使用谁的录音。这是公开内容，会随内容导出。变体默认已使用本体的录音。",
                                  "Names whose recordings this design also uses. This is public content and is exported. Variants already use the student's recordings.")))
        self.actor = QComboBox()
        self.actor.setEditable(True)
        self.actor.addItems(["", *voice.actors(self.space.files)])
        self.actor.setCurrentText(current)
        self.actor.lineEdit().setPlaceholderText(t("不指定", "None"))
        self.col.addWidget(self.actor)
        if not voice.ACTOR.fullmatch(key):
            self.col.addWidget(note(t("本款 ID 含短横线，不能直接拥有录音。需要专属录音时，请填写新的说话人名，例如 ",
                                      "This id contains a dash and cannot own recordings itself. For its own recordings enter a new name such as ")
                                    + key.replace("-", "_")))
        self.col.addStretch()
        self.footer()
        self.actor.currentTextChanged.connect(self.changed)
        self.dirty = False

    def edit(self, draft):
        voice.set_speaker(draft, self.key, self.actor.currentText().strip())


def summary(space, key, t):
    """Speaker order, played pools and gallery size. Reads the two lists only, never the audio."""
    files = {n: (space.root / "private" / n).read_bytes() for n in (voice.SELECTION, voice.LIBRARY)
             if (space.root / "private" / n).is_file()}
    return (" → ".join(voice.order(space.files, key)), describe(voice.pools(space.files, files, key), t),
            len(voice.lines(space.files, files, key)))


def export(w):
    from content_ui import new_folder
    vault = open_vault(w)
    target = new_folder(w, w.bi("导出私有语音", "Export private voices"), w.project.workspace.root.parent / "bapp-voice-private")
    if target:
        w.message(w.bi("已导出，仅供本地使用", "Exported for local use only"), str(vault.export(target)))


def undo(w):
    vault = open_vault(w)
    record = next((r for r in vault.records() if r["kind"] != voice.SOURCE_KIND), None)
    check(record, w.bi("没有语音保存记录", "No saved voice changes"))
    plan = vault.restore(record)
    if ask(w, w.bi("撤销最近一次语音保存", "Undo last voice save"), record["id"] + "\n\n" + "\n".join(plan.delta)):
        plan.commit()
        w.refresh()


def purge(w):
    vault = open_vault(w)
    if ask(w, w.bi("清除语音历史", "Clear voice history"),
           w.bi("永久删除被替换或移除的旧录音，以及语音保存记录。之后无法撤销。当前录音保留。",
                "Permanently delete replaced and removed recordings and the voice save records. This cannot be undone. Current recordings stay.")):
        vault.purge()


def add_actions(w, add):
    t = w.bi
    private = (w.project.workspace.root / "private").is_dir()
    from voice_overview import Overview
    add(t("语音覆盖与检查…", "Voice coverage and checks…"), lambda: Overview(w).exec())
    add(t("语音与鉴赏（本地）…", "Voices and gallery (local)…"), lambda: VoiceForm(w, w.current.id).exec(), bool(w.current))
    add(t("说话人…", "Speaker…"), lambda: SpeakerForm(w, w.current.id).exec(), bool(w.current))
    add(t("导出私有语音…", "Export private voices…"), lambda: export(w), private)
    add(t("撤销最近一次语音保存…", "Undo last voice save…"), lambda: undo(w), private)
    add(t("清除语音历史…", "Clear voice history…"), lambda: purge(w), private)
