# 本体架构与代码导航

[入口](../AGENTS.md) · [接口](RESOURCE_CONTRACT.md) · [兼容性](COMPATIBILITY.md)

## 当前实现（dev.26.3）

[build.gradle](../build.gradle) 将以下源码目录编入同一 main source set，产出一个 NeoForge JAR。目录分工不是已经拆分的核心库。

| 边界 | 实现与职责 |
|---|---|
| [common](../common/src/main/java/dev/bapp/core) | `Squeeze` 手持形变、`Press` 放置压弹、`Dance` 节拍采样、`Bond` 羁绊计算、`FeedbackPolicy` 语音与粒子策略、`FrameBatch` 帧内批次。保持无 Minecraft / 加载器依赖。 |
| [平台入口](../neoforge/src/main/java/dev/bapp) | `Bapp` 注册物品、方块、菜单、事件、网络及配置。`PlushItem/Block/Entity` 处理手持、放置与收回；`Music` 把原版事件转成共享时钟。 |
| 制作、强化 | `Patterns` 管纸样和收集；`SewingStation/Menu` 管交互、工作槽和扣料；`SewingCosts` 解析双材料并统一分配；`CostSync` 管服务端成本快照、重载和同步；`SewingRecipes` 描述展示配方；`HeldBuffs` 和 `Rescue` 分别管理增益与救援。JEI 是可选查看器。 |
| 陪伴与平板 | `CompanionEvents/Companions` 统计与进度；`CompanionLedger/ServiceDesk` 存档、寄存、返还；`HandbookItem/HandbookRoster` 快照与筛选；`TabletAction` 处理玩家意图。 |
| [客户端](../neoforge/src/main/java/dev/bapp/client) | `ClientSetup`、`PlushRenderer`、`PlushMaterials` 与 `WorldTranslucency` 管模型和渲染阶段；`Feedback`、`AccentParticle` 管语音和粒子；`HandbookScreen` 协调 `DirectoryPage/PartnerPage/MailPage`，保留同一屏幕与状态；`SewingScreen` 与 `client/jei` 管制作界面。专服路径别强行加载客户端类。 |
| [Mixin](../neoforge/src/main/java/dev/bapp/mixin) | 手部装备动画、透明层提交、旧物品迁移。移植时逐个核对注入位置、执行侧与回归测试。 |
| [资源](../src/main/resources) 与 [脚本](../scripts) | 源配置、成品资源、导入和验证分开；常规构建使用已提交成品，无需用户原包或 Studio。 |

## 修改时沿数据流检查

- 放置按压：`PressInput → PressPacket → PlushEntity → Press → PlushRenderer`。服务端验证持有者及超时，客户端采样。按压与音乐为独立临时时钟，不能把各自放置时刻当节拍零点。锁姿角度是持久状态。
- 身份与存储：款式用注册 ID，单只用物品 `CUSTOM_DATA` 中的 `:serial` UUID，持有人用 `:holder`（均加 Mod ID 前缀）。玩家纸样/收集、个人羁绊和娃娃累计经历分开。主世界 SavedData `blue_archive_plushies_plus_companions` 持久化台账和服务台；备份须连同玩家与世界数据。别用显示名或款式替代实例编号。
- 邮件：平板取得个人快照，客户端只发意图，服务端核查玩家、物品、收件人和票据。寄存原件与掉落位置线索不同；签收/退回/撤回防重放。不能仅凭实体消失自动复制物品，也不能向无关玩家暴露留言或位置。
- 分页与价格更新采用服务端快照。伙伴/邮件分别每批最多 64/128 条，游标带总数，越界请求夹取。首次打开及变更后返回完整快照；伙伴和邮件翻页仅返回对应部分，客户端合并。PartnerPage 管筛选和请求序号；TabletAction 每五刻最多处理一次最新查询，角色提示用同版注册顺序下的整数索引。成本重载生成新快照，菜单绑定打开时的快照，旧菜单拒绝操作；客户端与 JEI 接收同步后的价格。两者均不改变存档结构。
- 伙伴定位：CompanionLocate 校验当前登记人与个人档案，每 10 刻重新授权，定位协议 v2 在回复中携带代次。LocateScan 按需查找同维度附近实体和方块，已有方块命中每次复核，未命中时每 20 刻最多扫描一次已加载区块。LocateClient 管坐标卡片、槽位标记及维度隔离。LocateOutline 在 AFTER_ENTITIES 向原版轮廓缓冲提交目标，容器、无原版轮廓通道或 Iris 光影开启时使用方框。
- 声音：服务器向互动者发 `Cue`，客户端按资源包与冷却选择音频。无录音时动画和救援仍工作。不要把音频当游戏判定条件。
- 动作轮盘 `ActionController → ActionWheel → PlushEntity → PlushRenderer/MotionModels`。Motions 读取同版类路径动作目录，MotionDraft 校验轨道，MusicWheel 管适用款式与选区，MotionClip 管采样。服务端票据绑定原目标并复查权限，只持久化选择，临时单次开始刻不落盘。客户端按原模型元素显式烘焙部件，不从 BakedQuad 顺序推断，实际资源模型不匹配时回退。接口与 Studio 边界见[资源约定](RESOURCE_CONTRACT.md#动作轮盘与-studio-导出入口)。

## 伙伴生命周期（dev.30）

入口在 [dev.bapp](../neoforge/src/main/java/dev/bapp)。保留原物品键及主世界台账字段；下表中的新增索引只在服务端使用，不随档案下发。不存在某条索引不等于原件消失。

| 职责 | 入口和约束 |
|---|---|
| 身份、权限 | Companions 保留物品读写和业务入口。CompanionRegistry 核对款式、登记人、代次、注销标记；新增 `identities` 从可信实物按需补齐。权限变更只走制作、收录或签收。冲突的归属不直接销毁；注销和已失效代次另行处理。 |
| 副本 | CompanionCopies 每秒核对背包内及跨玩家的同时持有。明确的创造放置或装框才为手中副本换号；普通移动不换号。CompanionSafety 持久化冲突原因。发现不明副本、超前代次或回执异常时保留实物，暂停相关操作。 |
| 档案 | CompanionProgress 维护个人羁绊和累计经历，CompanionProfiles 构建分页结果。历史记录不授予管理权；PartnerDelete 在准备和最终执行时都复核。 |
| 实物凭据 | CompanionPresence 在正常下线时记录背包、末影箱等持久库存的编号和代次，不把光标和临时菜单当成离线凭据。上线撤销离线记录。放置和展示框锚点按需复核，区块或实体未加载时不能判定消失。 |
| 掉落与托管 | DropTracker 保存掉落线索。CompanionTransit 核对跨维度实体，交接超时或中断只留下线索。ServiceDesk 和 ReturnQueue 按编号互斥。LegacyCustody 校正旧非礼物包裹归属。DeathGuard 给重生模组留出 60 刻，死亡区未加载则重试，发现原件则暂停发放。 |
| 异常找回 | 去向不明不发领取票。CompanionRecovery 复核归属、在线库存、离线凭据、放置锚点、各维度原掉落实体和最后位置及申请人附近的已加载区域。仅在管理员确认并通过检查后，才允许推进代次并创建待领包裹。CustodyCommands 和 CustodyRepair 的使用见[管理员流程](../README.md)。 |

**交接日志**：CompanionJournal 和 JournalStore 在赠送、签收、归还、注销等操作前，按编号写入最近一次意图（`data/blue_archive_plushies_plus_journal/<UUID>.nbt`），再记录世界回执和适用的玩家回执。首次收录不移动实物，不同步写日志。写入失败拒绝交接；加载或登录时发现不一致不自动重放。日志不是跨存档事务。备份和回退须同时保留世界、日志、玩家数据和匹配的模组版本。

**搜索边界**：CompanionSearch 与 LocateScan 通过 StorageProbe 只读检查原版容器、收纳袋及 NeoForge 无方向物品接口；嵌套最多 3 层，单接口最多 2048 槽，每次探测预算 16384 项。不抽取、不强载区块、不打开未生成战利品。接口抛错或超限标记检查不完整，阻止异常补发。未观察的离线库存、虚拟仓储及其他不可见存储仍需人工核查。

## 演进方向（不是现有模块）

新增纯计算放 common，注册、事件、存储、网络、渲染和版本差异留在适配边界。基础注册与摆放、缝纫、交互、动画、羁绊、强化、救援、名册、播放、读取与验证应尽量不依赖具体 IP。名单、模型贴图、语音、专属配方、学院、界面风格及特殊玩法属于主题。保留主题入口的真实命名空间，不把它传播到通用算法。只在实际需求出现时抽取共用代码。
