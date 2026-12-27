"""Modal drafts: the host window stays on the last loaded snapshot until commit."""
from pathlib import Path
from PySide6.QtCore import Qt
from PySide6.QtGui import QPixmap, QColor
from PySide6.QtWidgets import (
    QDialog, QVBoxLayout, QHBoxLayout, QFormLayout, QLineEdit, QComboBox, QPlainTextEdit,
    QCheckBox, QFileDialog, QMessageBox, QColorDialog, QTableWidget, QTableWidgetItem, QScrollArea, QMenu,
)
import author
from material_editor import MaterialSlots
from project import LANGS, obj, ASSETS, NS, branch
from viewport import thumbnail
from widgets import box, label, button, TEAL, MUTED
from storage import check, restore


class ModBackend:
    """Mod project resources. content_editor offers the same functions for content workspaces."""
    @staticmethod
    def draft(w, doll):
        return author.draft(w.project, doll)

    @staticmethod
    def schools(w):
        return "dev26-writable" in w.project.capabilities and not w.project.read_only_reason

    @staticmethod
    def details(w, doll):
        base = w.project.resources
        return ({lang: obj(base, f"{ASSETS}/lang/{lang}.json")[f"block.{NS}.{doll.id}"] for lang in LANGS},
                obj(base, f"{ASSETS}/models/item/{doll.id}.json")["display"])

    @staticmethod
    def prepare(w, rows, preview):
        return author.prepare(w.project.root, w.baseline, rows, w.effects, preview)


def backend(w):
    if w.is_content():
        import content_editor
        return content_editor
    return ModBackend


def confirm(w, plan, image=None):
    t = w.bi
    content = w.is_content()
    if plan.removed and not content:
        plan.verify_removal()
    d = QDialog(w)
    d.setWindowTitle(t("确认文件变更", "Confirm file changes"))
    d.resize(860, 620)
    layout = QVBoxLayout(d)
    layout.setContentsMargins(22,20,22,20)
    layout.addWidget(label(t("检查差异", "Review changes")+f"  ·  {len(plan.delta)}",20,weight=650))
    if plan.source:
        layout.addWidget(label(t("恢复来源：","Restore from: ")+plan.source,13,MUTED))
    if plan.removed:
        ids = ", ".join(plan.removed)
        warning = label(plan.warning if content else t("删除注册 ID 会影响旧存档。仅确认从未发布、无需迁移的角色。删除前备份将自动锁定。",
                          "Removing registry IDs can break existing saves. Only remove unpublished characters that need no migration. Backup will be locked."),13,"#bc5a30",600)
        warning.setWordWrap(True)
        layout.addWidget(warning)
        summary = t("移除：","Remove: ")+ids
        if not content:
            summary += "\n"+t("保留的共享或来源不明贴图：","Shared or unowned textures kept: ")+(", ".join(plan.kept) or "—")
        details = label(summary,13)
        details.setWordWrap(True)
        layout.addWidget(details)
    body = QHBoxLayout()
    if image:
        thumb = label()
        thumb.setPixmap(QPixmap.fromImage(image))
        body.addWidget(thumb)
    diff = QPlainTextEdit()
    diff.setReadOnly(True)
    diff.setLineWrapMode(QPlainTextEdit.LineWrapMode.NoWrap)
    impact = getattr(plan, "impact", "")
    prefix = t("修改前的关联资源", "Existing dependencies") + "\n" + impact + "\n\n" if impact else ""
    diff.setPlainText(prefix + plan.diff())
    body.addWidget(diff,1)
    layout.addLayout(body,1)
    actions = QHBoxLayout()
    count = sum(new is None for _, new in plan.delta.values())
    actions.addWidget(label(t("删除文件", "Files to delete")+f": {count}   ·   "+
                            t("确认后自动备份", "Back up before writing"),13,MUTED))
    actions.addStretch()
    actions.addWidget(button(t("返回","Back"),d.reject,kind="outline"))
    save = button(t("确认保存","Confirm save") if not count else
                  t("确认删除并保存","Confirm deletions and save"),d.accept,kind="primary")
    save.setAutoDefault(False)
    if plan.removed:
        typed = QLineEdit()
        typed.setPlaceholderText(t("输入以下完整 ID 确认：","Type the exact ID(s) to confirm: ")+ids)
        save.setEnabled(False)
        typed.textChanged.connect(lambda value:save.setEnabled(value==ids))
        layout.addWidget(typed)
    actions.addWidget(save)
    layout.addLayout(actions)
    if d.exec():
        check(not plan.removed or typed.text()==ids,t("ID 不匹配","ID mismatch"))
        if not content and (plan.root/'.git').exists():
            import access
            access.require(plan.root)
        backup = plan.commit()
        w.refresh()
        w.message(t("已保存 · 记录编号","Saved · Record") if content else
                  t("已保存 · 备份位置","Saved · Backup folder"),str(backup))
        return True
    return False


class DraftDialog(QDialog):
    def __init__(self, w, title):
        super().__init__(w)
        self.w, self.t = w, w.bi
        self.dirty = False
        self.setWindowTitle(title)
        self.resize(610, min(740, w.screen().availableGeometry().height()-80))
        self.col = QVBoxLayout(self)
        self.col.setContentsMargins(24,18,24,20)
        self.col.setSpacing(12)
        self.col.addWidget(label(title,20,weight=650))

    def footer(self):
        self.error = label("",12,"#c45a33")
        self.error.setWordWrap(True)
        self.error.setMaximumHeight(64)
        self.col.addWidget(self.error)
        row = QHBoxLayout()
        row.addWidget(button(self.t("放弃","Discard"),self.reject,kind="outline"))
        row.addStretch()
        row.addWidget(button(self.t("验证并预览差异","Validate and review"),self.review,kind="primary"))
        self.col.addLayout(row)

    def changed(self,*_):
        self.dirty = True

    def reject(self):
        if not self.dirty or QMessageBox.question(self,"BAPP Studio",
                self.t("放弃未保存的修改？","Discard unsaved changes?"),
                QMessageBox.StandardButton.Yes | QMessageBox.StandardButton.No,
                QMessageBox.StandardButton.No) == QMessageBox.StandardButton.Yes:
            super().reject()

    def plan(self):
        """Return the plan, an optional preview image and the design to select after saving."""
        rows = self.rows()
        images = []
        plan = backend(self.w).prepare(self.w, rows,
                                       lambda d: images.append(thumbnail(d)) if len(rows)==1 else None)
        return plan, images[0] if images else None, rows[0]["id"] if len(rows)==1 else None

    def review(self):
        self.error.setText("")
        self.error.setToolTip("")
        try:
            plan, image, key = self.plan()
            if confirm(self.w,plan,image):
                self.accept()
                if key in self.w.project.dolls:
                    self.w.jump(key)
        except Exception as exc:
            self.error.setText(str(exc)[:240])
            self.error.setToolTip(str(exc))


class Editor(DraftDialog):
    def __init__(self, w, mode):
        t = w.bi
        title = {"edit":t("编辑角色","Edit character"), "new":t("新增角色","New character"),
                 "copy":t("复制为新款","Duplicate character")}[mode]
        super().__init__(w,title)
        self.mode = mode
        self.doll = d = w.current if mode != "new" else None
        self.content = w.is_content()
        data = backend(w).draft(w,d) if d else dict(color="72cdd0")
        if mode == "copy":
            data["id"] = ""
        area = QScrollArea()
        area.setWidgetResizable(True)
        pane = box(True)
        area.setWidget(pane)
        self.col.addWidget(area,1)
        form = QFormLayout()
        form.setVerticalSpacing(10)
        form.setHorizontalSpacing(22)
        pane.layout().addLayout(form)
        self.fields = {}

        def entry(key, title, extra=None):
            edit = QLineEdit(data.get(key,""))
            edit.textChanged.connect(self.changed)
            self.fields[key] = edit
            if extra:
                row = QHBoxLayout()
                row.addWidget(edit)
                row.addWidget(extra)
                form.addRow(title,row)
            else:
                form.addRow(title,edit)
            return edit

        entry("id", t("注册 ID","Registry ID")).setReadOnly(mode=="edit")
        if not d or (self.content and mode == "edit"):
            entry("file",t("替换模型","Replace model") if d else t("模型","Model"),button(t("选择 JSON / ZIP","Browse JSON / ZIP"),
                                                    self.choose,kind="outline"))
        entry("source",t("模型来源","Source")).setReadOnly(bool(d))
        for lang, name in zip(LANGS,["简体中文","English","日本語","한국어"]):
            entry(lang,name)
        entry("color",t("主题色","Color"),button(t("选色","Pick color"), self.color,kind="outline"))
        self.parent_box = QComboBox()
        if mode != "edit" or not d.parent:
            self.parent_box.addItem(t("独立基础款","Base character"),"")
        if mode != "edit" or d.parent:
            for x in w.project.ordered():
                if not x.parent:
                    self.parent_box.addItem(x.title(w.locale_id)+" · "+x.id,x.id)
        self.parent_box.setCurrentIndex(self.parent_box.findData(data.get("parent","")))
        form.addRow(t("继承自","Inherits from"),self.parent_box)
        self.own = QCheckBox(t("独立款式：归属该学生，但使用自己的推荐强化",
                               "Independent design of this student with its own buff"))
        self.state = QComboBox()
        if self.content:
            self.own.setChecked(data.get("kind") == "student")
            self.own.toggled.connect(self.inherit)
            self.own.toggled.connect(self.changed)
            form.addRow(self.own)
        if self.content and mode == "edit":
            for value, title in (("active", t("开放", "Active")), ("hidden", t("隐藏，可恢复", "Hidden, reversible")),
                                 ("retired", t("退役，不可撤销", "Retired, final"))):
                self.state.addItem(title, value)
            self.state.setCurrentIndex(self.state.findData(data["state"]))
            self.state.currentIndexChanged.connect(self.changed)
            form.addRow(t("生命周期", "Lifecycle"), self.state)
        self.effect = QComboBox()
        for key, title in w.effects.items():
            self.effect.addItem(title + "  I",key)
        if d:
            self.effect.setCurrentIndex(self.effect.findData(d.effect))
        self.effect.currentIndexChanged.connect(self.changed)
        self.school = QComboBox()
        self.school_available = backend(w).schools(w)
        if self.school_available:
            for school, zh, en in zip(author.SCHOOL_IDS,
                    ("阿拜多斯", "格黑娜", "千年", "阿里乌斯", "其他"),
                    ("Abydos", "Gehenna", "Millennium", "Arius", "Other")):
                self.school.addItem(t(zh, en), school)
            self.school_choice = w.project.schools.get((d.parent or d.id) if d else "", "other")
            for school in sorted(set(w.project.schools.values()) - set(author.SCHOOL_IDS)):
                self.school.addItem(school, school)  # Newer than this Studio. Selectable but not explained.
            self.school.setCurrentIndex(self.school.findData(self.school_choice))
        else:
            self.school.addItem(t("当前项目不支持学院配置", "School editing unavailable"), None)
            self.school_choice = None
        self.school.currentIndexChanged.connect(self.school_changed)
        self.parent_box.currentIndexChanged.connect(self.inherit)
        self.parent_box.currentIndexChanged.connect(self.changed)
        self.inherit()
        form.addRow(t("推荐强化","Buff"), self.effect)
        form.addRow(t("学院归属", "School"), self.school)
        school_note = label(t("变体继承基础款学院。自定义学院需要 Mod 支持。",
                              "Variants inherit their base school. Custom schools need Mod support."), 12, MUTED)
        school_note.setWordWrap(True)
        form.addRow(school_note)
        self.materials = MaterialSlots(t, data.get("slots", "").split())
        self.materials.changed.connect(self.changed)
        form.addRow(label(t("纹理槽与材质", "Texture slots and materials"), 13, MUTED))
        form.addRow(self.materials)
        form.addRow(button(t("读取模型纹理槽", "Read model texture slots"),
                           self.refresh_materials, kind="outline"))
        material_note = label(t("裁切用于不透明面和透明孔洞，半透明用于玻璃等部分透明效果。至少保留一个裁切面。未使用的槽位仅供查看。",
                                "Cutout handles solid faces and transparent holes. Translucent handles partial transparency such as glass. Keep at least one cutout face. Unused slots are view-only."), 12, MUTED)
        material_note.setWordWrap(True)
        form.addRow(material_note)
        self.tip = label("",12,MUTED)
        self.tip.setWordWrap(True)
        form.addRow(self.tip)
        self.refresh_materials()
        for key in ("file", "source"):
            if key in self.fields:
                self.fields[key].textChanged.connect(self.materials_stale)
                self.fields[key].editingFinished.connect(self.refresh_materials)
        self.full_names = {}
        self.overrides = {}
        self.transforms = {}
        if mode=="edit":
            self.full_names, self.display = backend(w).details(w, d)
            form.addRow(button(t("完整名称与显示变换…","Full names and display transforms…"),
                               self.advanced,kind="outline"))
        if mode != "edit" and self.content:
            note = label(t("仅使用获授权资源。新 ID 需由本体维护者审核历史锁后才能打包。",
                           "Authorized assets only. The Mod maintainer must review new ids before packaging."),12,MUTED)
            note.setWordWrap(True)
            form.addRow(note)
        elif mode != "edit":
            warning = label(t("仅使用获授权资源。新增会改变 JEI 数量；变体变化可能影响花名册测试。请保留原包，独立 JSON 不支持旧脚本全量重导。",
                              "Authorized assets only. New IDs change JEI counts. Variants may affect roster tests. Keep originals: loose JSON cannot be rebuilt by the legacy pack script."),12,MUTED)
            warning.setWordWrap(True)
            form.addRow(warning)
        pane.layout().addStretch()
        self.footer()
        if mode=="edit":
            remove = button(t("删除角色…","Delete character…"),self.delete_current,kind="outline")
            remove.setAutoDefault(False)
            remove.setStyleSheet("color:#db6743;")
            self.col.itemAt(self.col.count()-1).layout().insertWidget(1,remove)
        self.dirty = False

    def delete_current(self):
        if self.dirty:
            self.error.setText(self.t("请先保存或放弃当前草稿，再进行删除。","Save or discard the draft before deleting."))
            return
        if delete_character(self.w,self.doll.id):
            self.accept()

    def advanced(self):
        t = self.t
        dialog = QDialog(self)
        dialog.setWindowTitle(t("高级属性","Advanced properties"))
        dialog.resize(580,490)
        col = QVBoxLayout(dialog)
        col.addWidget(label(t("物品全名 · 留空沿用原有自动规则","Full names · blank keeps the existing naming rule"),15,weight=600))
        names = {}
        form = QFormLayout()
        col.addLayout(form)
        for lang,full in self.full_names.items():
            edit = QLineEdit(self.overrides.get(lang,""))
            edit.setPlaceholderText(full)
            names[lang] = edit
            form.addRow(lang, edit)
        col.addWidget(label(t("显示变换 · 不模拟游戏渲染","Display transforms · no game simulation"),15,weight=600))
        table = QTableWidget(len(self.display),4)
        fields = ("rotation","translation","scale")
        table.setHorizontalHeaderLabels(["Display",*fields])
        for i,(context,values) in enumerate(self.display.items()):
            heading = QTableWidgetItem(context)
            heading.setFlags(heading.flags() & ~Qt.ItemFlag.ItemIsEditable)
            table.setItem(i,0,heading)
            for j,field in enumerate(fields,1):
                vec = self.transforms.get(context,{}).get(field,values.get(field,[]))
                table.setItem(i,j,QTableWidgetItem(" ".join(map(str,vec))))
        table.resizeColumnsToContents()
        col.addWidget(table)
        def save():
            changes = {}
            try:
                for i,(context,values) in enumerate(self.display.items()):
                    for j,field in enumerate(fields,1):
                        raw = table.item(i,j).text().strip()
                        if not raw:
                            continue
                        vec = list(map(float,raw.replace(","," ").split()))
                        author.vector(vec,3)
                        if vec != values.get(field):
                            changes.setdefault(context,{})[field] = vec
            except ValueError:
                QMessageBox.warning(dialog,"XYZ",t("请输入三个有限数值","Enter three finite numbers"))
                return
            self.transforms = changes
            self.overrides = {k:e.text().strip() for k,e in names.items() if e.text().strip()}
            self.changed()
            dialog.accept()
        col.addWidget(button(t("应用到草稿","Apply to draft"),save,kind="primary"))
        dialog.exec()

    def inherit(self, *_):
        parent = self.parent_box.currentData()
        own = self.content and self.own.isChecked()
        self.own.setEnabled(bool(parent))
        self.effect.setEnabled(not parent or own)
        if parent and not own:
            self.effect.setCurrentIndex(self.effect.findData(self.w.project.dolls[parent].effect))
        self.school.setEnabled(self.school_available and not parent)
        if self.school_available:
            school = self.w.project.schools.get(parent, "other") if parent else self.school_choice
            self.school.blockSignals(True)
            self.school.setCurrentIndex(self.school.findData(school))
            self.school.blockSignals(False)

    def school_changed(self, *_):
        if self.school.isEnabled():
            self.school_choice = self.school.currentData()
            self.changed()

    def materials_stale(self, *_):
        self.materials.setEnabled(False)
        self.tip.setText(self.t("模型或来源已改变，请重新读取纹理槽。",
                                "Model or source changed. Read texture slots again."))

    def refresh_materials(self):
        try:
            file = self.fields.get("file")
            if file and file.text().strip():
                model, images, issues = author.inspect_import(
                    Path(file.text().strip()).resolve(), self.fields["source"].text().strip())
                self.materials.load_model(model, images, issues)
                self.tip.setText(self.t("存在缺失或无效贴图，详见槽位状态。", "Missing or invalid textures. See slot status.")
                                 if issues else "")
            elif self.doll:
                self.materials.load_doll(self.doll)
                self.tip.setText("")
            else:
                self.tip.setText(self.t("选择模型后读取纹理槽。", "Select a model to read its texture slots."))
            self.materials.setEnabled(True)
            return True
        except Exception as exc:
            self.materials.setEnabled(False)
            self.tip.setText(str(exc))
            return False

    def color(self):
        field = self.fields["color"]
        result = QColorDialog.getColor(QColor("#"+field.text().lstrip("#")), self,
                                       options=QColorDialog.ColorDialogOption.DontUseNativeDialog)
        if result.isValid():
            field.setText(result.name()[1:])

    def choose(self):
        file,_ = QFileDialog.getOpenFileName(self,"JSON / ZIP",str(self.w.project.root),"Models (*.json *.zip)")
        if not file:
            return
        path = Path(file)
        self.fields["file"].setText(file)
        if path.suffix.lower() == ".json":
            self.fields["source"].setText(path.stem)
            if not self.fields["id"].text():
                self.fields["id"].setText(path.stem)
            self.refresh_materials()
        else:
            self.tip.setText(self.t("填写包内 totem_of_undying/ 后的来源路径（不含 .json），或 classic/路径。",
                                    "Source: path under totem_of_undying/ without .json, or classic/path."))

    def rows(self):
        check(self.refresh_materials(), self.tip.text())
        row = {key: field.text().strip() for key,field in self.fields.items()}
        row.update(new=self.mode!="edit",parent=self.parent_box.currentData(),effect=self.effect.currentData())
        row["slots"] = " ".join(self.materials.selected())
        if self.school_available and not row["parent"]:
            if self.mode != "edit" or self.school.currentData() != self.w.project.schools.get(row["id"], "other"):
                row["school"] = self.school.currentData()
        row.update(transforms=self.transforms,full_names=self.overrides)
        if self.content:
            row["kind"] = "base" if not row["parent"] else "student" if self.own.isChecked() else "variant"
            row["state"] = self.state.currentData()
        if self.mode=="copy":
            row["copy"] = self.doll.id
        return [row]


class Batch(DraftDialog):
    def __init__(self,w):
        super().__init__(w, w.bi("批量维护","Batch editor"))
        self.resize(min(1050,w.width()),620)
        self.keys = ["id",*LANGS,"color","source","file","slots","parent","effect"]
        self.initial = [backend(w).draft(w,d) for d in w.project.ordered()]
        self.grid = QTableWidget(0,len(self.keys))
        self.grid.setHorizontalHeaderLabels(self.keys)
        self.grid.setAlternatingRowColors(True)
        self.grid.setWordWrap(False)
        self.grid.verticalHeader().setDefaultSectionSize(36)
        self.grid.setHorizontalScrollMode(QTableWidget.ScrollPerPixel)
        for row in self.initial:
            self.add(row)
        metrics = self.grid.fontMetrics()
        for i, key in enumerate(self.keys):
            minimum = 90 if key in ("color", "slots") else 124
            width = max((metrics.horizontalAdvance(row.get(key, "")) for row in self.initial), default=0)
            self.grid.setColumnWidth(i, min(260, max(minimum, width + 28)))
        self.grid.itemChanged.connect(self.changed)
        self.col.addWidget(self.grid)
        self.col.addWidget(button(w.bi("追加多个 JSON 模型","Append JSON models"),self.files,kind="outline"))
        self.col.addWidget(label(w.bi("已有款式批量修改名称和颜色。新增款请补齐四语、来源及效果。仅限授权资源。",
                                      "Edit names and colors. Complete new rows before review. Authorized assets only."),12,MUTED))
        self.footer()

    def add(self,row):
        i = self.grid.rowCount()
        self.grid.insertRow(i)
        for col,key in enumerate(self.keys):
            cell = QTableWidgetItem(row.get(key,""))
            if (i<len(self.initial) and key not in (*LANGS,"color")) or key=="file":
                cell.setFlags(cell.flags() & ~Qt.ItemFlag.ItemIsEditable)
                cell.setToolTip(cell.text())
            self.grid.setItem(i,col,cell)

    def files(self):
        files,_ = QFileDialog.getOpenFileNames(self,"JSON",str(self.w.project.root),"Models (*.json)")
        for file in files:
            key = Path(file).stem
            self.add(dict(id=key,source=key,file=file,color="72cdd0",effect=next(iter(self.w.effects))))
        self.grid.scrollToBottom()

    def rows(self):
        changed = []
        for i in range(self.grid.rowCount()):
            row = {k:self.grid.item(i,j).text().strip() for j,k in enumerate(self.keys)}
            if i>=len(self.initial):
                row["new"] = True
            elif all(row[k]==v for k,v in self.initial[i].items() if k in row):
                continue
            changed.append(row)
        return changed


def delete_character(w,key):
    import removal
    try:
        check(w.editable,w.bi("只读项目","Read-only project"))
        if w.is_content():
            return confirm(w, backend(w).remove(w, key))
        plan = removal.prepare(w.project.root,w.baseline,key)
        return confirm(w,plan)
    except Exception as exc:
        QMessageBox.warning(w,w.bi("无法删除角色","Cannot delete character"),f"{key}\n{exc}")
        return False


def character_menu(w,point):
    item = w.list.itemAt(point)
    if not item or not w.editable:
        return
    key = item.data(Qt.ItemDataRole.UserRole)
    w.list.setCurrentItem(item)
    menu = QMenu(w)
    edit = menu.addAction(w.bi("编辑角色","Edit character"))
    duplicate = menu.addAction(w.bi("复制为新款","Duplicate character"))
    menu.addSeparator()
    remove = menu.addAction(w.bi("删除角色…","Delete character…"))
    chosen = menu.exec(w.list.viewport().mapToGlobal(point))
    if chosen == remove:
        delete_character(w,key)
    elif chosen in (edit,duplicate):
        Editor(w,"edit" if chosen==edit else "copy").exec()
    menu.deleteLater()


def interrupted(w,root):
    from storage import safe
    from PySide6.QtCore import QLockFile
    folder = safe(root,".local/bapp-studio/backups")
    if not folder.is_dir():
        return
    for marker in sorted(folder.glob("*/pending"),reverse=True):
        lock = QLockFile(str(folder/"saving.lock"))
        lock.setStaleLockTime(0)
        if not lock.tryLock(0):
            return
        try:
            plan = restore(root,marker.parent)
        finally:
            lock.unlock()
        if plan:
            if not confirm(w,plan):
                raise ValueError(w.bi("存在中断的保存，重启后可恢复","Incomplete save. Restart to recover."))
        marker.unlink(missing_ok=True)
