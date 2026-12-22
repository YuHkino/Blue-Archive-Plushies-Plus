"""Local backup browser. Merely opening it never writes or cleans a backup."""
from PySide6.QtCore import Qt, QUrl
from PySide6.QtGui import QDesktopServices
from PySide6.QtWidgets import (
    QDialog, QVBoxLayout, QHBoxLayout, QTableWidget, QTableWidgetItem, QHeaderView,
    QAbstractItemView, QPlainTextEdit, QMessageBox, QSpinBox, QInputDialog, QSplitter,
)
import editor
import journal
import storage
from widgets import button, label, MUTED


def size_text(n):
    if n < 1024:
        return f"{n} B"
    if n < 1024**2:
        return f"{n/1024:.1f} KiB"
    return f"{n/1024**2:.1f} MiB"


class History(QDialog):
    def __init__(self,w):
        super().__init__(w)
        self.w, self.root, self.t = w, w.project.root, w.bi
        t = self.t
        title = t("历史记录与恢复","History and restore")
        self.setWindowTitle(title)
        self.resize(min(1040,w.width()),min(730,w.height()))
        col = QVBoxLayout(self)
        col.setContentsMargins(20,16,20,16)
        col.setSpacing(10)
        top = QHBoxLayout()
        col.addLayout(top)
        top.addWidget(label(title,20,weight=650))
        self.stats = label("",13,MUTED)
        top.addWidget(self.stats)
        top.addStretch()
        top.addWidget(label(t("建议保留最近","Keep newest"),12,MUTED))
        self.keep = QSpinBox()
        self.keep.setRange(1,10000)
        self.keep.setValue(w.preferences.value("keep",100,type=int) if w.preferences is not None else 100)
        if w.preferences is not None:
            self.keep.valueChanged.connect(lambda n:w.preferences.setValue("keep",n))
        top.addWidget(self.keep)
        self.action(top,t("选中更早记录","Select older"),self.older)
        split = QSplitter(Qt.Orientation.Vertical)
        split.setHandleWidth(2)
        col.addWidget(split,1)
        self.table = table = QTableWidget(0,6)
        table.setHorizontalHeaderLabels([t("时间","Time"),t("操作","Action"),t("角色 / ID","Character / ID"),
                                         t("文件","Files"),t("占用","Size"),t("状态","Status")])
        table.setSelectionBehavior(QAbstractItemView.SelectionBehavior.SelectRows)
        table.setSelectionMode(QAbstractItemView.SelectionMode.ExtendedSelection)
        table.setEditTriggers(QAbstractItemView.EditTrigger.NoEditTriggers)
        table.setShowGrid(False)
        table.verticalHeader().hide()
        table.verticalHeader().setDefaultSectionSize(36)
        header = table.horizontalHeader()
        header.setSectionResizeMode(QHeaderView.ResizeMode.ResizeToContents)
        header.setSectionResizeMode(2,QHeaderView.ResizeMode.Stretch)
        split.addWidget(table)
        self.preview = QPlainTextEdit()
        self.preview.setReadOnly(True)
        self.preview.setLineWrapMode(QPlainTextEdit.LineWrapMode.NoWrap)
        split.addWidget(self.preview)
        split.setSizes([300,245])
        self.notice = label("",12,MUTED)
        self.notice.setWordWrap(True)
        col.addWidget(self.notice)
        bottom = QHBoxLayout()
        col.addLayout(bottom)
        self.folder = self.action(bottom,t("打开目录","Open folder"),self.open_folder)
        self.lock = self.action(bottom,t("锁定","Lock"),self.toggle_lock)
        self.clean = self.action(bottom,t("清理所选","Clean selected"),self.clean_selected)
        bottom.addStretch()
        self.fields = self.action(bottom,t("恢复名称和颜色…","Restore names and colors…"),self.restore_fields)
        self.undo = self.action(bottom,t("恢复此操作…","Restore operation…"),self.restore_one,"primary")
        table.itemSelectionChanged.connect(self.selection)
        self.reload()

    def action(self,row,text,fn,kind="outline"):
        def run():
            try:
                fn()
            except Exception as exc:
                QMessageBox.warning(self,self.t("操作未完成","Operation failed"),str(exc))
                self.reload()
        btn = button(text,run,kind=kind)
        btn.setAutoDefault(False)
        row.addWidget(btn)
        return btn

    def reload(self,focus=None):
        t = self.t
        kinds = dict(add=t("新增","Add"),delete=t("删除","Delete"),edit=t("编辑","Edit"),
                     batch=t("批量","Batch"),color=t("主题色","Color"),restore=t("恢复","Restore"),
                     legacy=t("旧版备份","Legacy"))
        states = {"locked":t("已锁定","Locked"),"pending":t("待恢复","Pending"),
                  "rolled-back":t("已回滚","Rolled back"),"invalid":t("异常","Invalid"),
                  "ready":t("普通","Normal")}
        self.items = list(journal.records(self.root))
        total = sum(r.size for r in self.items)
        self.stats.setText("  "+str(len(self.items))+t(" 条记录"," records")+f"   ·   {size_text(total)}"+
                           (t("  超过 1 GiB","  Over 1 GiB") if total>=1024**3 else ""))
        self.table.blockSignals(True)
        self.table.clearSelection()
        self.table.setRowCount(len(self.items))
        chosen = 0
        for i,rec in enumerate(self.items):
            s = rec.path.name
            time = f"{s[:4]}-{s[4:6]}-{s[6:8]}  {s[9:11]}:{s[11:13]}:{s[13:15]}"
            info = rec.meta
            names = info.get("names",{}).get(self.w.locale_id,[])
            roles = ", ".join(f"{name} ({key})" for name,key in zip(names,info.get("ids",[])))
            if not roles:
                roles = ", ".join(sorted({p.rsplit("/",1)[-1] for p in rec.manifest}))
            values = [time,kinds.get(info.get("kind"),"—"),roles,str(len(rec.manifest)),
                      size_text(rec.size),states[rec.state]]
            for j,value in enumerate(values):
                cell = QTableWidgetItem(value)
                cell.setToolTip(value+"\n"+s)
                self.table.setItem(i,j,cell)
            if rec.path==focus:
                chosen = i
        if self.items:
            self.table.selectRow(chosen)
        self.table.blockSignals(False)
        self.selection()

    def selected(self):
        return [self.items[i.row()] for i in self.table.selectionModel().selectedRows()]

    def selection(self):
        t = self.t
        chosen = self.selected()
        rec = chosen[0] if len(chosen)==1 else None
        usable = bool(rec and rec.state in ("ready","locked"))
        self.lock.setEnabled(usable)
        self.lock.setText(t("解锁","Unlock") if rec and rec.state=="locked" else t("锁定","Lock"))
        self.undo.setEnabled(usable)
        self.clean.setEnabled(bool(chosen) and all(r.state=="ready" for r in chosen))
        self.folder.setEnabled(bool(rec and not rec.error))
        self.fields.setEnabled(bool(usable and rec.meta.get("fields") and journal.CAT not in rec.manifest))
        self.notice.setText(t("恢复前会自动备份。可多选清理；不会自动删除。","Restore creates a new backup. Select multiple rows to clean up. No automatic deletion."))
        if not rec:
            self.preview.setPlainText(t("暂无历史记录","No history yet") if not self.items else
                                      t("已选","Selected")+f": {len(chosen)}  ·  "+size_text(sum(r.size for r in chosen)))
            return
        text = rec.path.name
        if rec.state=="pending":
            self.notice.setText(t("发现未完成的保存。请关闭其他实例并重启以恢复。","Incomplete save. Close other instances and restart to recover."))
        if rec.state=="rolled-back":
            self.notice.setText(t("保存失败，改动已回滚。以下是原计划。","Save failed and was rolled back. The original plan is shown below."))
        if rec.meta.get("source"):
            text += t("\n恢复来源：","\nRestored from: ")+str(rec.meta["source"])
        try:
            if rec.meta.get("kind")=="legacy":
                self.notice.setText(t("旧版仅保存原件与摘要。点击恢复此操作查看反向差异，确认前不写入。",
                                      "Legacy backup: originals and hashes only. Restore operation previews the reverse diff before writing."))
            text += "\n\n"+rec.preview()
        except Exception as exc:
            text += "\n"+str(exc)
        self.preview.setPlainText(text)

    def older(self):
        from PySide6.QtCore import QItemSelectionModel
        self.table.clearSelection()
        selection = self.table.selectionModel()
        flags = QItemSelectionModel.SelectionFlag
        self.table.blockSignals(True)
        for i,rec in enumerate(self.items):
            if i>=self.keep.value() and rec.state=="ready":
                selection.select(self.table.model().index(i,0),flags.Rows|flags.Select)
        self.table.blockSignals(False)
        self.selection()

    def ask(self,text):
        choices = QMessageBox.StandardButton
        return QMessageBox.question(self,self.windowTitle(),text,choices.Yes|choices.No,choices.No)==choices.Yes

    def toggle_lock(self):
        rec, = self.selected()
        if rec.state=="locked" and not self.ask(self.t("解锁后可手动清理该备份，继续？","Unlock and allow manual cleanup?")):
            return
        journal.change_lock(self.root,rec)
        self.reload(rec.path)

    def open_folder(self):
        rec, = self.selected()
        path = storage.safe(self.root,rec.path.relative_to(self.root))
        QDesktopServices.openUrl(QUrl.fromLocalFile(str(path)))

    def clean_selected(self):
        records = self.selected()
        summary = f"{len(records)}  ·  {size_text(sum(r.size for r in records))}"
        if self.ask(self.t("永久删除选中的备份？无法撤销，不会改动项目资源。","Permanently delete selected backups? This cannot be undone. Project files will not change.")+"\n"+summary):
            journal.cleanup(self.root,records)
            self.reload()

    def restore_fields(self):
        rec, = self.selected()
        key,ok = QInputDialog.getItem(self,self.t("只恢复名称和颜色","Names and colors only"),
                                      "ID",sorted(rec.meta["fields"]),0,False)
        if ok and editor.confirm(self.w,journal.partial(self.root,rec,key)):
            self.accept()

    def restore_one(self):
        rec, = self.selected()
        storage.check(journal.read(self.root,rec.path)==rec,self.t("记录已变化","Record changed"))
        plan = storage.restore(self.root,rec.path)
        if plan and editor.confirm(self.w,plan):
            self.accept()
