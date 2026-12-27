"""Read-only adapter for the observed BAPP / NeoForge resource layout."""
from dataclasses import dataclass, field
from pathlib import Path
import json
import re
import tomllib

from i18n import Message, diagnostic, msg

NS = "blue_archive_plushies_plus"
ASSETS = f"assets/{NS}"
LANGS = ("zh_cn", "en_us", "ja_jp", "ko_kr")
# Current BAPP contract. A new school also needs support in the Mod.
SCHOOL_IDS = ("abydos", "gehenna", "millennium", "arius", "other")
ID = re.compile(r"[a-z0-9_-]+")


class ProjectError(ValueError):
    pass


def inside(root, relative):
    path = (root / relative).resolve()
    if not path.is_relative_to(root):
        raise ProjectError(msg("路径超出项目范围：{}", relative))
    return path


def unique(pairs):
    obj = {}
    for key, value in pairs:
        if key in obj:
            raise ProjectError(msg("重复键 {}", key))
        obj[key] = value
    return obj


def read(root, name):
    try:
        file = inside(root, name)
        if file.stat().st_size > 8_000_000:
            raise ProjectError(msg("文件超过 8 MB 浏览限制"))
        return file.read_text("utf-8-sig")
    except (OSError, ValueError) as exc:
        raise ProjectError(msg("{}：{}", name, diagnostic(exc))) from exc


def obj(root, name):
    try:
        value = json_value(root, name)
        if not isinstance(value, dict):
            raise ValueError(msg("需要 JSON 对象"))
        return value
    except (ValueError, RecursionError) as exc:
        raise ProjectError(msg("{}：{}", name, diagnostic(exc))) from exc


def json_value(root, name):
    return json.loads(read(root, name), object_pairs_hook=unique)


def optional_obj(root, name):
    """Read an optional manifest without turning an absent legacy file into an error."""
    try:
        return json_value(root, name), True
    except ProjectError as exc:
        path = inside(root, name)
        if not path.exists():
            return {}, False
        raise exc
    except (ValueError, RecursionError) as exc:
        raise ProjectError(msg("{}：{}", name, diagnostic(exc))) from exc


def branch(root):
    """Read HEAD in a normal checkout or a linked worktree; never execute project code."""
    try:
        git = root / ".git"
        if git.is_file():
            with git.open(encoding="utf-8") as stream:
                line = stream.readline(2048).strip()
            if not line.startswith("gitdir: "):
                return msg("未知分支")
            raw = line[8:].replace(chr(92), "/")
            if raw.startswith("//") or "/.git/worktrees/" not in raw:
                return msg("未知分支")
            git = (root / raw).resolve()
            if git.parent.name != "worktrees" or git.parent.parent.name != ".git":
                return msg("未知分支")
        with (git / "HEAD").open(encoding="utf-8") as stream:
            head = stream.readline(256).strip()
        if head.startswith("ref: refs/heads/"):
            return head[16:]
        if re.fullmatch(r"[a-f0-9]{40,64}", head):
            return f"detached · {head[:8]}"
    except (OSError, UnicodeError):
        pass
    return msg("未识别 Git 分支")


@dataclass
class Doll:
    id: str
    source: str
    names: dict
    color: str
    effect: str
    parent: str = ""
    children: list = field(default_factory=list)
    layers: dict = field(default_factory=dict)
    textures: dict = field(default_factory=dict)
    files: list = field(default_factory=list)
    issues: list = field(default_factory=list)

    def title(self, language="zh_cn"):
        return self.names.get(language) or self.names.get("zh_cn") or self.names.get("en_us") or self.id

    @property
    def elements(self):
        return sum(len(v) for v in self.layers.values())

    @property
    def faces(self):
        return sum(len(e["faces"]) for group in self.layers.values() for e in group)

    def matches(self, query):
        return query.casefold().strip() in " ".join(
            [self.id, self.source, *self.names.values()]).casefold()


@dataclass
class Project:
    root: Path
    version: str | Message
    target: str
    git: str | Message
    dolls: dict = field(default_factory=dict)
    issues: list = field(default_factory=list)
    schema: int | None = None
    motion_schema: int | None = None
    manifests: dict = field(default_factory=dict)
    capabilities: set = field(default_factory=set)
    read_only_reason: Message | None = None
    effects: list = field(default_factory=list)
    schools: dict = field(default_factory=dict)
    speakers: dict = field(default_factory=dict)
    sewing: dict = field(default_factory=dict)
    sources: dict = field(default_factory=dict)
    motions: dict = field(default_factory=dict)
    motion_actions: dict = field(default_factory=dict)
    motion_models: dict = field(default_factory=dict)

    @property
    def resources(self):
        return self.root / "src/main/resources"

    def locate(self, kind, name):
        """Path of one role file below resources. Content snapshots override this mapping."""
        if kind == "texture":
            return f"{ASSETS}/textures/{name}.png"
        folder = dict(state="blockstates/{}", item="models/item/{}", model="models/block/{}",
                      layer="models/block/layers/{}/translucent")[kind]
        return f"{ASSETS}/{folder.format(name)}.json"

    def ordered(self):
        for doll in self.dolls.values():
            if not doll.parent:
                yield doll
                for child in doll.children:
                    yield self.dolls[child]


def identify(root):
    root = Path(root).resolve()
    meta = tomllib.loads(read(root, "src/main/resources/META-INF/neoforge.mods.toml"))
    if not any(isinstance(m, dict) and m.get("modId") == NS for m in meta.get("mods", [])):
        raise ProjectError(msg("未找到 BAPP 的 NeoForge 模组声明"))
    prop = read(root, "gradle.properties")
    version = re.search(r"(?m)^\s*mod_version\s*=\s*([^\s#]+)", prop)
    build = read(root, "build.gradle")
    mc = re.search(r"""archivesName\s*=\s*['"][^'"]*-neoforge-([\d.]+)['"]""", build)
    neo = re.search(r"""neoForge\s*\{\s*version\s*=\s*['"]([\d.]+)['"]""", build)
    deps = meta.get("dependencies", {}).get(NS, [])
    ranges = {x["modId"]: x.get("versionRange") for x in deps}
    if not (mc and mc[1] == "1.21.1" and ranges.get("minecraft") == "[1.21.1,1.21.2)"
            and neo and neo[1] == "21.1.268" and ranges.get("neoforge") == "[21.1.0,21.2)"):
        raise ProjectError(msg("未知或未核验的 Minecraft / NeoForge 目标，不能按当前布局浏览"))
    return Project(root, version[1] if version else msg("未知版本"),
                   f"Minecraft {mc[1]}   /   NeoForge {neo[1]}", branch(root))


LEGACY_ONLY = "此工程超出旧编辑器支持范围，只读。请打开 BAPP Content 快照。"


def legacy_layout(root):
    """Even recovery must not bypass the legacy adapter's compatibility limit."""
    base = root / "src/main/resources"
    props = read(root, "gradle.properties")
    match = re.search(r"(?m)^\s*mod_version\s*=\s*0\.3\.0-alpha\.1-dev\.(\d+)(?:\.(\d+))?\s*$", props)
    if not match or (int(match[1]), int(match[2] or 0)) > (26, 3):
        return False
    markers = ["bapp/lifecycle.json", "bapp/variant_unlocks.json",
               f"{ASSETS}/profiles", f"{ASSETS}/voice_library"]
    return not any((base / name).exists() for name in markers)


def load_manifests(project):
    base = project.resources
    format_data, has_format = optional_obj(base, "bapp/format.json")
    project.manifests["format"] = format_data
    if has_format:
        schema = format_data.get("resource_schema")
        if type(schema) is not int or schema < 1:
            project.issues.append(msg("bapp/format.json 的 resource_schema 无效"))
            project.read_only_reason = msg("资源规范版本无效，只读保护")
        else:
            project.schema = schema
            if schema != 1:
                project.issues.append(msg("不支持的资源规范版本：{}", schema))
                project.read_only_reason = msg("资源规范版本未支持，只读保护")
    else:
        project.schema = None

    def manifest(name, kind=dict, folder=None):
        value, present = optional_obj(folder or base, name)
        project.manifests[name] = value if present else None
        if present and not isinstance(value, kind):
            project.issues.append(msg("{} 的顶层类型无效", name))
            project.read_only_reason = msg("资源清单结构无效，只读保护")
        return value if present and isinstance(value, kind) else {}

    effects = manifest("bapp/effects.json", list)
    if effects:
        if any(not isinstance(x, str) or not re.fullmatch(r"minecraft:[a-z0-9_]+", x) for x in effects):
            project.issues.append(msg("bapp/effects.json 含无效效果 ID"))
            project.read_only_reason = msg("效果清单无效，只读保护")
        elif len(set(effects)) != len(effects):
            project.issues.append(msg("bapp/effects.json 含重复效果 ID"))
            project.read_only_reason = msg("效果清单重复，只读保护")
        else:
            project.effects = effects

    project.schools = manifest("bapp/schools.json")
    if project.schools and any(not isinstance(k, str) or not isinstance(v, str)
                               or v not in SCHOOL_IDS
                               for k, v in project.schools.items()):
        project.issues.append(msg("bapp/schools.json 含无效学院映射"))
        project.read_only_reason = msg("学院清单无效，只读保护")

    project.speakers = manifest("bapp/speakers.json")
    if project.speakers and any(not isinstance(k, str) or not isinstance(v, str)
                                or not k or not v for k, v in project.speakers.items()):
        project.issues.append(msg("bapp/speakers.json 含无效说话人映射"))
        project.read_only_reason = msg("说话人清单无效，只读保护")

    project.sewing = manifest(f"data/{NS}/sewing.json")
    if project.sewing:
        if project.sewing.get("version") != 1 or not isinstance(project.sewing.get("default"), list):
            project.issues.append(msg("缝纫材料清单版本或 default 无效"))
            project.read_only_reason = msg("缝纫材料清单无效，只读保护")
        overrides = project.sewing.get("overrides", {})
        if not isinstance(overrides, dict):
            project.issues.append(msg("缝纫材料 overrides 必须是对象"))
            project.read_only_reason = msg("缝纫材料清单无效，只读保护")

    project.sources = manifest("models/plush_sources.json", folder=project.root)
    if project.sources and any(not isinstance(k, str) or not isinstance(v, dict)
                               for k, v in project.sources.items()):
        project.issues.append(msg("models/plush_sources.json 含无效来源"))
        project.read_only_reason = msg("模型来源清单无效，只读保护")
    for key, row in project.sources.items():
        if not isinstance(row, dict) or not {"type", "model", "textures"}.issubset(row):
            project.issues.append(msg("模型来源 {} 的字段不完整", key))
            project.read_only_reason = msg("模型来源清单无效，只读保护")
            continue
        if row["type"] != "local_model":
            project.issues.append(msg("模型来源 {} 的类型不支持", key))
            project.read_only_reason = msg("模型来源类型未支持，只读保护")
        for field, suffix in (("model", ".json"), ("textures", "")):
            value = row[field]
            if (not isinstance(value, str) or not value or value.startswith(("/", "\\"))
                    or "\\" in value or ".." in value.split("/")
                    or not all(part not in ("", ".") for part in value.split("/"))
                    or (suffix and not value.endswith(suffix))):
                project.issues.append(msg("模型来源 {} 的 {} 路径无效", key, field))
                project.read_only_reason = msg("模型来源路径无效，只读保护")

    motions, has_motions = optional_obj(base, "bapp/motions.json")
    project.manifests["bapp/motions.json"] = motions if has_motions else None
    if has_motions:
        version = motions.get("version")
        files = motions.get("files")
        if version != 1 or not isinstance(files, list) or len(set(files)) != len(files):
            project.issues.append(msg("bapp/motions.json 版本或 files 无效"))
            project.read_only_reason = msg("动作清单无效，只读保护")
        else:
            project.motion_schema = version
            project.motions = motions
            for filename in files:
                if (not isinstance(filename, str) or not re.fullmatch(r"[a-z0-9_-]+", filename)
                        or not inside(base, f"bapp/motions/{filename}.json").is_file()):
                    project.issues.append(msg("动作文件不存在或名称无效：{}", filename))
                    project.read_only_reason = msg("动作资源不完整，只读保护")
                    continue
                action = obj(base, f"bapp/motions/{filename}.json")
                if action.get("version") != 1 or not isinstance(action.get("action"), dict):
                    project.issues.append(msg("动作文件格式无效：{}", filename))
                    project.read_only_reason = msg("动作资源格式无效，只读保护")
                else:
                    project.motion_actions[filename] = action["action"]
                    project.motion_models[filename] = action.get("models", {})

    if not legacy_layout(project.root):
        project.read_only_reason = msg(LEGACY_ONLY)
    if project.schema == 1:
        project.capabilities.update({"schema1", "effects", "schools", "speakers", "sewing", "sources", "motions"})
        required = {"format", "bapp/effects.json", "bapp/schools.json",
                    "bapp/speakers.json", f"data/{NS}/sewing.json"}
        if any(project.manifests.get(name) is None for name in required):
            project.issues.append(msg("dev.26.3 缺少必要资源清单"))
            project.read_only_reason = msg("资源清单不完整，只读保护")
        if project.read_only_reason is None:
            project.capabilities.update({"dev26-readable", "dev26-writable"})
    else:
        project.capabilities.add("legacy")
    return project


def load_model(project, doll, rules):
    folder = project.resources
    key = doll.id

    def asset(kind):
        doll.files.append(project.locate(kind, key))
        return obj(folder, doll.files[-1])

    state = asset("state")
    if state["variants"][""]["model"] != f"{NS}:block/{key}":
        doll.issues.append(msg("方块状态引用与 ID 不符"))
    item = asset("item")
    if (item.get("parent") != "minecraft:builtin/entity" or item.get("gui_light") != "front"
            or "head" not in item.get("display", {})):
        doll.issues.append(msg("检查物品 parent、gui_light 或 display.head"))
    body = asset("model")
    for slot, loc in body["textures"].items():
        if not isinstance(loc, str) or not re.fullmatch(NS + r":[a-z0-9_/-]+", loc):
            raise ProjectError(msg("非法纹理引用 #{}：{}", slot, loc))
        path = project.locate("texture", loc.split(":")[1])
        file = inside(folder.resolve(), path)
        if not file.is_file():
            doll.issues.append(msg("缺失贴图：{}", path))
        doll.textures[slot] = file
        if path not in doll.files:
            doll.files.append(path)
    if not isinstance(rules, dict) or set(rules) - {"translucent"}:
        raise ProjectError(msg("不支持的材质类型"))
    slots = rules.get("translucent", [])
    if rules and (not isinstance(slots, list) or not slots or len(set(slots)) != len(slots)):
        raise ProjectError(msg("半透明槽为空、重复或格式错误"))
    parts = {"cutout": body}
    if slots:
        parts["translucent"] = asset("layer")
    for layer, part in parts.items():
        if part["textures"] != body["textures"] or part["render_type"] != f"minecraft:{layer}":
            raise ProjectError(msg("{} 层纹理或渲染类型不一致", layer))
        elements = part["elements"]
        if not isinstance(elements, list) or not 0 < len(elements) <= 4096:
            raise ProjectError(msg("模型为空或超过浏览限制"))
        used = set()
        for e in elements:
            for point in (e["from"], e["to"]):
                if len(point) != 3 or not all(-16 <= n <= 32 for n in point):
                    raise ProjectError(msg("元素坐标超出范围"))
            for face in e["faces"].values():
                ref = face["texture"]
                if not ref.startswith("#") or ref[1:] not in doll.textures:
                    raise ProjectError(msg("纹理槽不存在：{}", ref))
                used.add(ref)
        if (layer == "cutout" and used.intersection(slots)) or (
                layer == "translucent" and used != set(slots)):
            raise ProjectError(msg("{} 与 materials.json 指定的槽不符", layer))
        doll.layers[layer] = elements


def load(root):
    project = identify(root)
    base = inside(project.root, "src/main/resources")
    load_manifests(project)
    catalogue, colors, buffs, materials = (
        obj(base, f"bapp/{key}.json") for key in ("plushies", "colors", "buffs", "materials"))
    if not catalogue or any(not ID.fullmatch(k) for k in catalogue):
        raise ProjectError(msg("plushies.json 为空或含非法角色 ID"))
    if any(not isinstance(s, str) or not s.strip() for s in catalogue.values()):
        raise ProjectError(msg("plushies.json 模型来源必须为非空字符串"))
    langs = {lang: obj(base, f"{ASSETS}/lang/{lang}.json") for lang in LANGS}
    tag = obj(base, f"data/{NS}/tags/item/plushies.json")["values"]
    if not isinstance(tag, list) or len(tag) != len(catalogue) or set(tag) != {
            f"{NS}:{key}" for key in catalogue}:
        project.issues.append(msg("tags/item/plushies.json 与目录成员不一致"))
    parents = {}
    for key, row in buffs.items():
        if key not in catalogue or not isinstance(row, dict):
            raise ProjectError(msg("buffs.json 基础款无效：{}", key))
        children = row.get("variants", [])
        if not isinstance(children, list):
            raise ProjectError(msg("{} 的 variants 应为数组", key))
        for child in children:
            if child not in catalogue or child in parents or child in buffs:
                raise ProjectError(msg("buffs.json 变体重复、嵌套或不存在：{}", child))
            parents[child] = key
    if project.schema == 1:
        for key in project.schools:
            if key not in buffs or key not in catalogue:
                project.issues.append(msg("schools.json 引用了未知基础款：{}", key))
                project.read_only_reason = msg("学院清单引用无效，只读保护")
        for key in project.speakers:
            if key not in catalogue:
                project.issues.append(msg("speakers.json 引用了未知角色：{}", key))
                project.read_only_reason = msg("说话人清单引用无效，只读保护")
        for key in project.sewing.get("overrides", {}):
            if key not in catalogue:
                project.issues.append(msg("sewing.json 引用了未知角色：{}", key))
                project.read_only_reason = msg("缝纫清单引用无效，只读保护")
        for row in (project.sewing.get("default", []),
                    *project.sewing.get("overrides", {}).values()):
            if not isinstance(row, list) or len(row) != 2:
                project.issues.append(msg("缝纫材料必须包含两个材料项"))
                project.read_only_reason = msg("缝纫清单结构无效，只读保护")
                continue
            for item in row:
                if (not isinstance(item, dict) or set(item) not in ({"item", "count"}, {"tag", "count"})
                        or type(item.get("count")) is not int or not 1 <= item["count"] <= 64):
                    project.issues.append(msg("缝纫材料项无效"))
                    project.read_only_reason = msg("缝纫清单结构无效，只读保护")
        for key, row in project.sources.items():
            model = row.get("model") if isinstance(row, dict) else None
            textures = row.get("textures") if isinstance(row, dict) else None
            for relative in (f"models/sources/{model}", f"models/sources/{textures}"):
                if isinstance(relative, str) and not inside(project.root, relative).exists():
                    project.issues.append(msg("本地模型来源缺少文件：{}", relative))
                    project.read_only_reason = msg("本地模型来源不完整，只读保护")
    if set(materials) - set(catalogue):
        project.issues.append(msg("materials.json 引用了目录外的款式"))
    for key, source in catalogue.items():
        parent = parents.get(key, "")
        row = buffs.get(parent or key, {})
        color = colors.get(key)
        names = {}
        doll = Doll(key, source, names, color, row.get("effect", ""), parent)
        project.dolls[key] = doll
        if not isinstance(color, str) or not re.fullmatch("[0-9a-fA-F]{6}", color):
            doll.issues.append(msg("colors.json 缺失或颜色无效"))
            doll.color = ""
        if (not isinstance(doll.effect, str) or not re.fullmatch("minecraft:[a-z_]+", doll.effect)
                or row.get("amplifier") != 0):
            doll.issues.append(msg("buffs.json 推荐效果或等级异常"))
            doll.effect = ""
        for lang, table in langs.items():
            for prefix in (f"{NS}.doll.", f"block.{NS}."):
                value = table.get(prefix + key)
                if not isinstance(value, str) or not value.strip():
                    doll.issues.append(msg("{}.json 缺少 {}{}", lang, prefix, key))
            value = table.get(f"{NS}.doll.{key}")
            names[lang] = value if isinstance(value, str) else ""
        try:
            load_model(project, doll, materials.get(key, {}))
        except (OSError, KeyError, TypeError, ValueError, AttributeError) as exc:
            doll.issues.append(msg("模型资源异常：{}", diagnostic(exc)))
            doll.layers.clear()
    for key, doll in project.dolls.items():
        if doll.parent:
            project.dolls[doll.parent].children.append(key)
    return project
