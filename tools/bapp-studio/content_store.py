"""Independent content workspaces: snapshot IO, recoverable saves and history. No Git, Mod or Qt needed.

workspace/
  studio-workspace.json   identity, baseline digest and per-design history
  content/                a clean BAPP Content snapshot, nothing else
  .studio/                save lock, journal and replaced file versions
  private/                voice material, never part of content or exports (see content_voice)
"""
from contextlib import contextmanager
from contextvars import ContextVar
from datetime import datetime
import difflib
import hashlib
import json
import os
from pathlib import Path
import re
import tempfile
import time
import uuid

from content_json import decode, edit, encode
from content_rules import FAILURES, compatibility, errors, history, validate

META, CONTENT, STATE = "studio-workspace.json", "content", ".studio"
FORMAT, VERSION = "bapp-studio-workspace", 1
NAME = re.compile(r"[a-z0-9_-]+(?:\.json|\.png)?")
MAX_FILE, MAX_TOTAL, MAX_FILES, MAX_PARTS = 8 << 20, 128 << 20, 16000, 5
STAMP = re.compile(r"\d{8}-\d{6}-\d{6}-[a-f0-9]{6}")
SHA = re.compile(r"[a-f0-9]{64}")
IGNORE = b"# Local Studio state and private recordings stay out of any content repository.\n/.studio/\n/private/\n"


def check(ok, text):
    if not ok:
        raise ValueError(text)


def sha(data):
    return None if data is None else hashlib.sha256(data).hexdigest()


def digest(files):
    """Content SHA-256 as specified by the protocol."""
    total = hashlib.sha256()
    for name, data in sorted(files.items()):
        total.update(name.encode() + b"\0" + hashlib.sha256(data).digest())
    return total.hexdigest()


def linked(path):
    # 1024 is FILE_ATTRIBUTE_REPARSE_POINT, which covers Windows junctions.
    return path.is_symlink() or bool(getattr(path.lstat(), "st_file_attributes", 0) & 1024)


def valid_name(name):
    parts = name.split("/")
    return (len(parts) <= MAX_PARTS and all(NAME.fullmatch(p) for p in parts)
            and name.endswith((".json", ".png")))


def load(folder):
    """Read a snapshot as inert data. Anything the protocol forbids stops the whole read."""
    folder, files, total = Path(folder), {}, 0
    check(folder.is_dir() and not linked(folder), f"需要普通文件夹 / A plain folder is required: {folder}")
    stack = [folder]
    while stack:
        for path in stack.pop().iterdir():
            name = path.relative_to(folder).as_posix()
            check(not linked(path), f"不接受链接 / Links are not allowed: {name}")
            check(NAME.fullmatch(path.name) and len(name.split("/")) <= MAX_PARTS,
                  f"内容目录含额外或非法文件 / Unexpected entry in content: {name}")
            if path.is_dir():
                stack.append(path)
                continue
            check(path.is_file() and valid_name(name), f"不支持的文件 / Unsupported file: {name}")
            size = path.stat().st_size
            total += size
            check(size <= MAX_FILE and total <= MAX_TOTAL and len(files) < MAX_FILES,
                  f"超过大小或数量上限 / Size or count limit exceeded: {name}")
            files[name] = path.read_bytes()
    check("content.json" in files, "缺少 content.json / Missing content.json")
    return files


def check_location(folder):
    """Content never lands inside a Mod project, whose branches and grants have their own protection."""
    folder = Path(folder).resolve()
    for root in folder.parents:
        if (root / "src/main/resources/bapp/plushies.json").is_file():
            check(folder.relative_to(root).parts[0] in (".local", ".dev-cache"),
                  f"请放在模组工程之外 / Choose a folder outside the Mod project: {root}")


def write_new(folder, files):
    """Create a complete directory in one rename. Never merges into an existing one."""
    folder = Path(folder)
    check(not os.path.lexists(folder), f"目标已存在 / Target already exists: {folder}")
    folder.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=folder.parent, prefix=".studio-new-") as tmp:
        root = Path(tmp) / "output"
        root.mkdir()
        for name, data in files.items():
            check(valid_name(name), f"路径不安全 / Unsafe path: {name}")
            path = root / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
        check(load(root) == files, "写出内容与内存不一致 / Written content differs")
        root.rename(folder)


_stage = ContextVar("transaction_stage", default=None)
_WINDOWS = os.name == "nt"


def retry_io(operation):
    """Only sharing/access/lock errors on Windows. Never retry a content conflict."""
    for delay in (0.04, 0.08, 0.16, 0.32, None):
        try:
            return operation()
        except OSError as exc:
            if not _WINDOWS or getattr(exc, "winerror", None) not in (5, 32, 33) or delay is None:
                raise
            time.sleep(delay)


def replace(path, old, new):
    """Compare, then atomically create, replace or delete one file."""
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = None
    try:
        if new is not None:
            stage = _stage.get()
            with (stage.open("xb") if stage else tempfile.NamedTemporaryFile(
                    dir=path.parent, prefix=".studio-", delete=False)) as out:
                tmp = Path(out.name)
                out.write(new)
                out.flush()
                os.fsync(out.fileno())
        def install():
            try:
                current = path.read_bytes()
            except FileNotFoundError:
                current = None
            check(current == old, f"文件冲突 / File changed: {path.name}")
            if new is None:
                path.unlink()
            elif old is None:
                if os.name == "nt":
                    os.rename(tmp, path)
                else:
                    os.link(tmp, path)
            else:
                os.replace(tmp, path)
        retry_io(install)
    finally:
        if tmp is not None:
            retry_io(lambda: tmp.unlink(missing_ok=True))


@contextmanager
def exclusive(path):
    """Advisory lock released by the system even if Studio is killed."""
    path.parent.mkdir(parents=True, exist_ok=True)
    stream = open(path, "a+b")
    try:
        try:
            if os.name == "nt":
                import msvcrt
                stream.seek(0)
                msvcrt.locking(stream.fileno(), msvcrt.LK_NBLCK, 1)
            else:
                import fcntl
                fcntl.flock(stream, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except OSError as exc:
            raise ValueError("其他保存正在进行 / Another save is in progress") from exc
        yield
    finally:
        stream.close()


class Draft:
    """In-memory edits. Nothing touches the disk until a plan is committed."""
    def __init__(self, files, valid=valid_name):
        self.files, self.valid = dict(files), valid

    def json(self, name):
        return decode(self.files[name])

    def edit(self, name, change):
        """change(value) mutates a decoded copy. Only the edited spans of the file are rewritten."""
        self.files[name] = edit(self.files[name], change)

    def put(self, name, data):
        check(self.valid(name), f"路径不安全 / Unsafe path: {name}")
        self.files[name] = data if isinstance(data, bytes) else encode(data)

    def drop(self, name):
        del self.files[name]


class Plan:
    def __init__(self, workspace, before, after, kind="edit", source=""):
        self.workspace, self.before, self.after = workspace, before, dict(after)
        self.kind, self.source = kind, source
        self.delta = {name: (before.get(name), after.get(name)) for name in sorted(before.keys() | after.keys())
                      if before.get(name) != after.get(name)}
        check(self.delta, "没有变化 / No changes")
        for name, (_, new) in self.delta.items():
            check(workspace.valid(name), f"路径不安全 / Unsafe path: {name}")
            check(new is None or len(new) <= MAX_FILE, f"文件过大 / File too large: {name}")
        check(len(self.after) <= MAX_FILES and sum(map(len, self.after.values())) <= workspace.limit,
              "超过内容总量上限 / Content size limit exceeded")
        self.issues = workspace.examine(self.after)
        self.removed, self.added = workspace.compare(before, self.after)
        self.hooks = []  # Called after a successful save.

    @property
    def errors(self):
        return errors(self.issues)

    def diff(self):
        lines = [f"{'+' if old is None else '-' if new is None else '~'} {name}"
                 for name, (old, new) in self.delta.items()]
        for name, (old, new) in self.delta.items():
            lines.append("\n" + name)
            if name.endswith((".png", ".ogg")):
                lines.append(f"{sha(old)} → {sha(new)}")
                continue
            texts = [(data or b"").decode("utf-8-sig").splitlines() for data in (old, new)]
            if any(len(line) > 500 for text in texts for line in text):
                texts = [json.dumps(decode(data), ensure_ascii=False, indent=2).splitlines() if data else []
                         for data in (old, new)]
            lines.extend(difflib.unified_diff(*texts, "before", "after", lineterm="", n=1))
        return "\n".join(lines)

    def commit(self):
        stamp = self.workspace._commit(self)
        for hook in self.hooks:
            hook()
        return stamp


class Store:
    """Recoverable multi-file saves for one folder. Subclasses define what belongs to it.

    Expected members: folder, state, files, reasons, interrupted, limit, valid(name), read(), examine(files),
    compare(before, after) and reload().
    """
    @property
    def writable(self):
        return not self.reasons

    def draft(self):
        check(self.writable, "只读 / Read only: " + "; ".join(self.reasons))
        return Draft(self.files, self.valid)

    def plan(self, draft, kind="edit"):
        return Plan(self, self.files, draft.files, kind)

    def _object(self, key):
        check(isinstance(key, str) and SHA.fullmatch(key), "记录无效 / Invalid record")
        return self.state / "objects" / key[:2] / key

    def _keep(self, data):
        path = self._object(sha(data))
        if not path.exists():
            replace(path, None, data)

    def _version(self, key):
        if key is None:
            return None
        data = self._object(key).read_bytes()
        check(sha(data) == key, f"历史版本损坏 / Damaged stored version: {key[:12]}")
        return data

    def _apply(self, steps, record):
        # Stage beside the private journal, never among content or user recordings.
        token = _stage.set(self._temporary(record))
        try:
            for name, old, new in steps:
                replace(self.folder / name, old, new)
        finally:
            _stage.reset(token)
        for folder in sorted({p for name, _, new in steps if new is None
                              for p in (self.folder / name).parents if p != self.folder
                              and p.is_relative_to(self.folder)}, key=lambda p: -len(p.parts)):
            if folder.is_dir() and not any(folder.iterdir()):
                folder.rmdir()

    def _temporary(self, record):
        if "stage" not in record:  # beta.2 journal: never guess ownership of stray files
            return None
        check(record["stage"] == record["id"] + ".tmp" and STAMP.fullmatch(record["id"]),
              "无效事务 / Invalid transaction")
        return self.state / record["stage"]

    def _commit(self, plan):
        check(self.writable, "只读 / Read only: " + "; ".join(self.reasons))
        check(not plan.errors, "\n".join(map(str, plan.errors)))
        with exclusive(self.state / "lock"):
            check(not (self.state / "pending.json").exists(), "请先恢复中断的保存 / Recover the interrupted save first")
            check(self.read() == plan.before == self.files,
                  "外部修改，请重新加载 / External changes: reload")
            for pair in plan.delta.values():
                for data in pair:
                    if data is not None:
                        self._keep(data)
            stamp = datetime.now().strftime("%Y%m%d-%H%M%S-%f") + "-" + uuid.uuid4().hex[:6]
            record = dict(version=1, id=stamp, stage=stamp + ".tmp", kind=plan.kind, source=plan.source,
                          before=digest(plan.before), after=digest(plan.after),
                          files={name: [sha(old), sha(new)] for name, (old, new) in plan.delta.items()})
            pending = self.state / "pending.json"
            replace(pending, None, encode(record))
            try:
                self._apply([(name, old, new) for name, (old, new) in plan.delta.items()], record)
                check(self.read() == plan.after, "保存时发生外部变化 / External changes during save")
                replace(self.state / "history" / (stamp + ".json"), None, encode(record))
                retry_io(pending.unlink)
            except Exception as exc:
                try:
                    self._rollback(record)
                except Exception as failure:
                    self.interrupted = True
                    self.reasons = ["上次保存中断，请先恢复 / Recover the interrupted save first"]
                    raise RuntimeError(f"{exc}\n未能回退，记录已保留 / Rollback failed, journal kept: {failure}") from exc
                raise RuntimeError(f"{exc}\n已回退到保存前 / Rolled back") from exc
        self.reload()
        return stamp

    def _rollback(self, record):
        tmp = self._temporary(record)
        if tmp is not None and tmp.exists():
            check(not linked(tmp) and tmp.is_file(), "暂存文件异常 / Invalid staging file")
            retry_io(tmp.unlink)
        steps = []
        for name, (old, new) in record["files"].items():
            check(self.valid(name), f"路径不安全 / Unsafe path: {name}")
            path = self.folder / name
            data = path.read_bytes() if path.exists() else None
            if sha(data) != old:
                check(sha(data) == new, f"文件已被外部修改 / File changed externally: {name}")
                steps.append((name, data, self._version(old)))
        self._apply(steps, record)
        check(digest(self.read()) == record["before"],
              "回退后摘要不符 / Digest mismatch after rollback")
        (self.state / "history" / (record["id"] + ".json")).unlink(missing_ok=True)
        (self.state / "pending.json").unlink()

    def recover(self):
        """Return an interrupted save to its exact previous state. Conflicts leave everything untouched."""
        with exclusive(self.state / "lock"):
            path = self.state / "pending.json"
            if path.exists():
                record = decode(path.read_bytes())
                check(record.get("version") == 1 and STAMP.fullmatch(str(record.get("id"))), "记录无效 / Invalid record")
                self._rollback(record)
        self.interrupted = False
        self.reload()

    def records(self):
        folder = self.state / "history"
        if folder.is_dir():
            for path in sorted(folder.glob("*.json"), reverse=True):
                if STAMP.fullmatch(path.stem):
                    record = decode(path.read_bytes())
                    check(record.get("id") == path.stem, "历史编号不匹配 / History id mismatch")
                    yield record

    def manage_record(self, record, action):
        """Keep blobs shared by other records. Remove from the list by moving, not deleting."""
        key = record["id"]
        check(STAMP.fullmatch(key) and self.writable, "历史只读 / Read-only history")
        with exclusive(self.state / "lock"):
            path = self.state / "history" / (key + ".json")
            check(not (self.state / "pending.json").exists() and decode(path.read_bytes()) == record,
                  "历史已变化 / History changed")
            lock = path.with_suffix(".locked")
            if action == "lock":
                replace(lock, None, b"locked")
            elif action == "unlock":
                replace(lock, b"locked", None)
            else:
                check(action == "archive" and not lock.exists(), "记录已锁定 / Locked record")
                target = self.state / "archived" / path.name
                target.parent.mkdir(exist_ok=True)
                check(not linked(target.parent) and not os.path.lexists(target), "归档冲突 / Archive conflict")
                path.rename(target)

    def restore(self, record):
        """Plan the inverse of one save. Files edited since then are conflicts, never overwritten."""
        after = dict(self.files)
        for name, (old, new) in record["files"].items():
            check(sha(after.get(name)) == new, f"恢复冲突 / Restore conflict: {name}")
            data = self._version(old)
            if data is None:
                del after[name]
            else:
                after[name] = data
        plan = Plan(self, self.files, after, "restore", record["id"])
        plan.warning = "仅移除未发布款 / Only remove unpublished designs"
        return plan


class Workspace(Store):
    limit = MAX_TOTAL
    valid = staticmethod(valid_name)

    def __init__(self, root):
        self.root = Path(root).resolve()
        for name in (META, CONTENT, STATE):
            path = self.root / name
            check(not os.path.lexists(path) or not linked(path), f"不接受链接 / Links are not allowed: {name}")
        self.meta = decode((self.root / META).read_bytes())
        check(self.meta.get("format") == FORMAT and self.meta.get("version") == VERSION,
              "工作区格式未支持 / Unsupported workspace format")
        self.history = self.meta.get("history")
        self.interrupted = (self.state / "pending.json").exists()
        self.files = {}
        self.issues = []
        self.reasons = ["上次保存中断，请先恢复 / Recover the interrupted save first"]
        if not self.interrupted:
            self.reload()

    @property
    def content(self):
        return self.root / CONTENT

    folder = content

    @property
    def state(self):
        return self.root / STATE

    def read(self):
        return load(self.content)

    def examine(self, files):
        issues = validate(files, self.history)
        if not errors(issues):
            # Baseline review and direct predecessor are separate constraints.
            name = "catalog/lifecycle.json"
            before = decode(self.files[name])["roles"]
            after = decode(files[name])["roles"]
            for key, old in before.items():
                allowed = {"retired": ("retired", "legacy"), "legacy": ("legacy",)}.get(old["state"])
                if allowed:
                    check(after.get(key, {}).get("state") in allowed,
                          f"退役或封存不可逆 / Retirement or archival is final: {key}")
        return issues

    def compare(self, before, after):
        old, new = (decode(files["catalog/plushies.json"]) for files in (before, after))
        return sorted(old.keys() - new.keys()), sorted(new.keys() - old.keys())

    def reload(self):
        self.files = load(self.content)
        self.reasons = compatibility(self.files)
        if not self.reasons and self.history is None:
            # Without a trusted baseline, removed or reused historic ids could not be detected.
            self.reasons = ["导入的基线未通过校验 / The imported baseline failed validation"]
        try:
            check_location(self.root)
        except ValueError as exc:
            self.reasons = self.reasons + [str(exc)]
        self.issues = validate(self.files, self.history)
        # External edits can introduce semantics newer than the imported baseline.
        for issue in errors(self.issues):
            if issue.path == "catalog/variant_unlocks.json":
                self.reasons.append(str(issue))

    @staticmethod
    def is_workspace(folder):
        return (Path(folder) / META).is_file()

    @classmethod
    def create(cls, target, source):
        """Import a snapshot into a new workspace. The source is only read."""
        target, source = Path(target).resolve(), Path(source).resolve()
        check(not target.is_relative_to(source), "工作区不能放在来源内容内 / Workspace cannot be inside the source")
        check(not any((p / "content.json").exists() for p in target.parents),
              "工作区不能放在内容目录内 / Workspace cannot be inside a content folder")
        check(not os.path.lexists(target), f"目标已存在 / Target already exists: {target}")
        check_location(target)
        files = load(source)
        try:
            known = history(files) if not compatibility(files) and not errors(validate(files)) else None
        except FAILURES:
            known = None  # Still imported byte for byte. Studio keeps such a workspace read only.
        meta = dict(format=FORMAT, version=VERSION, created=datetime.now().isoformat(timespec="seconds"),
                    baseline=digest(files), history=known)
        target.parent.mkdir(parents=True, exist_ok=True)
        with tempfile.TemporaryDirectory(dir=target.parent, prefix=".studio-new-") as tmp:
            root = Path(tmp) / "workspace"
            write_new(root / CONTENT, files)
            (root / META).write_bytes(encode(meta))
            (root / ".gitignore").write_bytes(IGNORE)
            check(digest(load(source)) == meta["baseline"], "来源在导入期间变化 / Source changed during import")
            root.rename(target)
        return cls(target)

    def backup(self, folder):
        """Preserve even unsupported files as a new, non-delivery workspace."""
        check(not self.interrupted, "请先恢复 / Recover first")
        check(self.read() == self.files, "外部修改，请重新加载 / External changes: reload")
        folder = Path(folder).resolve()
        check(not folder.is_relative_to(self.root), "请选择工作区之外 / Choose outside workspace")
        check_location(folder)
        check(not os.path.lexists(folder), f"目标已存在 / Target already exists: {folder}")
        folder.parent.mkdir(parents=True, exist_ok=True)
        with tempfile.TemporaryDirectory(dir=folder.parent, prefix=".studio-backup-") as tmp:
            root = Path(tmp) / "backup"
            write_new(root / CONTENT, self.files)
            (root / META).write_bytes(encode(self.meta))
            (root / ".gitignore").write_bytes(IGNORE)
            check(self.read() == self.files, "外部修改 / External changes")
            root.rename(folder)
        return digest(self.files)

    def export(self, folder):
        """Write a detached clean snapshot for the Mod side. Returns its content SHA-256."""
        check(self.writable, "只读 / Read only: " + "; ".join(self.reasons))
        files = load(self.content)
        check(files == self.files, "外部修改，请重新加载 / External changes: reload")
        bad = validate(files, self.history)
        check(not bad, "不能交付，请使用内容备份 / Cannot deliver; use content backup:\n" + "\n".join(map(str, bad)))
        folder = Path(folder).resolve()
        check(not folder.is_relative_to(self.root), "请导出到工作区之外 / Export outside the workspace")
        check_location(folder)
        write_new(folder, files)
        return digest(files)
