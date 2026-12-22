# Mod 侧资源接口现状（dev.22）

[入口](../AGENTS.md) · [变更记录](RESOURCE_CHANGELOG.md) · [平台矩阵](COMPATIBILITY.md)

本文描述基于 `f7f3ec7` 的 dev.22 工作区接口。用户已批准 Studio MR-01 至 MR-09 对应的本体扩展。新增 `bapp/format.json` 的 `resource_schema` 为整数 `1`，仅标记本体资源结构。Studio 尚未完成往返验证，不能据此宣称工具兼容。Mod 版本、网络协议号和原版 pack_format 分别维护。

以下以 [src/main/resources](../src/main/resources) 为根，NS = `blue_archive_plushies_plus`，A = `assets/<NS>`，D = `data/<NS>`。`id` 指款式路径，不是单只娃娃 UUID。JSON 使用 UTF-8。

## 内置配置

[bapp/](../src/main/resources/bapp) 由 Java 从类路径读取，不是可由普通资源包热增注册项的目录。保持键名、顺序及语义，客户端和服务端用同一构建。

| 文件 | 现行结构与读取者 | 维护要求 |
|---|---|---|
| `plushies.json` | `id → 来源路径字符串`。Bapp 取键注册同名方块和物品；导入器使用值。 | 34 款。普通源为主包 `assets/minecraft/models/item/totem_of_undying/<值>.json`；`classic/` 前缀改读独立星野包 `assets/minecraft/models/item/<去前缀值>.json`。不要重命名既有键。 |
| `colors.json` | `id → 六位 RGB 十六进制字符串`，无 #。 | Bapp 运行时有缺色回退，成品校验仍要求每款显式给色。 |
| `buffs.json` | 基础 id → `effect`、`amplifier`、可选 `variants` 字符串数组。 | 每个 id 恰好作为基础款或变体出现一次。推荐效果在允许池内，等级参数 0。变体关系以此表为准，不从 ID 前缀推断。 |
| `materials.json` | 仅特殊 id → 材质层名 → 纹理槽数组；`koyuki-ice` 的 `translucent` 为 `["#2","#3"]`。 | 离线按面拆分，主体 cutout；客户端按层名注册。只有额外透明层已接通。新层必须联改导入、烘焙注册、渲染及验证。 |
| `format.json` | `{"resource_schema":1}` | 无文件支持旧布局。显式 null 或未知版本校验失败。 |
| `effects.json` | 原版效果 ID 数组，顺序即按钮顺序。 | schema 1 必须提供，保留 dev.21 的 14 项及顺序。移除某效果的最后一条推荐不会删除该选项。旧布局缺文件时按 buffs 首次出现顺序回退。 |
| `schools.json` | 基础 id → `abydos/gehenna/millennium/arius/other`。 | 变体继承基础款，新基础款未指定为 other。整表缺失沿用旧学院映射。学院集合本轮不扩充。 |
| `speakers.json` | 款式 id → 录音选择中的说话人键，例如 `{"beena":"hina"}`。 | 本地打包读取，逐事件继承，见语音段。运行时仍读 voices 清单。 |

## 从源到成品

- [import_plush.py](../scripts/import_plush.py) 支持本地散装模型和旧双 ZIP 混用，保留 display，修复特例并输出 A 下 `blockstates/<id>.json`、`models/block/<id>.json`、可选 `models/block/layers/<id>/<层>.json`、`models/item/<id>.json` 和 `textures/block/plush/<文件名>.png`。物品走 `minecraft:builtin/entity` 和正面 GUI 光照。复查 [修复规则](../scripts/plush_model_repairs.py)。不要把生成的几何当唯一源文件。
- A 下 `lang/{zh_cn,en_us,ja_jp,ko_kr}.json` 都要有 `<NS>.doll.<id>` 短名，导入器仅补缺失的 `block.<NS>.<id>`，保留已有翻译。四语键、占位符数量及含义一致。学院分组读取 schools 表。
- [models](../models) 中 `sewing_station.json` 与同名 bbmodel 供 `import_station.py` 使用；`tablet_models.py` 写 `schale_tablet.bbmodel`、`gift_box.bbmodel` 及对应成品。平板仍用 `plush_handbook`，旧 `plush_handbook.bbmodel` 不是现行源。脚本会写文件，先比对作者保存的最新版，避免覆盖手工编辑。
- D 下 `recipe/`、`advancement/recipes/`、`loot_table/`、`advancement/companions/` 和 `tags/item/plushies.json` 分别涉及工作台配方、解锁、掉落、进度及物品标签。新增款式要核对标签、收集进度和四语。缝制成本读 D 下 `sewing.json`，学习、强化、充能规则仍由 Java 处理。
- 改动后按 [构建说明](development.md) 检查成品、语言、材质与原包几何，检查 Git 差异和旧 ID；录音与原包不入库。普通构建不要求重新生成。

## 可选语音接口

`Feedback.reload` 从资源管理器读 `A/voices/<id>.json`，每款一份。现有键 `chat/hold/release/rescue` 的值为声音事件路径字符串数组（不含命名空间或 .ogg），关联 `A/sounds.json` 与 `A/sounds/<路径>.ogg`。缺少池子可静默，不影响游戏逻辑。没有逐句语义、字幕或情景字段。

区分运行时与本地打包输入。[voice_pack.py](../scripts/voice_pack.py) 读说话人 → 非空事件池 → 相对文件路径，限制在选择文件目录内、上级文件夹同说话人，单声道 24 kHz Vorbis，时长严格介于 0.3 与 12 秒，事件键唯一。有 speakers 表时，每个事件依次选择本款、显式说话人、基础款、基础款说话人，均无内容则静默。无 speakers 表时保留旧前缀映射与 beena 特例，并要求四池齐全。没有新增运行时语音事件、字幕或角色录音。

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

每份成本恰为两个材料项，分别且只能指定 item 或 tag，count 为 1–64 整数。overrides 的键必须是已注册款式，值结构同 default。按完整款式 ID 匹配，不自动继承基础款成本。未知字段、重复键、未知物品、空标签与 AIR 均拒绝。每项最多解析 1024 个候选，覆盖最多 1000 款、覆盖候选总数最多 100000。重叠标签通过统一分配计划扣除，不能重复计算同一物品。

服务端启动读取，缺文件保留羊毛×2、线×4。非法启动配置阻止启动，运行中非法重载保留上一份快照并记日志。有效数据重载发布新快照、关闭旧价格菜单并同步客户端与 JEI。客户端价格只用于展示，制作与过期请求始终由服务端校验。强化、充能和纸样成本不在此表内。

## 校验与兼容边界

[resource_rules.py](../scripts/resource_rules.py) 提供 `validate(read)`，read 接受资源根相对路径，返回 bytes 或 None。仅解析数据，不执行被选项目脚本。它检查结构、家族覆盖、保留 ID、效果顺序、主题色、标签与成本语法。实际物品/标签存在性由游戏注册表校验，成品语言、模型及几何由 [verify.py](../scripts/verify.py) 检查。正反样例见 [test_resources.py](../scripts/test_resources.py)。

[dev21.json](../scripts/compat/dev21.json) 固定保护已发布的 34 个 ID 和效果顺序。禁止新增款式占用工作站、纸样、礼盒、胸针和平板 ID。目录最多 1000 款。本轮没有 ID 退役、改名或存档迁移器。平板伙伴/邮件按 64/128 条分批请求，服务端保留完整记录。完整兼容性与回退注意事项见 [接口变更](RESOURCE_CHANGELOG.md)。
