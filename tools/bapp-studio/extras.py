"""Workbench actions are restricted to the installation's own development tree."""
from pathlib import Path
import os
import re
import shutil
import subprocess
from PySide6.QtCore import QProcess, QProcessEnvironment
from PySide6.QtWidgets import QMenu, QDialog, QPlainTextEdit, QVBoxLayout, QMessageBox
import editor
from history_ui import History
from widgets import STYLE, open_menu
from project import branch
from storage import check, safe


def theme(w, toggle=False):
    if toggle:
        w.dark = not w.dark
        if w.preferences is not None:
            w.preferences.setValue("theme","dark" if w.dark else "light")
    w.setStyleSheet(STYLE + ("""
        QWidget {color:#dce9f2;}
        QLabel[tone="#627589"] {color:#b1c3d5;}
        QLabel[tone="#007f7a"] {color:#76e3d6;}
        QLabel[tone="#bc5a30"],QLabel[tone="#c45a33"] {color:#ffb78f;}
        QMainWindow,QDialog,QFrame#bar,QScrollArea,QScrollArea > QWidget > QWidget,QListWidget,
        QMenu,QTableWidget,QHeaderView::section,QSpinBox {background:#192738; color:#e2ebf5;alternate-background-color:#21334a;border-color:#394c64;}
        QHeaderView,QHeaderView::section,QTableCornerButton::section,QSplitter::handle {background:#273b50;}
        QTableWidget {gridline-color:#394c64;selection-background-color:#225059;selection-color:#cefff9;}
        QTableWidget QLineEdit {background:#101e30;color:#e2ebf5;border-color:#76e3d6;}
        QTableWidget::item:focus {border-color:#76e3d6;}
        QComboBox::drop-down,QSpinBox::up-button,QSpinBox::down-button {background:#a6cbce;}
        QTableWidget::item:selected,QTableWidget::item:selected:!active {background:#225059;color:#cefff9;}
        QFrame#preview,QFrame#tile,QFrame#tabs,QLineEdit,QComboBox,QPlainTextEdit,
        QComboBox QAbstractItemView {background:#101e30;color:#e2ebf5;border-color:#394c64;}
        QPushButton,QPushButton#outline,QPushButton#seg,QPushButton#link {color:#e0edf5;border-color:#435470;}
        QPushButton#outline {background:#24384c;}
        QPushButton#outline:hover,QPushButton#link:hover,QPushButton#seg:hover {background:#30475c;}
        QComboBox QAbstractItemView {selection-background-color:#225059;selection-color:#cefff9;}
        QMenu::separator {background:#394c64;}
        QPushButton#seg:checked,QPushButton#link,QPushButton:hover,QMenu::item:selected,
        QListWidget::item:selected,QListWidget::item:selected:!active,QListWidget::item:hover {background:#225059;color:#cefff9;}
        QPushButton#primary {background:#007c76;color:white;}
        QDialogButtonBox QPushButton,QMessageBox QPushButton,QToolButton {background:#24384c;color:#e0edf5;border-color:#435470;}
        QDialogButtonBox QPushButton:hover,QMessageBox QPushButton:hover,QToolButton:hover {background:#225059;}
        QDialogButtonBox QPushButton:default,QMessageBox QPushButton:default {background:#007c76;color:white;}
        QCheckBox::indicator:unchecked,QRadioButton::indicator:unchecked {background:#192738;border-color:#637a90;}
        QCheckBox:focus,QRadioButton:focus {color:#76e3d6;}
        QScrollBar::handle:horizontal,QScrollBar::handle:vertical {background:#486078;}
    """ if w.dark else "") + """
        QPushButton:disabled,QMenu::item:disabled {color:#93a0a9;}
    """ + ("""
        QPushButton#outline:disabled {color:#64778b;}
        QPushButton#primary:disabled {background:#24384c;color:#64778b;}
    """ if w.dark else """
        QPushButton#outline:disabled {color:#a9b4bd;}
        QPushButton#primary:disabled {background:#dfe6eb;color:#8d9aa5;}
    """))
    w.setProperty("night",w.dark)
    if hasattr(w, "health") and w.project and "F5" not in w.health.text() and not w.health_state.source.startswith("读取"):
        w.set_health()


def actions(w):
    t = w.bi
    menu = QMenu(w)
    available = w.baseline is not None

    def add(title, fn, enabled=True):
        action = menu.addAction(title)
        action.setEnabled(enabled)
        def run():
            try:
                fn()
            except Exception as exc:
                w.message(t("操作未完成","Operation failed"),str(exc))
        action.triggered.connect(run)

    def voice():
        from audio_tools import Voice
        Voice(w).exec()

    if w.is_content():
        import content_ui
        if w.editable:
            from build_center import Center
            add(t("构建中心与联合验证…", "Build center and checks…"), lambda: Center(w).exec())
            add(t("角色依赖分析…", "Design dependencies…"), lambda: Center(w, True).exec(), bool(w.current))
            menu.addSeparator()
            add(t("复制为新款","Duplicate character"),lambda:editor.Editor(w,"copy").exec(),bool(w.current))
            add(t("批量维护","Batch editor"),lambda:editor.Batch(w).exec())
            import content_forms as forms
            add(t("学生档案…","Student file…"),lambda:forms.ProfileForm(w,w.current.id).exec(),bool(w.current))
            add(t("获取方式与材料…","Unlock and materials…"),lambda:forms.AcquireForm(w,w.current.id).exec(),bool(w.current))
            add(t("默认缝纫材料…","Default sewing materials…"),lambda:forms.DefaultCostForm(w).exec())
            import content_voice_ui
            content_voice_ui.add_actions(w, add)
            import content_motion_ui
            content_motion_ui.add_actions(w, add)
            add(t("移除或封存角色…","Remove or archive character…"),lambda:editor.delete_character(w,w.current.id),bool(w.current))
            menu.addSeparator()
        content_ui.add_actions(w, add)
        menu.addSeparator()
        add(t("浅色主题","Light theme") if w.dark else t("深色主题","Dark theme"),lambda:theme(w,True))
        open_menu(menu, w.more)
        return

    if not available and w.project.read_only_reason is None:
        import access
        add(t('授权本次隔离编辑…', 'Authorize isolated editing…'), lambda: access.authorize(w))

    add(t("复制为新款","Duplicate character"),lambda:editor.Editor(w,"copy").exec(),available and bool(w.current))
    add(t("批量维护","Batch editor"),lambda:editor.Batch(w).exec(),available)
    add(t("删除角色…","Delete character…"),lambda:editor.delete_character(w,w.current.id),available and bool(w.current))
    add(t("历史记录与恢复","History and restore"),lambda:History(w).exec(),available)
    menu.addSeparator()
    add(t("语音工作室 · 本地","Voice studio · local"),voice,available and bool(w.current) and w.project.schema is None)
    add(t("缝纫配方","Sewing recipes"),lambda:recipes(w),available)
    menu.addSeparator()
    add(t("Git 状态","Git status"),lambda:git_status(w),available)
    add(t("构建 Mod","Build Mod"),lambda:build(w,False),available)
    add(t("构建并运行 GameTest","Build and run GameTest"),lambda:build(w,True),available)
    menu.addSeparator()
    add(t("浅色主题","Light theme") if w.dark else t("深色主题","Dark theme"),lambda:theme(w,True))
    open_menu(menu, w.more)


def recipes(w):
    if w.project.schema == 1:
        import json
        w.message(w.bi('缝纫配方 · 只读', 'Sewing recipes · Read only'),
                  json.dumps(w.project.sewing, ensure_ascii=False, indent=2))
        return
    file = safe(w.project.root,"neoforge/src/main/java/dev/bapp/SewingRecipes.java")
    text = file.read_text("utf8")
    rows = re.findall(r'(SEW|UPGRADE|CHARGE)\("\w+",(\d+),(\d+)\)',text)
    check(len(rows)==3 and "ItemTags.WOOL" in text, "Unknown recipe format")
    items = {"SEW":"#minecraft:wool"}
    items.update({kind:"minecraft:"+item.lower() for kind,item in
                  re.findall(r"case (UPGRADE|CHARGE) -> Items\.(\w+);",text)})
    lines = [f"{kind}    ·    minecraft:string × {n}    +    {items[kind]} × {m}" for kind,n,m in rows]
    w.message(w.bi("缝纫配方 · 只读","Sewing recipes · Read only"),"\n\n".join(lines)+"\n\n"+
              w.bi("所有款式共用 Java 配方。普通款需图纸，变体由基础款跳舞解锁。独立配方需本体适配。",
                   "Shared Java rules. Base: pattern. Variant: dancing base. Overrides require Mod support."))


def git_status(w):
    from access import git
    w.message('Git',git(w.project.root,'status','-sb'))


def java21():
    """Locate the JDK 21 launcher. Elsewhere than Windows the release file proves the version."""
    if os.name == "nt":
        jdks = list(Path(os.environ["ProgramFiles"],"Java").glob("jdk-21*"))
        java = (jdks[-1] if jdks else Path(os.getenv("JAVA_HOME","")))/"bin/java.exe"
        check(java.is_file(),"JDK 21")
        return java
    homes = [Path(os.environ["JAVA_HOME"])] if os.getenv("JAVA_HOME") else []
    for folder in (Path.home()/"Library/Java/JavaVirtualMachines",Path("/Library/Java/JavaVirtualMachines")):
        homes += sorted(folder.glob("*/Contents/Home"),reverse=True)
    for home in homes:
        release, java = home/"release", home/"bin/java"
        if java.is_file() and release.is_file() and re.search(r'^JAVA_VERSION="21[."]',release.read_text("utf8"),re.M):
            return java
    raise ValueError("JDK 21")


def build(w, tests):
    root = w.project.root
    import access
    access.require(root)
    t = w.bi
    if QMessageBox.question(w,"Gradle",t("运行本项目的 Gradle 构建脚本？","Run this project's Gradle build scripts?")+
                            "\n"+str(root),defaultButton=QMessageBox.StandardButton.No)!=QMessageBox.StandardButton.Yes:
        return
    env = QProcessEnvironment.systemEnvironment()
    for key,part in (("GRADLE_USER_HOME","gradle"),("TEMP","temp"),("TMP","temp"),("TMPDIR","temp")):
        path = safe(root,".dev-cache/"+part)
        path.mkdir(parents=True,exist_ok=True)
        env.insert(key,str(path))
    java = java21()
    dialog = QDialog(w)
    dialog.setWindowTitle("Gradle")
    dialog.resize(840,560)
    log = QPlainTextEdit()
    log.setReadOnly(True)
    log.setMaximumBlockCount(6000)
    QVBoxLayout(dialog).addWidget(log)
    proc = QProcess(dialog)
    proc.setProcessChannelMode(QProcess.ProcessChannelMode.MergedChannels)
    proc.setWorkingDirectory(str(root))
    env.insert("JAVA_TOOL_OPTIONS","-Duser.language=en -Dfile.encoding=UTF-8")
    proc.setProcessEnvironment(env)
    proc.readyReadStandardOutput.connect(lambda:log.appendPlainText(bytes(proc.readAllStandardOutput()).decode("utf8","replace")))
    proc.finished.connect(lambda code:log.appendPlainText(f"\nExit: {code}"))
    proc.errorOccurred.connect(lambda:log.appendPlainText(proc.errorString()))
    proc.start(str(java),["-Djava.io.tmpdir="+env.value("TEMP"),"-classpath","gradle/wrapper/gradle-wrapper.jar",
                          "org.gradle.wrapper.GradleWrapperMain","--no-daemon","build"]+
               (["runGameTestServer"] if tests else []))
    dialog.exec()
    if proc.state()!=QProcess.ProcessState.NotRunning:
        proc.kill()
        proc.waitForFinished(2000)
