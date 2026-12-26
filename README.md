# Blue Archive Plushies Plus

**Minecraft Java 1.21.1 · NeoForge 21.1.x · Java 21 · 0.4.0-beta.1**

[简体中文](#zh-cn) · [English](#english) · [玩家指南 / Player guide](docs/PLAYER_GUIDE.md) · [版本记录 / Changelog](CHANGELOG.md) · [致谢 / Credits](CREDITS.md)

<img src="docs/media/squeeze.gif" width="35%" alt="揉捏白子 / Squeezing Shiroko"> <img src="docs/media/dance.gif" width="61.6%" alt="娃娃同步起舞 / Plushies dancing together">

<a id="zh-cn"></a>

## 简体中文

把喜欢的学生缝成一只娃娃。你可以把她戴在头上、摆在唱片机旁，也可以登记成伙伴，让平板记住你们初遇、旅行和互相救援的日子。

这是非官方《蔚蓝档案》同人模组。**26 位学生，34 款娃娃**，支持简体中文、英语、日语和韩语。模型和贴图已内置，常规构建不含角色录音。

> **内部测试，尚未公开发布。** 请先备份整个世界（含玩家、维度和交接日志），在副本上测试。联机两端须同版；回退时同时恢复旧程序与匹配的世界备份。已知风险包括异常台账、伙伴代次和自定义缝制材料，详见[技术复审](docs/BETA_REVIEW.md)。

### 安装与第一次缝制

安装 NeoForge（测试版本 21.1.268），把一个模组 JAR 放进实例的 `mods/`。源码 ZIP 不能直接安装。JEI 可选；使用它时点击缝纫机标题查看配方，「＋」只预选，不扣材料。

![电子缝纫机合成与材料 / Sewing station and materials](docs/media/first-stitch.svg)

1. 在工作台左上、中左各放一个铁锭，右中放红石粉，底行放三块木板。放下电子缝纫机，右击打开。
2. 纸和线各一份无序合成空白纸样。工作槽留空，选基础款并解锁。每款学一次，以后可反复缝制。
3. 背包备好每只默认需要的两块羊毛和四根线。普通模式可一次做 1–16 只，伙伴模式一次一只。取走工作槽里的成品。
4. 用书和空白纸样无序合成夏莱平板。右击打开**学生名册**，点「查看档案」连续滚动阅读。8 款变体共用本体资料；语音按款式收集解锁，播放还需要对应录音。

### 我的伙伴与回忆

| 你想做什么 | 做法 |
|---|---|
| 装饰或互动 | 普通娃娃同款同组件可堆叠至 16。长按使用键揉捏，右击摆放，主手留空潜行右击收回。普通娃娃没有找回保护。 |
| 解锁变体 | 在 16 格内播放唱片或连续触发音符盒至少三次，空手按住起舞的基础款。Beena 与日奈共用资料，但仍用独立纸样。 |
| 记录陪伴 | 普通娃娃放副手 → 我的伙伴 → 收录副手娃娃。每次一只，拆堆需空位，登记不可逆。学会纸样不等于已收集。 |
| 提升能力 | 将伙伴放入缝纫机，分别安装手持增益、充入不死图腾。新娃娃两者皆无，头戴不触发。 |
| 赠送或寻回 | 平板「赠送娃娃」需副手伙伴、礼盒和在线收件人。登记人可在陪伴档案定位；「失物与邮件」处理签收与失物。未知去向不保证找回。 |

**清除个人档案会重置你的回忆；注销娃娃会作废该编号，无法撤销。** 操作无回复时请先核实结果，不要反复确认。启用墓碑或背包恢复模组前，先检查是否需要关闭 `keepMaxBond`，避免两套死亡接管。

[动作轮盘、胸针、羁绊和配置](docs/PLAYER_GUIDE.md#zh-cn) · [赠送、失物与管理员命令](docs/PLAYER_GUIDE.md#赠送与失物招领) · [缝纫与升级](docs/buff-upgrades.md) · [机制](docs/mechanics.md)

![早期游戏实拍，模型比例与材质后续有调整 / Earlier build; scale and materials have changed](docs/media/riverbank.png)

<a id="english"></a>

## English

Sew a plush, wear it as a hat or put it beside a jukebox. Register a companion to keep a record of your first meeting, travels and rescues. This unofficial Blue Archive fan mod includes **34 designs for 26 students** in Simplified Chinese, English, Japanese and Korean. Models and textures are included; character recordings are not.

> **Internal Beta, not a public release.** Back up the whole world, including player data, dimensions and transfer journals. Test on a copy with matching client and server versions. Roll back the binaries and world backup together. Known risks include incomplete ledgers, malformed companion generations and custom ingredients. See the [review](docs/BETA_REVIEW.md).

### Your first plush

Install NeoForge (tested on 21.1.268) and put one mod JAR in `mods/`, not the source ZIP. JEI is optional. Click the station title to browse JEI recipes; “+” only selects a recipe.

1. Craft the station with iron ingots at top left and middle left, redstone dust at middle right and three planks across the bottom. Place it and right-click.
2. Combine paper and string for a blank pattern. With the work slot empty, unlock a base design once and reuse it.
3. Keep two wool and four string per plush in your inventory by default. Sew 1–16 ordinary plushies or one companion and take the result.
4. Combine a book and a blank pattern for the Schale Tablet. Browse student profiles before collecting anything. Eight variants share their base profiles. Voice entries unlock per collected design and need matching audio to play.

### Companions and memories

- **Play:** Hold use to squeeze. Place a plush and sneak-use with an empty main hand to pick it up. Play a disc within 16 blocks or trigger a note block at least three times in succession. Press a dancing base plush empty-handed to discover variants. Beena shares Hina’s profile but has a separate pattern.
- **Register:** Ordinary plushies stack to 16 when identical and have no recovery protection. Put one in your offhand and register it in My Companions. Splitting a stack needs a free slot. Registration is permanent. Knowing a pattern does not count as collecting the design.
- **Upgrade:** Install a held buff and charge a totem independently at the station. Neither is active by default or while worn as a hat.
- **Gift or find:** Hold a companion in your offhand, keep a gift box in your inventory and choose an online recipient. The registered holder can locate a companion from its profile. Check mail for deliveries and lost items. Recovery is not guaranteed.

Clearing a personal profile resets your memories. **Retiring a companion permanently invalidates its ID.** Check the result before retrying an unresponsive action. Consider disabling `keepMaxBond` when another mod handles graves or inventory restoration.

[Full guide](docs/PLAYER_GUIDE.md#english) · [Mail and recovery commands](docs/PLAYER_GUIDE.md#gifts-and-lost-items) · [Settings and creative commands](docs/PLAYER_GUIDE.md#guides)

<a id="guides"></a>

## 从源码构建 · Build from source

使用 JDK 21，在项目根目录运行下列命令之一，从 `build/libs/` 获取常规 JAR。Use JDK 21 and run the wrapper from the project root. Find the regular JAR in `build/libs/`.

| Windows | macOS / Linux |
|---|---|
| `.\gradlew.bat build` | `./gradlew build` |

[开发与测试 / Development](docs/development.md) · [兼容性 / Compatibility](docs/COMPATIBILITY.md) · [角色 ID / Designs](src/main/resources/bapp/plushies.json) · [资源接口 / Resource contract](docs/RESOURCE_CONTRACT.md) · [当前状态 / Status](docs/DEVELOPMENT_STATUS.md)

## 致谢 · Credits

[角色语音来源与免责声明 / Voice sources and disclaimer](CREDITS.md) · [学生档案来源 / Profile sources](docs/STUDENT_SOURCES.md)

原始娃娃模型与贴图来自 [NKYS plush team](https://x.com/hitoriyama_san)。本项目为非官方同人作品；《蔚蓝档案》及角色权利归各自权利人所有。请尊重原资源包的使用条款。

Original plush models and textures are by the [NKYS plush team](https://x.com/hitoriyama_san). This is an unofficial fan project; Blue Archive and its characters belong to their respective owners. Please respect the original asset terms.

[素材来源 / Asset credits](CREDITS.md) · [开发与构建 / Development](docs/development.md) · [简体中文 ↑](#zh-cn) · [English ↑](#english)
