# BAPP Studio · 角色参数与资源依赖

当前增量已支持 dev.26.3 schema 1 的基础资源受控往返，实测见 [测试计划](TEST_PLAN.md)。原始来源清单为仓库根 `models/plush_sources.json`，其 `models/sources/` 输入与原始模型一并进入冲突快照。来源清单和输入只读，不能随成品保存一起重写。通用快照包含这些输入，不将它们误放到 `src/main/resources/models/`。未知字段由局部修改保留，未知语义或规范进入只读。

Phase 0 / 9ab330c。下面的“必需”指形成可维护、可验证的完整项目，不等于 Java 在每处都会拒绝缺项。表格是审计快照，应用必须重新读取文件，不得导入本文作为第二套数据库。 本页仅为 Studio 视角的适配分析。共享 docs/RESOURCE_CONTRACT.md 及其变更记录由 Mod 维护者负责；接收情况见 [接口台账](RESOURCE_CHANGELOG.md)。

## 0. 接口版本与适用范围

本文件是当前无清单格式的观测记录，尚非跨版本可执行 Schema。字段名称、路径、语言集、材质、效果容量与源格式只约束对应版本的适配器。未来格式由 [兼容协议](COMPATIBILITY.md) 定义版本、Schema 集、读写能力、未知字段和迁移边界；变更通过 [接口台账](RESOURCE_CHANGELOG.md) 交接。未经统一审核不在现有 JSON 增加版本字段或重写为新布局。

### 跨目标的角色语义与资源归属

首选复用同一套 BAPP 字段和 ID 语义，物理文件仍是唯一数据源。逻辑视图只存在于一次项目会话中，不引入另一套通用角色文件，不在每个角色行重复写入 Minecraft 或加载器标记。

| 逻辑对象 | 共用的语义 | 需要由目标确认的部分 |
|---|---|---|
| 角色与变体 | 稳定 ID、来源、基础款关联、名称、主题色、推荐意图 | 注册命名空间、目录顺序、合法效果、变体消费方式、标签位置 |
| 模型与贴图 | 元素、面、槽、UV、PNG 和变换的可解释部分 | 源语法与目标模型编码、物品入口、展示上下文、特殊渲染通道及派生产物 |
| 多语言与声音 | 每款翻译、事件池、音频引用、授权边界 | 键生成规则、资源根、包元数据、事件与编码支持、打包命名 |
| 扩展 | 原始字节、来源位置、所属目标及反向引用 | 未识别字段或平台专用文件不跨目标套用，不在重生成时删除 |

契约描述符先定义逻辑资源和字段含义，目标规则再解析物理路径、可用编码和消费者。路径、模型组织或打包方式不同，不必复制完整 Schema；字段含义或必填规则变化则按 [兼容协议](COMPATIBILITY.md) 评估格式升级。资源索引至少区分项目根、模块、逻辑 ID、来源文件和消费目标集合。按真实构建关系区分共享输入、模块专用输入、派生输出和未知归属；不假设名称为 common 的目录必然共享，不把构建副本当作源。多个根同名时必须确认覆盖顺序及所有者。

### 主题内容与资源身份

这里的统一语义是 BAPP 跨 Minecraft 版本和加载器的约定，不是所有主题必须使用的角色格式。通用解析器可接收已验证的资源根、命名空间、槽表和规则；由 BAPP 适配器提供具体取值。不要用全局字符串替换转换命名空间。一个主题内的简短 ID 不能充当跨 Mod 主键；索引需保留所属项目与完整注册标识。现有 BAPP JSON 键和值均不改变，不增加 theme、core 或新的角色属性。

原包修复（如 hakari_atsuko 的 particle、Motors 字牌和冰层）以及 beena 语音映射只在对应主题与来源条件下解释；通用分层、音频验证不内置这些角色假设。主题专属配方和玩法只在实际有读取端时可编辑。跨版本导入限同一已支持 Mod，不能据此授权跨主题复制美术、模型、音频或专属配置。

### 跨项目比较与转换（未来能力，非当前写入承诺）

1. 独立探测源、目标的格式和环境。源始终只读，保留源快照；按稳定 ID 及逻辑资源比较新增、变更、缺失、引用冲突和仅物理路径不同。外部来源不能可靠解释时只显示原文差异。目标同 ID 不自动视为更新授权。
2. 分开报告“角色数据差异”“契约格式差异”“平台表现差异”。逐项标记可直接复用、按已审规则转换、需人工处理或禁止。即使格式相同，若目标缺少半透明渲染能力，也不得把附层直接丢弃、烘成不透明或假装等价。
3. 仅在已有明确方向的转换规则时，经源解码、公共语义映射、目标编码生成候选。未知内容若无法证明保真，则阻止受影响资源导入；保留目标已有扩展、共享引用和原始顺序。不得把源项目缺项解释为删除目标文件。未获授权音频不进入计划。
4. 显示目标写集、会影响的其他模块、不可逆差异和验证状态。重新核验源与目标指纹，走目标项目的确认、备份、事务及对应 Mod 验证。只改目标，不更改源分支。单款导入不升级全项目格式；项目迁移另走获批的迁移流程。不推断反向转换，也不处理世界存档。

## 1. 一款角色的写集

以下第 1–5 节专指当前 Minecraft 1.21.1 NeoForge 基线。记 R = [src/main/resources](../../src/main/resources)，N = `blue_archive_plushies_plus`，A = R/assets/N，D = R/data/N，x = 稳定的角色 ID（不带命名空间）。下列路径展开时替换变量。项目级事实来自 [Bapp](../../neoforge/src/main/java/dev/bapp/Bapp.java)、[HeldBuffs](../../neoforge/src/main/java/dev/bapp/HeldBuffs.java)、[导入器](../../scripts/import_plush.py) 与 [成品校验](../../scripts/verify.py)。

| 位置 / 类型 | 必要性及粒度 | 消费者和约束 |
|---|---|---|
| R/bapp/plushies.json 对象键 x | 必需，每款独立 | Bapp 只遍历键，按原顺序注册同名方块、物品，加入共享方块实体类型及创造页。非空；只追加，首款也是页签图标。 |
| 同键值 source 字符串 | 必需，工具层 | 原始包索引而非游戏模型路径；现有规则见 §3。不得当作变体父 ID。 |
| R/bapp/colors.json[x] 字符串 | 每款必填 | 六位 RGB 十六进制，无 #，新值小写。Java 缺键回退 78dafa，但 verify 要求全覆盖。用于主题粒子等，不重染 PNG。 |
| R/bapp/buffs.json[base].effect | 每个基础款必需 | 有注册的 minecraft 命名空间有益效果；按首次出现去重形成全局可选池，非角色专享。 |
| 同行 amplifier 整数 | 保存要求显式 0 | Java 缺省 0，但 verifier 直接取键；0 即 I 级，无更高等级输入。 |
| 同行 variants 字符串数组 | 可省，变体必须被引用一次 | 平面关系；所有基础键与各数组元素不重不漏恰好覆盖目录。禁止环、自指、嵌套、双父、同时为基础。顺序不由连字符决定。 |
| R/bapp/materials.json[x].translucent | 可选，每款独立 | 非空、不重复、实际被面使用的槽数组，例如 ["#2","#3"]。普通款无该条目。整个 materials 文件仍必需。 |
| A/lang/{zh_cn,en_us,ja_jp,ko_kr}.json 的 N.doll.x | 每种必填，独立短名 | 现有导入器取值，不是注册键。UTF-8 非空，拒绝重复键，不覆盖无关翻译。 |
| 同文件 block.N.x | 每种必需，派生 | 分别拼接「棉花娃娃」「 Plush」「のぬいぐるみ」「 인형」。物品沿用方块描述，花名册用 hover name 去 album.suffix，非直接读短名。已有自定义长名不匹配时展示冲突。 |
| D/tags/item/plushies.json.values | 必需，自动追加 N:x | 与目录集合完全一致，拒绝重复，保留 replace:false；白名单及成品校验使用。现有 import_plush 不生成此项。 |
| A/textures/block/plush/*.png | 每个引用必需，可共享 | 以模型纹理表为准，不能用 ID 推断；检查文件签名、实际解码、像素上限与透明通道。 |
| A/models/block/x.json | 必需，生成 | textures、elements、render_type=minecraft:cutout；必须有主体。 |
| A/models/block/layers/x/translucent.json | 有规则时必需，生成 | 独立模型，纹理表与主体相同，render_type=minecraft:translucent；多余层也会令 verify 失败。 |
| A/models/item/x.json | 必需，生成 | parent=minecraft:builtin/entity，gui_light=front，textures.particle、display；不把方块几何重复放入物品。 |
| A/blockstates/x.json | 必需，生成 | variants 的空键指向对象，model=N:block/x。摆放角度、下沉和动作由游戏处理。 |
| 可选包内 A 相对路径 voices/x.json | 可选，每款独立 | 仅四类池，见 §5。基础包无录音仍有效。 |

一个普通新款通常改 **8 个共享文件**（目录、颜色、推荐、四语、标签），新增 3 个 JSON 和零至多张新 PNG（复用时可为零）。半透明另改 materials 并生成层。只改短名通常只碰对应语言文件。变体追加到父行，不新建自己的推荐行；其余注册、颜色、模型、语言、标签同普通款。删除旧层属于删除操作，必须可追溯且单独确认，不能仅删除规则留下孤层。

## 2. 标识、顺序与存档

- 解析先检查所有层次的重复键，再构造有序对象。Studio 新 ID 收窄为 `^[a-z0-9][a-z0-9_-]*$`，这是防止目录逃逸和翻译歧义的工具策略，不是 Minecraft 全部语法。拒绝 Windows 设备名、大小写折叠冲突、已有路径及注册冲突（包括 sewing_station、blank_pattern、gift_box、pose_pin、plush_handbook）。已存在但超出支持范围的标识只读，不自动改名。
- [SewingMenu](../../neoforge/src/main/java/dev/bapp/SewingMenu.java) 的动作带索引，LEARN/MAKE/INSTALL 从 1000/2000/3000 起。目录最多容纳 1000 个互不重叠的学习/制作索引，不代表实测支持规模。客户端与服务端需同序同内容；花名册 Progress 的 collected/learned 各限 4096，伙伴与服务台快照另限 64/128，不是目录上限。
- 当前 14 种效果已占满 7×2 界面。编辑推荐前后对比效果集合与首现顺序；删除唯一来源会令已有 ability 值不再被 ALLOWED 识别，改变推荐影响尚未迁移的旧物品。禁止无审核地缩池、扩池、换序或改变已有变体归属。仅本地检查不能声称远端一致；可比对双方导出的有序目录、推荐、变体与效果列表摘要。
- [Patterns](../../neoforge/src/main/java/dev/bapp/Patterns.java) 按玩家持久化 N:patterns 下的 doll/x、collected/x；角色 ID 同时进入物品、世界方块、已放置实体的物品副本、伙伴记录、收藏、赠送包裹、恢复快照、声音与资源路径。N:ability（locked/off/效果 ID）、N:charged、N:pinned_yaw、N:serial、N:holder 属于单个实例。复制配置绝不复制实例数据。PlushMigrationMixin 处理旧强化，不是改名迁移器。禁止工具自动改名、删款或写世界。

## 3. 输入与模型参数

[原包导入](../../scripts/import_plush.py) 对普通 source 读取主 ZIP 中 assets/minecraft/models/item/totem_of_undying/{source}.json；classic/ 前缀去除后读取独立 ZIP 中 assets/minecraft/models/item/{余串}.json。纹理移除 minecraft: 后取 assets/minecraft/textures/{路径}.png，旧脚本按末段扁平化，有重名风险。根目录现无这两份 ZIP；构建使用已提交资源。

**直接 JSON 新款的兼容提案（尚未实施）**：保留字符串值，预留 `studio/<x>` 指向仓库内 `models/bapp-studio/<x>/model.json` 及同目录 textures/ 下的源 PNG（按规范化相对路径），仅保存经授权可入库的源。拒绝与原包索引碰撞。它是可重建的艺术源文件，不再复制角色元数据；运行时以 R 为准。先让共享解析器、批量 CLI、verify 的可选几何比对同时识别该前缀，再开放保存；保留旧双 ZIP 调用和逐面比对，不跳过新款。直接源缺失时允许浏览成品，禁止破坏性重导。若不批准此扩展，直接导入仅预览，保存仅支持可在现行双包定位的来源，不能伪造 source。修改显示参数时须区分可更新的本地源与不可写的 ZIP，后者需显式转换来源或只读。

| 字段 | 参数约束及处理 |
|---|---|
| textures | 槽键不带 #；面以 #slot 引用。输入可解析本地槽别名，检测循环、缺项；输出具体 N:block/plush/路径，不带扩展名。particle 必须解析；上游 hakari_atsuko 特例用槽 3。缺失且多候选时让用户选择。 |
| elements[] | 非空，from/to 均为有限数三元组，分量在 [-16,32]；允许零厚度贴花，不盲目消除。保留 shade 等已有信息。 |
| rotation | 可选；origin 三元组、axis 为 x/y/z、angle 属于 0、±22.5、±45，rescale 按原值。禁止自行近似不支持角度。 |
| faces | 六向子集；逐面 texture、可选 uv 四元组（保留反向和小数）、rotation 0/90/180/270，保留 tintindex、cullface 等。缺 UV 按方向派生；不支持的动态 tint 显示限制。 |
| display | 物品需有 head；保留第一/三人称左右手、gui、ground、fixed、head 和未知键如 on_shelf。rotation/translation/scale 为有限三元组；原包缺 fixed 仅补 rotation [0,180,0]、translation [0,1.5,0]。缺 head 不默造。 |
| 其他 | 首版限自包含 Java 方块几何导出，不能完整解析的 parent、loader、动画纹理、外部资源引用保留并阻止有损重写；不宣称支持任意 bbmodel。 |

顺序：校验输入 → 解析贴图 → 拷贝原模型 → [repair_model](../../scripts/plush_model_repairs.py) → split_materials → 生成主体/附层、物品、状态 → 校验每个面的多重集合（元素属性、方向、UV、纹理）。分层允许同立方体跨层，不能比较拆分后立方体总数。不要在已修复的成品上再次套用源修复。优香 Motors 要求原始 206 元素，第 192 号元素只留 north、Z=5.2；冰冻小雪原始 253 元素，246 为核心、247–252 为外壳，偏移 0.05 并校正朝向。成品断言为 1377 个主体面和 #2/#3 各 6 个半透明面。上游变化触发保护时停止，不按近似下标修补。

## 4. 实测目录

按 plushies.json 原序。效果省略 minecraft:，等级全为 I。列出纹理表中除 particle 的键，不等同于每个槽都可以分层。基础款以 — 标明。

| ID | 中文短名 | source | 父款 | 推荐 | RGB | 槽 |
|---|---|---|---|---|---|---|
| hoshino | 星野 | takanashi_hoshino | — | resistance | ff85b4 | 2 |
| shiroko | 白子 | sunaookami_shiroko | — | speed | 58ccfa | 1 |
| hina | 日奈 | sorasaki_hina | — | strength | b289ff | 1 |
| mutsuki | 睦月 | asagi_mutsuki | — | invisibility | ff829f | 1 |
| yuuka-motors | 优香·Motors | hayase_motors | yuuka | haste | 8781ff | 2, 4 |
| yuuka | 优香 | hayase_yuuka | — | haste | 8781ff | 1 |
| haruka | 遥香 | igusa_haruka | — | fire_resistance | c498e6 | 0 |
| nonomi | 野宫 | izayoi_nonomi | — | strength | ffd261 | 1 |
| serika | 芹香 | kuromi_serika | — | haste | f16e82 | 1 |
| koyuki | 小雪 | kurosaki_koyuki | — | luck | fca9ea | 1 |
| koyuki-ice | 冰冻小雪 | kurosaki_koyuki_frozen | koyuki | luck | 7be7ff | 2, 3, 4 |
| ayane | 绫音 | okusora_ayane | — | night_vision | ffbe5c | 2 |
| ayane-ii | 绫音·二 | okusora_ayane_2 | ayane | night_vision | ffbe5c | 2 |
| kayoko | 佳代子 | onikata_kayoko | — | invisibility | c59dc1 | 0 |
| aru | 爱露 | rikuhachima_aru | — | strength | ff666e | 1 |
| aru-shocked | 震惊爱露 | rikuhachima_aru_shocked | aru | strength | ff666e | 1 |
| hoshino-wandering | 流浪星野 | takanashi_hoshino_homeless | hoshino | resistance | ff85b4 | 2 |
| rio | 莉音 | tsukatsuki_rio | — | haste | eb5477 | 1 |
| noa | 诺亚 | ushio_noa | — | night_vision | b6c9fa | 2 |
| ako | 亚子 | amau_ako | — | absorption | 6ab8ff | 0 |
| beena | Beena | beena | — | strength | d490fa | 1, 2 |
| chinatsu | 千夏 | hinomiya_chinatsu | — | regeneration | fed9ac | 0 |
| iori | 伊织 | shiromi_iori | — | night_vision | c38dff | 0 |
| toki | 时 | asuma_toki | — | speed | 65cbff | 1 |
| asuna | 明日奈 | ichinose_asuna | — | jump_boost | ffd663 | 1 |
| karin | 花凛 | kadudate_karin | — | strength | 7695ed | 2 |
| neru | 尼禄 | mikamo_neru | — | strength | ff875b | 3 |
| akane | 朱音 | murokasa_akane | — | haste | d9b6ff | 1 |
| mutsuki-ii | 睦月·二 | asagi_mutsuki_2 | mutsuki | invisibility | ff829f | 1, 2 |
| atsuko | 亚津子 | hakari_atsuko | — | health_boost | c197fa | 3 |
| saori | 纱织 | joumae_saori | — | water_breathing | 659afb | 1 |
| hiyori | 日和 | tsuchinaga_hiyori | — | slow_falling | b4acec | 1, 3 |
| misaki | 美咲 | imashino_misaki | — | regeneration | e689bc | 3 |
| hoshino-classic | 星野·独立版 | classic/totem_of_undying | hoshino | resistance | ff85b4 | 0 |

扫描 34 个主体及 1 个附层，共 6687 条元素、38062 个面，引用 33 张不同 PNG。纹理表反向索引发现共享：kurosaki_koyuki（小雪两款）、hayase_yuuka（优香两款）、sorasaki_hina（日奈与 beena）、okusora_ayane（绫音两款与 mutsuki-ii）、asagi_mutsuki（睦月两款）。不要按角色族猜测影响面。新图同路径同字节复用；不同字节默认按新 ID 隔离命名并重定向本次槽，禁止静默覆盖共享文件。

## 5. 语音链

[Cue](../../neoforge/src/main/java/dev/bapp/Cue.java) 发送款式与动作给互动者；[Feedback](../../neoforge/src/main/java/dev/bapp/client/Feedback.java) 按实际 ID 读资源，不从 buffs 继承。chat 为手持释放时长 <4 tick 或摆放按压获准；hold 在手持第 12 tick；其余手持释放为 release；守护触发 rescue，优先于普通语音。缺少录音不影响交互。

- 可选包内 assets/N/voices/x.json 的上述每个键可省，值为事件路径数组（运行时接受 `[a-z0-9_./-]+`，不带命名空间，工具另禁空段和穿越）。事件 e → assets/N/sounds.json[e].sounds → N:voice/actor/stem → assets/N/sounds/voice/actor/stem.ogg。不得假设所有 sounds 定义都是简单字符串形式。
- [voice_pack.py](../../scripts/voice_pack.py) 选择表为 actor → 四个非空池 → 相对路径数组，解析后需在选择表目录内且直接父目录名为 actor。事件键 voice/actor/stem 全局唯一且符合 `[a-z0-9_/]+`；OGG Vorbis、单声道、24000 Hz、严格 0.3 < 秒数 < 12。脚本按头部与末页估时，不代替解码。beena → hina，其余按首个连字符前缀；新连字符 ID 提示误关联风险。独立变体覆盖可由运行时读取，但打包脚本尚需支持显式映射。
- 普通资源树不含 voices、sounds.json 或录音；历史交接的 rio 缺音及 33/34 覆盖不是本次实测。选择表、录音与测试成品不得成为发布输入。详见 [设计](DESIGN.md)。
