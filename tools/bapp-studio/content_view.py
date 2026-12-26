"""Show a BAPP Content snapshot in the existing browser. Nothing here depends on a Mod project."""
from dataclasses import dataclass, field
from pathlib import Path

from content_json import decode
from content_rules import EFFECTS, FAILURES, TABLES, compatibility, errors, parents, validate
from content_store import CONTENT, META, Workspace, digest, load
from i18n import diagnostic, msg
from project import LANGS, NS, Doll, Project, ProjectError, load_model


@dataclass
class ContentProject(Project):
    workspace: Workspace | None = None
    folder: Path | None = None
    sha256: str = ""
    files: dict = field(default_factory=dict)
    warnings: list = field(default_factory=list)
    problems: list = field(default_factory=list)
    reasons: list = field(default_factory=list)

    @property
    def resources(self):
        return self.folder

    def locate(self, kind, name):
        if kind == "texture":
            return f"textures/{name.rsplit('/', 1)[-1]}.png"
        part = dict(state="state", item="item", model="model", layer="translucent")[kind]
        return f"designs/{name}/{part}.json"

    def shared_files(self):
        return (["content.json"] + [f"catalog/{name}.json" for name in TABLES]
                + [f"locales/{lang}.json" for lang in LANGS]
                + [f"motions/{name}.json" for name in self.motion_actions])


def recognised(root):
    """Return the content folder for a snapshot or workspace, or None for a Mod project."""
    root = Path(root)
    if Workspace.is_workspace(root):
        return root / CONTENT
    return root if (root / "content.json").is_file() else None


def open_content(root):
    root = Path(root).resolve()
    if (root.parent / META).is_file() and root.name == CONTENT:
        root = root.parent
    workspace = Workspace(root) if Workspace.is_workspace(root) else None
    if workspace and workspace.interrupted:
        raise ProjectError(msg("上次保存中断，请先恢复"))
    folder = workspace.content if workspace else root
    files = workspace.files if workspace else load(root)
    try:
        manifest = decode(files["content.json"])
        version = f"BAPP Content {manifest.get('major')}.{manifest.get('minor')}"
    except FAILURES as exc:
        raise ProjectError(msg("{}：{}", "content.json", diagnostic(exc))) from exc
    project = ContentProject(root, version, "", msg("内容工作区") if workspace else msg("内容快照 · 只读"),
                             workspace=workspace, folder=folder, sha256=digest(files), files=files)
    issues = workspace.issues if workspace else validate(files)
    project.reasons = workspace.reasons if workspace else compatibility(files)
    project.problems = errors(issues)
    project.warnings = [i for i in issues if i.level != "error"]
    if project.reasons:
        project.read_only_reason = msg("内容协议不完全兼容，详见“内容兼容性”")
    try:
        tables = {name: decode(files[f"catalog/{name}.json"]) for name in TABLES}
        labels = {lang: decode(files[f"locales/{lang}.json"]) for lang in LANGS}
        fill(project, files, tables, labels)
    except FAILURES as exc:
        project.dolls.clear()
        raise ProjectError(msg("无法浏览此内容：{}", diagnostic(exc))) from exc
    shown = {f"designs/{key}" for key, doll in project.dolls.items() if doll.issues}
    project.issues = [str(i) for i in project.problems if i.path not in shown]
    return project


def unchanged(project):
    """Is the content on disk still what the window shows?"""
    try:
        return load(project.folder) == project.files
    except (OSError, ValueError):
        return False


def fill(project, files, tables, labels):
    family, buffs = parents(tables["buffs"]), tables["buffs"]
    project.schools, project.speakers, project.sewing = tables["schools"], tables["speakers"], tables["sewing"]
    project.motions = tables["motions"]
    project.effects = list(dict.fromkeys([*EFFECTS, *(row["effect"] for row in buffs.values())]))
    for name in project.motions.get("files", []):
        try:
            data = decode(files[f"motions/{name}.json"])
            project.motion_actions[name] = data["action"]
            project.motion_models[name] = data.get("models", {})
        except FAILURES:
            continue  # validate() already reports the file.
    for key, source in tables["plushies"].items():
        row = buffs.get(key) or buffs.get(family.get(key), {})
        doll = Doll(key, source, {lang: labels[lang].get(f"{NS}.doll.{key}", "") for lang in LANGS},
                    tables["colors"].get(key, ""), row.get("effect", ""), family.get(key, ""))
        project.dolls[key] = doll
        try:
            load_model(project, doll, tables["materials"].get(key, {}))
        except (OSError, *FAILURES) as exc:
            doll.issues.append(msg("模型资源异常：{}", diagnostic(exc)))
            doll.layers.clear()
        if f"profiles/{key}.json" in files:
            doll.files.append(f"profiles/{key}.json")
    for key, doll in project.dolls.items():
        if doll.parent:
            project.dolls[doll.parent].children.append(key)


def report(project, t):
    """Plain text compatibility and validation report. t picks between Chinese and English."""
    lines = [project.version, "SHA-256  " + project.sha256, ""]
    if project.workspace:
        base = project.workspace.meta["baseline"]
        lines.append(t("与导入基线一致", "Identical to the imported baseline") if base == project.sha256
                     else t("导入基线  ", "Imported baseline  ") + base)
    students = sum(not d.parent for d in project.dolls.values())
    lines.append(t(f"{students} 位学生 · {len(project.dolls)} 款 · {len(project.dolls) - students} 款变体",
                   f"{students} students · {len(project.dolls)} designs · {len(project.dolls) - students} variants"))
    for title, rows in ((t("只读原因", "Read-only reasons"), project.reasons),
                        (t("错误", "Errors"), project.problems), (t("提示", "Warnings"), project.warnings)):
        lines += ["", f"{title}  {len(rows)}", *map(str, rows)]
    return "\n".join(lines)
