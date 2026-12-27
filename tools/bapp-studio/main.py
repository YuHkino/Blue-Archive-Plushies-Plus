"""BAPP Studio. External projects remain read-only."""
from pathlib import Path
import sys
from time import monotonic

from PySide6.QtCore import Qt, QSize, QTimer, QFileSystemWatcher, QSettings
from PySide6.QtGui import QPixmap, QKeySequence, QShortcut
from PySide6.QtWidgets import (
    QApplication, QMainWindow, QLineEdit, QListWidget, QListWidgetItem,
    QAbstractItemView, QScrollArea, QFileDialog, QButtonGroup, QDialog,
    QPlainTextEdit, QVBoxLayout, QComboBox, QFrame,
)

import project
import editor
import storage
import motion
import viewport
import access
import content_ui
import content_view
from extras import actions, theme
from i18n import LANGUAGES, Message, diagnostic, msg, translate
from model_geometry import texture
from widgets import (
    Canvas, box, label, button, glyph, icon, divider, stretch_text, clear,
    STYLE, INK, MUTED, TEAL, CENTER,
)

from version import VERSION
ROOT = Path(__file__).resolve().parents[2]
if getattr(sys, "frozen", False):
    ROOT = Path(sys.executable).resolve().parent
ANGLES = [(22,12), (0,0), (90,0), (180,0)]
EFFECTS = dict(resistance="抗性提升", speed="速度", strength="力量", invisibility="隐身",
               haste="急迫", fire_resistance="抗火", luck="幸运", night_vision="夜视",
               absorption="伤害吸收", regeneration="生命恢复", jump_boost="跳跃提升",
               health_boost="生命提升", water_breathing="水下呼吸", slow_falling="缓降")
BAD = "#bc5a30"


def tabs(titles, changed, bind):
    row = box(gap=2, margins=(3,3,3,3), name="tabs")
    group = QButtonGroup(row)
    for i, text in enumerate(titles):
        btn = bind(button("", lambda: None, kind="seg"), text)
        btn.setCheckable(True)
        btn.setFixedHeight(29)
        group.addButton(btn, i)
        row.layout().addWidget(btn, 1)
    group.button(0).setChecked(True)
    group.idClicked.connect(changed)
    return row, group


def chip(text, bg="#e1f5f1", color=TEAL):
    w = label(text, 12, color, 600)
    w.setStyleSheet(w.styleSheet()+f"color:{color};background:{bg};border-radius:6px;padding:3px 8px;")
    w.setAlignment(CENTER)
    return w


def copy_btn(value, language):
    b = button("", lambda: QApplication.clipboard().setText(value), "copy", "small", translate(language, "复制"))
    b.setFixedSize(28,28)
    return b


class Window(QMainWindow):
    def __init__(self, root=ROOT, preferences=None):
        super().__init__()
        self.preferences = preferences
        saved = preferences.value("language") if preferences is not None else None
        self.locale_id = saved if saved in LANGUAGES else "zh_cn"
        self.bindings = []
        self.baseline = None
        self.home_root = ROOT
        self.dark = preferences is not None and preferences.value("theme") == "dark"
        self.setWindowTitle(f"BAPP Studio   ·   {VERSION}")
        self.setWindowIcon(icon("logo"))
        theme(self)
        self.setMinimumSize(992, 660)
        area = self.screen().availableGeometry()
        self.resize(min(1360,area.width()-36), min(858,area.height()-65))
        self.watcher = QFileSystemWatcher(self)
        self.watcher.fileChanged.connect(self.changed)
        self.watcher.directoryChanged.connect(self.changed)
        self.project = None
        self.current = None
        self.thumbs = {}
        self.queue = []
        self.collapsed = set()
        self.timer = QTimer(self)
        self.timer.timeout.connect(self.next_thumb)
        self.motion_timer = QTimer(self)
        self.motion_timer.setInterval(33)
        self.motion_timer.timeout.connect(self.advance_motion)
        self.motion_time = 0.0
        self.motion_last_tick = None
        self.motion_finished = False
        self.preview_frame = None
        main = box(True)
        self.setCentralWidget(main)
        main.layout().addWidget(self.toolbar())
        main.layout().addWidget(divider())
        body = box()
        main.layout().addWidget(body, 1)
        body.layout().addWidget(self.sidebar())
        body.layout().addWidget(divider(True))
        body.layout().addWidget(self.workspace(), 1)
        body.layout().addWidget(divider(True))
        body.layout().addWidget(self.inspector())
        main.layout().addWidget(divider())
        main.layout().addWidget(self.status())
        QShortcut(QKeySequence("Ctrl+F"), self, activated=self.search.setFocus)
        QShortcut(QKeySequence("Ctrl+O"), self, activated=self.open_folder)
        QShortcut(QKeySequence("F5"), self, activated=self.refresh)
        if root is not None and Path(root).resolve() == ROOT and project.branch(ROOT) == "feature/bapp-studio" and project.legacy_layout(ROOT):
            try:
                if any((ROOT/'.local/bapp-studio/backups').glob('*/pending')):
                    access.grant(ROOT, ROOT, storage.snapshot(ROOT), recovery=True)
                editor.interrupted(self,ROOT)
            except Exception as exc:
                self.message(self.bi("需要恢复","Recovery required"),str(exc))
        if root is None or (root == ROOT and not (ROOT / "gradle.properties").is_file()):
            self.new_btn.setEnabled(False)
            self.edit_btn.setEnabled(False)
            self.more.setEnabled(False)
            self.health_state = msg("按 Ctrl+O 打开内容快照或工作区")
            self.health.setText(self.t(self.health_state))
            self.release.setText(VERSION)
            self.render()
        else:
            self.open_project(root)

    def bi(self, zh, en):
        return en if self.locale_id == "en_us" else zh

    @property
    def effects(self):
        values = self.project.effects if self.project and self.project.effects else ["minecraft:"+key for key in EFFECTS]
        return {key:self.bi(EFFECTS.get(key.removeprefix("minecraft:"), key.removeprefix("minecraft:").replace("_"," ").title()),
                           key.removeprefix("minecraft:").replace("_"," ").title()) for key in values}

    def t(self, source, *args):
        return translate(self.locale_id, source, *args)

    def bind(self, widget, source, setter="setText"):
        update = getattr(widget, setter)
        self.bindings.append((update, source))
        update(self.t(source))
        if setter == "setToolTip" and not widget.text():
            self.bind(widget, source, "setAccessibleName")
        return widget

    def switch_language(self, index):
        self.locale_id = self.language.itemData(index)
        for update, source in self.bindings:
            update(self.t(source))
        self.health.setText(self.t(self.health_state))
        if self.project:
            self.project_labels()
            camera = self.canvas.zoom, self.canvas.pan, self.canvas.yaw, self.canvas.pitch
            playback = (self.motion_select.currentData(), self.motion_time,
                        self.motion_finished, self.motion_timer.isActive())
            slot = self.slots.currentData()
            self.filter_list()
            if slot is not None:
                self.slots.setCurrentIndex(self.slots.findData(slot))
            key, time, finished, playing = playback
            index = self.motion_select.findData(key)
            if index >= 0:
                self.motion_select.setCurrentIndex(index)
                self.motion_time, self.motion_finished = time, finished
                if playing:
                    self.motion_last_tick = monotonic()
                    self.motion_timer.start()
                    self.motion_button.setText(self.t("停止动作"))
            self.canvas.zoom, self.canvas.pan, self.canvas.yaw, self.canvas.pitch = camera
            self.canvas.update()
        else:
            self.render()
        if self.preferences is not None:
            self.preferences.setValue("language", self.locale_id)
            self.preferences.sync()

    def toolbar(self):
        w = box(gap=11, margins=(20,0,20,0), name="bar")
        w.setFixedHeight(66)
        bar = w.layout()
        bar.addWidget(glyph("logo",36))
        bar.addWidget(label("BAPP Studio",21,INK,700))
        bar.addSpacing(15)
        line = divider(True)
        line.setFixedHeight(25)
        bar.addWidget(line)
        self.folder = self.bind(button("", self.open_folder, "folder"), "打开项目")
        self.bind(self.folder, "选择项目目录  Ctrl+O", "setToolTip")
        self.folder.setMaximumWidth(198)
        bar.addWidget(self.folder)
        self.release = label("",12,MUTED,500)
        bar.addWidget(self.release)
        bar.addStretch()
        self.more = button("Tools ▾",lambda: actions(self),kind="outline")
        bar.addWidget(self.more)
        self.language = QComboBox()
        for key, title in LANGUAGES.items():
            self.language.addItem(title, key)
        self.language.setCurrentIndex(self.language.findData(self.locale_id))
        self.language.currentIndexChanged.connect(self.switch_language)
        self.language.setAccessibleName("界面语言 / Language")
        self.language.setFixedHeight(34)
        bar.addWidget(self.language)
        reload_btn = self.bind(button("", self.refresh, "sync", "outline"), "重新加载")
        bar.addWidget(self.bind(reload_btn, "从磁盘重读  F5", "setToolTip"))
        bar.addWidget(self.bind(button("", self.validate, "check", "primary"), "检查资源"))
        return w

    def sidebar(self):
        pane = box(True, margins=(10,0,10,0), name="bar")
        pane.setFixedWidth(262)
        col = pane.layout()
        header = box(True, 13, (7,19,7,10))
        title = box(gap=9)
        title.layout().addWidget(self.bind(label("",17,INK,650), "角色目录"))
        self.count = chip("0", "#edf2f6", MUTED)
        title.layout().addWidget(self.count)
        title.layout().addStretch()
        header.layout().addWidget(title)
        self.search = QLineEdit()
        self.bind(self.search, "搜索名称、ID 或来源", "setPlaceholderText")
        self.search.addAction(icon("search"), QLineEdit.ActionPosition.LeadingPosition)
        self.search.setClearButtonEnabled(True)
        self.search.setFixedHeight(36)
        self.search.textChanged.connect(self.filter_list)
        header.layout().addWidget(self.search)
        self.filters, self.filter = tabs(["全部", "基础款", "变体"], self.filter_list, self.bind)
        header.layout().addWidget(self.filters)
        col.addWidget(header)
        self.list = QListWidget()
        self.list.setContextMenuPolicy(Qt.ContextMenuPolicy.CustomContextMenu)
        self.list.customContextMenuRequested.connect(lambda point:editor.character_menu(self,point))
        self.list.setHorizontalScrollBarPolicy(Qt.ScrollBarPolicy.ScrollBarAlwaysOff)
        self.list.setVerticalScrollMode(QAbstractItemView.ScrollMode.ScrollPerPixel)
        self.list.setSpacing(2)
        self.list.currentItemChanged.connect(self.select)
        col.addWidget(self.list,1)
        self.no_results = self.bind(label("",14,MUTED), "没有匹配的角色")
        self.no_results.setAlignment(CENTER)
        col.addWidget(self.no_results,1)
        self.no_results.hide()
        return pane

    def workspace(self):
        pane = box(True, name="preview")
        header = box(gap=8, margins=(23,18,21,13))
        self.title = self.bind(label("",23,INK,700), "选择角色")
        self.title.setMinimumWidth(0)
        self.title.setWordWrap(True)
        header.layout().addWidget(self.title)
        self.kind = chip("")
        self.kind.hide()
        header.layout().addWidget(self.kind)
        header.layout().addStretch()
        self.views, self.view = tabs(["三维模型","原始贴图"], self.render, self.bind)
        self.views.setFixedWidth(190)
        header.layout().addWidget(self.views)
        pane.layout().addWidget(header)
        self.canvas = Canvas(self.t)
        pane.layout().addWidget(self.canvas,1)
        tools = box(gap=4,margins=(19,9,20,17))
        self.angles, self.angle = tabs(["斜视","正面","侧面","背面"], self.preset_camera, self.bind)
        self.angles.setFixedWidth(224)
        tools.layout().addWidget(self.angles)
        self.slots = QComboBox()
        self.slots.setMinimumWidth(120)
        self.slots.setMaximumWidth(272)
        self.slots.setFixedHeight(33)
        self.slots.currentIndexChanged.connect(self.render)
        tools.layout().addWidget(self.slots)
        self.slots.hide()
        self.motion_select = QComboBox()
        self.motion_select.setMinimumWidth(150)
        self.motion_select.setMaximumWidth(230)
        self.motion_select.setFixedHeight(33)
        self.motion_select.currentIndexChanged.connect(self.reset_motion)
        self.motion_select.hide()
        self.playback = box(gap=8, margins=(23,0,20,12))
        self.playback.layout().addWidget(self.motion_select)
        self.motion_button = self.bind(button("", self.toggle_motion, kind="outline"), "播放动作")
        self.motion_button.setFixedHeight(33)
        self.motion_button.hide()
        self.playback.layout().addWidget(self.motion_button)
        self.playback.layout().addStretch()
        tools.layout().addStretch()
        for name, tip, fn in [("minus","缩小",lambda: self.canvas.magnify(.8)),
                              ("plus","放大",lambda: self.canvas.magnify(1.25)),
                              ("fit","适应窗口 · 双击复位",self.canvas.reset)]:
            b = self.bind(button("",fn,name,"outline"), tip, "setToolTip")
            b.setFixedSize(34,34)
            tools.layout().addWidget(b)
        pane.layout().addWidget(tools)
        pane.layout().addWidget(self.playback)
        pane.layout().addWidget(divider())
        self.stats = box(margins=(14,15,14,16),name="bar")
        pane.layout().addWidget(self.stats)
        return pane

    def inspector(self):
        panel = box(True, margins=(19,18,19,0), name="bar")
        panel.setFixedWidth(315)
        self.sections, self.section = tabs(["角色属性","资源文件"], self.details, self.bind)
        panel.layout().addWidget(self.sections)
        self.scroll = QScrollArea()
        self.scroll.setWidgetResizable(True)
        self.scroll.setHorizontalScrollBarPolicy(Qt.ScrollBarPolicy.ScrollBarAlwaysOff)
        panel.layout().addWidget(self.scroll)
        row = box(gap=8,margins=(0,10,0,14))
        self.edit_btn = self.bind(button("",lambda:editor.Editor(self,"edit").exec(),kind="outline"),"编辑角色")
        self.new_btn = self.bind(button("",lambda:editor.Editor(self,"new").exec(),kind="primary"),"＋ 新增角色")
        for btn in (self.edit_btn,self.new_btn):
            btn.setEnabled(False)
            row.layout().addWidget(btn,1)
        panel.layout().addWidget(row)
        return panel

    def status(self):
        w = box(gap=8, margins=(18,0,18,0), name="bar")
        w.setFixedHeight(37)
        self.health_state = msg("尚未加载")
        self.health = label(self.t(self.health_state),12,TEAL,500)
        self.loc = stretch_text(label("",12,MUTED))
        self.target = label("",12,MUTED)
        self.branch = label("",12,MUTED)
        self.branch.setMaximumWidth(218)
        for widget in (self.health,self.loc,self.target,glyph("branch",15),self.branch):
            w.layout().addWidget(widget)
        w.layout().setStretch(1,1)
        return w

    def message(self, title, content):
        d = QDialog(self)
        d.setWindowTitle(title)
        d.setAttribute(Qt.WidgetAttribute.WA_DeleteOnClose)
        d.resize(600,350)
        layout = QVBoxLayout(d)
        layout.setContentsMargins(20,18,20,18)
        layout.addWidget(label(title,18,INK,600))
        text = QPlainTextEdit()
        text.setReadOnly(True)
        text.setPlainText(content)
        layout.addWidget(text)
        layout.addWidget(button(self.t("关闭"),d.close,kind="primary"),0,Qt.AlignmentFlag.AlignRight)
        d.show()

    def open_folder(self):
        root = QFileDialog.getExistingDirectory(self, self.t("选择 BAPP 项目根目录"),
                    str(self.project.root if self.project else ROOT))
        if root:
            self.open_project(root)

    def refresh(self):
        if not self.project:
            return self.open_folder()
        return self.open_project(self.project.root if self.project else ROOT)

    def is_content(self):
        return isinstance(self.project, content_view.ContentProject)

    @property
    def editable(self):
        if self.is_content():
            space = self.project.workspace
            return space is not None and space.writable
        return self.baseline is not None

    def load_content(self, root):
        """Open a content snapshot. No Git, loader or Mod version takes part in the decision."""
        if (root/content_view.META).is_file() and not content_ui.recover(self, root):
            raise ValueError(self.bi("保存尚未恢复，未载入", "Not loaded. The interrupted save was not recovered"))
        return content_view.open_content(root)

    def open_project(self, root):
        try:
            root = Path(root).resolve()
            content = content_view.recognised(root) is not None
            if content:
                loaded = self.load_content(root)
            if self.project and self.project.root != root:
                access.revoke(self.project.root)
                self.baseline = None
                self.edit_btn.setEnabled(False)
                self.new_btn.setEnabled(False)
            writable = (not content and root == ROOT and project.branch(ROOT) == "feature/bapp-studio"
                        and not any((ROOT/".local/bapp-studio/backups").glob("*/pending")))
            baseline = None if content else storage.snapshot(root)
            if not content:
                loaded = project.load(root)
            if content or loaded.read_only_reason is not None:
                access.revoke(root)
                writable = False
                baseline = None
            elif writable:
                access.grant(root, ROOT, baseline)
            else:
                try:
                    access.require(root)
                    writable = True
                except ValueError:
                    baseline = None
            # Schema 1 projects remain read-only until every new manifest has a
            # round-trip adapter. Legacy beta projects keep their existing gate.
            if loaded.schema == 1 and "dev26-writable" not in loaded.capabilities:
                writable = False
                baseline = None
                if loaded.read_only_reason is None:
                    loaded.read_only_reason = msg("dev.26.3 资源适配不完整，只读浏览")
            if writable and (loaded.read_only_reason is not None or loaded.issues or any(d.issues or d.effect not in (loaded.effects or self.effects)
                                                 for d in loaded.dolls.values())
                             or storage.snapshot(root) != baseline
                             or any((root/'.local/bapp-studio/backups').glob('*/pending'))):
                baseline = None
        except (OSError, ValueError, KeyError, TypeError, AttributeError, RuntimeError) as exc:
            note = self.t("当前仍显示上次读取的快照。") if self.project else self.t("请重新选择项目根目录。")
            reason = diagnostic(exc)
            if isinstance(reason, Message):
                reason = self.t(reason)
            self.message(self.t("未能载入项目"), f"{note}\n\n{root}\n\n{reason}")
            self.health_state = msg("读取失败 · 未更新")
            self.health.setText(self.t(self.health_state))
            self.health.setStyleSheet(f"color:{BAD};font-size:12px;")
            return False
        same = self.project and loaded.root == self.project.root
        previous = self.current.id if same and self.current else None
        self.timer.stop()
        self.thumbs.clear()
        texture.cache_clear()
        self.project = loaded
        self.more.setEnabled(True)
        self.baseline = baseline
        self.watch_project()
        self.current = None
        self.collapsed.clear()
        if not same:
            self.search.blockSignals(True)
            self.search.clear()
            self.search.blockSignals(False)
            for group in (self.filter, self.angle, self.view, self.section):
                group.button(0).setChecked(True)
        self.project_labels()
        self.set_health()
        self.filter_list(prefer=previous)
        return True

    def project_labels(self):
        loaded = self.project
        self.more.setText(self.bi("工作台 ▾","Tools ▾") if self.editable
                          else self.bi("只读 ▾","Read-only ▾"))
        self.new_btn.setEnabled(self.editable)
        self.folder.setText(loaded.root.name + "   ▾")
        self.folder.setToolTip(str(loaded.root) + "\n" + self.t("切换项目  Ctrl+O"))
        version = self.t(loaded.version) if isinstance(loaded.version, Message) else loaded.version
        schema = "legacy" if loaded.schema is None else f"resource schema {loaded.schema}"
        self.release.setText(f"{version}  ·  {loaded.sha256[:12]}" if self.is_content() else f"{version}  ·  {schema}")
        self.target.setText(loaded.target + "     ")
        branch = self.t(loaded.git) if isinstance(loaded.git, Message) else loaded.git
        self.branch.setText(branch)
        self.branch.setToolTip(branch)
        self.loc.setText("   " + str(loaded.root))
        self.loc.setToolTip(str(loaded.root))

    def watch_project(self):
        old = self.watcher.files() + self.watcher.directories()
        if old:
            self.watcher.removePaths(old)
        root = self.project.root
        base = self.project.resources
        if self.is_content():
            paths = [base, *base.rglob("*")]
            self.watcher.addPaths([str(p) for p in paths])
            return
        files = {root/"gradle.properties", root/"build.gradle", base/"META-INF/neoforge.mods.toml",
                 base/f"data/{project.NS}/tags/item/plushies.json"}
        files.update(base/f"bapp/{k}.json" for k in ("plushies","materials","colors","buffs"))
        files.update(base/f"bapp/{k}.json" for k in ("format","effects","schools","speakers","motions"))
        files.update({base/f"data/{project.NS}/sewing.json", root/"models/plush_sources.json"})
        files.update(base/f"bapp/motions/{name}.json" for name in self.project.motions.get("files", []))
        for row in self.project.sources.values():
            if isinstance(row, dict):
                for key in ("model", "textures"):
                    value = row.get(key)
                    if isinstance(value, str):
                        files.add(root/"models/sources"/value)
        files.update(base/f"{project.ASSETS}/lang/{lang}.json" for lang in project.LANGS)
        files.update(base/path for d in self.project.dolls.values() for path in d.files)
        files.update({path.parent for path in files if path.parent.is_relative_to(root)})
        paths = [str(p) for p in files if p.exists() and p.resolve().is_relative_to(root)]
        if paths:
            self.watcher.addPaths(paths)

    def changed(self, _):
        if self.is_content() and content_view.unchanged(self.project):
            return  # A late notice about Studio's own save.
        if self.baseline is not None:
            try:
                access.require(self.project.root)
            except (OSError, ValueError):
                self.baseline = None
                self.new_btn.setEnabled(False)
                self.edit_btn.setEnabled(False)
        self.health_state = msg("●  文件已变化 · 按 F5 重新加载")
        self.health.setText(self.t(self.health_state))
        self.health.setStyleSheet(f"color:{BAD};font-size:12px;")

    def set_health(self):
        count = len(self.project.issues) + sum(len(x.issues) for x in self.project.dolls.values())
        color = ("#ffb78f" if count else "#76e3d6") if self.dark else (BAD if count else TEAL)
        self.health.setStyleSheet(f"color:{color};font-size:12px;")
        if self.project.read_only_reason is not None:
            self.health_state = msg("●  只读：{}", self.project.read_only_reason)
        else:
            self.health_state = msg("●  {} 项待检查", count) if count else msg("●  资源索引正常")
        self.health.setText(self.t(self.health_state))

    def validate(self):
        if not self.refresh():
            return
        if self.is_content():
            content_ui.show_report(self)
            return
        dolls = self.project.dolls
        files = {p for d in dolls.values() for p in d.textures.values()}
        issues = [self.t(i) for i in self.project.issues]
        for d in dolls.values():
            for file in set(d.textures.values()):
                if file.exists():
                    try:
                        texture(file)
                    except ValueError as exc:
                        d.issues.append(diagnostic(exc))
            issues.extend(f"{d.id} · {self.t(i)}" for i in d.issues)
        self.set_health()
        self.details()
        result = self.t("{} 项异常", len(issues)) if issues else self.t("未发现异常")
        stats = self.t("{} 款角色   /   {} 个变体   /   {} 张贴图", len(dolls),
                       sum(bool(d.parent) for d in dolls.values()), len(files))
        report = "\n".join(issues) or self.t("已核对目录、四语名称、标签、模型与纹理引用，并解码 PNG。")
        scope = self.t("已读取资源规范、清单和角色核心资源；仍不包含游戏注册表、语音包、构建或客户端视觉验收。")
        if self.project.schema == 1:
            scope += "\n" + self.bi(
                f"dev.26.3 清单：效果 {len(self.project.effects)} 项，学院 {len(self.project.schools)} 项，"
                f"说话人 {len(self.project.speakers)} 项，动作 {len(self.project.motions.get('files', []))} 项，"
                f"缝纫覆盖 {len(self.project.sewing.get('overrides', {}))} 项。",
                f"dev.26.3 manifests: {len(self.project.effects)} effects, {len(self.project.schools)} schools, "
                f"{len(self.project.speakers)} speakers, {len(self.project.motions.get('files', []))} motions, "
                f"{len(self.project.sewing.get('overrides', {}))} sewing overrides.")
        referenced = {p.resolve() for p in files}
        folder = self.project.resources/project.ASSETS
        unused = [str(p.relative_to(folder)) for p in (folder/"textures/block/plush").rglob("*.png")
                  if p.resolve() not in referenced]
        for path in (folder/"models/block/layers").rglob("*.json"):
            role = self.project.dolls.get(path.parent.name)
            if not role or path.stem not in role.layers:
                unused.append(str(path.relative_to(folder)))
        if unused:
            report += "\n\n"+self.bi("警告 · 目录未引用，请人工复核","Warning · unreferenced, review manually")+"\n"+"\n".join(sorted(unused))
        self.message(self.t("资源检查 · {}", result), "\n\n".join([stats, report, scope]))

    def toggle(self, key):
        self.collapsed.symmetric_difference_update({key})
        self.filter_list(prefer=key)

    def jump(self, key):
        self.search.blockSignals(True)
        self.search.clear()
        self.search.blockSignals(False)
        self.filter.button(0).setChecked(True)
        self.collapsed.discard(self.project.dolls[key].parent)
        self.filter_list(prefer=key)

    def filter_list(self, *_, prefer=None):
        if not self.project:
            return
        if prefer is None and self.current:
            prefer = self.current.id
        query = self.search.text().strip()
        kind = self.filter.checkedId()
        self.list.blockSignals(True)
        self.list.clear()
        self.queue.clear()
        chosen = 0
        total = 0
        for doll in self.project.ordered():
            if not doll.matches(query) or (kind == 1 and doll.parent) or (kind == 2 and not doll.parent):
                continue
            total += 1
            tree = not query and kind == 0
            if tree and doll.parent in self.collapsed:
                continue
            if doll.id == prefer:
                chosen = self.list.count()
            item = QListWidgetItem(self.list)
            item.setData(Qt.ItemDataRole.UserRole, doll.id)
            item.setSizeHint(QSize(180,56))
            row = box(gap=9, margins=(10,3,6,3))
            if tree and doll.parent:
                row.layout().addWidget(glyph("child",14,"#95a7b7"))
            thumb = label()
            thumb.setAlignment(CENTER)
            thumb.setFixedSize(41,42)
            self.queue.append((thumb,doll))
            row.layout().addWidget(thumb)
            titles = box(True,1)
            titles.layout().addStretch()
            titles.layout().addWidget(stretch_text(label(doll.title(self.locale_id),14,INK,600)))
            titles.layout().addWidget(stretch_text(label(doll.id,12,MUTED,mono=True)))
            titles.layout().addStretch()
            row.layout().addWidget(titles,1)
            if doll.issues:
                row.layout().addWidget(glyph("alert",16,BAD))
            if doll.children and tree:
                arrow = "right" if doll.id in self.collapsed else "down"
                b = button("", lambda _, key=doll.id:self.toggle(key), arrow, "small", self.t("展开 / 折叠变体"))
                b.setFixedSize(28,28)
                row.layout().addWidget(b)
            row.setToolTip(f"{doll.title(self.locale_id)} · {doll.id}")
            self.list.setItemWidget(item,row)
        self.count.setText(str(total))
        self.list.blockSignals(False)
        self.no_results.setVisible(not total)
        self.list.setVisible(bool(total))
        if total:
            self.list.setCurrentRow(chosen)
            self.list.scrollToItem(self.list.currentItem())
            self.timer.start(5)
        else:
            self.select(None)

    def next_thumb(self):
        if not self.queue:
            self.timer.stop()
            return
        thumb, doll = self.queue.pop(0)
        if doll.id not in self.thumbs:
            image = viewport.thumbnail(doll, 104, 0, 6)
            self.thumbs[doll.id] = QPixmap.fromImage(image).scaled(
                40,40,Qt.AspectRatioMode.KeepAspectRatio,Qt.TransformationMode.SmoothTransformation
            ) if image else icon("cube").pixmap(25,25)
        thumb.setPixmap(self.thumbs[doll.id])

    def select(self, item, *_):
        self.stop_motion()
        self.motion_time = 0.0
        self.motion_finished = False
        self.current = d = self.project.dolls[item.data(Qt.ItemDataRole.UserRole)] if item else None
        self.angle.button(0).setChecked(True)
        try:
            self.preview_frame = viewport.camera_frame(d) if d and d.layers else None
        except (ValueError, KeyError, TypeError, ArithmeticError, IndexError):
            # Rendering reports malformed geometry in the canvas, leaving browsing usable.
            self.preview_frame = None
        self.title.setText(d.title(self.locale_id) if d else self.t("选择角色"))
        self.title.setToolTip(d.title(self.locale_id) if d else "")
        self.kind.setVisible(bool(d))
        self.edit_btn.setEnabled(bool(d) and self.editable)
        self.kind.setText(self.t("变体款" if d and d.parent else "基础款"))
        self.slots.blockSignals(True)
        self.slots.clear()
        clear(self.stats.layout())
        self.populate_motions(d)
        if d:
            for slot, path in d.textures.items():
                self.slots.addItem(f"#{slot}   {path.name}", slot)
            values = [("cube","模型元素",d.elements),("face","模型面",d.faces),
                      ("image","纹理槽",len(d.textures.keys()-{"particle"})),
                      ("layers","材质层",len(d.layers))]
            for i,(symbol,title,value) in enumerate(values):
                if i:
                    self.stats.layout().addWidget(divider(True))
                block = box(True,2,(14,0,4,0))
                top = box(gap=6)
                top.layout().addWidget(glyph(symbol,15))
                top.layout().addWidget(label(self.t(title),12,MUTED))
                top.layout().addStretch()
                block.layout().addWidget(top)
                block.layout().addWidget(label(f"{value:,}",21,INK,650))
                self.stats.layout().addWidget(block,1)
        self.slots.blockSignals(False)
        self.render()
        self.details()

    def render(self, *_):
        d = self.current
        mode = self.view.checkedId()
        if mode != 0:
            self.stop_motion()
        model = mode == 0
        self.angles.setVisible(mode == 0)
        self.slots.setVisible(mode == 1)
        self.motion_select.setVisible(mode == 0 and self.motion_select.count() > 0)
        self.motion_button.setVisible(mode == 0 and self.motion_select.count() > 0)
        self.playback.setVisible(mode == 0 and self.motion_select.count() > 1)
        self.motion_button.setEnabled(self.selected_motion() is not None)
        if not d:
            self.canvas.present(None,model,self.t("未选择角色"))
            if not self.project:
                self.canvas.present(None, model, self.bi("打开含 content.json 的文件夹或已有工作区  ·  Ctrl+O",
                                                         "Open a content.json folder or workspace  ·  Ctrl+O"))
            self.canvas.setToolTip("")
        elif mode == 0:
            self.canvas.present_model(d, lambda doll, size, yaw, pitch:
                                      viewport.render(doll, size, yaw, pitch,
                                                      None if self.motion_finished else self.selected_motion(), self.motion_time,
                                                      self.preview_frame, self.canvas.zoom,
                                                      (self.canvas.pan.x()*2/min(self.canvas.width(), self.canvas.height()),
                                                       -self.canvas.pan.y()*2/min(self.canvas.width(), self.canvas.height()))),
                                      self.t("无法初始化 OpenGL 三维预览"))
            self.canvas.setToolTip(self.t("三维预览 · 左键旋转，右键或中键平移，滚轮缩放，双击复位"))
        else:
            try:
                path = d.textures[self.slots.currentData()]
                image = texture(path)
                self.canvas.present(image,False)
                self.canvas.setToolTip(f"{path.name} · {image.width()} × {image.height()} px")
            except (ValueError, KeyError) as exc:
                self.canvas.present(None,False,self.t("贴图不可用：{}", diagnostic(exc)))
                self.canvas.setToolTip("")

    def populate_motions(self, doll):
        self.motion_select.blockSignals(True)
        self.motion_select.clear()
        self.motion_select.addItem(self.t("无动作"), None)
        problems = []
        for key, action in self.project.motion_actions.items():
            if not doll or not isinstance(action.get("targets"), list):
                continue
            if doll.id in action["targets"] or "*" in action["targets"]:
                try:
                    model = self.project.resources / self.project.locate("model", doll.id)
                    models = self.project.motion_models.get(key)
                    expected = models.get(doll.id) if isinstance(models, dict) else None
                    motion.validate(action, doll, expected, model.read_bytes())
                    self.motion_select.addItem(key, key)
                except (ValueError, OSError) as exc:
                    problems.append(f"{key} · {exc}")
                    self.motion_select.addItem(self.t("动作不可用：{}", key), None)
                    item = self.motion_select.model().item(self.motion_select.count()-1)
                    item.setEnabled(False)
                    item.setToolTip(str(exc))
        self.motion_select.blockSignals(False)
        self.motion_select.setToolTip(self.t("动作预览支持根轨道和已核验部件轨道，单次播放结束后回到静止模型")
                                      + ("\n" + "\n".join(problems) if problems else ""))

    def selected_motion(self):
        key = self.motion_select.currentData()
        return self.project.motion_actions.get(key) if key else None

    def reset_motion(self, *_):
        self.stop_motion()
        self.motion_time = 0.0
        self.motion_finished = False
        self.render()

    def stop_motion(self):
        self.motion_timer.stop()
        self.motion_last_tick = None
        self.motion_button.setText(self.t("播放动作"))

    def toggle_motion(self):
        if self.motion_timer.isActive():
            self.stop_motion()
        else:
            if self.selected_motion() is None:
                return
            self.motion_time = 0.0
            self.motion_finished = False
            self.motion_last_tick = monotonic()
            self.motion_timer.start()
            self.motion_button.setText(self.t("停止动作"))

    def advance_motion(self):
        action = self.selected_motion()
        seconds = (action or {}).get("clip", {}).get("seconds", 0)
        if seconds <= 0:
            self.stop_motion()
            return
        now = monotonic()
        elapsed = now - self.motion_last_tick if self.motion_last_tick is not None else self.motion_timer.interval()/1000
        self.motion_last_tick = now
        self.motion_time += elapsed
        if self.motion_time >= seconds:
            if action.get("playback", "ONCE") == "MUSIC_LOOP":
                self.motion_time %= seconds
            else:
                self.stop_motion()
                self.motion_time = 0.0
                self.motion_finished = True
        self.canvas.update()

    def closeEvent(self, event):
        self.stop_motion()
        super().closeEvent(event)

    def details(self, *_):
        pane = box(True,9,(1,17,6,16))
        self.scroll.setWidget(pane)
        col = pane.layout()
        d = self.current
        if not d:
            return

        def heading(title,symbol):
            row = box(gap=7)
            row.layout().addWidget(glyph(symbol,17,TEAL))
            row.layout().addWidget(label(self.t(title),14,INK,650))
            row.layout().addStretch()
            col.addWidget(row)

        def field(key, value, copy=False, mono=False):
            row = box(gap=4)
            tag = label(self.t(key),13,MUTED)
            tag.setFixedWidth(70)
            row.layout().addWidget(tag)
            txt = label(value or "—",13,INK,500,mono)
            txt.setTextInteractionFlags(Qt.TextInteractionFlag.TextSelectableByMouse)
            txt.setWordWrap(True)
            txt.setMinimumHeight(24)
            txt.setToolTip(value)
            row.layout().addWidget(stretch_text(txt),1)
            if copy:
                row.layout().addWidget(copy_btn(value, self.locale_id))
            col.addWidget(row)

        def separate():
            col.addSpacing(3)
            col.addWidget(divider())
            col.addSpacing(4)

        if d.issues:
            for note in d.issues:
                warn = label(self.t(note),12,BAD)
                warn.setWordWrap(True)
                col.addWidget(warn)
        if self.section.checkedId() == 1:
            heading("角色资源","folder")
            col.addWidget(label(self.bi("相对于内容目录 · 点击复制完整路径", "Relative to the content folder · click to copy")
                                if self.is_content() else self.t("相对于 src/main/resources · 点击复制完整路径"),11,MUTED))
            paths = d.files + [f"bapp/{x}.json" for x in ("plushies","colors","buffs","materials")]
            paths += [f"{project.ASSETS}/lang/{lang}.json" for lang in project.LANGS]
            paths += [f"data/{project.NS}/tags/item/plushies.json"]
            if self.is_content():
                paths = d.files + self.project.shared_files()
            elif self.project.schema == 1:
                paths += ["bapp/format.json", "bapp/effects.json", "bapp/schools.json",
                          "bapp/speakers.json", f"data/{project.NS}/sewing.json"]
                if self.project.sources:
                    paths.append("models/plush_sources.json")
                if self.project.motions:
                    paths.append("bapp/motions.json")
                    paths.extend(f"bapp/motions/{name}.json" for name in self.project.motions.get("files", []))
            for name in paths:
                path = self.project.resources / name
                row = box(True,2,(9,7,9,8),name="tile")
                top = box()
                top.layout().addWidget(stretch_text(label(path.name,13,INK,600)),1)
                top.layout().addWidget(copy_btn(str(path), self.locale_id))
                row.layout().addWidget(top)
                row.layout().addWidget(stretch_text(label(name.rsplit("/",1)[0].removeprefix(
                    project.ASSETS+"/"),11,MUTED)))
                row.setToolTip(str(path))
                col.addWidget(row)
            col.addStretch()
            return
        heading("基础信息","sliders")
        field("角色 ID",d.id,True,True)
        field("模型来源",d.source,mono=True)
        if self.project.sources.get(d.id):
            field("来源类型",self.project.sources[d.id].get("type","unknown"),mono=True)
        color = box(gap=7)
        color.layout().addWidget(label(self.t("主题色"),13,MUTED))
        color.layout().addSpacing(28)
        swatch = QFrame()
        swatch.setFixedSize(18,18)
        swatch.setStyleSheet(f"background:#{d.color or 'cccccc'};border-radius:5px")
        color.layout().addWidget(swatch)
        color.layout().addWidget(label("#"+d.color.upper() if d.color else "—",13,INK,500,True))
        color.layout().addStretch()
        color.layout().addWidget(copy_btn("#"+d.color, self.locale_id))
        col.addWidget(color)
        effect = d.effect.removeprefix("minecraft:")
        effect_name = (effect.replace("_", " ").title() if self.locale_id == "en_us"
                       else EFFECTS.get(effect, effect))
        field("推荐强化", effect_name+"  I" if effect else "—")
        separate()
        heading("多语言名称","lang")
        for key, text in zip(project.LANGS, ["简体中文","English","日本語","한국어"]):
            field(text,d.names[key])
        separate()
        heading("纹理与材质","layers")
        for slot, path in d.textures.items():
            if slot == "particle":
                continue
            row = box(gap=7)
            btn = button(f"#{slot}   {path.name}",lambda _,key=slot:self.show_texture(key),
                         "image","link",str(path))
            row.layout().addWidget(stretch_text(btn),1)
            col.addWidget(row)
        field("渲染层","  +  ".join(d.layers),mono=True)
        if self.is_content():
            self.content_details(d, heading, field, separate, col)
        related = [d.parent] if d.parent else d.children
        if related:
            separate()
            heading("继承自基础款" if d.parent else "关联变体","link")
            for key in related:
                target = self.project.dolls[key]
                col.addWidget(button(target.title(self.locale_id),lambda _,key=key:self.jump(key),"child","link"))
        col.addStretch()

    def content_details(self, d, heading, field, separate, col):
        import content_forms as forms
        try:
            rows, unlock, cost = forms.summary(self.project, d.id, self.bi, self.locale_id)
        except (ValueError, KeyError, TypeError, AttributeError):
            return  # Broken tables are listed by the compatibility report.
        separate()
        heading(self.bi("学生档案", "Student file"), "roster")
        for title, text in rows:
            field(title, text)
        if not rows:
            field(self.bi("状态", "Status"), self.bi("未填写", "Empty"))
        if self.editable:
            col.addWidget(button(self.bi("编辑学生档案", "Edit student file"),
                                 lambda: forms.ProfileForm(self, d.id).exec(), kind="outline"))
        separate()
        heading(self.bi("获取方式与材料", "Unlock and materials"), "lock")
        field(self.bi("解锁", "Unlock"), unlock)
        field(self.bi("材料", "Materials"), cost)
        if self.editable:
            col.addWidget(button(self.bi("编辑获取方式与材料", "Edit unlock and materials"),
                                 lambda: forms.AcquireForm(self, d.id).exec(), kind="outline"))
        if self.project.workspace is None:
            return
        import content_motion_ui as motion_ui
        separate()
        heading(self.bi("动作", "Motions"), "layers")
        try:
            shown = motion_ui.summary(self.project, d.id, self.bi)
        except (ValueError, KeyError, TypeError, AttributeError) as exc:
            shown = [({}, self.bi("状态", "Status"), str(exc))]
        for titles, name, state in shown:
            field(titles.get(self.locale_id) or name, state)
        if not shown:
            field(self.bi("专属动作", "Own motions"), self.bi("无，使用默认舞蹈", "None, uses the default dance"))
        if self.editable:
            col.addWidget(button(self.bi("管理动作", "Manage motions"),
                                 lambda: motion_ui.MotionForm(self, shown[0][1] if shown else None).exec(), kind="outline"))
        import content_voice_ui as voices
        separate()
        heading(self.bi("语音（仅本地）", "Voices (local only)"), "roster")
        try:
            order, pools, count = voices.summary(self.project.workspace, d.id, self.bi)
            field(self.bi("说话人", "Speaker"), order)
            field(self.bi("播放", "Plays"), pools)
            field(self.bi("鉴赏", "Gallery"), str(count))
        except (ValueError, KeyError, TypeError, AttributeError, OSError) as exc:
            field(self.bi("状态", "Status"), str(exc))
        if self.editable:
            def edit_voices():
                try:
                    voices.VoiceForm(self, d.id).exec()
                except (ValueError, OSError) as exc:
                    self.message(self.bi("操作未完成", "Operation failed"), str(exc))
            col.addWidget(button(self.bi("编辑语音与鉴赏", "Edit voices and gallery"), edit_voices, kind="outline"))

    def show_texture(self, slot):
        self.slots.setCurrentIndex(self.slots.findData(slot))
        self.view.button(1).click()

    def preset_camera(self, index):
        self.canvas.yaw, self.canvas.pitch = ANGLES[index]
        self.canvas.update()


def content_smoke(app, source):
    """Exercise packaged imports and real transactions on a temporary copy only."""
    import tempfile
    from content_store import Workspace, digest
    from content_forms import ProfileForm, AcquireForm
    from content_voice import Vault
    from content_motion_ui import summary
    window = Window(None)
    window.show()
    app.processEvents()
    if window.project or window.new_btn.isEnabled() or not window.open_project(source) or window.editable:
        return 10
    with tempfile.TemporaryDirectory(prefix="studio-selftest-") as tmp:
        space = Workspace.create(Path(tmp) / "work", source)
        if not window.open_project(space.root) or not window.editable or not window.current:
            return 11
        key = window.current.id
        window.language.setCurrentIndex(1)
        from build_center import Center
        from voice_overview import Overview
        for dialog in (Center(window), Overview(window)):
            if dialog.grab().isNull():
                return 13
            dialog.close()
        for form in (ProfileForm(window, key), AcquireForm(window, key)):
            form.close()
        summary(window.project, key, window.bi)
        Vault(space)
        initial = digest(space.files)
        draft = space.draft()
        draft.edit("catalog/colors.json", lambda d: d.update({key: "FFFFFF" if d[key] != "FFFFFF" else "000000"}))
        space.plan(draft).commit()
        space.restore(next(space.records())).commit()
        if space.export(Path(tmp) / "export") != initial:
            return 12
        window.watcher.removePaths(window.watcher.files() + window.watcher.directories())
        window.close()
    return 0


if __name__ == "__main__":
    from audio_tools import extend_path
    extend_path()
    app = QApplication(sys.argv)
    app.setStyle("Fusion")
    if "--content-smoke-test" in sys.argv:
        sys.exit(content_smoke(app, Path(sys.argv[2]).resolve()))
    if "--preview-smoke-test" in sys.argv:
        from hashlib import sha256
        target = Path(sys.argv[2]) if len(sys.argv) > 2 else ROOT
        window = Window(target)
        window.timer.stop()
        if not window.current:
            sys.exit(4)
        frame = viewport.render(window.current, 160)
        if not any(frame.pixelColor(x, y).alpha() for x in range(160) for y in range(160)):
            sys.exit(5)
        for key, action in window.project.motion_actions.items():
            for target in action.get("targets", []):
                if target not in window.project.dolls:
                    continue
                window.jump(target)
                index = window.motion_select.findData(key)
                if index < 0:
                    sys.exit(6)
                window.motion_select.setCurrentIndex(index)
                before = window.canvas.model_renderer(window.current, 160, 22, 12)
                window.motion_time = min(1.3, action["clip"]["seconds"]*.5)
                after = window.canvas.model_renderer(window.current, 160, 22, 12)
                if sha256(before.constBits()).digest() == sha256(after.constBits()).digest():
                    sys.exit(7)
        window.close()
        sys.exit(0)
    if "--smoke-test" in sys.argv:
        from audio_tools import Voice
        window = Window()
        window.show()
        app.processEvents()
        if not window.current or window.baseline is None:
            sys.exit(2)
        from history_ui import History
        import removal
        dialogs = [editor.Editor(window,"edit"),editor.Editor(window,"new"),editor.Batch(window),Voice(window),History(window)]
        window.language.setCurrentIndex(1)
        theme(window,True)
        sys.exit(0 if not window.grab().isNull() and len(dialogs)==5 else 3)
    settings = QSettings(str(ROOT / ".local/bapp-studio/preferences.ini"), QSettings.Format.IniFormat)
    default = None if getattr(sys, "frozen", False) else ROOT
    window = Window(Path(sys.argv[1]) if len(sys.argv)>1 else default, settings)
    window.show()
    sys.exit(app.exec())
