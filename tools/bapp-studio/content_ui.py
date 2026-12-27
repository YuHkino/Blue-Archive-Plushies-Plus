"""Menu actions for content snapshots and workspaces."""
from pathlib import Path

from PySide6.QtWidgets import QFileDialog, QMessageBox, QDialog, QVBoxLayout, QHBoxLayout, QListWidget, QPlainTextEdit

from content_store import Workspace, check
from content_view import report


def confirm(w, title, text):
    return QMessageBox.question(w, title, text, defaultButton=QMessageBox.StandardButton.No) == QMessageBox.StandardButton.Yes


def show_report(w):
    w.message(w.bi("内容兼容性", "Content compatibility"), report(w.project, w.bi))


def new_folder(w, title, suggestion):
    """Ask for a folder that does not exist yet. Existing folders are refused later, never merged."""
    path, _ = QFileDialog.getSaveFileName(w, title, str(suggestion), "", "",
                                          QFileDialog.Option.DontConfirmOverwrite)
    return Path(path) if path else None


def create_workspace(w):
    source = w.project.folder
    target = new_folder(w, w.bi("新工作区文件夹", "New workspace folder"), source.parent / (source.name + "-studio"))
    if target:
        w.open_project(Workspace.create(target, source).root)


def export_snapshot(w):
    space = w.project.workspace
    target = new_folder(w, w.bi("导出内容快照", "Export content snapshot"), space.root.parent / (space.root.name + "-export"))
    if target:
        value = space.export(target)
        w.message(w.bi("已导出", "Exported"), f"{target}\n\nSHA-256  {value}")


def backup(w):
    space = w.project.workspace
    target = new_folder(w, w.bi("备份公开内容（不含私有文件和历史）", "Back up content (no private files or history)"),
                        space.root.parent / (space.root.name + "-backup"))
    if target:
        value = space.backup(target)
        w.message(w.bi("已备份，非交付快照", "Backup only, not a delivery"), f"{target}\n\nSHA-256  {value}")


def undo_last(w):
    space = w.project.workspace
    record = next(space.records(), None)
    check(record, w.bi("没有保存记录", "No saved changes"))
    plan = space.restore(record)
    if plan.removed:
        import editor
        return editor.confirm(w, plan)
    if confirm(w, w.bi("撤销最近一次保存", "Undo last save"), record["id"] + "\n\n" + "\n".join(plan.delta)):
        plan.commit()
        w.refresh()


def history(w):
    from widgets import button
    import editor
    space, t = w.project.workspace, w.bi
    rows = list(space.records())
    check(rows, t("没有保存记录", "No saved changes"))
    dialog = QDialog(w)
    dialog.setWindowTitle(t("内容历史 · 恢复前自动备份", "Content history · automatic backup before restore"))
    dialog.resize(850, 580)
    layout = QVBoxLayout(dialog)
    listing, files = QListWidget(), QPlainTextEdit()
    files.setReadOnly(True)
    layout.addWidget(listing, 2)
    layout.addWidget(files, 3)
    bar = QHBoxLayout()
    layout.addLayout(bar)

    def locked(row):
        return (space.state / "history" / (row["id"] + ".locked")).exists()

    def show(index):
        if index < 0:
            return
        row = rows[index]
        files.setPlainText("\n".join(row["files"]))
        lock.setText(t("解锁", "Unlock") if locked(row) else t("锁定", "Lock"))
        archive.setEnabled(not locked(row))

    def perform(action):
        row = rows[listing.currentRow()]
        if action == "restore":
            plan = space.restore(row)
            check(not plan.errors, "\n".join(map(str, plan.errors)))
            if editor.confirm(w, plan):
                dialog.accept()
            return
        if action == "toggle":
            action = "unlock" if locked(row) else "lock"
        if action == "lock" or confirm(dialog, t("确认操作", "Confirm action"),
                row["id"] + "\n" + (t("从列表移至 .studio/archived，不删除文件？", "Move to .studio/archived without deleting files?")
                                    if action == "archive" else t("解除记录保护？", "Unlock this record?"))):
            space.manage_record(row, action)
            dialog.accept()

    def run(action):
        try:
            perform(action)
        except Exception as exc:
            files.setPlainText(str(exc))

    lock = button("", lambda: run("toggle"), kind="outline")
    archive = button(t("归档记录", "Archive record"), lambda: run("archive"), kind="outline")
    bar.addWidget(lock)
    bar.addWidget(archive)
    bar.addStretch()
    bar.addWidget(button(t("预览恢复差异", "Review restore diff"), lambda: run("restore"), kind="primary"))
    for row in rows:
        listing.addItem(("🔒 " if locked(row) else "") + row["id"] + "  ·  " + row["kind"] + "  ·  " + row.get("source", ""))
    listing.currentRowChanged.connect(show)
    listing.setCurrentRow(0)
    dialog.exec()


def recover(w, root):
    """Offer to roll an interrupted save back. Returns True once the workspace is consistent."""
    space = Workspace(root)
    if not space.interrupted:
        return True
    if not confirm(w, w.bi("需要恢复", "Recovery required"),
                   w.bi("上次保存没有完成。是否回退到保存前的内容？外部修改过的文件不会被覆盖。",
                        "The last save did not finish. Roll back to the previous content? Externally changed files are kept.")):
        return False
    space.recover()
    return True


def add_actions(w, add):
    add(w.bi("内容兼容性…", "Content compatibility…"), lambda: show_report(w))
    if w.project.workspace is None:
        add(w.bi("创建可编辑工作区…", "Create editable workspace…"), lambda: create_workspace(w))
    else:
        add(w.bi("内容历史与恢复…", "Content history and restore…"), lambda: history(w), w.project.workspace.writable)
        add(w.bi("备份内容（保留未知文件）…", "Back up content (keep unknown files)…"), lambda: backup(w))
        add(w.bi("导出内容快照…", "Export content snapshot…"), lambda: export_snapshot(w),
            w.project.workspace.writable and not w.project.problems)
        add(w.bi("撤销最近一次保存…", "Undo last save…"), lambda: undo_last(w), w.project.workspace.writable)
