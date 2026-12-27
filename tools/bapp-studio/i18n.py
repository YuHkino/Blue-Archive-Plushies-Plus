"""Studio UI text. Project values (including four-language names) are never translated here."""
from dataclasses import dataclass

LANGUAGES = {"zh_cn": "简体中文", "en_us": "English"}
EN = {
    "编辑角色": "Edit",
    "＋ 新增角色": "+ New",
    "内容工作区": "Content workspace",
    "内容快照 · 只读": "Content snapshot · Read only",
    "上次保存中断，请先恢复": "Recover the interrupted save first",
    "内容协议不完全兼容，详见“内容兼容性”": "Content protocol not fully supported. See Content compatibility",
    "无法浏览此内容：{}": "Cannot browse this content: {}",
    "打开项目": "Open project",
    "选择项目目录  Ctrl+O": "Choose project folder  Ctrl+O",
    "切换项目  Ctrl+O": "Switch project  Ctrl+O",
    "只读模式": "Read-only",
    "重新加载": "Reload",
    "从磁盘重读  F5": "Reload from disk  F5",
    "检查资源": "Check assets",
    "角色目录": "Characters",
    "搜索名称、ID 或来源": "Search name, ID or source",
    "全部": "All",
    "基础款": "Base",
    "变体": "Variants",
    "变体款": "Variant",
    "没有匹配的角色": "No matching characters",
    "选择角色": "Select a character",
    "未选择角色": "No character selected",
    "三维模型": "3D model",
    "原始贴图": "Texture",
    "斜视": "Angle",
    "正面": "Front",
    "侧面": "Side",
    "背面": "Back",
    "缩小": "Zoom out",
    "放大": "Zoom in",
    "适应窗口 · 双击复位": "Fit to view · Double-click to reset",
    "角色属性": "Properties",
    "资源文件": "Files",
    "尚未加载": "Not loaded",
    "关闭": "Close",
    "复制": "Copy",
    "选择 BAPP 项目根目录": "Select a BAPP project root",
    "当前仍显示上次读取的快照。": "Showing the last successfully loaded snapshot.",
    "请重新选择项目根目录。": "Select a valid project root.",
    "未能载入项目": "Could not load project",
    "读取失败 · 未更新": "Load failed · Not updated",
    "●  文件已变化 · 按 F5 重新加载": "●  Files changed · Press F5 to reload",
    "●  {} 项待检查": "●  Issues: {}",
    "●  资源索引正常": "●  Assets indexed",
    "资源检查 · {}": "Asset check · {}",
    "{} 项异常": "Issues: {}",
    "未发现异常": "No issues found",
    "{} 款角色   /   {} 个变体   /   {} 张贴图": "Characters: {}   /   Variants: {}   /   Textures: {}",
    "已核对目录、四语名称、标签、模型与纹理引用，并解码 PNG。":
        "Checked the catalogue, names in four languages, tags, model and texture references, and PNG decoding.",
    "仅基础资源检查，不包含游戏注册表、语音包、构建或客户端视觉验收。":
        "Basic checks only. Game registries, voice packs, builds and in-game visuals are not tested.",
    "展开 / 折叠变体": "Expand / collapse variants",
    "模型元素": "Elements",
    "模型面": "Faces",
    "纹理槽": "Slots",
    "材质层": "Layers",
    "三维模型预览 · 拖动旋转，滚轮缩放，双击复位":
        "3D model preview · Drag to rotate, scroll to zoom, double-click to reset",
    "三维预览 · 左键旋转，右键或中键平移，滚轮缩放，双击复位":
        "3D preview · Left drag to orbit, right or middle drag to pan, scroll to zoom, double-click to reset",
    "无法初始化 OpenGL 三维预览": "Unable to initialize the OpenGL 3D preview",
    "动作预览支持根轨道和已核验部件轨道，单次播放结束后回到静止模型":
        "Preview supports root and verified part tracks. One-shot playback returns to the rest model."
        "\nInvalid actions are excluded. Model binding errors are listed below.",
    "Minecraft JSON 三维模型预览 · 拖动旋转，滚轮缩放，双击复位":
        "Minecraft JSON 3D model preview · Drag to rotate, scroll to zoom, double-click to reset",
    "贴图不可用：{}": "Texture unavailable: {}",
    "无法投影：{}": "Projection unavailable: {}",
    "无动作": "No action",
    "动作不可用：{}": "Action unavailable · {}",
    "播放动作": "Play action",
    "停止动作": "Stop action",
    "动作预览为近似根轨道，不代表游戏内最终渲染":
        "Action preview approximates the root track and is not the final in-game render",
    "角色资源": "Character assets",
    "相对于 src/main/resources · 点击复制完整路径": "Relative to src/main/resources · Copy full path",
    "基础信息": "Overview",
    "角色 ID": "ID",
    "模型来源": "Source",
    "主题色": "Color",
    "推荐强化": "Buff",
    "多语言名称": "Localized names",
    "纹理与材质": "Textures and materials",
    "渲染层": "Layers",
    "继承自基础款": "Inherits from",
    "关联变体": "Related variants",
    "未知分支": "Unknown branch",
    "未识别 Git 分支": "Git branch unavailable",
    "未知版本": "Unknown version",
    "路径超出项目范围：{}": "Path outside project: {}",
    "重复键 {}": "Duplicate key: {}",
    "文件超过 8 MB 浏览限制": "File exceeds the 8 MB limit",
    "需要 JSON 对象": "Expected a JSON object",
    "未找到 BAPP 的 NeoForge 模组声明": "BAPP NeoForge metadata not found",
    "未知或未核验的 Minecraft / NeoForge 目标，不能按当前布局浏览":
        "Unknown or unverified Minecraft / NeoForge target. This layout is not supported.",
    "方块状态引用与 ID 不符": "Blockstate reference does not match the ID",
    "检查物品 parent、gui_light 或 display.head": "Check item parent, gui_light and display.head",
    "非法纹理引用 #{}：{}": "Invalid texture reference #{}: {}",
    "缺失贴图：{}": "Missing texture: {}",
    "不支持的材质类型": "Unsupported material type",
    "半透明槽为空、重复或格式错误": "Empty, duplicate or invalid translucent slots",
    "{} 层纹理或渲染类型不一致": "Inconsistent textures or render type in layer {}",
    "模型为空或超过浏览限制": "Empty model or too many elements",
    "元素坐标超出范围": "Element coordinates out of range",
    "纹理槽不存在：{}": "Missing texture slot: {}",
    "{} 与 materials.json 指定的槽不符": "{} does not match the slots in materials.json",
    "plushies.json 为空或含非法角色 ID": "Empty catalogue or invalid ID in plushies.json",
    "plushies.json 模型来源必须为非空字符串": "Model sources in plushies.json must be non-empty strings",
    "tags/item/plushies.json 与目录成员不一致": "tags/item/plushies.json does not match the catalogue",
    "buffs.json 基础款无效：{}": "Invalid base in buffs.json: {}",
    "{} 的 variants 应为数组": "Expected a variants array for {}",
    "buffs.json 变体重复、嵌套或不存在：{}": "Duplicate, nested or missing variant in buffs.json: {}",
    "materials.json 引用了目录外的款式": "Unknown character in materials.json",
    "colors.json 缺失或颜色无效": "Missing or invalid color in colors.json",
    "buffs.json 推荐效果或等级异常": "Invalid recommendation or level in buffs.json",
    "{}.json 缺少 {}{}": "{}.json is missing {}{}",
    "模型资源异常：{}": "Model error: {}",
    "无效或过大的 PNG：{}": "Invalid or oversized PNG: {}",
    "PNG 无法解码：{}": "Could not decode PNG: {}",
    "没有可显示的模型面": "No visible model faces",
    "无效 UV": "Invalid UV",
    "按 Ctrl+O 打开内容快照或工作区": "Ctrl+O: open a snapshot or workspace",
    "此工程超出旧编辑器支持范围，只读。请打开 BAPP Content 快照。": "Unsupported legacy project. Read only. Open a BAPP Content snapshot instead.",
    "{}：{}": "{}: {}",
}


@dataclass(frozen=True)
class Message:
    """Defer formatting diagnostics until display so a language switch needs no disk reload."""
    source: str
    args: tuple = ()

    def __str__(self):
        return translate("zh_cn", self)


def msg(source, *args):
    return Message(source, args)


def translate(language, source, *args):
    if isinstance(source, Message):
        source, args = source.source, source.args
    template = EN.get(source, source) if language == "en_us" else source
    if not args:
        return template
    return template.format(*(translate(language, a) if isinstance(a, Message) else a for a in args))


def diagnostic(exc):
    if len(exc.args) == 1 and isinstance(exc.args[0], Message):
        return exc.args[0]
    return str(exc)
