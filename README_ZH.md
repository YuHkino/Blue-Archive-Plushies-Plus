# Blue Archive Plushies Plus

[English](README.md) · **简体中文**　|　[玩家指南](docs/PLAYER_GUIDE.md#zh-cn) · [版本记录](CHANGELOG.md) · [致谢](CREDITS.md)

**Minecraft Java 1.21.1 · NeoForge 21.1.x · Java 21 · 1.0.0-rc.1**

<a id="zh-cn"></a>

把喜欢的学生缝成一只娃娃。你可以把她戴在头上、摆在唱片机旁，也可以登记成伙伴，让平板记住你们初遇、旅行和互相救援的日子。

![早期游戏实拍，模型比例与材质后续有调整 / Earlier build; scale and materials have changed](docs/media/riverbank.png)

| 模组资料 | 内容 |
|---|---|
| Mod ID | `blue_archive_plushies_plus` |
| 类型 | 非官方同人 · 装饰摆件、收集、陪伴、联机赠礼 |
| 收录 | 4 所学院，26 位学生，34 款娃娃。27 款消耗纸样，7 款通过互动发现 |
| 运行环境 | Minecraft Java 1.21.1，Java 21，NeoForge 21.1.x（测试：21.1.268） |
| 安装位置 | 客户端与服务端均需安装相同版本；JEI 可选 |
| 语言与声音 | 简体中文、英语、日语、韩语。模型与贴图内置，常规构建不含角色录音 |

[下载 RC.1 模组 JAR](https://github.com/YuHkino/Blue-Archive-Plushies-Plus/releases/download/v1.0.0-rc.1/BlueArchivePlushiesPlus-neoforge-1.21.1-1.0.0-rc.1.jar) · [预发布说明与校验值](https://github.com/YuHkino/Blue-Archive-Plushies-Plus/releases/tag/v1.0.0-rc.1)

> **公开候选版，仍在验收。** 客户端和服务端均将同一份 JAR 放入 mods，移出旧版。无需安装 Studio 或语音包。先备份整个世界，使用新世界或格式 3 的隔离副本。Beta.1 格式 2 的伙伴台账不能直接升级。回退时同时恢复旧程序与匹配的世界备份（含玩家、维度和交接日志）。详见[技术复审](docs/BETA_REVIEW.md)。

**RC.1 · 变体事件扩展。** 内容作者可[自定义行为与条件](docs/STUDIO_UNLOCKS.md)，例如手持本体在夜间乘坐矿车。 34 款娃娃和 8 款变体的解锁规则不变。普通 JAR 无需录音即可使用。本地测试可选普通版加[独立语音 ZIP](docs/VOICE_PACK.md)，或只装内置语音版，二者不要混装。见[本地构建说明](docs/development.md#local-integration-build)。

<details>
<summary>内容创作者：变体事件与已有角色编辑</summary>

本体工具读取 [Content 1.0 内容快照](docs/STUDIO_CONTENT.md)。可以用[事件编辑器](docs/STUDIO_UNLOCKS.md)组合按压娃娃时的触发条件，也可以在[修改款式前预览](docs/STUDIO_LIFECYCLE.md)受影响的变体、译文和共享资源。暂时停止制作可选择隐藏；若要移除原始资源并保留注册 ID，则选择封存。

这些是本体侧命令行工具，不包含 Studio 界面。变更须经审核、重新构建，并在客户端与服务端同步更新后重启。

</details>

## 目录

| 我想…… | 直接查阅 |
|---|---|
| 从零开始 | [安装与第一只娃娃](#start) · [物品与配方](#recipes) · [普通与伙伴](#types) |
| 集齐全款 | [34 款图鉴](#catalogue) · [摆放与舞蹈](#play) · [夏莱平板与语音](#tablet) |
| 培养伙伴 | [档案与羁绊](#我的伙伴与回忆) · [增益与守护](#upgrades) · [特殊回忆](#memories) |
| 联机或管理存档 | [赠送与找回](#mail) · [配置与命令](#server) · [常见问题](#faq) |
| 其他资料 | [英文首页](README.md) · [源码构建](#guides) · [素材来源](CREDITS.md) |

<a id="start"></a>

## 安装与第一只娃娃

将一个与加载器匹配的模组 JAR 放入实例的 `mods/`，更新时移出旧版。不要把仓库源码 ZIP 当作模组，也不要同时安装同版本的不同构建。需要自行构建时见[源码构建](#guides)。

**可选：JEI**　可点击缝纫机标题栏查询配方，未安装 JEI 也能使用缝纫机。从 `1.2.0-beta.2` 起，BAPP 不再限制 JEI 的安装版本。若缺少展示接口，BAPP 会跳过配方联动。JEI 自身需要的前置仍须安装。详见[兼容性说明](docs/COMPATIBILITY.md)。

![电子缝纫机合成与材料 / Sewing station and materials](docs/media/first-stitch.svg)

**从空背包到第一只普通娃娃**（已有工作台，默认材料）：铁锭 ×2、红石粉 ×1、木板 ×3、纸 ×1、线 ×5、羊毛 ×2。线中有 1 根用来做纸样，另外 4 根用于缝制。

![空白纸样、电子缝纫机和白子成品 / Learn the pattern, sew and collect Shiroko](docs/media/workshop.png)

*下方各节的中英双语步骤图均用本版模型离线渲染，物品比例按图解调整，并非游戏界面截图。*

1. **制作电子缝纫机**　在工作台左上和中左各放 1 个铁锭，右中放 1 份红石粉，底行放 3 块木板（可混用）。放下后右击打开。
2. **解锁纸样**　保持工作槽为空，选择一款基础款娃娃并点击“解锁纸样”。每款基础纸样都需要 1 张空白纸样，用 1 张纸和 1 根线无序合成。解锁后可反复缝制。
3. **缝制**　每只默认消耗 2 块羊毛（任意颜色，可混用）和 4 根线，放在主背包或快捷栏。普通模式用 − / + 选择 1–16 只，或点模式按钮切换到「伙伴」单只制作。服务器可按款式调整材料，按总量一次扣除。成品进入工作槽，取走后可继续缝制。关闭界面时，成品会退回背包，放不下则掉落在附近。

例如，想给两位朋友各做一只白子摆件，学会白子纸样后只需再准备 4 块羊毛和 8 根线，数量调到 2 即可。如果要通过平板正式赠送，则要先把娃娃登记为伙伴，并另备礼盒。

<a id="recipes"></a>

## 物品与配方

除电子缝纫机和舞步场记板外，表中的合成均为无序配方。物品 ID 省略命名空间 `blue_archive_plushies_plus:`。

| 物品 | 合成材料 | 用途 |
|---|---|---|
| [电子缝纫机](src/main/resources/data/blue_archive_plushies_plus/recipe/sewing_station.json) `sewing_station` | 铁锭 ×2、红石粉 ×1、任意木板 ×3 | 学习纸样、缝制、升级和充能 |
| 空白纸样 `blank_pattern` | 纸 ×1、线 ×1 | 学习一款纸样，或作为平板材料 |
| 夏莱平板 `schale_tablet` | 书 ×1、空白纸样 ×1 | 查看学生、管理伙伴、赠送和找回 |
| 娃娃礼盒 `gift_box` | 纸 ×2、线 ×1 | 正式寄出时消耗一个 |
| 定姿胸针 `pose_pin` | 铁粒 ×1、青金石 ×1 | 固定或解除摆件姿势，可反复使用 |
| 舞步场记板 `action_controller` | 青金石 ×1、紫水晶碎片 ×2、铜锭 ×1、线 ×1 | 选择动作或重播 |
| 羁绊印章（＋、−） | 无生存配方 | [测试专用](#server)，会改变真实羁绊 |

**舞步场记板的工作台摆法**（[查看配方文件](src/main/resources/data/blue_archive_plushies_plus/recipe/action_controller.json)）：

| 左列 | 中列 | 右列 |
|:---:|:---:|:---:|
| — | 青金石 | — |
| 紫水晶碎片 | 铜锭 | 紫水晶碎片 |
| — | 线 | — |

<a id="types"></a>

## 普通娃娃与伙伴娃娃

| 项目 | 普通娃娃 | 已登记伙伴 |
|---|---|---|
| 缝制 | 默认模式，一次 1–16 只 | 伙伴模式，一次 1 只 |
| 堆叠 | 款式和组件相同时最多 16 只 | 每只有独立编号，不堆叠 |
| 摆放、头戴、揉捏、跳舞 | 支持 | 支持 |
| 解锁互动纸样 | 支持 | 支持 |
| 个人羁绊、回忆、定位 | 无 | 由登记人使用 |
| 安装增益、图腾充能、正式赠送 | 先登记 | 支持 |
| 遗失 | 遵循普通物品规则 | 有条件保护，不能保证找回 |

**如何收录**：制作时选择伙伴，或将普通娃娃放在副手，打开夏莱平板 → 我的伙伴 → 收录副手娃娃。每次只登记一只，多只时需背包空位，剩余的仍是普通娃娃，可在同一页面继续收录。事后登记不补造制作人和日期。升级、充能和正式赠送请使用伙伴。

![副手放星野，主手使用夏莱平板，确认收录 / Adopt Hoshino with the Schale Tablet](docs/media/adoption.png)

**收藏记录与纸样知识分开保存。** 缝制、正式签收或在平板中手动收录才会登记。拿到普通娃娃不会自动编号或建档。只学会纸样不算已收集，赠品也不会教你对应的纸样。

<a id="catalogue"></a>

## 34 款娃娃图鉴

**资料按学生，纸样和收集按款式，羁绊按玩家与单只伙伴。** 例如两只星野可以有不同的羁绊，但你无需学习两次星野纸样。名册里有 8 款变体，其中 Beena 与日奈共用资料，仍需消耗一张空白纸样。

「纸样」在空工作槽中消耗一张空白纸样。按压时先放下基础款，主手留空，按住使用键；手持条件允许主手或副手，群系与矿车每秒检查一次。互动不消耗娃娃或副手道具，不要求伙伴身份。已学会的纸样永久保留，星野两款分别解锁。推荐增益仅供选配。


<details>
<summary>展开 34 款图鉴：学院、款式、ID、解锁方式及推荐增益</summary>

| 学院 | 款式 / Design | ID | 解锁方式 | 推荐增益 |
|---|---|---|---|---|
| 阿拜多斯 | 白子 · Shiroko | `shiroko` | 纸样 | 速度 |
| 阿拜多斯 | 星野 · Hoshino | `hoshino` | 纸样 | 抗性提升 |
| 阿拜多斯 | 流浪星野 · Hoshino-Wandering | `hoshino-wandering` | 手持星野到访 3 种群系 | 抗性提升 |
| 阿拜多斯 | 星野·独立版 · Hoshino-Classic | `hoshino-classic` | 按压起舞的星野 | 抗性提升 |
| 阿拜多斯 | 芹香 · Serika | `serika` | 纸样 | 急迫 |
| 阿拜多斯 | 野宫 · Nonomi | `nonomi` | 纸样 | 力量 |
| 阿拜多斯 | 绫音 · Ayane | `ayane` | 纸样 | 夜视 |
| 阿拜多斯 | 绫音·二 · Ayane-II | `ayane-ii` | 副手拿空地图，按压绫音 | 夜视 |
| 格黑娜 | 日奈 · Hina | `hina` | 纸样 | 力量 |
| 格黑娜 | Beena | `beena` | 独立纸样 | 力量 |
| 格黑娜 | 睦月 · Mutsuki | `mutsuki` | 纸样 | 隐身 |
| 格黑娜 | 睦月·二 · Mutsuki-II | `mutsuki-ii` | 副手拿烟花火箭，按压睦月 | 隐身 |
| 格黑娜 | 遥香 · Haruka | `haruka` | 纸样 | 抗火 |
| 格黑娜 | 佳代子 · Kayoko | `kayoko` | 纸样 | 隐身 |
| 格黑娜 | 爱露 · Aru | `aru` | 纸样 | 力量 |
| 格黑娜 | 震惊爱露 · Aru-Shocked | `aru-shocked` | 手持爱露，在爆炸中心 8 格内 | 力量 |
| 格黑娜 | 亚子 · Ako | `ako` | 纸样 | 伤害吸收 |
| 格黑娜 | 千夏 · Chinatsu | `chinatsu` | 纸样 | 生命恢复 |
| 格黑娜 | 伊织 · Iori | `iori` | 纸样 | 夜视 |
| 千年科学学园 | 优香 · Yuuka | `yuuka` | 纸样 | 急迫 |
| 千年科学学园 | 优香·Motors · Yuuka-Motors | `yuuka-motors` | 手持优香乘坐矿车 | 急迫 |
| 千年科学学园 | 小雪 · Koyuki | `koyuki` | 纸样 | 幸运 |
| 千年科学学园 | 冰冻小雪 · Koyuki-Ice | `koyuki-ice` | 站在细雪中按压小雪 | 幸运 |
| 千年科学学园 | 莉音 · Rio | `rio` | 纸样 | 急迫 |
| 千年科学学园 | 诺亚 · Noa | `noa` | 纸样 | 夜视 |
| 千年科学学园 | 时 · Toki | `toki` | 纸样 | 速度 |
| 千年科学学园 | 明日奈 · Asuna | `asuna` | 纸样 | 跳跃提升 |
| 千年科学学园 | 花凛 · Karin | `karin` | 纸样 | 力量 |
| 千年科学学园 | 尼禄 · Neru | `neru` | 纸样 | 力量 |
| 千年科学学园 | 朱音 · Akane | `akane` | 纸样 | 急迫 |
| 阿里乌斯 | 亚津子 · Atsuko | `atsuko` | 纸样 | 生命提升 |
| 阿里乌斯 | 纱织 · Saori | `saori` | 纸样 | 水下呼吸 |
| 阿里乌斯 | 日和 · Hiyori | `hiyori` | 纸样 | 缓降 |
| 阿里乌斯 | 美咲 · Misaki | `misaki` | 纸样 | 生命恢复 |

</details>

<a id="play"></a>

## 摆放、揉捏与舞蹈

<img src="docs/media/squeeze.gif" width="35%" alt="揉捏白子 / Squeezing Shiroko"> <img src="docs/media/dance.gif" width="61.6%" alt="娃娃同步起舞 / Plushies dancing together">

*左：手持白子侧弯回弹。右：多只娃娃跟随同一音源起舞。两张动图为动作演示。*

| 想做什么 | 怎么做 |
| --- | --- |
| 手持揉捏 | 手持娃娃长按使用键：娃娃随机上下压扁或朝左、右弯曲，松开后回弹。 |
| 按住地面娃娃 | 主手留空，对着摆好的娃娃按住使用键：娃娃先压到约三分之二高度，**保持按压**；松手、准星移开或打开界面后才弹性回弹。动作会同步给其他玩家。 |
| 摆放与收回 | 右击完整支撑面或干燥下半砖的顶面来摆放。收回时保持**主手留空**、潜行右击；副手可以拿着东西。 |
| 戴在头上 | 放入头盔槽，不提供护甲，也不触发图腾守护或舞蹈。已安装增益的伙伴可在双手都没有可用增益时提供效果。 |
| 定姿胸针 | 1 个铁粒和 1 个青金石无序合成。手持胸针右击已摆放的娃娃，锁定当时的朝向，恢复正常比例并停止跳舞。仍可空手按压，再用胸针解除。可重复使用，收回娃娃后保留设置。 |
| 同步舞蹈 | 在 16 格内播放唱片，或连续触发音符盒至少 3 次。同一音源附近的娃娃会一起旋转、随拍轻弹；后摆放的娃娃也会跟上。想队列整齐，摆放时请朝同一方向。 |
| 可选音乐联动（仅 1.1 测试版） | 在 16 格内用 NetMusic 播放器、大喇叭广播或 Iam Music Player Renewed 音箱播放。服务端检测到播放时，娃娃会按固定节拍跳舞，也能满足音乐类解锁条件。指定唱片仍要使用对应唱片。上方 RC.1 下载版尚未包含此功能。 |

**音符盒为什么不动？** 同时响起的和弦只算一次。相邻有效触发间隔为 2–24 游戏刻（20 TPS 时约 0.1–1.2 秒）。可以先每隔半秒触发一次，连续三次试验。若仍不跳，检查胸针、距离及客户端的 `musicDance`。只想让娃娃随拍轻弹，可关闭 `musicRotation`。

### 舞步场记板

![用场记板选动作、重播和用胸针定姿 / Select a motion, replay it and pin the pose](docs/media/cue.png)

- **选择动作**：主手拿场记板，右击摆好的娃娃。左键或回车确认，右键或 Esc 取消。轮盘默认八格，超出的动作进入滚动列表。
- **播放与重播**：默认舞蹈全款共用。常规构建还包含遥香和莉音各自的单次动作，选中后不需要音乐，结束时恢复原有舞蹈或静止。潜行右击可重播。
- **预设与定姿**：副手持一只娃娃，对空使用场记板只保存选择，放下后还需手动触发单次动作。胸针定姿优先，并会中断单次动作。

<a id="tablet"></a>

## 夏莱平板

本开发版将夏莱平板改为 `blue_archive_plushies_plus:schale_tablet`，不迁移旧平板。更新前请完整备份测试世界。旧平板可能消失，请用一本书和一张空白纸样重新合成。客户端和服务端需同步更新。

手持右击进入主页。子页面按 Esc 返回上一级，在主页按 Esc 关闭。

| 图标 | 入口 | 功能 |
|:---:|---|---|
| <img src="src/main/resources/assets/blue_archive_plushies_plus/textures/gui/apps/roster.png" width="54" alt="学生名册"> | **学生名册**<br>Roster | 按学院、星标、收集状态和变体筛选；查看资料与语音。 |
| <img src="src/main/resources/assets/blue_archive_plushies_plus/textures/gui/apps/partners.png" width="54" alt="我的伙伴"> | **我的伙伴**<br>My companions | 收录副手娃娃，查看羁绊、回忆、赠送记录，星标或定位伙伴。 |
| <img src="src/main/resources/assets/blue_archive_plushies_plus/textures/gui/apps/compose.png" width="54" alt="赠送娃娃"> | **赠送娃娃**<br>Send a gift | 选择在线收件人、包装色和留言，确认寄出。 |
| <img src="src/main/resources/assets/blue_archive_plushies_plus/textures/gui/apps/office.png" width="54" alt="失物与邮件"> | **失物与邮件**<br>Mail & returns | 签收、退回或撤回礼物，查看失物、托管和归还状态。 |
| <img src="src/main/resources/assets/blue_archive_plushies_plus/textures/gui/apps/goals.png" width="54" alt="进度"> | **进度**<br>Progress | 打开原版进度界面，查看「与你相伴的日常」。 |
| <img src="src/main/resources/assets/blue_archive_plushies_plus/textures/gui/apps/preferences.png" width="54" alt="设置"> | **设置**<br>Settings | 打开模组配置，调整语音、粒子、通知、显示距离等。 |

### 学生名册与档案

搜索名称或 ID，用滚轮或箭头翻页。拖动大图旋转模型，右击复位。点关联款式可以切到同一学生的其他娃娃。名册的款式收藏与「我的伙伴」中某只娃娃的星标是两回事。

| 页面 | 解锁条件 | 阅读和操作 |
|---|---|---|
| 基本资料 | 无需收集 | 点「查看档案」。滚轮、↑/↓ 或拖动右侧滚动条连续阅读；Page Up / Down 快速滚动，Home / End 跳到首尾 |
| 语音鉴赏 | 收集对应款式，不要求创建伙伴 | 分类箭头切组，滚轮或 Page Up / Down 翻页，空格播放或停止。每款最多 30 条 |
| 两页通用 | — | ←/→ 切换学生，Esc 返回。字幕只显示当前语言；旧包没有逐句资料时不补猜译文 |

### 随行语音

常规构建不附录音。装有匹配资源时，自动语音仅自己听见，依次查找主手、副手和头戴位的对应语音池。收进背包、打开界面或正在试听时，不会触发新的随行语音。

| 场景 | 触发与间隔（按 20 TPS） |
|---|---|
| 闲聊 | 默认随机 90–150 秒；可切换为 180–300 秒、30–60 秒或关闭。遇敌时暂停 |
| 遇敌 | 检查 10 格内可见、非友方的怪物。至少连续 5 秒未发现后才算新一轮靠近，冷却 45 秒 |
| 进食 | 完成进食才判定，中断不算。优先普通进食池，缺少时才尝试移动进食池。冷却 30 秒 |

自动语音共用计时，切换装备不会重置。播放后留有 10 秒静默间隔。关闭闲聊不会同时关闭遇敌和进食，后两项由 `voiceEvents` 控制。

## 我的伙伴与回忆

右键打开夏莱平板，点 **我的伙伴**。每只伙伴拥有独立编号。搜索名称、昵称或编号，并按最近、羁绊、陪伴时间或相遇时间排序；可筛选当前携带或曾经赠送的伙伴。**陪伴档案** 会显示双方经历。编号只在档案中显示一处，可选隐藏、短编号或完整编号；**复制编号** 始终复制完整 UUID。**回忆记录** 按游戏日列出相遇、冒险和救援等事件。优先展示背包里的娃娃，每批加载 64 只，继续翻页可访问后续记录。服务台同样支持跨批浏览。无法追溯的制作信息显示为横线。

**归属**　制作人、当前登记人和临时携带者可以是不同的人。正式签收或服主允许的副手收录会移交管理权，捡起、代拿、放置不会。移交后原登记人仍可查看、星标或清除自己的档案，不能继续定位或解除伙伴。

**星标与首页**　星标伙伴优先排列，首页使用第一个星标伙伴。即使设置为隐藏编号，「复制编号」仍会复制完整 UUID。

### 羁绊成长

同一名玩家与同一只伙伴单独计分，不随时间衰减。下表为稳定陪伴时的基础收益，不含首次回忆等额外奖励。

| 陪伴方式 | 每分钟羁绊 |
| --- | ---: |
| 主手、副手或头戴 | 2 |
| 未选中的快捷栏 | 1 |
| 自己登记、摆放在 8 格内的娃娃，最多同时计时 8 只 | 0.5 |
| 普通背包或箱子 | 0 |

| 羁绊等级 | 1 | 2 | 3 | 4 | 5 |
|---|---:|---:|---:|---:|---:|
| 累计点数门槛 | 0 | 100 | 350 | 900 | 2,000 |
| 可成长增益的等级上限 | I | I | II | II | III |

按压额外 +2 点（每分钟至多一次），音乐额外 +3 点（每五分钟至多一次）。成功触发伙伴守护 +50 点；携带并首次记录新的非主世界维度 +30 点。首次回忆另计。纯靠手持从 0 到 100 点需约 50 分钟，实际可能更快。

档案提供两种管理操作。**清除个人档案** 会重置当前玩家与该娃娃的羁绊、回忆和陪伴统计，保留娃娃、Buff、编号、制作信息及赠送履历；之后拾取娃娃或主动互动会从零开始建立个人档案，制作人和制作日期仍从共享履历读取。

**解除伙伴** 需要当前登记人副手拿着原件，在平板中确认两次。已解锁增益（即便停用）、已充能、托管中或存在冲突时不能解除。解除后原物品变回普通娃娃，保留自定义名称，原编号、羁绊和共享履历不再可用。再次登记会分配新编号。丢失实物时只能清除个人档案，不能远程销毁或补发。

<a id="upgrades"></a>

## 增益与图腾守护

把伙伴娃娃放在电子缝纫机的工作槽里即可选择升级；新娃娃默认**没有增益、未充能**。

| 升级 | 花费 | 效果 |
| --- | --- | --- |
| 安装增益 | 首次紫水晶碎片 ×1、线 ×2 | 从 14 种效果中选一种。换效果、关闭、重新开启均免费 |
| 图腾充能 | 每次 1 个不死图腾 | 最多储存 1 次守护。手持时自动抵挡一次原版图腾可挡的致命伤，消耗充能并保留娃娃和增益。也可以在另一只手持不死图腾，潜行对空使用来充能。 |

**增益优先级：主手 → 副手 → 头戴，只取第一个可用效果。** 不会把多个娃娃的效果叠加，也不会自动改选等级最高的伙伴。摆件、展示框、普通背包和箱子内不提供增益。

| 最高等级 | 可选增益 |
|---|---|
| III | 速度、急迫、幸运、跳跃提升 |
| II | 抗性提升、力量、伤害吸收、生命恢复、生命提升 |
| I | 隐身、抗火、夜视、水下呼吸、缓降 |

**例子：** 三级羁绊的白子选速度，头戴可提供速度 II。若主手再拿一只启用了夜视的伙伴，则只取夜视 I。把主手伙伴的增益关闭后，白子的速度再次生效。赠送后按新登记人的个人羁绊重新计算。

**守护只检查双手。** 原版不死图腾优先；两手都有可用充能时优先主手。触发后保留娃娃和已安装增益，消耗一次充能，生命值设为 1 点（半颗心），并获得生命恢复 II（45 秒）、伤害吸收 II（5 秒）、抗火 I（40 秒）。虚空等绕过无敌的伤害不会触发。头戴伙伴即使已充能也不能替你挡下致命伤。

<a id="memories"></a>

## 进度与特殊回忆

平板「进度」打开原版进度页。收集 5、15、34 款各有里程碑；同一伙伴的陪伴时长和同行距离则分别记录 1、10、100 小时与 1、10、100 公里。放在附近的伙伴可以累计陪伴时间，但不会跟着玩家增加同行距离。

<details>
<summary>展开查看部分隐藏回忆的触发条件（含剧透）</summary>

以下以自己登记的伙伴为准。需要手持或头戴时，主手、副手和头盔槽均可。

| 回忆 | 条件 |
|---|---|
| 午休时间 | 手持或头戴星野系列，在允许使用床的维度，白天右击床 |
| 预算之内 | 手持或头戴优香系列，与村民交易 |
| 狼与白子 | 手持或头戴白子，成功驯服狼 |
| 二次冷冻 | 带冰冻小雪进入细雪，可放在快捷栏、手中或头上 |
| 小型音乐节 | 自己登记的至少 5 只伙伴在身边 8 格内同时随音乐起舞，计入的伙伴不能被胸针定姿 |
| 终末见证者 | 手持或头戴伙伴，在距离末影龙不足 128 格处见证它倒下 |
| 第五次奇迹 | 同一只伙伴救你 5 次 |
| 初见即守护 | 与伙伴相遇的游戏日内就触发它的守护 |

</details>

<a id="mail"></a>

## 赠送与失物招领

### 正式赠送

![礼盒放背包，伙伴放副手，主手使用夏莱平板 / Gift box in inventory, companion in offhand and tablet in main hand](docs/media/parcel.gif)

1. **礼盒** 用 2 张纸和 1 根线无序合成。主手持平板，副手持一只自己登记的可赠送伙伴，背包放一个礼盒。
2. **赠送娃娃** 输入在线玩家的游戏名，填写最多 80 个字符的留言，选择包装色并确认两次。寄出即消耗礼盒，撤回或退回不退包装。娃娃原件由世界存档保管。
3. **失物与邮件** 可签收、退回或在签收前撤回，操作前留一个背包空位。收件箱最多同时等待签收 24 件。签收后保留制作信息、充能、升级和编号，双方各自保留羁绊。**我的伙伴 → 赠送记录** 展示最近 8 条与自己有关的赠送留言。回到曾经的持有人身边还会解锁重逢回忆。

**示例：** 把一只已经充能的伙伴暂时交给朋友保管，并不会移交定位权。通过平板正式签收后，朋友才成为新的登记人；充能随原件保留，个人羁绊不会相加。

### 遗失后按什么顺序找？

1. **先确认类型。** 普通娃娃没有定位和失物保护。伙伴先查看档案和最近位置，留意背包、末影箱、展示框和存储容器。
2. **查找原件。** 当前登记人选中伙伴后点「陪伴档案 → 定位」，在同维度 64 格内查找，最长 60 秒。已在自己背包时会提示具体位置；打开背包或存放娃娃的箱子可查看天蓝色槽位框。支持放置、展示框、掉落物、附近玩家、生物装备及可读容器；搜索有层数与容量上限。自己的末影箱、鼠标指针、服务台和自动归还队列有单独提示。世界目标显示坐标和距离；找回后短暂提示并结束。未加载区块、离线背包和第三方仓储网络不在查找范围内。
3. **查看「失物与邮件」。** 正常到期的伙伴默认由登记人免费领取；虚空及满足条件的满级死亡保护走自动归还队列。背包满时先腾空位，死亡地点未加载时按提示返回核查。
4. **出现异常时停止操作。** 「去向未确认」只提供最后位置和编号，不根据线索或日志补发。「已暂停」表示存在数据冲突，原物品不会自动换号。请检查箱子、墓碑、离线玩家及仓储网络，并把完整 UUID 交给管理员。不能核实的物品不要销毁，也不要单独回滚玩家数据。

伙伴掉落物抵御火焰、岩浆、爆炸和仙人掌。主动销毁、第三方强制删除和不完整的存档回滚无法保证恢复。若墓碑或背包恢复模组已经接管死亡掉落，建议关闭 `keepMaxBond`，只保留一套接管机制。

<a id="server"></a>

## 服主、配置与命令

<details>
<summary>服务器配置与羁绊测试印章</summary>

`allowCompanionRegistration` 关闭后禁用伙伴缝制及无主普通娃娃的新登记；此时创造模式摆放或放入展示框会保留原件身份，手中副本变回普通娃娃，不删除旧伙伴或中断已有归还。`detailedCompanionHistory` 关闭后暂停新增共享维度及冒险日期，时长与距离仅保存在玩家个人档案，赠送只累计次数，旧赠送明细暂不展示。个人羁绊、里程碑和安全回执仍保留。两项默认开启。

**服务器**　`bindOwner` 默认关闭，允许自由交换。开启后限制其他玩家直接拾取、使用、锁定、取回和破坏已绑定娃娃，正式赠送仍可转交。它无法代替领地保护或阻止所有外部管道搬运。可用 `keepMaxBond` 控制满级死亡保护，`autoReturnExpired` 可改为到期自动返还。清理工具支持物品标签时，可将 `#blue_archive_plushies_plus:plushies` 加入白名单。

**调试印章**　在平板的 **设置** 中开启“启用羁绊测试印章”。创造模式单人存档启用后可直接使用。专用服务器默认仍要求权限等级 2；关闭“羁绊测试印章要求管理员权限”会允许所有持有印章的玩家修改羁绊，请只在可信测试环境中关闭。

羁绊印章（＋、−）为无配方的羁绊测试道具，可从创造栏或指令取得。主手持印章、副手持自己登记的一只伙伴，对空右击增加或减少 1 点羁绊，潜行右击调整 100 点，可重复使用。会真实改变该玩家与这只娃娃的羁绊，建议在测试世界操作。

</details>

<details>
<summary><strong>创造模式指令</strong></summary>

```mcfunction
/give @s blue_archive_plushies_plus:sewing_station
/give @s blue_archive_plushies_plus:blank_pattern
/give @s blue_archive_plushies_plus:schale_tablet
/give @s blue_archive_plushies_plus:gift_box
/give @s blue_archive_plushies_plus:pose_pin
/give @s blue_archive_plushies_plus:bond_test_plus
/give @s blue_archive_plushies_plus:bond_test_minus
/give @s blue_archive_plushies_plus:action_controller
/give @s blue_archive_plushies_plus:hoshino
```

</details>

<details>
<summary><strong>客户端设置与默认值</strong></summary>

模组列表 → Blue Archive Plushies Plus → 配置。Settings are available under Mods → Blue Archive Plushies Plus → Config.

服务端 / SERVER: `allowCompanionRegistration=true`, `detailedCompanionHistory=true`, `bindOwner=false`, `keepMaxBond=true`, `autoReturnExpired=false`.

通用调试选项 / COMMON (bond testing): `enableBondTools=false`, `bondToolsRequireOp=true`.

`config/blue_archive_plushies_plus-client.toml`

| 设置 / Setting | 默认 / Default | 作用 / Purpose |
| --- | --- | --- |
| `voiceVolume` | `0.85` | 角色语音音量，范围 0–1 / Voice volume from 0 to 1 |
| `voices` | `true` | 角色语音 / Character voices |
| `voiceRate` | `NORMAL` | 随行闲聊间隔（秒，20 TPS） / Idle chatter interval (seconds at 20 TPS): `OFF` 关闭 / off, `RARE` 180–300, `NORMAL` 90–150, `FREQUENT` 30–60 |
| `voiceEvents` | `true` | 遇敌和吃完食物时的语音，独立于闲聊频率 / Encounter and finished-meal lines, independent of idle chatter |
| `musicDance` | `true` | 音乐舞蹈总开关 / Music dance |
| `musicRotation` | `true` | 关闭后只上下弹，胸针锁定优先 / Disable spin for bounce only. The pin still stops all dance motion. |
| `sideSqueeze` | `true` | 手持随机侧弯 / Random sideways squeeze |
| `musicParticles` | `true` | 舞蹈音符与星芒 / Dancing notes and stars |
| `musicParticleDensity` | `STANDARD` | 轻量、标准、活跃 / LIGHT, STANDARD, LIVELY |
| `musicParticleDistance` | `24` | 音乐粒子距离 / Music particle range (4–64 blocks) |
| `musicParticleLimit` | `12` | 视野内音乐粒子总上限 / Shared live music particle limit (1–48) |
| `rescueParticles` | `true` | 复活星环 / Rescue star ring |
| `rescueParticleCount` | `16` | 复活星环数量 / Rescue burst count (2–48) |
| `particleSize` | `1.0` | 粒子大小 / Particle scale (0.5–2) |
| `plushRenderDistance` | `64` | 放置娃娃渲染距离 / Render distance (16–128 blocks) |
| `fullDanceDistance` | `128` | 远处普通舞蹈按游戏刻采样 / Standard dance updates once per tick beyond this distance (8–128 blocks) |
| `bondNotices` / `anniversaryNotices` | `true` | 羁绊和纪念日通知分别开关 / Independent bond and anniversary notices |
| `noticeDuration` | `1.0` | 通知时长倍率 / Notice duration multiplier (0.5–3) |
| `partnerSort` | `RECENT` | 伙伴默认排序 / Default partner order (RECENT, BOND, TIME, MET) |
| `partnerCarriedOnly` / `partnerSentOnly` | `false` | 伙伴默认筛选，两项同时开启取交集 / Default filters for carried and previously sent partners. Both apply if enabled. |
| `partnerSerialDisplay` | `SHORT` | 档案编号显示 / Profile ID: HIDDEN, SHORT, FULL |
| `companionLocateEffect` | `true` | 定位轮廓和槽位提示 / Locator outlines and slot highlights |
| `companionLocateHud` | `true` | 定位信息叠层 / Locator HUD |
| `favorites` | `[]` | 客户端星标 / Local favorite IDs |

</details>

<details>
<summary>管理员诊断、恢复和台账维护（权限等级 3）</summary>

管理员（权限等级 3）应先备份整个世界，加载最后发现区域并让相关玩家在线。以下写操作均会记录日志，不能代替手工核查：

- `/bapp inspect <完整编号>`：查看登记状态、暂停原因、托管与日志状态，不发放物品。
- `/bapp reconcile <在线玩家> <完整编号> confirm`：核实后让玩家副手持唯一可信原件，核对登记与回执；也能核实仅保留在服务台或队列的单份托管件。已由死亡模组原样返还的物品可核销完全相同的待返还件。

**存档维护**　客户端和服务器同步升级。先备份完整世界（特别是 `data/blue_archive_plushies_plus_journal/`、玩家数据和维度），回退必须同时还原旧包和旧世界，不能拿新版世界直接降级。封存款保留旧物品及编号，使用统一外观，不能重新制作。没有移除现有 34 款。

管理员（权限等级 3）可用 `/bapp storage status` 查看计数，`audit` 核对回执及托管冲突，`cleanup preview` 预览空队列，完整备份后再执行 `cleanup confirm`。这些操作不会扫描离线背包或补发物品。

</details>

<a id="faq"></a>

## 常见问题

| 现象 | 建议检查 |
|---|---|
| 材料够，却不能制作 | 工作槽需为空；先学纸样，检查主背包或快捷栏里的材料是否够整批消耗，以及服务器是否修改了配方 |
| 拿到了赠品，为什么还不能做同款？ | 收集记录不传授纸样。查[图鉴](#catalogue)中的解锁方式 |
| 头戴有增益，为什么没有救命？ | 两套判定独立。守护需要手持并有充能；头戴只能提供符合条件的增益 |
| 副手收录失败 | 拆堆时留一个空位，确认服务器允许登记。核对是否已成功，再重新打开平板刷新副手状态 |
| 语音已解锁但没有声音 | 解锁只代表满足收集条件。常规包没有录音；有匹配资源时再检查语音开关、音量和分类 |
| 领取、清除或解除伙伴没有回复 | 先核对实际物品与档案状态。不要重复提交不可逆操作；必要时请管理员检查台账 |
| 想给服务器改配方 | 查看[缝制材料约定](docs/RESOURCE_CONTRACT.md#自定义缝制材料)。本版不要把可能装有物品的容器设为材料 |

<a id="guides"></a>

## 从源码构建

使用 JDK 21，在项目根目录运行下列命令之一，从 `build/libs/` 获取常规 JAR。

| Windows | macOS / Linux |
|---|---|
| `.\gradlew.bat build` | `./gradlew build` |

[公共与加载器目录](docs/ARCHITECTURE.md#layout) · [开发与测试](docs/development.md) · [兼容性](docs/COMPATIBILITY.md) · [角色 ID](src/main/resources/bapp/plushies.json) · [资源接口](docs/RESOURCE_CONTRACT.md) · [当前状态](docs/DEVELOPMENT_STATUS.md)

## 致谢与免责声明

原始娃娃模型与贴图来自 [NKYS plush team](https://x.com/hitoriyama_san)。本项目为非官方同人作品；《蔚蓝档案》及角色权利归各自权利人所有。请尊重原资源包的使用条款。

常规构建不包含角色录音。详见[语音来源与免责声明](CREDITS.md)和[学生资料依据](docs/STUDENT_SOURCES.md)。参见[可选语音 ZIP 安装与移除](docs/VOICE_PACK.md)。

[返回顶部](#blue-archive-plushies-plus) · [English](README.md)
