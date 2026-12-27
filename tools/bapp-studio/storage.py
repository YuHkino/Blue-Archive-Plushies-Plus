"""Resource snapshots and compare-before-replace transactions."""
import difflib
import gzip
import hashlib
import json
import os
from pathlib import Path
from PySide6.QtCore import QLockFile
import tempfile
import uuid
from datetime import datetime

import project

RESOURCE = Path("src/main/resources")
PREFIX = (RESOURCE.as_posix() + "/", "build.gradle", "gradle.properties")


def check(ok, message):
    if not ok:
        raise ValueError(message)


def safe(root, name):
    path = root / name
    check(path.is_relative_to(root) and ".." not in path.parts and path.resolve() == path
          and ":" not in str(path.relative_to(root)), f"路径不安全 / Unsafe path: {name}")
    return path


def snapshot(root):
    files = {}
    for name in PREFIX[1:]:
        files[name] = safe(root, name).read_bytes()
    for folder, dirs, names in os.walk(safe(root, RESOURCE), onerror=raise_io):
        for name in dirs:
            safe(root, Path(folder).relative_to(root) / name)
        for name in names:
            path = Path(folder) / name
            key = path.relative_to(root).as_posix()
            check(not path.is_symlink(), key)
            files[key] = path.read_bytes()
    sources = safe(root, 'models')
    if sources.is_dir():
        for path in sources.rglob('*'):
            safe(root, path.relative_to(root))
            if path.is_file():
                files[path.relative_to(root).as_posix()] = path.read_bytes()
    return files


def raise_io(exc):
    raise exc


def digest(data):
    return hashlib.sha256(data).hexdigest() if data is not None else None


def atomic(path, old, new):
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = None
    try:
        if new is not None:
            with tempfile.NamedTemporaryFile(dir=path.parent, delete=False) as out:
                tmp = Path(out.name)
                out.write(new)
                out.flush()
                os.fsync(out.fileno())
        check((path.read_bytes() if path.exists() else None) == old,
              f"文件冲突 / File changed: {path}")
        if new is None:
            path.unlink()
        elif old is None:
            if os.name == "nt":
                os.rename(tmp, path)  # Windows refuses to overwrite a concurrent creation.
            else:
                os.link(tmp, path)
        else:
            os.replace(tmp, path)
    finally:
        if tmp is not None:
            tmp.unlink(missing_ok=True)


def require_legacy(root):
    check(project.legacy_layout(root), project.LEGACY_ONLY + " / Read only: open a BAPP Content snapshot.")


def validate(root):
    p = project.load(root)
    errors = list(map(str, p.issues))
    if p.read_only_reason is not None:
        errors.append(str(p.read_only_reason))
    for d in p.dolls.values():
        errors.extend(f"{d.id}: {issue}" for issue in d.issues)
    check(not errors, "\n".join(errors))
    return p


class Plan:
    def __init__(self, root, baseline, after):
        self.root = root
        self.baseline = baseline
        self.delta = {}
        for name in sorted(baseline.keys() | after.keys()):
            old, new = baseline.get(name), after.get(name)
            if old != new:
                check(name.startswith(PREFIX[0]), name)
                safe(root, name)
                self.delta[name] = old, new
        check(self.delta, "没有变化 / No changes")
        self.source = ""
        self.kept = []
        self.roles = []
        self.removed = []
        self.added = []
        catalogue = PREFIX[0]+"bapp/plushies.json"
        if catalogue in self.delta:
            old, new = (json.loads(data.decode("utf-8-sig")) for data in self.delta[catalogue])
            self.removed = sorted(old.keys()-new.keys())
            self.added = sorted(new.keys()-old.keys())
            self.roles = self.removed + self.added

    def verify_removal(self):
        if self.removed:
            from removal import guard
            remaining = self.baseline.copy()
            for name, (_, data) in self.delta.items():
                if data is None:
                    remaining.pop(name)
                else:
                    remaining[name] = data
            guard(self.root,self.removed,remaining,[k for k,v in self.delta.items() if v[1] is None])

    def diff(self):
        lines = [str(self.root), ""]
        for name, (old, new) in self.delta.items():
            action = "+" if old is None else "-" if new is None else "~"
            lines.append(f"{action} {name}")
        for name, (old, new) in self.delta.items():
            lines.append("\n" + name)
            if name.endswith(".json"):
                def display(data):
                    if not data:
                        return []
                    text = data.decode("utf-8-sig")
                    if max(map(len, text.splitlines()), default=0) > 500:
                        text = json.dumps(json.loads(text), ensure_ascii=False, indent=2)
                    return text.splitlines()
                lines.extend(difflib.unified_diff(display(old), display(new), "before", "after", lineterm="", n=1))
            else:
                lines.append(f"{digest(old)} → {digest(new)}")
        return "\n".join(lines)

    def commit(self):
        root = self.root
        require_legacy(root)
        import access
        if (root/'.git').exists():
            access.require(root, self)
        folder = safe(root, ".local/bapp-studio/backups")
        folder.mkdir(parents=True, exist_ok=True)
        lock = QLockFile(str(folder / "saving.lock"))
        lock.setStaleLockTime(0)
        check(lock.tryLock(0), "其他保存正在进行 / Save in progress")
        try:
            if (root/'.git').exists():
                access.require(root, self)
            check(snapshot(root) == self.baseline, "外部修改，请重新加载 / External changes: reload")
            if self.removed and (root/".git").exists():
                self.verify_removal()
            stamp = datetime.now().strftime("%Y%m%d-%H%M%S-%f")
            backup = folder / (stamp + "-" + uuid.uuid4().hex[:6])
            backup.mkdir()
            manifest = {}
            for name, (old, new) in self.delta.items():
                if old is not None:
                    dest = backup / name
                    dest.parent.mkdir(parents=True, exist_ok=True)
                    dest.write_bytes(old)
                manifest[name] = [digest(old), digest(new)]
            (backup / "plan.json").write_text(json.dumps(manifest), "utf8")
            from journal import describe
            (backup/"record.json").write_text(json.dumps(describe(self),ensure_ascii=False),"utf8")
            (backup/"changes.gz").write_bytes(gzip.compress(self.diff().encode(),compresslevel=3))
            if self.removed:
                (backup/"locked").touch()
            pending = backup / "pending"
            pending.touch()
            done = []
            try:
                for name, (old, new) in self.delta.items():
                    atomic(safe(root, name), old, new)
                    done.append(name)
                validate(root)
                for name, (_, new) in self.delta.items():
                    path = safe(root, name)
                    check((path.read_bytes() if path.exists() else None) == new, name)
                expected = self.baseline.copy()
                for name, (_, data) in self.delta.items():
                    if data is None:
                        expected.pop(name)
                    else:
                        expected[name] = data
                check(snapshot(root) == expected, '保存时发生外部变化 / External changes during save')
                access.advance(root, expected)
                pending.unlink()
            except Exception as exc:
                failed = []
                for name in reversed(done):
                    try:
                        old, new = self.delta[name]
                        atomic(safe(root, name), new, old)
                    except Exception:
                        failed.append(name)
                if not failed:
                    (backup/"rolled-back").touch()
                    pending.unlink(missing_ok=True)
                raise RuntimeError(f"{exc}\nBackup: {backup}\nRollback conflicts: {failed}") from exc
            return backup
        finally:
            lock.unlock()


def restore(root, backup):
    require_legacy(root)
    folder = safe(root, ".local/bapp-studio/backups")
    check(backup.parent == folder and backup.resolve() == backup, "Invalid backup")
    baseline = snapshot(root)
    after = baseline.copy()
    interrupted = (backup/"pending").exists()
    for key, (before, saved) in project.obj(backup, "plan.json").items():
        check(key.startswith(PREFIX[0]) and Path(key).as_posix() == key and key.endswith((".json", ".png")), key)
        safe(root, key)
        if interrupted and digest(baseline.get(key)) == before:
            continue
        check(digest(baseline.get(key)) == saved, f"恢复冲突 / Restore conflict: {key}")
        if before is None:
            del after[key]
        else:
            data = safe(backup, key).read_bytes()
            check(digest(data) == before, key)
            after[key] = data
    if interrupted and baseline == after:
        return None
    with Sandbox(root, after) as stage:
        validate(stage)
    plan = Plan(root, baseline, after)
    plan.source = backup.name
    return plan


class Sandbox:
    def __init__(self, root, files):
        folder = safe(root, ".dev-cache/studio-preview")
        folder.mkdir(parents=True, exist_ok=True)
        self.tmp = tempfile.TemporaryDirectory(dir=folder)
        self.path = Path(self.tmp.name)
        for name, content in files.items():
            file = self.path / name
            check(file.is_relative_to(self.path) and ".." not in file.parts, name)
            file.parent.mkdir(parents=True, exist_ok=True)
            file.write_bytes(content)

    def __enter__(self):
        return self.path

    def __exit__(self, *args):
        self.tmp.cleanup()
