# 本体架构与代码导航

[入口](../AGENTS.md) · [接口](RESOURCE_CONTRACT.md) · [兼容性](COMPATIBILITY.md)

<a id="layout"></a>
## 共享源码与独立平台

在 `develop` 开发时按依赖选择目录。根 Gradle 构建 NeoForge，Fabric 有自己的 Gradle 工程。两边使用相同的 Java 包名，判断归属时看文件路径。

| 归属 | 文件放在哪里 | 范围 |
|---|---|---|
| 跨版本纯逻辑 | [common/src/main/java](../common/src/main/java) | 仅用 JDK。羁绊数值、节拍、形变等算法可跨加载器复用。 |
| MC 1.21.1 共享实现 | [common/minecraft-1.21.1/src/main/java](../common/minecraft-1.21.1/src/main/java) | 可以使用该版 Minecraft 类型，不导入 NeoForge、Fabric API 或可选模组。 |
| 公共资源源目录 | [src/main/resources](../src/main/resources) | `bapp/` 放角色和规则，`assets/` 放模型、贴图与语言，`data/` 放配方等数据。各端按已支持功能选取内容。 |
| NeoForge 1.21.1 | [Java](../neoforge/src/main/java) · [资源](../neoforge/src/main/resources) · [构建](../build.gradle) | 平台注册、存档、网络、渲染、JEI 和音乐联动。当前由此端打包 `META-INF/neoforge.mods.toml`、`bapp.mixins.json` 和 `pack.mcmeta`。 |
| Fabric 1.21.1 | [Java](../fabric/src/main/java) · [资源](../fabric/src/main/resources) · [构建](../fabric/build.gradle) | Fabric 入口、事件、独立台账、命令、Mixin、`fabric.mod.json` 和专属提示。公共资源的选取规则见 `processResources`。 |
| Forge 1.21.1 开发版 | [独立工程](../forge/README.md) | 复用公共 core、档案、生命周期、身份组件、缝纫界面、材料与变体规则。复用 Bond、Memories 和[公共动作与粒子逻辑](handoffs/forge-beta3-dev6.md)，以及[语音调度、字幕和可选音乐源](handoffs/forge-beta3-dev7.md)。Forge 独立管理台账、签收、注册、方块实体、通信、渲染与 GameTest，不参与完整目标。1.20.1 计划在 beta.4 独立验证。 |

**示例**　修改羁绊等级阈值只改共享的 `Bond`。修改物品上的 UUID 读写约定要核对 1.21.1 的 `CompanionIdentity`，并验证两端的存档。死亡事件、交接落盘和界面注册分别在各加载器下接入。不同加载器之间不直接引用对方的源码目录。

**新增资源**　角色资料由[内容协议](STUDIO_CONTENT.md)管理。保持原有运行时路径，避免复制一份角色数据到每个加载器。共享源目录中的文件不一定进入所有 JAR，例如 `bapp/test/` 是测试夹具，Fabric 只打包已接入的配方。新增平台专属文件时放在该端的资源目录，避免与公共路径重名。变更源码目录时同步检查 [独立构建脚本](../scripts/content_build.py) 和 [隔离测试](../scripts/test_content.py)。旧的单角色探针与完整 Fabric 开发工程分开维护。


[纯逻辑](../common/src/main/java/dev/bapp/core) 不依赖游戏。[1.21.1 共享实现](../common/minecraft-1.21.1/src/main/java/dev/bapp) 允许 Minecraft 类型，包含 StudentCatalog、CompanionIdentity、RoleLifecycle、SewingStation、SewingCosts、SewingWire、VariantRules 和 VariantEvent。两端分别编译，平台入口、事件挂接、菜单、存储和网络封装独立提供。[Fabric 工程](../fabric/README.md) 单独构建，不能与 NeoForge 工程合并为一个类路径。

## 1.21.1 共享动作与渲染

[共享目录](../common/minecraft-1.21.1/src/main/java/dev/bapp)包含 Motions、MotionDraft、客户端 MotionModels、ActionWheelScreen、IdleQuads 和仅客户端加载的 PlushHandMixin。两端分别提供 ActionWheel 的网络注册与物品权限、PlushMaterials 的额外模型注册。公共代码使用相同 Java 包名，每个平台独立编译，专服不加载客户端绘制类。Fabric 的 [MotionClient](../fabric/src/main/java/dev/bapp/client/MotionClient.java) 负责模型重载和提交，[FabricInput](../fabric/src/main/java/dev/bapp/FabricInput.java) 跟踪手持与地面按压。见[测试与适配边界](handoffs/fabric-batch6.md)。

## 双端电子缝纫机

[SewingPanel](../common/minecraft-1.21.1/src/main/java/dev/bapp/client/SewingPanel.java) 负责选款、材料与增益预览、文字缩放、翻页和确认。工作槽与背包位置、头像点击换算统一使用 [SewingGrid](../common/minecraft-1.21.1/src/main/java/dev/bapp/SewingGrid.java)。[NeoForge](../neoforge/src/main/java/dev/bapp/client/SewingScreen.java) 与 [Fabric](../fabric/src/main/java/dev/bapp/SewingScreen.java) 各自处理菜单状态、JEI 预选和动作编号。Fabric 保留副手槽 37。改动界面时要同时检查 JEI 标题点击区和背包快移。实际支付、解锁、物品和登记由原服务端菜单校验。

## 双端夏莱平板

[TabletScreen](../common/minecraft-1.21.1/src/main/java/dev/bapp/client/TabletScreen.java) 管理页面、控件焦点和坐标换算。[TabletRoster](../common/minecraft-1.21.1/src/main/java/dev/bapp/TabletRoster.java) 处理筛选。[TabletView](../common/minecraft-1.21.1/src/main/java/dev/bapp/TabletView.java) 合并只读快照，[TabletRequests](../common/minecraft-1.21.1/src/main/java/dev/bapp/TabletRequests.java) 描述查询、管理与邮件意图，检查回复序号。学校、图标、学生资料和四语文本来自公共资源。

- [平板设置定义](../common/minecraft-1.21.1/src/main/java/dev/bapp/client/TabletSettingsDefinition.java)统一 23 项控件和取值范围。[NeoForge 绑定](../neoforge/src/main/java/dev/bapp/client/TabletSettingsAdapter.java)使用原生配置，[Fabric 绑定](../fabric/src/main/java/dev/bapp/TabletSettingsAdapter.java)写入本地偏好。添加公共设置时同步两个绑定与四语文案。平台专属入口通过 `addPlatformSettings` 追加，不进入公共清单。
- 每个加载器提供一个不依赖客户端的 `TabletAccess`，对接注册表、款式及身份读取。搜索提示的索引顺序须与该端服务端一致。
- [NeoForge](../neoforge/src/main/java/dev/bapp/client/TabletPlatform.java) 和 [Fabric](../fabric/src/main/java/dev/bapp/TabletPlatform.java) 分别接入设置、试听、配方、定位及网络。NeoForge 用原生数据包，伙伴和邮件分别每页 64、128 条。Fabric 均为 32 条，客户端将绝对位置换算为服务端页号。
- Fabric [TabletNetwork](../fabric/src/main/java/dev/bapp/TabletNetwork.java) 校验持有、会话、权限和动作。[TabletPages](../fabric/src/main/java/dev/bapp/TabletPages.java) 只投影玩家可见的记录。每次回复换发一次性凭据，客户端最多保留一个在途请求和一次待执行查询。注销另核对挑战、UUID、副手原物品与 200 tick 有效期。详见[试用说明](../fabric/README.md#夏莱平板)。
- Forge 1.21.1 独立工程直接编译这些公共页面。TabletAccess 解析注册对象，TabletPlatform 绑定客户端偏好、页面回调和网络，TabletNetwork 在主线程验证一次性会话，TabletPages 只发送当前玩家可见的摘要。参见[验证范围](handoffs/forge-beta3-dev5.md)。

## NeoForge 主工程

[build.gradle](../build.gradle) 将以下源码目录编入同一 main source set，产出一个 NeoForge JAR。目录分工不是已经拆分的核心库。

多加载器的目标边界见[统一主线方案](DECISIONS.md#12-多加载器开发与分支管理)。[MusicSources](../common/src/main/java/dev/bapp/core/MusicSources.java) 管理音源快照、距离选择和节拍。NeoForge 与 Fabric 各自检测可选模组，1.21.1 共享目录中的 `ExternalMusic` 负责按维度隔离、绑定可选模组、控制轮询和错误重试。原版事件由 `Music` 优先处理。详见 [NeoForge 测试](handoffs/music-1.1.md)和 [Fabric 测试](handoffs/fabric-batch7.md)。两端共用 `StudentResources` 读取档案与语音清单，分别接入资源重载、客户端音频和界面。

| 边界 | 实现与职责 |
|---|---|
| [common](../common/src/main/java/dev/bapp/core) | `Squeeze` 手持形变、`Press` 放置压弹、`Dance` 节拍采样、`Bond` 羁绊计算、`FeedbackPolicy` 语音与粒子策略、`FrameBatch` 帧内批次。保持无 Minecraft / 加载器依赖。 |
| [平台入口](../neoforge/src/main/java/dev/bapp) | `Bapp` 注册物品、方块、菜单、事件、网络及配置。`PlushItem/Block/Entity` 处理手持、放置与收回；`Music` 把原版事件转成共享时钟。 |
| 制作、强化 | `Patterns` 管纸样和收集；`SewingStation/Menu` 管交互、工作槽和扣料；`SewingCosts` 解析双材料并统一分配；`CostSync` 管服务端成本快照、重载和同步；`SewingRecipes` 描述展示配方；`HeldBuffs` 和 `Rescue` 分别管理增益与救援。JEI 是可选查看器。 |
| 变体纸样 | VariantUnlocks 按本体索引，VariantEvent 解析 v3 与判定过滤，UnlockSignals 按需注册原版事件，Patterns 沿用玩家持久数据。参见[事件契约](STUDIO_UNLOCKS.md)。 |
| 陪伴与平板 | `CompanionEvents/Companions` 统计与进度；`CompanionLedger/ServiceDesk` 存档、寄存、返还；`TabletItem/TabletRoster` 快照与筛选；`TabletAction` 处理玩家意图。 |
| [客户端](../neoforge/src/main/java/dev/bapp/client) | `ClientSetup`、`PlushRenderer`、`PlushMaterials` 与 `WorldTranslucency` 管模型和渲染阶段；`Feedback`、`AccentParticle` 管语音和粒子；`TabletPlatform` 对接公共页面；`SewingScreen` 与 `client/jei` 管制作界面。专服路径别强行加载客户端类。 |
| [Mixin](../neoforge/src/main/java/dev/bapp/mixin) | 手部装备动画、透明层提交。移植时逐个核对注入位置、执行侧与回归测试。 |
| [资源](../src/main/resources) 与 [脚本](../scripts) | 源配置、成品资源、导入和验证分开；常规构建使用已提交成品，无需用户原包或 Studio。 |

## 修改时沿数据流检查

- 放置按压：`PressInput → PressPacket → PlushEntity → Press → PlushRenderer`。服务端验证持有者及超时，客户端采样。按压与音乐为独立临时时钟，不能把各自放置时刻当节拍零点。锁姿角度是持久状态。
- 身份与存储：款式用注册 ID，伙伴单只用物品 `CUSTOM_DATA` 中的 `:serial` UUID，持有人用 `:holder`（均加 Mod ID 前缀）。玩家纸样/收集、个人羁绊和娃娃累计经历分开。主世界 SavedData `blue_archive_plushies_plus_companions` 持久化台账和服务台；备份须连同玩家与世界数据。别用显示名或款式替代实例编号。
- 邮件：平板取得个人快照，客户端只发意图，服务端核查玩家、物品、收件人和票据。寄存原件与掉落位置线索不同；签收/退回/撤回防重放。不能仅凭实体消失自动复制物品，也不能向无关玩家暴露留言或位置。
- 分页与价格更新采用服务端快照。伙伴/邮件分别每批最多 64/128 条，游标带总数，越界请求夹取。首次打开只发收藏、纸样、统计数、首页角色与副手操作凭证，模型预览按需创建；进入子页再请求数据，邮件写入正常处理后返回首批快照，限流只回 BUSY，客户端按请求号、操作和当前票据或草稿过滤迟到响应；平板协议 10 在伙伴回复中独立传递首页总数、展示角色、副手凭证；请求第零项时同步收藏。筛选结果总数不覆盖首页。邮件仅展开本页最多 128 条；死亡归还展示复用排队时的只读信息，发放仍重新解析。PartnerPage 管筛选和请求序号；TabletAction 每五刻分别处理最新一次伙伴查询和邮件翻页，写入另行限流，角色提示用同版注册顺序下的整数索引。成本重载生成新快照，菜单绑定打开时的快照，旧菜单拒绝操作；客户端与 JEI 接收同步后的价格。两者均不改变存档结构。
- 伙伴定位：CompanionLocate 校验当前登记人与个人档案，每 10 刻重新授权，定位协议 v4 使用 UUID，不再传代次。LocateScan 按需查找同维度附近实体和方块，已有方块命中每次复核，未命中时每 20 刻最多扫描一次已加载区块。LocateClient 管坐标卡片、槽位标记及维度隔离。LocateOutline 在 AFTER_ENTITIES 向原版轮廓缓冲提交目标，容器、无原版轮廓通道或 Iris 光影开启时使用方框。
- 声音：服务器向互动者发 `Cue`，客户端按资源包与冷却选择音频。无录音时动画和救援仍工作。不要把音频当游戏判定条件。
- 静止摆件主层仍由方块实体逐帧绘制。IdleQuads 对原版 SimpleBakedModel 和 BufferBuilder 按面列表复用本次亮度与光照参数，保留原六向及无方向顺序、白色乘数和顶点颜色。按压和舞蹈收尾结束前、定姿、自定义动作、手持与展示框、透明附加层、包装缓冲或检测到 Sodium / Embeddium / Iris 时沿用原提交。无跨帧网格缓存或区块重建切换。
- 同一不可变动作轨道在完全相同的采样时间可复用一次插值结果，最多保留 256 条轨道，资源重载清空，超限直接采样。动作轮盘 `ActionController → ActionWheel → PlushEntity → PlushRenderer/MotionModels`。Motions 读取同版类路径动作目录，MotionDraft 校验轨道，MusicWheel 管适用款式与选区，MotionClip 管采样。服务端票据绑定原目标并复查权限，只持久化选择，临时单次开始刻不落盘。客户端按原模型元素显式烘焙部件，不从 BakedQuad 顺序推断，实际资源模型不匹配时回退。接口与 Studio 边界见[资源约定](RESOURCE_CONTRACT.md#动作轮盘与-studio-导出入口)。

## 伙伴生命周期（dev.30）

入口在 [dev.bapp](../neoforge/src/main/java/dev/bapp)。保留原物品键及主世界台账字段；下表中的新增索引只在服务端使用，不随档案下发。不存在某条索引不等于原件消失。

| 职责 | 入口和约束 |
|---|---|
| 身份、权限 | CompanionRegistry 以 UUID、款式和登记人校验活动记录。仅制作、明确收录和合法交接写入。无登记记录的编号实物保留但无权使用，携带、摆放和加载不能重建登记。 |
| 副本 | CompanionCopies 每秒核对背包内及跨玩家的同时持有。明确的创造放置或装框才为手中副本换号；普通移动不换号。CompanionSafety 持久化冲突原因。发现不明副本或回执异常时保留实物，暂停相关操作。 |
| 档案 | CompanionProgress 维护个人羁绊和累计经历，CompanionProfiles 构建分页结果。历史记录不授予管理权；PartnerDelete 在准备和最终执行时都复核。 |
| 实物凭据 | CompanionPresence 只持久化摆件和展示框锚点，按需复核，未加载不判消失。下线仅释放会话缓存，不扫描或记录离线物品。 |
| 掉落与托管 | DropTracker 保存掉落线索。CompanionTransit 核对跨维度实体，交接超时或中断只留下线索。ServiceDesk 和 ReturnQueue 按编号互斥。加载时核验包裹原件与登记。DeathGuard 给重生模组留出 60 刻，死亡区未加载则重试，发现原件则暂停发放。 |
| 异常找回 | 未知去向不是托管。CompanionRecovery 仅检查实物包裹，签收和自动归还共用来源、锚点和携带核对。管理员只能核实原件或现有托管件，不能凭回执补发。见[管理员流程](../README.md)。 |

**交接日志**：CompanionJournal 和 JournalStore 在赠送、签收、归还、过户等操作前，按编号写入最近一次意图（见下方分片约定），再记录世界回执和适用的玩家回执。首次收录和副手原地解除不交接实物，不写新日志。解除移除活动身份、个人和世界记录；旧持有人历史不再展示，不遍历离线文件，不抹除既有交易回执。写入失败拒绝交接；加载或登录时发现不一致不自动重放。日志不是跨存档事务。备份和回退须同时保留世界、日志、玩家数据和匹配的模组版本。

**搜索边界**：CompanionSearch 与 LocateScan 通过 StorageProbe 只读检查原版容器、收纳袋及 NeoForge 无方向物品接口；嵌套最多 3 层，单接口最多 2048 槽，每次探测预算 16384 项。不抽取、不强载区块、不打开未生成战利品。接口抛错或超限标记检查不完整，阻止异常补发。未观察的离线库存、虚拟仓储及其他不可见存储仍需人工核查。

## dev.32 名册子页

`StudentPage` 复用 TabletScreen 的缩放与筛选，`StudentDetails` 按实际换行高度连续排列字段与正文，复用预览的屏幕坐标裁剪；`VoicePage` 管理分类、选中与翻页。按款式收藏标记解锁，不查询伙伴 UUID。客户端 `StudentResources` 按需读取并在资源重载时清空；`StudentCatalog` 只处理清单、继承与旧池限量。试听由 Feedback 单独跟踪实例，不触发 Cue 或羁绊，不需要网络包及持久化字段。资料关联通过 `TabletAccess.base` 读取，不要将独立纸样的外观归属反推为跳舞解锁。见[资源接口](RESOURCE_CONTRACT.md#dev32-学生资料与语音鉴赏)。

## dev.31 普通与伙伴

- `DollKind` 在同一注册物品上区分普通、已有编号和异常身份。新普通件有一致的 `:plain` 标记，默认未解锁增益，最多 16 只；没有按只分配的身份数据。普通放置仍保存一只的组件与姿态。缺少新标记的历史物品不自动降级，原编号优先，身份残缺或编号数量异常时暂停常规操作。
- `SewingMenu` 由服务端校验模式、数量、纸样和成本快照，普通模式整批规划后扣费，伙伴只制作一只。手动登记使用 `Registration` 的玩家级一次性凭证（1200 刻），核对副手快照、空位和光标。只为登记的一只发号，既有编号的过户仍需检查托管和其他实物。普通模式不写逐只台账，收藏仍按玩家和款式记录。
- 服务端新建开关不删除旧档。关闭详细履历后保留个人进度、冷却和防重复奖励标记，既有共享履历不清空；新赠送累计次数但不追加信件。安全回执不依赖展示选项。玩家设置见[指南](../README_ZH.md#我的伙伴与回忆)。

## Beta.3 伙伴身份轻量化

- 参考车万女仆的[实体与收纳状态](https://github.com/TartaricAcid/TouhouLittleMaid/blob/1.21/src/main/java/com/github/tartaricacid/touhoulittlemaid/item/AbstractStoreMaidItem.java)，只借鉴数据归属，不引入依赖。伙伴缝制写入自定义数据 :maker、:made（UTC），登记时提取离线展示摘要，不作授权依据。普通件、事后登记及创造分离的新编号不捏造制作信息。玩家保存时长和距离，不再逐秒镜像到全局；共享维度仅初见时写入。
- 在线携带按 UUID 反查弱引用并核对实物，不证明全世界唯一。个人列表每位玩家只缓存最后一组查询的有序编号，最多复用 100 刻，首页重算，成长、星标、更名、持有集、赠送筛选或活动登记变更触发失效；权限和每页数据不缓存。
- 只认已寄存的原件。掉落线索不含可重建快照，事务意图只记录动作、参与者、编号、令牌和阶段。临时异步交付仍核对队列原文。保留强刷、回读、冲突暂停；不提供全局查重保证或日志重建。在线检查和锚点仍服务于换主及交接互斥。

## Beta.2 技术加固

- 本测试版仅接受台账格式 3。未来正式版更新须在 SaveFormat 增加旧版读取或迁移分派，配套上一版实档、重启一致性和整体回退测试；不得沿用本次测试例外。
- 缝制分配器只在候选槽符合需求时检查容器，沿用 StorageProbe 的有界只读能力和扩展适配器。未公开的私有存储无法识别，不宜设作材料。
- 伙伴操作协议 10：对话框以请求号、编号及操作类型匹配回复，服务端在准备和确认时核验副手原件、登记人、升级、充能与占用，确认时另验副手组件快照与一次性解除票据。等待上限 10 秒，Esc 可退出；已发送写请求不撤回、不自动重试。准备阶段退出仅放弃等待票据。

## dev.31 存档维护

- `RoleLifecycle` 分离永久注册集合、仍有美术的目录与开放获取的款式。保留旧物品和方块原类型及 ID；封存只是外观和获取规则变更，不遍历世界、不改第三方 NBT、不派生可重复兑换的新物品。维护者入口见[资源接口](RESOURCE_CONTRACT.md)。
- `SaveFormat` 在服务器读取主世界台账前做文件及结构预检（512 MiB NBT 预算）。拒绝在已有非空日志目录但台账缺失、加载失败或队列结构异常时静默建立空档。拒绝无标记旧测试数据；新台账写入 `storage_schema=minimum_reader=3`、迁移完成标记和历史角色状态。版本未知、标记不完整、历史键缺失、终态回退或明显结构错误都应停服核对备份，不能靠删标记恢复。预检不是整份存档的完整性证明。
- `StoredPlush` 无法还原的物品标签按原样保存，不广播原始内容、不合成替代物；方块移除时将异常记录保存在 `quarantine` 供人工核查。没有自动补发或按时间删除。
- 交接以 `prepared` 意图先行，Beta.3 起记录必要参与者而非变更前后物品快照；台账及参与玩家记录回执，按历任寄件人保留最近移出令牌，防连续转赠后早期寄件人回档；地面寄存、非死亡返还记录最近来源实体 UUID，检查已加载实体并在旧来源重新加入时暂停。重启、登录发现不符时暂停对应编号，不以一份离线快照自动重放。玩家登录仅清理已被可信新回执取代的个人回执。
- 主世界 `data/blue_archive_plushies_plus_journal/` 只读写分片，发现旧单文件时停止交接。每个编号保留最近意图。UUID 哈希低 10 位选取 1024 个常规分片之一，约 2 MiB 后新编号向二级分片分流，旧记录原位更新。分片发布限制单次意图估算大小 6 MiB；完成压缩后在同一文件通道上强制落盘一次、按 16 MiB NBT 预算回读比对后原子替换。失败时拒绝交接。损坏分片限制相关编号；无法完成目录核查则暂停全部交接。
- 寄出、签收、死亡接管等仍同步持久化，不能保证慢盘无卡顿。自动归还按玩家 UUID 去重排队，全服每刻取一人、轮查至多四条、最多发一件；下线仅丢弃调度请求。
- 队列自动发放使用一个在途 `DeliveryWrite`，预留对应分片，后台只处理独立 NBT 和文件。压缩、强刷、回读完成前不动队列、实物和正式日志；主线程核对当前在线玩家、条目位置和内容、登记、占用、空位及外部存储后才原子替换并交付。停服等待在途任务但不发放，失败仅留可复用的 `.tmp`。原子替换仍可能等待文件系统；这不是跨玩家、区块和世界文件的原子事务。
- 只读探测区分找到、查无和未查完；交接时无法完成核查则拒绝。离线背包和未暴露的存储不在保证范围内。见[第三方边界](COMPATIBILITY.md)。
- `audit` 只检查当前台账回执结构和活动登记缺失的托管冲突，并非全盘检查或修复。命令见[玩家指南](../README.md)。旧版不认识分片，禁止仅替换 JAR 回退。

## 演进方向（不是现有模块）

新增纯计算放 common，注册、事件、存储、网络、渲染和版本差异留在适配边界。基础注册与摆放、缝纫、交互、动画、羁绊、强化、救援、名册、播放、读取与验证应尽量不依赖具体 IP。名单、模型贴图、语音、专属配方、学院、界面风格及特殊玩法属于主题。保留主题入口的真实命名空间，不把它传播到通用算法。只在实际需求出现时抽取共用代码。
