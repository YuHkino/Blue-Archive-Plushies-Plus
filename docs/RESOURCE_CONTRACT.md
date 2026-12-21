# Mod 侧资源接口现状（dev.21）

[入口](../AGENTS.md) · [变更记录](RESOURCE_CHANGELOG.md) · [平台矩阵](COMPATIBILITY.md)

**范围：** 这是 `9ab330c` 的读取、生成、校验行为清单，供双方审计。不是已达成的共享 Schema。当前没有双方约定的资源格式版本字段；Mod 版本、网络协议号、原版 pack_format 不能替代它。禁止仅凭本文改写 Studio 格式。

以下以 [src/main/resources](../src/main/resources) 为根，NS = `blue_archive_plushies_plus`，A = `assets/<NS>`，D = `data/<NS>`。`id` 指款式路径，不是单只娃娃 UUID。JSON 使用 UTF-8。

## 内置配置

[bapp/](../src/main/resources/bapp) 由 Java 从类路径读取，不是可由普通资源包热增注册项的目录。保持键名、顺序及语义，客户端和服务端用同一构建。

| 文件 | 现行结构与读取者 | 维护要求 |
|---|---|---|
| `plushies.json` | `id → 来源路径字符串`。Bapp 取键注册同名方块和物品；导入器使用值。 | 34 款。普通源为主包 `assets/minecraft/models/item/totem_of_undying/<值>.json`；`classic/` 前缀改读独立星野包 `assets/minecraft/models/item/<去前缀值>.json`。不要重命名既有键。 |
| `colors.json` | `id → 六位 RGB 十六进制字符串`，无 #。 | Bapp 运行时有缺色回退，成品校验仍要求每款显式给色。 |
| `buffs.json` | 基础 id → `effect`、`amplifier`、可选 `variants` 字符串数组。 | 每个 id 恰好作为基础款或变体出现一次。原版有益效果，等级参数 0。HeldBuffs 按首次出现顺序去重，当前界面/校验上限 14。推荐不等于强制绑定。 |
| `materials.json` | 仅特殊 id → 材质层名 → 纹理槽数组；`koyuki-ice` 的 `translucent` 为 `["#2","#3"]`。 | 离线按面拆分，主体 cutout；客户端按层名注册。只有额外透明层已接通。新层必须联改导入、烘焙注册、渲染及验证。 |

## 从源到成品

- [import_plush.py](../scripts/import_plush.py) 读取两份本地 ZIP，保留 display，修复特例并输出 A 下 `blockstates/<id>.json`、`models/block/<id>.json`、可选 `models/block/layers/<id>/<层>.json`、`models/item/<id>.json` 和 `textures/block/plush/<文件名>.png`。物品走 `minecraft:builtin/entity` 和正面 GUI 光照。注意同名纹理覆盖风险，复查 [修复规则](../scripts/plush_model_repairs.py)。不要把生成的几何当唯一源文件。
- A 下 `lang/{zh_cn,en_us,ja_jp,ko_kr}.json` 都要有 `<NS>.doll.<id>` 短名，导入器生成 `block.<NS>.<id>`。四语键、占位符数量及含义一致。学院分组仍在 HandbookRoster，非配置字段。
- [models](../models) 中 `sewing_station.json` 与同名 bbmodel 供 `import_station.py` 使用；`tablet_models.py` 写 `schale_tablet.bbmodel`、`gift_box.bbmodel` 及对应成品。平板仍用 `plush_handbook`，旧 `plush_handbook.bbmodel` 不是现行源。脚本会写文件，先比对作者保存的最新版，避免覆盖手工编辑。
- D 下 `recipe/`、`advancement/recipes/`、`loot_table/`、`advancement/companions/` 和 `tags/item/plushies.json` 分别涉及工作台配方、解锁、掉落、进度及物品标签。新增款式要核对标签、收集进度和四语。缝纫机成本与行为在 SewingRecipes / SewingMenu 等 Java 代码中，不能仅改配方 JSON。
- 改动后按 [构建说明](development.md) 检查成品、语言、材质与原包几何，检查 Git 差异和旧 ID；录音与原包不入库。普通构建不要求重新生成。

## 可选语音接口

`Feedback.reload` 从资源管理器读 `A/voices/<id>.json`，每款一份。现有键 `chat/hold/release/rescue` 的值为声音事件路径字符串数组（不含命名空间或 .ogg），关联 `A/sounds.json` 与 `A/sounds/<路径>.ogg`。缺少池子可静默，不影响游戏逻辑。没有逐句语义、字幕或情景字段。

区分运行时与本地打包输入：[voice_pack.py](../scripts/voice_pack.py) 读角色 → 四个非空池 → 相对文件路径，限制在选择文件目录内、上级文件夹同角色，单声道 24 kHz Vorbis，时长严格介于 0.3 与 12 秒，事件键唯一。脚本有变体映射，不代表未来统一命名规则。

## 双方待定

先交换各自的审计结果与示例，再确定配置定义归属、版本标识、验证规则及错误处理、默认值、增量扩展、旧包读取、迁移/回退和目标平台映射。以同一组正反样例对照验证。未达成共识前维持旧读取，不能要求 Studio 先转换才能构建。仅开放维护者确需管理的参数，不把联机权限、去重等安全判定交给资源配置。
