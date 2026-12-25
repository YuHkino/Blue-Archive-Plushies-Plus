<div align="center">

# Blue Archive Plushies Plus

**把喜欢的娃娃缝出来，戴在头上，或者让它们跟着唱片一起跳舞。**<br>
Sew your favorite plush, wear it on your head, or put on a record and watch the whole group dance.

**Minecraft: Java Edition 1.21.1**　·　**NeoForge 21.1.x**　·　**Java 21**　·　**`0.3.0-alpha.1-dev.32`**

[简体中文](#zh-cn)　·　[English](#english)　·　[更多资料 / Guides](#guides)　·　[致谢 / Credits](CREDITS.md)

<img src="docs/media/squeeze.gif" width="35%" alt="手持白子侧弯回弹 / Shiroko springs back after a squeeze"> <img src="docs/media/dance.gif" width="61.6%" alt="三只娃娃同步旋转回弹 / Three plushies dancing in sync">

<sub>手持揉捏与同步舞蹈 · 动作样片 / Squeeze and dance animation previews</sub>

</div>

<p align="center"><img src="docs/media/first-stitch.svg" width="97%" alt="电子缝纫机合成图和第一只娃娃的材料 / Sewing station crafting grid and first plush materials"></p>

<a id="zh-cn"></a>

## 简体中文

Blue Archive Plushies Plus 是一个非官方的《蔚蓝档案》Minecraft 同人模组。**26 位学生、34 款娃娃**——把喜欢的角色缝出来、摆在地上、戴在头上，或者让整群娃娃跟着音乐一起跳舞。界面支持简体中文、English、日本語和한국어。

> **开发状态**　当前源码为 `0.3.0-alpha.1-dev.32` 开发测试版。默认构建包含已获分发许可的遥香和莉音动作，仍待本版客户端验收。轮盘模糊修复已获用户确认。本仓库及常规构建不包含角色录音，本地语音测试包不会上传到仓库。

### 安装

1. 需要 **Minecraft: Java Edition 1.21.1**、**Java 21** 和 **NeoForge 21.1.x**；目前测试版本为 **NeoForge 21.1.268**。
2. 将一个模组 JAR 放进实例的 `mods/` 文件夹，更新时先移除旧版。联机时客户端和服务端需安装同一版本。模型和贴图已内置于普通构建。
3. 从源码构建：在项目根目录运行 Windows 的 `.\gradlew.bat build`，或 macOS / Linux 的 `./gradlew build`，再从 `build/libs/` 取出 JAR。源码 ZIP 不能直接当作模组安装。

**可选：JEI**　可点击缝纫机标题栏查询配方，未安装 JEI 也能使用缝纫机。已测试 JEI `19.76.1.484` 搭配 Mezz Config `0.7.5`。

### 从第一只娃娃开始

1. **制作电子缝纫机**　在工作台左上和中左各放 1 个铁锭，右中放 1 份红石粉，底行放 3 块木板（可混用）。放下后右击打开。
2. **解锁纸样**　保持工作槽为空，选择一款基础款娃娃并点击“解锁纸样”。每款基础纸样都需要 1 张空白纸样，用 1 张纸和 1 根线无序合成。解锁后可反复缝制。
3. **缝制**　每只默认消耗 2 块羊毛（任意颜色，可混用）和 4 根线，放在主背包或快捷栏。普通模式用 − / + 选择 1–16 只，或点模式按钮切换到「伙伴」单只制作。服务器可按款式调整材料，按总量一次扣除。成品进入工作槽，取走后可继续缝制。关闭界面时，成品会退回背包，放不下则掉落在附近。

### 和娃娃互动

| 想做什么 | 怎么做 |
| --- | --- |
| 手持揉捏 | 手持娃娃长按使用键：娃娃随机上下压扁或朝左、右弯曲，松开后回弹。 |
| 按住地面娃娃 | 主手留空，对着摆好的娃娃按住使用键：娃娃先压到约三分之二高度，**保持按压**；松手、准星移开或打开界面后才弹性回弹。动作会同步给其他玩家。 |
| 摆放与收回 | 右击完整支撑面或干燥下半砖的顶面来摆放。收回时保持**主手留空**、潜行右击；副手可以拿着东西。 |
| 戴在头上 | 把娃娃放进头盔槽。纯装饰，不提供护甲、手持增益或图腾守护，也不会跟着音乐摆舞。 |
| 定姿胸针 | 1 个铁粒和 1 个青金石无序合成。手持胸针右击已摆放的娃娃，锁定当时的朝向，恢复正常比例并停止跳舞。仍可空手按压，再用胸针解除。可重复使用，收回娃娃后保留设置。 |
| 同步舞蹈 | 在 16 格内播放唱片，或连续触发音符盒至少 3 次。同一音源附近的娃娃会一起旋转、随拍轻弹；后摆放的娃娃也会跟上。想队列整齐，摆放时请朝同一方向。 |
| 解锁变体 | 让基础款随音乐起舞，然后**空手按住**它即可永久学会变体：星野 → 流浪星野、星野·独立版；优香 → 优香·Motors；小雪 → 冰冻小雪；绫音 → 绫音·二；睦月 → 睦月·二；爱露 → 震惊爱露。基础款不会消失。 |
| 夏莱平板 | 用书和空白纸样各 1 个无序合成，手持右击进入主页，选择 **学生名册**。可搜索名称或 ID，按学院、星标、收集状态和变体筛选，拖动大图旋转（右击复位），滚轮或箭头翻页；点击关联款式可切换查看同一角色的其他娃娃。普通娃娃放在副手后可在 **我的伙伴** 中手动收录。星标伙伴会优先显示，主页使用第一个星标伙伴。 |

**学生档案与语音鉴赏**　名册选中娃娃，点「查看档案」。资料无需收集；收集对应款式即可解锁语音，无需创建伙伴。左右方向键切换学生，Esc 返回。基本资料可用滚轮、上下方向键或拖动右侧滚动条连续阅读；Page Up / Page Down 快速滚动，Home / End 跳到开头或末尾。语音鉴赏用滚轮或 Page Up / Page Down 翻页，空格播放或停止。分类箭头切换语音组。每款最多 30 条，只显示当前语言的译文。普通构建不含录音；旧语音包没有逐句资料时可以试听，但不猜译文。Beena 是日奈的变体，原有空白纸样制作方式不变。

**随行语音**　装有对应语音的娃娃拿在主手、副手或戴在头上时，只有你能听到自动语音。按上述顺序选第一款有对应语音的娃娃，放回背包就不再触发。旧四池包不会把互动对话当作闲聊。

**收藏记录与纸样知识分开保存。** 缝制、正式签收或在平板中手动收录才会登记。拿到普通娃娃不会自动编号或建档。只学会纸样不算已收集，赠品也不会教你对应的纸样。旧存档已学会的纸样继续有效。

### 我的伙伴与回忆

- **普通娃娃**（默认）：相同款式和组件最多堆叠 16 只。可放置、戴在头上、拥抱、跳舞和发现变体。没有独立编号、羁绊、定位或失物保护，像普通物品一样可能烧毁、掉入虚空或到期消失。
- **伙伴娃娃**：制作时选择伙伴，或将普通娃娃放在副手，打开夏莱平板 → 我的伙伴 → 收录副手娃娃。每次只登记一只，多只时需背包空位，剩余的仍是普通娃娃。登记不可逆；事后登记不补造制作人和日期。升级、充能和正式赠送请使用伙伴。旧版已编号的娃娃即使未登记也不会降级。
- **服主选项**：`allowCompanionRegistration` 关闭后禁止新建伙伴，不删除旧伙伴或中断已有归还。`detailedCompanionHistory` 关闭后暂停新增共享陪伴时长、距离、维度及冒险日期，赠送只累计次数，旧赠送明细暂不展示。个人羁绊、里程碑和安全回执仍保留。两项默认开启。

右键打开夏莱平板，点 **我的伙伴**。每只伙伴拥有独立编号。搜索名称、昵称或编号，并按最近、羁绊、陪伴时间或相遇时间排序；可筛选当前携带或曾经赠送的伙伴。**陪伴档案** 会显示双方经历。编号只在档案中显示一处，可选隐藏、短编号或完整编号；**复制编号** 始终复制完整 UUID。**回忆记录** 按游戏日列出相遇、冒险和救援等事件。优先展示背包里的娃娃，每批加载 64 只，继续翻页可访问后续记录。服务台同样支持跨批浏览。旧版娃娃在拿到后补发编号，无法追溯的制作信息显示为横线。

**归属**　制作人、当前登记人和临时携带者可以是不同的人。正式签收或服主允许的副手收录会移交管理权，捡起、代拿、放置不会。移交后原登记人仍可查看、星标或清除自己的档案，不能继续定位或注销。旧存档只有历史而暂未核实实物时会显示「仅档案」，持有原件后重新打开平板即可核对。

**定位**　当前登记人选中伙伴后点「陪伴档案 → 定位」，在同维度 64 格内查找，最长 60 秒。已在自己背包时会提示具体位置；打开背包或存放娃娃的箱子可查看天蓝色槽位框。支持放置、展示框、掉落物、附近玩家、生物装备及可读容器；搜索有层数与容量上限。自己的末影箱、鼠标指针、服务台和自动归还队列有单独提示。世界目标显示坐标和距离；找回后短暂提示并结束。未加载区块、离线背包和第三方仓储网络不在查找范围内。

档案提供两种删除操作。**清除个人档案** 会重置当前玩家与该娃娃的羁绊、回忆和陪伴统计，保留娃娃、Buff、编号、制作信息及赠送履历；之后拾取娃娃或主动互动会从零开始建立个人档案，制作人和制作日期仍从共享履历读取。**注销娃娃** 仅当前登记人可用，礼物或归还包裹托管期间不可用。需要两次确认，会清除可追踪的娃娃物品与世界记录，无法撤销。为了防止未加载区块、容器或离线玩家中的旧副本重新出现，世界存档会保留该编号的注销标记；这些副本在加载、取出或玩家上线时失效。

| 陪伴方式 | 每分钟羁绊 |
| --- | ---: |
| 主手、副手或头戴 | 2 |
| 未选中的快捷栏 | 1 |
| 自己放置在 8 格内的娃娃，最多同时计时 8 只 | 0.5 |
| 普通背包或箱子 | 0 |

按压每分钟最多额外获得 2 点，听音乐每五分钟最多额外获得 3 点。探索新维度、救援和初次解锁回忆也会增加羁绊。五级门槛为 0、100、350、900、2000 点。羁绊跟随玩家与娃娃的组合，分别记录、不会衰减。原版进度页 **与你相伴的日常** 记载玩家首次达成的目标。

### 赠送与失物招领

旧收藏册沿用原物品 ID，打开后进入夏莱平板主页。按 Esc 返回主页，再按一次关闭。**进度** 和 **设置** 分别打开原版进度和本模组配置。

1. **礼盒** 用 2 张纸和 1 根线无序合成。主手持平板，副手持娃娃，背包放一个礼盒。
2. **赠送娃娃** 输入在线玩家的游戏名，填写最多 80 个字符的留言，选择包装色并确认两次。寄出即消耗礼盒，撤回或退回不退包装。娃娃原件由世界存档保管。
3. **失物与邮件** 可签收、退回或在签收前撤回，操作前留一个背包空位。收件箱最多同时等待签收 24 件。签收后保留制作信息、充能、升级和编号，双方各自保留羁绊。**我的伙伴 → 赠送记录** 展示最近 8 条与自己有关的赠送留言。回到曾经的持有人身边还会解锁重逢回忆。

**伙伴掉落保护**　有持有人记录的伙伴抵御火焰、岩浆、爆炸和仙人掌。正常到期后由登记人在 **失物与邮件** 免费领取，不以最后丢出者为准。旧版有编号但未收录的娃娃可以记录临时保管人，不会因此建档。虚空和满级死亡保护使用自动归还队列。离线、背包满或死亡地点尚未加载时会等待；按「失物与邮件」中的位置回到死亡地点核查。使用墓碑或自动恢复背包的模组时，建议将 `keepMaxBond` 设为 `false`，只保留一套死亡接管。位置仅供最后一次发现时参考。主动销毁或第三方强删无法保证恢复。升级前请备份整个世界，包括 `data` 和 `playerdata`。

**调试印章**　在平板的 **设置** 中开启“启用羁绊测试印章”。创造模式单人存档启用后可直接使用。专用服务器默认仍要求权限等级 2；关闭“羁绊测试印章要求管理员权限”会允许所有持有印章的玩家修改羁绊，请只在可信测试环境中关闭。

**服务器**　`bindOwner` 默认关闭，允许自由交换。开启后限制其他玩家直接拾取、使用、锁定、取回和破坏已绑定娃娃，正式赠送仍可转交。它无法代替领地保护或阻止所有外部管道搬运。可用 `keepMaxBond` 控制满级死亡保护，`autoReturnExpired` 可改为到期自动返还。清理工具支持物品标签时，可将 `#blue_archive_plushies_plus:plushies` 加入白名单。

**异常恢复**　「去向未确认」只提供最后位置和编号，不能直接补发。「已暂停」表示存在数据冲突，原物品不会自动换号。请检查箱子、墓碑、离线玩家及仓储网络，并把完整 UUID 交给管理员。不能核实的物品不要销毁，也不要单独回滚玩家数据。

管理员（权限等级 3）应先备份整个世界，加载最后发现区域并让相关玩家在线。以下写操作均会记录日志，不能代替手工核查：

- `/bapp inspect <完整编号>`：查看代次、暂停原因、托管与日志状态，不发放物品。
- `/bapp restore <在线玩家> <完整编号> confirm`：仅在确认原件确实丢失后，把去向不明的快照转成待领包裹。**恢复成功即作废旧代次，即使背包已满。**
- `/bapp reconcile <在线玩家> <完整编号> confirm`：核实后让玩家副手持唯一可信原件，对齐编号的代次和回执；也能核实仅保留在服务台或队列的单份托管件。已由死亡模组原样返还的物品可核销完全相同的待返还件。
- `/bapp salvage <在线玩家> <完整编号> confirm`：仅在日志与存档不一致、没有可用原件或托管件时，尝试用归属和代次匹配的交接日志恢复。没有可信证据时会拒绝，请使用整套备份。

**dev.31 存档维护**　客户端和服务器同步升级。先备份完整世界（特别是 `data/blue_archive_plushies_plus_journal/`、玩家数据和维度），回退必须同时还原旧包和旧世界，不能拿新版世界直接降级。封存款保留旧物品及编号，使用统一外观，不能重新制作。没有移除现有 34 款。

管理员（权限等级 3）可用 `/bapp storage status` 查看计数，`audit` 核对内存中的回执结构及注销冲突，`cleanup preview` 预览失效离线凭据与空队列，`cleanup confirm` 复核并清理。备份后可在低峰执行 `/bapp storage compact confirm`，后台一次将一个旧文件合并到分片，核对无误才移除相应的旧文件。可用 status 追踪剩余数和失败数，重启后可重新发起。`partial` 表示离线检查不完整，`quarantine` 是隔离的异常方块数据，`damaged`、`conflicts` 表示日志损坏或冲突。出现异常先保留备份并排查，不要删记录或强行补发。不会清空档案、失物、注销凭据或第三方存储。

### 两项独立升级

把伙伴娃娃放在电子缝纫机的工作槽里即可选择升级；新娃娃默认**没有增益、未充能**。

| 升级 | 花费 | 效果 |
| --- | --- | --- |
| 手持增益 | 每只首次 1 个紫水晶碎片 + 2 根线 | 从 14 种原版 I 级效果里任选一种。首次安装后，更换、关闭或重新开启均免费。双手都有增益时优先主手；主手没有启用时才使用副手。 |
| 图腾充能 | 每次 1 个不死图腾 | 最多储存 1 次守护。手持时自动抵挡一次原版图腾可挡的致命伤，消耗充能并保留娃娃和增益。也可以在另一只手持不死图腾，潜行对空使用来充能。 |

增益和守护只在**手持**时生效；摆放、头戴、放在背包或展示都不生效。完整数值、各角色推荐和边界规则见下方文档。使用 JEI 时，点击缝纫机标题栏可查看配方；**「＋」只预选款式或增益**，材料只会在缝纫台确认操作时扣除。

**继续阅读：** [电子缝纫机与升级详解](docs/buff-upgrades.md) · [角色推荐与互动机制](docs/mechanics.md) · [开发与构建](docs/development.md) · [全部角色 ID](src/main/resources/bapp/plushies.json)

---

<div align="center">

<img src="docs/media/riverbank.png" width="800" alt="河边摆放的六只娃娃，包括冰冻小雪 / Six plushies on the riverbank, including frozen Koyuki">

<sub>早期版本游戏实拍，模型比例与材质后续有调整 / In-game screenshot from an earlier build. Scale and materials have since changed.</sub>

</div>

<a id="english"></a>

## English

Blue Archive Plushies Plus is an unofficial fan mod for Minecraft: Java Edition. It adds **34 plush designs for 26 students**: sew your favorites, place them in the world, wear one on your head, or let a whole group dance to music. The UI is available in English, Simplified Chinese, Japanese, and Korean.

> **Development status**　The current source tree is on the `0.3.0-alpha.1-dev.32` test build. The default build includes Haruka and Rio animations with confirmed distribution permission. Client acceptance for this build is pending. The user has confirmed the wheel blur fix. Character recordings are not included in this repository or its regular builds. Local voiced test packages are never uploaded here.

### Installation

1. You need **Minecraft: Java Edition 1.21.1**, **Java 21**, and **NeoForge 21.1.x**. The current tested build is **NeoForge 21.1.268**.
2. Put one mod JAR into your instance’s `mods/` folder, removing any older version first. For multiplayer, install the same version on the client and server. Models and textures are included in the regular build.
3. To build from source, run `.\gradlew.bat build` on Windows or `./gradlew build` on macOS or Linux from the project root, then take the JAR from `build/libs/`. A source ZIP is not an installable mod.

**Optional: JEI**　Click the sewing station’s title bar to look up its recipes. The station works without JEI. Tested with JEI `19.76.1.484` and Mezz Config `0.7.5`.

### From your first plush to a collection

1. **Craft a sewing station.** Place two iron ingots in the top-left and middle-left slots, one redstone dust in the middle-right slot, and three planks along the bottom row (any mix of wood types works). Place the station and right-click it.
2. **Learn a pattern.** Leave the work slot empty, choose a standard design, and select **Learn**. Every standard design, including your first, needs one blank pattern, crafted shapelessly from one paper and one string. Learned patterns are reusable.
3. **Sew.** By default, keep two wool of any colors (mixed colors are fine) and four string in your main inventory or hotbar, per plush. Use − / + for a batch of 1–16 ordinary plushies or toggle to make a single companion. Servers can customize materials per design, so check the displayed cost. Take the finished plush out of the work slot to sew another, or leave a companion there for upgrades. If you close the screen, the plush returns to your inventory or drops nearby if it does not fit.

### Playing with your plushies

| Want to… | How it works |
| --- | --- |
| Squeeze one by hand | Hold Use while holding the plush. It randomly squashes vertically or bends left or right, then springs back when you let go. |
| Press a placed plush | With your main hand empty, hold Use on a placed plush. It compresses to roughly two-thirds of its height and **stays compressed** until you release the button, look away, or open a screen, then bounces back. Other players see the motion too. |
| Place or pick up | Right-click a solid support surface or the top of a dry bottom slab to place it. To pick one up, keep your **main hand empty**, sneak, and right-click. Your off hand may still hold an item. |
| Wear it | Put it in the helmet slot. It provides the installed held buff and bond-based growth, while remaining decorative with no armor, totem guard, or dancing. |
| Pose Pin | Combine one iron nugget and one lapis lazuli. Use the reusable pin on a placed plush to keep its current facing and relax to normal size. It stops dancing but still responds to squeezes. Pin it again to resume. The lock survives pickup. |
| Dance together | Play a record within 16 blocks, or trigger a note block at least three times in a row. Plushies sharing the same music source spin and bounce in sync; ones placed later join in too. Place them facing the same direction for a matching line-up. |
| Unlock variants | Let a base plush dance to the music, then **hold Use with an empty hand** on it to learn its variants permanently: Hoshino → Hoshino-Wandering and Hoshino-Classic; Yuuka → Yuuka-Motors; Koyuki → Koyuki-Ice; Ayane → Ayane-II; Mutsuki → Mutsuki-II; Aru → Aru-Shocked. You keep the base plush. |
| Use the SCHALE tablet | Craft it shapelessly from one book and one blank pattern, then right-click and choose **Roster**. Search by name or ID and filter by school, favorites, collection status or variants; drag the large preview to rotate it (right-click to reset), and turn pages with the mouse wheel or arrows. Select a related design to switch to another version of the same character. Only companion sewing creates a maker record. To register an ordinary plush manually, use **My companions**. Starred partners are listed first, and the home page uses the first starred partner. |

**Student files and voices.** Open Details from the roster. Profiles are public; collect each design to listen, without registering a companion. Use left/right to switch students and Esc to return. Scroll profiles with the wheel, up/down arrows or scrollbar. Page Up/Down scrolls by a screen and Home/End jumps to the start or end. In Voices, the wheel or Page Up/Down turns pages and Space plays or stops a clip. Use the category arrows to filter. Up to 30 clips per design; captions use only your selected language. Legacy packs can play without translations. Beena is a Hina variant and retains its own paper recipe.

**Companion voices.** Only you hear automatic lines. The first plush with a matching clip wins, in main hand, off hand, then head order. Stowing it in your inventory stops new triggers. Legacy four-pool packs never reuse interaction lines for idle chatter.

**Collection history and pattern knowledge are tracked separately.** Sewing a plush, accepting a formal gift or registering it with the tablet records it in your collection. Ordinary plushies never get an ID just by being carried. Gifts do not teach the pattern. Learning a pattern alone does not count as collecting the plush. Previously learned patterns stay valid.

### Companions and memories

Open the SCHALE tablet and select **My companions**. Each companion has a unique serial. Ordinary plushies stack to 16 with matching components. They can be displayed, worn, hugged and danced with, but have no bond, locator or recovery protection. They may burn, despawn or fall into the void.

To make one a companion, put it in your offhand before opening the tablet and confirm registration. Leave one free slot for a split stack. This is permanent and does not invent maker details. Only companions support new upgrades, charges and formal gifts. Previously numbered items keep their protection and data.

Server options (both on by default): `allowCompanionRegistration` controls new registrations, not existing companions. Turning off `detailedCompanionHistory` pauses shared time, distance, dimensions and adventure dates. New gifts count without storing letters in history; previous letters are hidden, not erased. Personal bond progress and custody receipts remain.

Search by name or serial, sort by recency, bond, time together or first meeting, and filter carried or previously gifted companions. **Profile** shows personal and lifetime history. The serial appears once, in the profile, and can be hidden, shortened or shown in full. Copying always uses the full UUID. **Memories** lists milestones by in-game day. Hover over one to see its condition. The tablet loads companions in batches of 64. Keep paging to access later records. The service desk also supports paging across batches. Older plushies get an ID when acquired. Unknown crafting details appear as a dash.

**Ownership** · Only the current registered holder can locate or retire a plush. Accepting a gift or registering the offhand plush when permitted transfers that authority. Carrying or placing a plush does not. Previous holders can still read, star or clear their own history. For a legacy record marked “History only”, bring the original into your inventory and reopen the tablet. Retirement is unavailable while a gift or return is pending.

**Locate** · Choose a companion and select **Profile → Locate** to search within 64 blocks in the same dimension for up to 60 seconds. The HUD shows the inventory location or nearby world coordinates and distance. It checks item frames, nearby players, mob equipment and readable storage subject to depth and size limits. Your ender chest, cursor, the service desk and queued returns have separate status messages. Open your inventory or the matching chest to see the highlighted slot. Recovering the plush ends the search with a brief confirmation. Unloaded chunks, offline inventories and third-party storage networks are not searched.

Profiles offer two removal actions. **Clear personal record** resets the current player's bond, memories and companionship statistics while keeping the plush, buffs, serial, maker details and gift history. Picking up the plush or interacting with it later starts a fresh personal record. Its maker and crafting date remain available from the shared history. **Retire plush** takes two confirmations and removes traceable item copies and world records. This cannot be undone. The world save keeps a small retirement marker for the serial so copies in unloaded chunks, containers or offline inventories cannot reappear. Those copies are invalidated when loaded, taken out or when their owner joins.

| Where the plush is | Bond per minute |
| --- | ---: |
| Either hand or worn on your head | 2 |
| Another hotbar slot | 1 |
| Placed by you within 8 blocks, up to eight at once | 0.5 |
| Main inventory or storage | 0 |

Squeezing earns 2 extra points once per minute. Music earns 3 extra points once every five minutes. New dimensions, rescues and memories also grant bond. The five levels start at 0, 100, 350, 900 and 2,000 points. Bond is personal to each player and plush and never decays. The **Days Together** advancement tab tracks firsts across all your plushies.

### Gifts and lost items

Existing handbooks keep their item ID and open the SCHALE tablet. Press Esc to return home and again to close. **Progress** and **Settings** open vanilla advancements and the mod configuration.

1. Craft a **Plush Gift Box** shapelessly with two paper and one string. Hold the tablet in your main hand and the plush in your off hand. Keep the box in your inventory.
2. Choose **Send a gift**, enter an online player's username, add up to 80 characters and choose a ribbon color. Confirm twice. Sending consumes the box even if the parcel is returned. The server stores the original plush.
3. Open **Mail & returns** to claim, decline or withdraw an unclaimed gift. Leave a free inventory slot. Each recipient can have up to 24 incoming gifts. Serial, upgrades and maker survive transfers. Each player's bond stays personal. **My companions → Gifts** shows the eight latest exchanges you participated in. Reuniting with a companion unlocks a memory.

**Companion drop protection** covers fire, lava, explosions and cactus damage. The registered holder, not the last thrower, can collect expired drops for free in **Mail & returns**. Void rescues and level 5 death protection use automatic delivery. Previously numbered, unregistered plushies may record a temporary carrier without being adopted. Delivery waits for inventory space, login and, for death returns, a loaded death site. If another mod restores your inventory or places a grave, consider disabling `keepMaxBond` so only one mod handles death. Locations are last sightings. Recovery after deliberate destruction or forced removal is not guaranteed. Back up the world including `data` and `playerdata` before upgrading.

**Bond testing stamps** are disabled by default. Enable them in the tablet's **Settings**. Creative singleplayer can use them directly once enabled. Dedicated servers still require permission level 2 by default. Turning off the operator requirement lets any player holding a stamp change bond, so reserve that for trusted test environments.

**Servers** allow free exchange by default. Enable `bindOwner` to limit direct pickup, use, pinning, retrieval and breaking to the holder. Formal gifts still transfer ownership. This does not secure land or third-party logistics. Use `keepMaxBond` for level 5 death protection and `autoReturnExpired` for automatic expiry returns. Cleaners supporting item tags can whitelist `#blue_archive_plushies_plus:plushies`.

**Recovery** · An unconfirmed loss is a lead, not a claim. Conflicting copies are put on hold. Check chests, graves, offline inventories and storage networks. Give an operator the full UUID. Back up the entire world before intervention; never roll back player files separately.

Level 3 operators can use `/bapp inspect <fullSerial>` to check the ledger. Load the last known area first. The following operations use `/bapp <action> <onlinePlayer> <fullSerial> confirm` and are logged:

- `restore`: after verifying a real loss, convert the snapshot to a claim. **This invalidates the old generation immediately**, even when the inventory is full.
- `reconcile`: verify the sole trusted original in the player's off hand or acknowledge a single detained parcel. Can settle an identical queued death return if another mod already returned the original.
- `salvage`: attempt recovery from a matching custody journal after a rollback, only without an existing original or parcel. Insufficient evidence requires a complete backup.

**dev.31 maintenance**　Update both sides together. Back up the entire world including player files, dimensions and `data/blue_archive_plushies_plus_journal/`. Roll back the matching world and binary together. Archived designs keep their original IDs and a common appearance; they cannot be crafted. All 34 current designs are still active.

At permission level 3 use `/bapp storage status` for counts, `audit` for in-memory receipt checks and retirement conflicts, and `cleanup preview` then `cleanup confirm` for stale offline witnesses and empty queues. After backup run `/bapp storage compact confirm` off peak to pack old journal files one at a time in the background. Verified originals are removed only after comparison. Check status for outstanding files and failures; reissue after restart. `partial` counts incomplete offline checks, `quarantine` records unreadable block data, and `damaged` and `conflicts` flag journal issues. Preserve backups and investigate before attempting recovery. No player inventories, third-party containers, active parcels or retirement records are purged.

### Two independent upgrades

Leave a companion in the sewing station’s work slot to choose its upgrades. New plushies start with **no held buff and no charge**.

| Upgrade | Cost | Effect |
| --- | --- | --- |
| Held buff | First time per plush: 1 amethyst shard + 2 string | Choose one of 14 vanilla effects. It starts at level I and grows with personal bond at levels 3 and 5, with safe caps for stronger effects. The main hand wins, then the off hand, then the helmet slot. Switching, disabling, or re-enabling it is free. |
| Totem charge | 1 Totem of Undying per charge | Stores one guard, at most one at a time. While held, it automatically blocks one fatal hit that a vanilla totem could prevent, consumes the charge, and keeps both the plush and its buff. You can also hold the plush and a totem in opposite hands and sneak-use in the air to charge it. |

Buffs apply while the plush is **held or worn on your head**. Placing it, keeping it in your inventory, or displaying it does not activate them. The personal buff reaches level II at bond level 3 and level III at bond level 5 where the vanilla effect supports it. Resistance, strength, absorption, regeneration and health boost stop at level II. Invisibility, fire resistance, night vision, water breathing and slow falling keep their original level because vanilla does not strengthen their amplifier. With JEI installed, click the station’s title bar to browse recipes; its **+** button only preselects a design or buff. Materials are spent only when you confirm at the sewing station.

**Further reading (Chinese):** [Recipes and upgrades](docs/buff-upgrades.md) · [Mechanics and suggested buffs](docs/mechanics.md) · [Development and building](docs/development.md) · [All design IDs](src/main/resources/bapp/plushies.json)

---

<a id="guides"></a>

## 更多资料 · Guides & extras

- [电子缝纫机、纸样与升级详解 / Station, patterns and upgrades（中文）](docs/buff-upgrades.md)
- [互动机制、角色推荐与边界规则 / Mechanics and suggested buffs（中文）](docs/mechanics.md)
- [开发、测试与本地语音包说明 / Development and local voice builds（中文）](docs/development.md)
- [全部 34 个角色 ID / All 34 design IDs](src/main/resources/bapp/plushies.json)
- [素材来源与致谢 / Asset credits](CREDITS.md)

<details>
<summary><strong>创造模式指令 / Creative commands</strong></summary>

```mcfunction
/give @s blue_archive_plushies_plus:sewing_station
/give @s blue_archive_plushies_plus:blank_pattern
/give @s blue_archive_plushies_plus:plush_handbook
/give @s blue_archive_plushies_plus:gift_box
/give @s blue_archive_plushies_plus:pose_pin
/give @s blue_archive_plushies_plus:bond_test_plus
/give @s blue_archive_plushies_plus:bond_test_minus
/give @s blue_archive_plushies_plus:action_controller
/give @s blue_archive_plushies_plus:hoshino
```

</details>

羁绊印章（＋、−）为无配方的羁绊测试道具，可从创造栏或指令取得。主手持印章、副手持一只娃娃，对空右击增加或减少 1 点羁绊，潜行右击调整 100 点，可重复使用。会真实改变该玩家与这只娃娃的羁绊，建议在测试世界操作。

The positive and negative bond stamps are reusable bond testing tools with no recipes, available through creative inventory or commands. Hold a stamp in the main hand and one plush in the offhand. Right-click in the air to add or remove 1 bond point, or sneak to adjust 100 points. These tools change the player's actual bond with that plush, so use a test world.

主手持舞步场记板，右击放置的娃娃打开共用轮盘，左键或回车确认，右键或 Esc 取消。普通构建包含默认舞蹈，以及遥香和莉音各自的单次专属动作。选择单次动作后无需音乐立即播放，结束后恢复原有音乐舞蹈或静止。潜行右击可重播所选动作。副手持一只娃娃时对空使用只预设选择，放下后仍需触发单次动作。默认舞蹈全款共用，音乐循环动作跟随同源时钟。胸针定姿优先并中断单次动作。沿用客户端 `musicDance` 总开关，`musicRotation` 仅控制默认舞蹈旋转。场记板可用铜锭、青金石、紫水晶碎片和线合成，并在 JEI 中显示。羁绊测试印章和其他测试物品只在 JEI 中显示，不提供配方。轮盘默认八格，更多动作进入一个可滚动列表。扩展格式见[动作接口](docs/RESOURCE_CONTRACT.md#动作轮盘与-studio-导出入口)。

Hold the Dance Cue Slate in the main hand and right-click a placed plush to open the shared wheel. Confirm with left click or Enter, and cancel with right click or Esc. Public builds include the default dance and a one-shot action for each of Haruka and Rio. A one-shot action starts immediately without music, then returns to the ordinary dance or rest. Sneak-use replays the saved choice. Using it in the air with one offhand plush saves a choice only. Placing it does not start a one-shot action. The default dance is shared by every design, and music loops use the shared source clock. Pinning takes priority and cancels one-shot playback. The existing `musicDance` option controls custom actions too. `musicRotation` controls the default dance spin. The slate is craftable from copper, lapis lazuli, an amethyst shard and string, and its recipe appears in JEI. Bond tester stamps and the other test items appear in JEI without recipes. The ring defaults to eight slots with a single scrollable overflow list. See the [motion interface](docs/RESOURCE_CONTRACT.md#动作轮盘与-studio-导出入口) for extensions.

<details>
<summary><strong>客户端设置 / Client settings</strong></summary>

模组列表 → Blue Archive Plushies Plus → 配置。Settings are available under Mods → Blue Archive Plushies Plus → Config.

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
| `favorites` | `[]` | 客户端星标 / Local favorite IDs |

</details>

---

### 致谢 · Credits

原始娃娃模型与贴图来自 [NKYS plush team](https://x.com/hitoriyama_san)。本项目为非官方同人作品；《蔚蓝档案》及角色权利归各自权利人所有。请尊重原资源包的使用条款。

Original plush models and textures are by the [NKYS plush team](https://x.com/hitoriyama_san). This is an unofficial fan project; Blue Archive and its characters belong to their respective owners. Please respect the original asset terms.

[素材来源 / Asset credits](CREDITS.md) · [开发与构建 / Development](docs/development.md) · [简体中文 ↑](#zh-cn) · [English ↑](#english)
