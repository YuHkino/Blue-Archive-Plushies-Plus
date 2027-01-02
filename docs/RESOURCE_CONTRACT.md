# Mod 侧资源接口现状（Beta.6）

独立内容源及工具兼容策略见 [Studio 协议](STUDIO_CONTENT.md)。以下路径仅描述当前运行时映射，不能作为编辑器的新工作区格式。

[入口](../AGENTS.md) · [变更记录](RESOURCE_CHANGELOG.md) · [平台矩阵](COMPATIBILITY.md)

本文记录 Beta.4 接口，延续 dev.26.3 资源及动作约定。用户已批准 Studio MR-01 至 MR-09 对应的本体扩展，并确认遥香、莉音两套开发者动作可以分发。`bapp/format.json` 的 `resource_schema` 为整数 `1`，仅标记本体资源结构。Studio beta.2 已完成部分现有资源编辑的保留与重构建检查，完整动作编辑往返尚未支持，不能据此宣称全面兼容，见[联调记录](dev263-validation.md)。Mod 版本、网络协议号和原版 pack_format 分别维护。

以下以 [src/main/resources](../src/main/resources) 为根，NS = `blue_archive_plushies_plus`，A = `assets/<NS>`，D = `data/<NS>`。`id` 指款式路径，不是单只娃娃 UUID。JSON 使用 UTF-8。

## 内置配置

[bapp/](../src/main/resources/bapp) 由 Java 从类路径读取，不是可由普通资源包热增注册项的目录。保持键名、顺序及语义，客户端和服务端用同一构建。

| 文件 | 现行结构与读取者 | 维护要求 |
|---|---|---|
| `plushies.json` | `id → 来源路径字符串`。Bapp 取键注册同名方块和物品；导入器使用值。 | 34 款。普通源为主包 `assets/minecraft/models/item/totem_of_undying/<值>.json`；`classic/` 前缀改读独立星野包 `assets/minecraft/models/item/<去前缀值>.json`。不要重命名既有键。 |
| `colors.json` | `id → 六位 RGB 十六进制字符串`，无 #。 | Bapp 运行时有缺色回退，成品校验仍要求每款显式给色。 |
| `buffs.json` | 基础 id → `effect`、`amplifier`、可选 `variants` 字符串数组、`student` 名册归属。 | 每个 id 恰好作为基础款或变体出现一次。推荐效果在允许池内，等级参数 0。变体关系以此表为准，不从 ID 前缀推断。 |
| `variant_unlocks.json` | 独立 v1/v2/v3，按变体 ID 指定纸样条件。 | 见[解锁规则](#变体纸样)；和学生、增益继承分开。 |
| `materials.json` | 仅特殊 id → 材质层名 → 纹理槽数组；`koyuki-ice` 的 `translucent` 为 `["#2","#3"]`。 | 离线按面拆分，主体 cutout；客户端按层名注册。只有额外透明层已接通。新层必须联改导入、烘焙注册、渲染及验证。 |
| `format.json` | `{"resource_schema":1}` | 无文件支持旧布局。显式 null 或未知版本校验失败。 |
| `effects.json` | 原版效果 ID 数组，顺序即按钮顺序。 | schema 1 必须提供，保留 dev.21 的 14 项及顺序。移除某效果的最后一条推荐不会删除该选项。旧布局缺文件时按 buffs 首次出现顺序回退。 |
| `schools.json` | 基础款 ID → 已定义的学院 ID | 变体继承基础款，未指定为 other。整表缺失沿用旧学院映射。 |
| `academy_defaults.json` 与可选的 `academies.json` | 本体内置定义和内容扩展 | 见 [MR-12 学院扩展](STUDIO_ACADEMIES.md)。筛选项 any 不可分配。 |
| `speakers.json` | 款式 id → 录音选择中的说话人键，例如 `{"beena":"hina"}`。 | 本地打包读取，逐事件继承，见语音段。运行时仍读 voices 清单。 |

## 从源到成品

- [import_plush.py](../scripts/import_plush.py) 支持本地散装模型和旧双 ZIP 混用，保留 display，修复特例并输出 A 下 `blockstates/<id>.json`、`models/block/<id>.json`、可选 `models/block/layers/<id>/<层>.json`、`models/item/<id>.json` 和 `textures/block/plush/<文件名>.png`。物品走 `minecraft:builtin/entity` 和正面 GUI 光照。复查 [修复规则](../scripts/plush_model_repairs.py)。不要把生成的几何当唯一源文件。
- A 下 `lang/{zh_cn,en_us,ja_jp,ko_kr}.json` 都要有 `<NS>.doll.<id>` 短名，导入器仅补缺失的 `block.<NS>.<id>`，保留已有翻译。四语键、占位符数量及含义一致。学院分组读取 schools 表。
- [models](../models) 中 `sewing_station.json` 与同名 bbmodel 供 `import_station.py` 使用；`tablet_models.py` 写 `schale_tablet.bbmodel`、`gift_box.bbmodel` 及对应成品。平板注册、模型、物品贴图与界面底图统一用 `schale_tablet`，底图生成脚本为 `tablet_art.py`。旧实体书工程保存在 `models/archive/`，不参与构建。脚本会写文件，先比对作者保存的最新版，避免覆盖手工编辑。
- 平板主页六个入口使用 `A/textures/gui/apps/<key>.png`，按显示顺序为 `roster`、`partners`、`compose`、`office`、`goals`、`preferences`。内置图标是 120×120 RGBA 透明贴图，绘制为 40×40；不烘焙按钮底色、四语标题或未读数。可按文件单独覆盖，与手持平板模型无关。
- D 下 `recipe/`、`advancement/recipes/`、`loot_table/`、`advancement/companions/` 和 `tags/item/plushies.json` 分别涉及工作台配方、解锁、掉落、进度及物品标签。新增款式要核对标签、收集进度和四语。缝制成本读 D 下 `sewing.json`，学习、强化、充能规则仍由 Java 处理。
- 改动后按 [构建说明](development.md) 检查成品、语言、材质与原包几何，检查 Git 差异和旧 ID；录音与原包不入库。普通构建不要求重新生成。

## 可选语音接口

`Feedback.reload` 从资源管理器读 `A/voices/<id>.json`，每款一份。互动键 `chat/hold/release/rescue` 和可选自动键 `idle/encounter/eat/eat_moving` 的值为声音事件路径字符串数组（不含命名空间或 .ogg），关联 `A/sounds.json` 与 `A/sounds/<路径>.ogg`。缺少池子可静默，不影响游戏逻辑。游戏内字幕由公共 `VoiceCaptions` 按实际播放的声音路径匹配继承后的鉴赏清单，读取当前语言的 `captions`。不依赖标题或数组位置。未提供对应译文时不显示字幕。 旧四池包继续使用原互动，不以 `chat` 补闲聊。

区分运行时与本地打包输入。[voice_pack.py](../scripts/voice_pack.py) 读说话人 → 非空事件池 → 相对文件路径，限制在选择文件目录内、上级文件夹同说话人，单声道 24 kHz Vorbis，时长严格介于 0.3 与 12 秒，事件键唯一。有 speakers 表时，每个事件依次选择本款、显式说话人、基础款、基础款说话人，均无内容则静默。无 speakers 表时保留旧前缀映射与 beena 特例，并要求四池齐全。dev.32 支持独立鉴赏清单与本地打包输入，见下。

## 变体纸样

Beta.6 新增[解锁模块 v3 与 Studio 能力表](STUDIO_UNLOCKS.md)，保留 v1 和 [v2 press](handoffs/beta5-dev3.md)。unlock_events.json 由本体维护，不属于角色快照。下表描述出厂 v1。

[清单](../src/main/resources/bapp/variant_unlocks.json)是本体构建输入，不是运行时数据包。根为 `{"version":1,"rules":{}}`，键是 buffs 里 variants 或 student 所关联的款式 ID。每条只允许 trigger 和对应参数；重复键由构建工具拒绝。普通基础款仍消耗一张空白纸样。新增子款缺少条目时，variants 默认 dance，独立 student 默认 paper；现有八款均已显式声明。历史工程可缺整表，dev.3 的成品必须带表。仅开放款能新发现，事件解锁的本体也须开放。

|trigger|参数|实际条件|
|---|---|---|
|paper|无|空白纸样，不走事件|
|dance|无|主手空，音乐节拍有效时开始按压放置的本体|
|snow|无|玩家处于细雪中，主手空按压本体|
|offhand|item：完整原版物品 ID，非空气|主手空按压本体，副手持指定物品，不消耗|
|minecart|无|手持本体乘矿车|
|biomes|count：1–32 整数|手持本体累计到访不同群系，按注册 ID 去重|
|explosion|radius：1–32 整数|手持本体，距爆炸中心不超过指定格数，无需受伤|

手持检查主副手，不含背包、头戴。群系与矿车每秒检查一次；群系在玩家原纸样数据下暂存 `biomes/<款式>`，解锁后删除。旧 `doll/<款式>` 不回收。提示按 trigger 翻译，缝纫台、平板、JEI 共用。改规则后双端同步升级；有效规则（含基础款与参数）参与平板目录指纹。编辑器不认识本表时保留原文件，不能从展示文字反推规则。新增普通角色无需编辑此表。

## dev.32 学生资料与语音鉴赏

沿用资源 schema 1；两个可选清单各自使用整数 `version: 1`。客户端首次查看时读取，重新加载资源后缓存失效。相同路径以高优先级资源包的**整份文件**为准；下述继承指不同款式间的关系，不是同路径多包合并。清单及运行时播放池按 UTF-8 读取，每文件最多 128 KiB。`remove`、`syncPools` 若存在须为布尔值；只能移除实际继承的条目。此处不读写玩家档案、编号、羁绊、昵称或交易凭据。

- 家族默认由 `buffs.json` 的 variants 指定。已独立制作的外观可在自己的行设置 `"student":"hina"`（如 beena），共享名册、学院、资料、鉴赏家族，不改变自己的纸样/增益及已收集标记。关联限一层，目标须保留独立基础行；不链式引用、不自指，源不再拥有 variants。隐藏或退役不删除资料。封存基础款前应让保留的款式脱离引用并复制仍需使用的资料。说话人映射本身不授予学生身份。
- 两类清单分别选择继承策略：缺文件继承基础款，`mode: "replace"`（默认）独立，空数组明确清空，`mode: "extend"` 按条目 id 合并。相同 id 整条替换并保留位置，新增追加，`{"id":"…","remove":true}` 移除继承条目。顺序即显示顺序，需完整重排时输出 replace。清单间的条目 id 不要求全局唯一；同一数组不得重复，禁止按行号关联音频或翻译。
- `A/profiles/<id>.json`：`fields` 最多 16 行，`sections` 最多 12 段；条目为 `{id,label,value}`，后两项引用四语语言键。样例：[日奈](../src/main/resources/assets/blue_archive_plushies_plus/profiles/hina.json)、[Beena](../src/main/resources/assets/blue_archive_plushies_plus/profiles/beena.json)。当前 26 份基础资料使用 `club/job/year/age/birthday/height/hobby` 及 `story/sensei`，见[核对索引](STUDENT_SOURCES.md)。这是内容约定，不是解析器白名单。8 个变体暂时不追加款式介绍；缺文件或只声明 extend 时均显示本体资料。编辑器应保留继承关系，不把合并结果复制成独立文件。姓名只取款式的当前语言名，学院复用名册。不要额外生成外文姓名。
- `A/voice_library/<id>.json`：`entries` 输入与合并后均最多 30 条。说话人由声音事件确定，不按文件名猜测。条目示意（仅为格式样例）：

```json
{
  "version": 1,
  "mode": "extend",
  "entries": [{
    "id": "welcome",
    "category": "chat",
    "sound": "voice/demo/welcome",
    "captions": {"zh_cn":"欢迎！","en_us":"Welcome!","ja_jp":"ようこそ！","ko_kr":"어서 오세요!"}
  }]
}
```

`sound` 最长 192 个小写 ASCII 字符（字母、数字、`_-.` 和 `/`），不允许空路径段、单独的 `.` 段或任何连续两点 `..`。它是模组内的单一事件路径，不含命名空间、扩展名；只绑定一个确定音频，拒绝随机池、重复声音和缺文件。可选 `title` 为四语键；缺省按分类自动编号。分类为互动或自动池键之一，或自定义四语键（默认仅鉴赏）。ID、分类及语言键用小写 ASCII 字母、数字、点、短横线、下划线，最长 160。译文是每语言一条纯文本，限 240 个 UTF-16 单元，建议一两句。仅显示当前语言，旧包缺译不借用其他台词。无清单的旧包按可用池交替取样、去重、限 30，不改互动池。无录音仍可看资料。收集解锁是客户端展示规则，不是资源访问控制。

**生成播放池**：本地打包时，只有本款清单显式设置 `syncPools: true` 才用合并后的条目整体替换本款原池，不逐池补缺。同步后无可播放条目时写入 `{}`，避免回落至低优先级池。无效池文件按款整体拒绝。先按上述规则继承、移除或替换条目，再按 `category` 归入同名池。可选 `"triggers":["idle","encounter"]` 让同一条目额外参与自动播放，鉴赏仍只计一次。数组只允许四个自动键，不得重复或等于本条分类。替换继承条目时须重写要保留的 triggers。未开启同步时沿用原录音选择逻辑，不继承基础款的同步开关。客户端只从 `voices/<id>.json` 取播放池，不执行鉴赏清单中的 triggers。

`idle` 用于随行闲聊，`encounter` 用于附近出现可见敌怪。完成进食时先按主手、副手、头部依次查找 `eat`；都没有且玩家正在水平移动时才按相同顺序查找 `eat_moving`。中断进食不触发。

**Studio 工作流**：保留未知字段、条目 ID 和顺序。编辑共享条目时提示受影响的变体；替换音频后重新核对译文；删除前检查所有引用。录音原件、译文草稿、审核状态和来源保留在本地项目，不能混入公共 JAR。旧工具不能保真时应拒绝破坏性导出。导出资料时同步四语 lang；鉴赏可直接导出资源包，也可在本地选择文件旁写同名 `<stem>.library.json`，其根是款式 ID → 上述清单。音频需在本地选择中声明一次，多款可引用同一资源。验证命令见[开发说明](development.md)。

## 散装模型与导入安全

可选 `models/plush_sources.json` 按 id 覆盖来源。例如 `{"shiroko":{"type":"local_model","model":"shiroko/model.json","textures":"shiroko/textures"}}`。model 和 textures 均相对 `models/sources/`，模型仍使用原版 textures、display、elements。纹理键 `minecraft:foo/bar` 对应纹理根下 `foo/bar.png`。路径必须在源根内，拒绝绝对路径、反斜杠、`..` 和越界符号链接。

未覆盖的款式继续读取双 ZIP，全部覆盖时无需 ZIP。默认仅预检列出变更，`--apply` 才写入。缺文件、同名不同内容的贴图、已有成品模型与源不一致均拒绝写入，维护者需审查源和手工修改。写入前预检全部输出，写入中检测旧内容并在普通异常时回退已写项。进程被强杀或断电的原子恢复未实现，操作前保留备份。标签仅补缺失 ID，不静默删除额外项。常规构建直接使用成品，不执行导入。

## 自定义缝制材料

数据包路径为 `data/blue_archive_plushies_plus/sewing.json`，版本和默认文件如下。

```json
{
  "version": 1,
  "default": [{"tag":"minecraft:wool","count":2},{"item":"minecraft:string","count":4}],
  "overrides": {}
}
```

每份成本恰为两个材料项，分别且只能指定 item 或 tag，count 为 1–64 整数。overrides 的键必须是已注册款式，值结构同 default。按完整款式 ID 匹配，不自动继承基础款成本。未知字段、重复键、未知物品、空标签、AIR 和任何 PlushItem 均拒绝；材料标签只要含一只娃娃就整项拒绝。离线工具仅能检查直接 ID 与本体 plushies 标签，其他标签以服务端解析为准。每项最多解析 1024 个候选，覆盖最多 1000 款、覆盖候选总数最多 100000。重叠标签通过统一分配计划扣除，不能重复计算同一物品。

服务端启动读取，缺文件保留羊毛×2、线×4。非法启动配置阻止启动，运行中非法重载保留上一份快照并记日志。有效数据重载发布新快照、关闭旧价格菜单并同步客户端与 JEI。客户端价格只用于展示，制作与过期请求始终由服务端校验。强化、充能和纸样成本不在此表内。

## dev.31 角色生命周期

普通和伙伴共用同一款式、模型、注册键和单只配方。Studio 不应拆出第二个 ID、写入 `:plain`、生成实例 UUID 或按批量放大成本。批量上限、登记与身份迁移属于运行时行为。两端按注册顺序、状态及修订生成平板协议指纹；发布时应同步更新。

[生命周期表](../src/main/resources/bapp/lifecycle.json) 的 `version: 1` 独立于资源 schema。键为永久物品及方块 ID，值至少包含 `state`、正整数 `revision`。Studio 应保存未知字段、款式顺序和原始 ID；不识别本表时应阻止破坏性导出，不能用当前名册重建历史。注册表仅在模组启动时构建，不支持热增删。现有 34 款均为 active。

| 状态 | plushies.json | 获取与存档行为 |
|---|---|---|
| active | 必须存在 | 正常开放。新 ID 同时加入表，从 revision 1 开始。 |
| hidden | 保留 | 暂停展示和制作，保留原件与模型，可恢复。 |
| retired | 保留 | 永久退役，不再作为新款开放，可转封存。 |
| legacy | 必须移出 | 保留原 ID 和数据，构建生成通用封存方块状态及物品显示，不需要原模型。不可复用。 |

- 普通 variants 和事件解锁款要求开放基础款；student 关联的独立纸样（如 Beena）允许基础款隐藏，但不能删除其资料依赖。见[生命周期编辑](STUDIO_LIFECYCLE.md)。新增变体按纸样规则发现，不因升级批量修改玩家解锁。收藏进度只计开放款，原有达标记录不回收。
- 封存时同步移除原模型、物品 JSON、方块状态、颜色、推荐、材质、名称、动作目标与成本等过期引用；共享贴图先查引用。保留保护标签内的历史 ID。`legacy_parcel` 为内部模型保留名。没有补偿券、批量销毁或直接操作外部仓库。
- 模型/贴图修正不改 ID；调整 `revision`，复核展示参数、部件映射、动作指纹、材质和四语。应用时以新资源重绘，不在每只娃娃上保存模型副本。构建校验之外，成品脚本按方块状态、物品模型、主模型及其引用的贴图检查修订；指定 `--previous-jar` 时也会比较材质配置、附加层模型及其引用的贴图；动作仍需单独验证。
- [历史基线](../scripts/compat/roles.json) 与 [dev.21 锁](../scripts/compat/dev21.json) 由本体维护，禁止 Studio 改写。在更新基线前执行 `python -B scripts/role_history.py --previous-jar <上一版成品>`，人工核对输出的增量，再将审核通过的新增 ID、修订、视觉指纹与终态纳入基线。使用 `--check --previous-jar <上一版成品>` 复验；打包时 Gradle 核对 ID、状态和修订，成品校验另核对视觉指纹。不可删历史键或用生成器掩盖未审核的同 ID 换角。语义身份不能仅靠模型指纹判定。
- 回退必须使用升级前世界及配套模组。旧版 Studio 尚未联调。测试入口见[开发验证](development.md)。

## 校验与兼容边界

动作资源另见下节，与既有角色资源结构版本分别维护。

[resource_rules.py](../scripts/resource_rules.py) 提供 `validate(read)`，read 接受资源根相对路径，返回 bytes 或 None。仅解析数据，不执行被选项目脚本。它检查结构、家族覆盖、保留 ID、效果顺序、主题色、标签与成本语法。实际物品/标签存在性由游戏注册表校验，成品语言、模型及几何由 [verify.py](../scripts/verify.py) 检查。正反样例见 [test_resources.py](../scripts/test_resources.py)。

[dev21.json](../scripts/compat/dev21.json) 固定保护已发布的 34 个 ID 和效果顺序。禁止新增款式占用工作站、纸样、礼盒、胸针和平板 ID，以及 `bond_test_plus`、`bond_test_minus`、`action_controller` 工具 ID。目录最多 1000 款。dev.31 增加封存，不提供 ID 重命名或自动替换。平板伙伴/邮件按 64/128 条分批请求，服务端保留完整记录。完整兼容性与回退注意事项见 [接口变更](RESOURCE_CHANGELOG.md)。

## 动作轮盘与 Studio 导出入口

`dev.26-motion.1` 接通独立版本 1 的动作目录，保持 `resource_schema=1`。这是供 Studio 后续接入的本体接口，beta.2 的现有资源编辑保留检查已完成，完整动作编辑往返尚未支持，详见[联调记录](dev263-validation.md)。读取类路径中的导出文件，客户端与服务端使用同一份 Mod 构建。普通资源包或数据包目前不能热增动作，新增或修改动作后重新打包并重启。既有美术资源包仍可使用，部件动作遇到不匹配模型时停用并回退普通舞蹈，日志每个动作和款式仅记一次，资源重载后重新检查。

目录文件为 `bapp/motions.json`，例如 `{"version":1,"capacity":8,"files":["sakurono_haruka","sakurono_rio"]}`。files 按顺序列出 `bapp/motions/<id>.json`，最多 256 个。capacity 为 2–12 的整数，默认 8，只改变环上选择数。超出时最后一格打开单层滚动列表，不限制总动作数为八个。`default` 是全款共享的内置音乐舞蹈，不列入 files。

每份动作顶层包含 `version=1`、`action` 和部件动作必需的 `models`。默认目录包含已获分发许可的[遥香](../src/main/resources/bapp/motions/sakurono_haruka.json)和[莉音](../src/main/resources/bapp/motions/sakurono_rio.json)真实轨道。`bapp/test/motions` 仍保留同 ID 的独立合成测试样例，不进入成品。新增动作不需要原始 bbmodel、外部附件或录音。action 的字段如下。

| 字段 | 约定 |
|---|---|
| id | 与文件名一致的稳定 ID，1–128 个小写字母、数字、下划线或连字符，不能占用 default。 |
| targets | 非空款式 ID 数组，按完整 ID 匹配，不扩展家族。仅无 parts 的整模动作可用单独的 `"*"`。 |
| playback | `ONCE` 或 `MUSIC_LOOP`，省略为 ONCE。单次独立服务端开始刻，循环使用既有音乐源开始刻与自身时长取模。 |
| clip | `seconds` 为有限正数且不超过 120，`root` 为整模轨道，`parts` 为部件轨道数组，可为空。 |
| parts 项 | `first` 与 `end` 为从零开始、左闭右开的模型 elements 下标，按序不重叠且不得越界，`track` 为该部件轨道。最多 1024 段。 |

轨道均含三轴 `pivot` 与 `position`、`rotation`、`scale` 数组。关键帧为 `{"time":秒数,"value":{"x":数值,"y":数值,"z":数值}}`，时间非负、严格递增且不超过时长。总帧数最多 10000，文件不超过 256 KiB（UTF-8 字节），各轴绝对值不超过 4096。位移和枢轴使用模型单位，16 单位为一个方块。旋转单位为度，XYZ Euler，列向量矩阵为 `Rz * Ry * Rx`。缩放必须为正。空通道或首帧之前使用单位变换，末帧之后保持末帧，内部线性插值。每层变换为 `T(pivot + position) * Rz * Ry * Rx * S * T(-pivot)`，先部件后整模，再应用摆放朝向、半砖偏移与按压。不会叠加默认舞蹈的旋转和回弹。

models 形如 `{"haruka":"64 位小写 SHA-256"}`，值为当前 `A/models/block/<target>.json` UTF-8 字节仅将 CRLF 转为 LF 后的 SHA-256（不删除末尾换行，不调整排版或键序）。每个带部件动作的目标都必须有相符指纹。除上述换行等价情形外，模型内容或排版变化后，需复核部件映射再重导指纹。客户端检查实际资源包模型，避免同数量重排造成错绑。部件动作当前支持单层原版 elements 模型，不支持父级继承几何、自定义模型加载器或额外透明层。整模动作继续使用现有完整渲染路径与材质层。不得为了绑定通过而自动覆盖模型。

[提取脚本](../scripts/preview_motion.py) 只向标准输出导出 JSON，不修改源或导入贴图、替换模型、根组外附件。要求单个 free 格式 once 动画，同名目标根组，几何数量、顺序和整体偏移匹配，没有非零绑定旋转，每条部件路径最多一层动画子组，部件区间连续，插值为 linear。复杂动画需先评估，不能静默丢失层级或插值。Studio 后续应保留动作稳定 ID、未知字段、目录顺序和四语 `<NS>.motion.action.<id>`，在模型变更时要求重新核对绑定。通用根动作和音乐循环文件可按上述接口独立导出。

动作选择仅以 `CUSTOM_DATA` 的 `<NS>:action` 字符串随原物品保存，选择 default 时移除该键，未知或不适用动作回退默认并保留原始物品数据。服务端仅同步公开选择与临时开始刻，不发送完整物品或私人伙伴记录。放置、重载和重启均不自动开始单次动作，胸针定姿会中断单次动作。副手入口只保存设置。轮盘请求绑定 600 游戏刻（正常约 30 秒）有效的服务端票据，确认时重新检查主手控制器、目标原件、距离、建造权限和绑定权限。客户端只有展示权。

成品使用 `scripts/motion_resources.py` 校验，`scripts/test_motion.py` 覆盖样例、模型重排、非法区间和采样变换。Studio 联调还需验证导入、保留未知字段、修改、重导出、重新构建和客户端播放，不能将本体测试等同于 Studio 兼容性验收。

dev.26.2 对已声明格式补齐严格检查。目录和动作 JSON 拒绝重复键，version、capacity 及部件下标必须为整数类型，不接受字符串、布尔值或小数表示。targets 不可重复，所有向量必须显式提供 x/y/z，数值字段不接受字符串或布尔值，轨道通道必须为数组。目录和动作 JSON 嵌套最多 64 层。未知扩展字段继续可读，工具往返时应保留。合法现有动作无需迁移，曾依赖缺轴默认值或类型转换的异常文件需修正源后重新导出。共享正反例见 [motion_validation.json](../src/main/resources/bapp/test/motion_validation.json)，运行 [test_motion_validation.py](../scripts/test_motion_validation.py) 同时验证实际 Java 和 Python 读取器。
