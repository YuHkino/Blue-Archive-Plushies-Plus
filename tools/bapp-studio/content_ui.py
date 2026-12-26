"""Menu actions for content snapshots and workspaces."""
from pathlib import Path

from PySide6.QtWidgets import QFileDialog, QMessageBox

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


def undo_last(w):
    space = w.project.workspace
    record = next(space.records(), None)
    check(record, w.bi("没有保存记录", "No saved changes"))
    plan = space.restore(record)
    if confirm(w, w.bi("撤销最近一次保存", "Undo last save"), record["id"] + "\n\n" + "\n".join(plan.delta)):
        plan.commit()
        w.refresh()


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
        add(w.bi("导出内容快照…", "Export content snapshot…"), lambda: export_snapshot(w),
            w.project.workspace.writable and not w.project.problems)
        add(w.bi("撤销最近一次保存…", "Undo last save…"), lambda: undo_last(w), w.project.workspace.writable)
