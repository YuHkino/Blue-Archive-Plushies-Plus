"""Non-blocking core checks and local builds for saved Content workspaces."""
from datetime import datetime
import json
import os
from pathlib import Path
import shutil
import sys

from PySide6.QtCore import QThread, Signal, QUrl
from PySide6.QtGui import QDesktopServices
from PySide6.QtWidgets import (QComboBox, QDialog, QFileDialog, QFormLayout, QHBoxLayout,
                               QLineEdit, QMessageBox, QPlainTextEdit, QVBoxLayout)

from studio_build import run, REV
from widgets import button, label, MUTED


def defaults():
    """Suggest local paths, never run anything during discovery."""
    from extras import java21
    try:
        java = str(java21().parent.parent)
    except (ValueError, OSError, KeyError):
        java = os.getenv("JAVA_HOME", "")
    python = (shutil.which("python.exe") or "") if getattr(sys, "frozen", False) else sys.executable
    for folder in Path(sys.executable if getattr(sys, "frozen", False) else __file__).resolve().parents:
        if (folder / "tools/bapp-studio/AGENTS.md").is_file() and (folder / ".git").exists():
            cache = folder / ".dev-cache/gradle"
            venv = folder / ".venv/Scripts/python.exe"
            if getattr(sys, "frozen", False) and venv.is_file() and sys.platform == "win32":
                python = str(venv)
            return str(folder), python, java, str(cache) if cache.is_dir() else ""
    return "", python, java, ""


def describe(doc, t):
    fields = [
        ("id", "款式", "Design"), ("state", "状态", "State"), ("revision", "修订", "Revision"),
        ("locked", "历史锁", "Locked"), ("deleteBlockers", "删除阻止项", "Deletion blockers"),
        ("transitions", "允许操作", "Transitions"), ("parent", "所属学生", "Student"),
        ("children", "关联变体", "Variants"), ("activeDependents", "依赖本体解锁", "Needs parent"),
        ("speaker", "说话人", "Speaker"), ("speakerUsers", "复用语音", "Speaker users"),
        ("motions", "绑定动作", "Motions"), ("wildcardMotions", "通用动作", "Global motions"),
        ("unlock", "解锁覆盖", "Unlock override"), ("sewing", "材料覆盖", "Cost override")]
    lines = [t("仅分析公开资源，不读取私有音频。", "Public resources only. Private audio not inspected.")]
    for key, zh, en in fields:
        value = doc[key]
        if value is not None and value != []:
            lines.append(t(zh, en) + "  ·  " + json.dumps(value, ensure_ascii=False))
    for key, title in (("textures", t("共享贴图", "Shared textures")), ("profileKeys", t("共享档案词条", "Shared profile keys"))):
        lines.append("\n" + title)
        lines.extend(path + " → " + ", ".join(users) for path, users in doc[key].items() if users)
    return "\n".join(lines)


class Task(QThread):
    line = Signal(str)

    def __init__(self, args):
        super().__init__()
        self.args = args
        self.error = self.result = None

    def run(self):
        try:
            self.result = run(**self.args, log=self.line.emit)
        except Exception as exc:
            self.error = str(exc) or type(exc).__name__


class Center(QDialog):
    def __init__(self, w, dependencies=False):
        super().__init__(w)
        self.w, self.t, self.task = w, w.bi, None
        t = self.t
        self.key = w.current.id if w.current else None
        self.space = w.project.workspace
        self.setWindowTitle(t("构建中心", "Build center"))
        self.resize(830, 660)
        col = QVBoxLayout(self)
        col.setContentsMargins(24, 18, 24, 18)
        col.setSpacing(10)
        col.addWidget(label(t("本地构建与验证", "Local builds and checks"), 20, weight=650))
        col.addWidget(label("NeoForge 1.21.1   /   Beta.5   ·   " + REV[:7] + "   ·   " +
                            t("仅本地，不发布", "Local only, no publishing"), 13, MUTED))
        form = QFormLayout()
        col.addLayout(form)
        self.paths = {}
        self.controls = []
        self.prefs = w.preferences
        repo, python, java, cache = defaults()
        for name, title, default in [
            ("repo", t("可信 Git 仓库", "Trusted Git checkout"), repo),
            ("python", "Python 3.13", python),
            ("java", "JDK 21", java),
            ("output", t("本地输出", "Local output"), str(self.space.root.parent / "BAPP-Builds")),
            ("cache", t("Gradle 缓存", "Gradle cache"), cache)]:
            row = QHBoxLayout()
            field = self.paths[name] = QLineEdit(self.prefs.value("build/" + name, default) if self.prefs else default)
            pick = button(t("选择…", "Browse…"), lambda _, n=name: self.pick(n), kind="outline")
            row.addWidget(field)
            row.addWidget(pick)
            form.addRow(title, row)
            self.controls.extend([field, pick])
        self.paths["cache"].setPlaceholderText(t("默认：输出目录下的 gradle-cache", "Default: gradle-cache under output"))
        self.paths["java"].setPlaceholderText(t("留空使用系统 Java", "Leave blank for system Java"))
        self.mode, self.edition = QComboBox(), QLineEdit(datetime.now().strftime("test_%Y%m%d_%H%M%S"))
        for key, zh, en in [("check", "联合验证 · 公开资源", "Validate public content"),
                            ("check_voice", "联合验证 · 含私有语音", "Validate with private voices"),
                            ("plain", "普通 JAR", "Plain JAR"), ("pack", "独立语音 ZIP", "Voice ZIP only"),
                            ("voices", "本地语音三件套", "Plain JAR + voiced JAR + ZIP")]:
            self.mode.addItem(t(zh, en), key)
        if self.key:
            self.mode.addItem(t("角色依赖分析", "Design dependencies") + " · " + self.key, "dependencies")
        self.mode.setCurrentIndex(self.mode.findData("dependencies") if dependencies else 0)
        form.addRow(t("任务", "Task"), self.mode)
        form.addRow(t("版本目录", "Edition"), self.edition)
        self.controls.extend([self.mode, self.edition])
        self.log = QPlainTextEdit()
        self.log.setReadOnly(True)
        self.log.setMaximumBlockCount(3000)
        self.log.setPlainText(t("核对仓库、Python 和缓存路径，仅使用可信工具。验证无需 Java。构建需预热的离线缓存。\n只读取上次保存的内容。输出目录请放在工作区和仓库之外。",
                                "Verify paths and use only trusted tools. Checks need no Java. Builds need a warm offline cache.\nOnly saved content is read. Choose an output outside workspaces and repositories."))
        col.addWidget(self.log, 1)
        row = QHBoxLayout()
        col.addLayout(row)
        self.status = label(t("就绪", "Ready"), 13, weight=600)
        row.addWidget(self.status)
        row.addStretch()
        history = button(t("历史构建", "Past builds"), self.history, kind="outline")
        row.addWidget(history)
        self.controls.append(history)
        self.open = button(t("打开产物", "Open artifacts"), self.browse, kind="outline")
        self.open.setEnabled(False)
        row.addWidget(self.open)
        self.start = button(t("执行任务", "Run task"), self.launch, kind="primary")
        row.addWidget(self.start)
        self.controls.append(self.start)

    def browse(self):
        QDesktopServices.openUrl(QUrl.fromLocalFile(str(self.result)))

    def history(self):
        t = self.t
        root = Path(self.paths["output"].text())
        self.open.setEnabled(False)
        self.log.clear()
        self.status.setText(t("本地目录", "Local folders"))
        try:
            if not root.is_absolute() or not root.is_dir():
                raise ValueError(t("请选择已有输出目录。", "Select an existing output directory."))
            for folder in sorted(root.iterdir(), key=lambda p: p.name):
                if folder.name.startswith(".") or not folder.is_dir() or folder.resolve().parent != root.resolve():
                    continue
                manifest = folder / "manifest.json"
                if manifest.is_file() and not manifest.is_symlink() and manifest.stat().st_size < 65536:
                    try:
                        doc = json.loads(manifest.read_bytes())
                        if doc["localOnly"] is True:
                            self.log.appendPlainText(f"{folder.name}  ·  {doc['modVersion']}  ·  {doc['target']}  ·  "
                                                     + ("+ voices" if doc["voices"] else "JAR")
                                                     + "\n" + doc["contentSha256"])
                    except (KeyError, TypeError, ValueError):
                        self.log.appendPlainText(folder.name + t(" · 清单异常", " · Invalid manifest"))
                elif any(folder.glob("*-voices-ja.zip")):
                    self.log.appendPlainText(folder.name + "  ·  ZIP")
            self.log.appendPlainText(t("仅列出本地产物，不代表重新验签。", "Local inventory only; checksums not reverified."))
            self.result = root
            self.open.setEnabled(True)
        except (ValueError, OSError) as exc:
            self.log.appendPlainText(str(exc))

    def pick(self, name):
        field = self.paths[name]
        title = self.t("选择路径", "Choose path")
        selected = (QFileDialog.getOpenFileName(self, title, field.text(), "Python (python.exe python3*)")[0]
                    if name == "python" else QFileDialog.getExistingDirectory(self, title, field.text()))
        if selected:
            field.setText(selected)

    def launch(self):
        t = self.t
        paths = {k: field.text().strip() for k, field in self.paths.items()}
        if any(not Path(paths[k]).is_absolute() for k in ("output", "python", "repo")) or any(
                paths[k] and not Path(paths[k]).is_absolute() for k in ("cache", "java")):
            self.log.setPlainText(t("请完整填写仓库、Python 与输出目录的绝对路径。", "Provide absolute paths for the repository, Python and output."))
            return
        mode = self.mode.currentData()
        if mode in ("check_voice", "pack", "voices") and QMessageBox.question(
                self, t("仅供本地测试", "Local testing only"),
                t("确认有权使用本地录音？语音产物不可公开分发。", "Authorized to use these recordings locally? Do not publish voice artifacts."),
                defaultButton=QMessageBox.StandardButton.No) != QMessageBox.StandardButton.Yes:
            return
        if self.prefs:
            for k, value in paths.items():
                self.prefs.setValue("build/" + k, value)
        output = Path(paths["output"]).resolve()
        # Preserve the venv launcher rather than resolving through its symlink.
        args = dict(space=self.space, repo=Path(paths["repo"]).resolve(), python=Path(paths["python"]),
                    java=paths["java"], output=output, mode=mode, key=self.key,
                    cache=Path(paths["cache"]).resolve() if paths["cache"] else output / "gradle-cache",
                    label=self.edition.text().strip())
        self.log.clear()
        self.open.setEnabled(False)
        for widget in self.controls:
            widget.setEnabled(False)
        self.status.setText(t("正在执行…", "Working…"))
        self.task = Task(args)
        self.task.line.connect(self.log.appendPlainText)
        self.task.finished.connect(self.complete)
        self.task.start()

    def complete(self):
        task, self.task = self.task, None
        self.result = task.result
        self.status.setText(self.t("未通过", "Failed") if task.error else self.t("已完成", "Complete"))
        if task.error:
            self.log.appendPlainText(task.error)
        elif isinstance(task.result, dict):
            self.log.appendPlainText(describe(task.result, self.t))
            self.log.verticalScrollBar().setValue(0)
        elif task.result:
            self.log.appendPlainText(str(task.result))
            self.open.setEnabled(True)
        for widget in self.controls:
            widget.setEnabled(True)
        task.deleteLater()

    def reject(self):
        if self.task is None:
            super().reject()

    def closeEvent(self, event):
        if self.task is not None:
            event.ignore()
        else:
            super().closeEvent(event)
