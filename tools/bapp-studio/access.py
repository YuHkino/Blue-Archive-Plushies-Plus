"""Session-scoped write grants. Selected projects never supply executable code."""
from dataclasses import dataclass
import os
from pathlib import Path
import subprocess

WINDOWS = os.name == 'nt'
_grants = {}


def git(root, *args):
    env = {k: v for k, v in os.environ.items() if not k.upper().startswith('GIT_')}
    env.update(GIT_NO_LAZY_FETCH='1',GIT_TERMINAL_PROMPT='0')
    result = subprocess.run(['git', '--no-optional-locks', '-c',
                             'safe.directory='+root.as_posix(), '-c', 'core.fsmonitor=false',
                             '-C', str(root), *args], env=env, capture_output=True,
                            timeout=10, creationflags=getattr(subprocess, 'CREATE_NO_WINDOW', 0))
    if result.returncode:
        raise ValueError(result.stderr.decode('utf8', 'replace'))
    return result.stdout.decode('utf8', 'replace').strip()


def identity(root):
    root = Path(root).resolve()
    lines = git(root, 'rev-parse', '--path-format=absolute', '--show-toplevel',
                '--git-common-dir', 'HEAD', '--symbolic-full-name', 'HEAD').splitlines()
    if len(lines) != 4 or Path(lines[0]).resolve() != root or not lines[3].startswith('refs/heads/'):
        raise ValueError('请选择 Git 根目录 / Select the Git root')
    branch = lines[3].removeprefix('refs/heads/')
    if branch in ('main', 'master', 'develop'):
        raise ValueError('受保护分支 / Protected branch')
    return branch, lines[2], str(Path(lines[1]).resolve())


def eligible(root, home):
    from storage import require_legacy
    root, home = Path(root).resolve(), Path(home).resolve()
    require_legacy(root)
    value = identity(root)
    if root != home:
        # The drive rule only has meaning on Windows. Every other check applies everywhere.
        if WINDOWS and root.drive.upper() != 'D:':
            raise ValueError('仅允许 D 盘独立测试克隆 / A standalone test clone on D is required')
        if not (root/'.git').is_dir():
            raise ValueError('仅允许独立测试克隆 / A standalone test clone is required')
        if (home/'.git').exists() and value[2] == identity(home)[2]:
            raise ValueError('请选择隔离克隆 / Select an isolated clone')
    return value


def revoke(root):
    _grants.pop(Path(root).resolve(), None)


@dataclass
class Grant:
    root: Path
    home: Path
    who: tuple
    baseline: dict
    recovery: bool = False

    def check(self):
        from storage import snapshot
        if eligible(self.root, self.home) != self.who or snapshot(self.root) != self.baseline:
            revoke(self.root)
            raise ValueError('授权失效，请重载并重新授权 / Grant expired. Reload and authorize again')


def grant(root, home, baseline, recovery=False):
    from storage import validate, snapshot
    root, home = Path(root).resolve(), Path(home).resolve()
    who = eligible(root, home)
    if not recovery:
        validate(root)
    if snapshot(root) != baseline:
        raise ValueError('资源已变化 / Resources changed')
    value = Grant(root, home, who, baseline, recovery)
    _grants[root] = value
    return value


def require(root, plan=None):
    root = Path(root).resolve()
    value = _grants.get(root)
    if value is None:
        raise ValueError('只读，请先授权 / Read only. Authorize this session first')
    value.check()
    if plan is not None:
        pending = list((root/'.local/bapp-studio/backups').glob('*/pending'))
        if (value.recovery or pending) and (len(pending) != 1 or plan.source != pending[0].parent.name):
            raise ValueError('请先恢复中断事务 / Recover the interrupted save first')
    return value


def advance(root, expected):
    from storage import snapshot
    value = _grants.get(Path(root).resolve())
    if value:
        if eligible(value.root,value.home) != value.who or snapshot(value.root) != expected:
            revoke(root)
            raise ValueError('保存时发生外部变化 / External changes during save')
        value.baseline = expected


def authorize(w):
    """Explicit opt-in, valid only for the identity and resource snapshot shown."""
    from PySide6.QtWidgets import QDialog, QVBoxLayout, QPlainTextEdit, QLineEdit, QCheckBox
    from widgets import button
    from storage import snapshot
    root = w.project.root
    who = eligible(root, w.home_root)
    baseline = snapshot(root)
    dialog = QDialog(w)
    dialog.setWindowTitle(w.bi('授权本次隔离编辑', 'Authorize isolated editing'))
    dialog.resize(730, 480)
    layout = QVBoxLayout(dialog)
    details = QPlainTextEdit()
    details.setReadOnly(True)
    details.setPlainText('\n'.join([str(root), *who[:2], str(w.project.version),
        f'resource schema {w.project.schema}', str(root/'.local/bapp-studio/backups'),
        git(root, 'status', '--short'),
        w.bi('只授权当前会话资源写入，不授权执行项目脚本。输入目录名并勾选。',
             'Resource writes for this session only. Project scripts remain untrusted. Type the folder name and check the box.')]))
    layout.addWidget(details)
    typed = QLineEdit()
    typed.setPlaceholderText(root.name)
    layout.addWidget(typed)
    consent = QCheckBox(w.bi('允许本次写入此隔离副本', 'Allow this session to write to this isolated clone'))
    layout.addWidget(consent)
    save = button(w.bi('授权', 'Authorize'), dialog.accept, kind='primary')
    save.setEnabled(False)
    update = lambda: save.setEnabled(typed.text() == root.name and consent.isChecked())
    typed.textChanged.connect(update)
    consent.toggled.connect(update)
    layout.addWidget(save)
    layout.addWidget(button(w.bi('取消', 'Cancel'), dialog.reject))
    if dialog.exec() and typed.text() == root.name and consent.isChecked():
        if eligible(root,w.home_root) != who:
            raise ValueError('确认期间 Git 身份已变化 / Git identity changed during confirmation')
        pending = any((root/'.local/bapp-studio/backups').glob('*/pending'))
        grant(root, w.home_root, baseline, recovery=pending)
        try:
            import editor
            editor.interrupted(w, root)
            grant(root, w.home_root, __import__('storage').snapshot(root))
            w.refresh()
        except Exception:
            revoke(root)
            raise
