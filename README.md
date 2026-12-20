<div align="center">

# Blue Archive Plushies Plus

**把喜欢的娃娃缝出来，戴在头上，或者让它们跟着唱片一起跳舞。**<br>
Sew your favorite plush, wear it on your head, or put on a record and watch the whole group dance.

**Minecraft: Java Edition 1.21.1**　·　**NeoForge 21.1.x**　·　**Java 21**　·　**`0.3.0-alpha.1-dev.14`**

[简体中文](#zh-cn)　·　[English](#english)　·　[更多资料 / Guides](#guides)　·　[致谢 / Credits](CREDITS.md)

<img src="docs/media/squeeze.gif" width="35%" alt="手持白子侧弯回弹 / Shiroko springs back after a squeeze"> <img src="docs/media/dance.gif" width="61.6%" alt="三只娃娃同步旋转回弹 / Three plushies dancing in sync">

<sub>手持揉捏与同步舞蹈 · 动作样片 / Squeeze and dance animation previews</sub>

</div>

<p align="center"><img src="docs/media/first-stitch.svg" width="97%" alt="电子缝纫机合成图和第一只娃娃的材料 / Sewing station crafting grid and first plush materials"></p>

<a id="zh-cn"></a>

## 简体中文

Blue Archive Plushies Plus 是一个非官方的《蔚蓝档案》Minecraft 同人模组。**27 款普通娃娃、7 款变体**——把喜欢的角色缝出来、摆在地上、戴在头上，或者让整群娃娃跟着音乐一起跳舞。界面支持简体中文、English、日本語和한국어。

> **开发状态**　当前源码为 `0.3.0-alpha.1-dev.14` 开发测试版。本仓库及常规构建不包含角色录音，本地语音测试包不会上传到仓库。

### 安装

1. 需要 **Minecraft: Java Edition 1.21.1**、**Java 21** 和 **NeoForge 21.1.x**；目前测试版本为 **NeoForge 21.1.268**。
2. 将一个模组 JAR 放进实例的 `mods/` 文件夹，更新时先移除旧版。联机时客户端和服务端需安装同一版本。模型和贴图已内置于普通构建。
3. 从源码构建：在项目根目录运行 Windows 的 `.\gradlew.bat build`，或 macOS / Linux 的 `./gradlew build`，再从 `build/libs/` 取出 JAR。源码 ZIP 不能直接当作模组安装。

**可选：JEI**　可点击缝纫机标题栏查询配方，未安装 JEI 也能使用缝纫机。已测试 JEI `19.76.1.484` 搭配 Mezz Config `0.7.5`。

### 从第一只娃娃开始

1. **制作电子缝纫机**　在工作台左上和中左各放 1 个铁锭，右中放 1 份红石粉，底行放 3 块木板（可混用）。放下后右击打开。
2. **解锁纸样**　保持工作槽为空，选择一款普通娃娃并点击“解锁纸样”。首款普通纸样免费；之后每款需要 1 张空白纸样，用 1 张纸和 1 根线无序合成。解锁后可反复缝制。
3. **缝制**　在主背包和快捷栏里准备 2 块羊毛（任意颜色，可混用）和 4 根线，点击“缝制”。成品会进入工作槽：取走它可以继续缝制；留在槽内，就可以继续加增益或充能。关闭界面时，成品会退回背包，放不下则掉落在附近。

### 和娃娃互动

| 想做什么 | 怎么做 |
| --- | --- |
| 手持揉捏 | 手持娃娃长按使用键：娃娃随机上下压扁或朝左、右弯曲，松开后回弹。 |
| 按住地面娃娃 | 主手留空，对着摆好的娃娃按住使用键：娃娃先压到约三分之二高度，**保持按压**；松手、准星移开或打开界面后才弹性回弹。动作会同步给其他玩家。 |
| 摆放与收回 | 右击完整支撑面或干燥下半砖的顶面来摆放。收回时保持**主手留空**、潜行右击；副手可以拿着东西。 |
| 戴在头上 | 把娃娃放进头盔槽。纯装饰，不提供护甲、手持增益或图腾守护，也不会跟着音乐摆舞。 |
| 同步舞蹈 | 在 16 格内播放唱片，或连续触发音符盒至少 3 次。同一音源附近的娃娃会一起旋转、随拍轻弹；后摆放的娃娃也会跟上。想队列整齐，摆放时请朝同一方向。 |
| 解锁变体 | 让基础款随音乐起舞，然后**空手按住**它即可永久学会变体：星野 → 流浪星野、星野·独立版；优香 → 优香·Motors；小雪 → 冰冻小雪；绫音 → 绫音·二；睦月 → 睦月·二；爱露 → 震惊爱露。基础款不会消失。 |
| 娃娃收藏册 | 用书和空白纸样各 1 个无序合成，手持右击使用。可按“全部 / 已收集 / 未收集 / 变体”筛选，拖动大图旋转（右击复位），滚轮或箭头翻页；点击关联款式可切换查看同一角色的其他娃娃。 |

**收藏记录与纸样知识分开保存。** 缝出一只娃娃，或让它进入背包（包括收到赠品），就会永久登记到收藏册；只学会纸样不算已收集，赠品也不会教你对应的纸样。旧存档已学会的纸样继续有效；以前放在箱子或地上的娃娃，需要收进背包才会补录。

### 两项独立升级

拿到成品后，把它留在电子缝纫机的工作槽里即可选择升级；新娃娃默认**没有增益、未充能**。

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

Blue Archive Plushies Plus is an unofficial fan mod for Minecraft: Java Edition. It adds **27 standard plushies and 7 variants**: sew your favorites, place them in the world, wear one on your head, or let a whole group dance to music. The UI is available in English, Simplified Chinese, Japanese, and Korean.

> **Development status**　The current source tree is on the `0.3.0-alpha.1-dev.14` test build. Character recordings are not included in this repository or its regular builds. Local voiced test packages are never uploaded here.

### Installation

1. You need **Minecraft: Java Edition 1.21.1**, **Java 21**, and **NeoForge 21.1.x**. The current tested build is **NeoForge 21.1.268**.
2. Put one mod JAR into your instance’s `mods/` folder, removing any older version first. For multiplayer, install the same version on the client and server. Models and textures are included in the regular build.
3. To build from source, run `.\gradlew.bat build` on Windows or `./gradlew build` on macOS or Linux from the project root, then take the JAR from `build/libs/`. A source ZIP is not an installable mod.

**Optional: JEI**　Click the sewing station’s title bar to look up its recipes. The station works without JEI. Tested with JEI `19.76.1.484` and Mezz Config `0.7.5`.

### From your first plush to a collection

1. **Craft a sewing station.** Place two iron ingots in the top-left and middle-left slots, one redstone dust in the middle-right slot, and three planks along the bottom row (any mix of wood types works). Place the station and right-click it.
2. **Learn a pattern.** Leave the work slot empty, choose a standard design, and select **Learn**. Your first standard pattern is free. Each further standard pattern needs one blank pattern, crafted shapelessly from one paper and one string. Learned patterns are reusable.
3. **Sew.** Keep two wool of any colors (mixed colors are fine) and four string in your main inventory or hotbar, then select **Sew**. The finished plush appears in the work slot: take it out to sew another, or leave it there to add a buff or a charge. If you close the screen, the plush returns to your inventory or drops nearby if it does not fit.

### Playing with your plushies

| Want to… | How it works |
| --- | --- |
| Squeeze one by hand | Hold Use while holding the plush. It randomly squashes vertically or bends left or right, then springs back when you let go. |
| Press a placed plush | With your main hand empty, hold Use on a placed plush. It compresses to roughly two-thirds of its height and **stays compressed** until you release the button, look away, or open a screen, then bounces back. Other players see the motion too. |
| Place or pick up | Right-click a solid support surface or the top of a dry bottom slab to place it. To pick one up, keep your **main hand empty**, sneak, and right-click. Your off hand may still hold an item. |
| Wear it | Put it in the helmet slot. It is decorative only: no armor, held buff, totem guard, or dancing. |
| Dance together | Play a record within 16 blocks, or trigger a note block at least three times in a row. Plushies sharing the same music source spin and bounce in sync; ones placed later join in too. Place them facing the same direction for a matching line-up. |
| Unlock variants | Let a base plush dance to the music, then **hold Use with an empty hand** on it to learn its variants permanently: Hoshino → Hoshino-Wandering and Hoshino-Classic; Yuuka → Yuuka-Motors; Koyuki → Koyuki-Ice; Ayane → Ayane-II; Mutsuki → Mutsuki-II; Aru → Aru-Shocked. You keep the base plush. |
| Use the plush handbook | Craft it shapelessly from one book and one blank pattern, then right-click to open it. Filter by All, Owned, Missing, or Variants; drag the large preview to rotate it (right-click to reset), and turn pages with the mouse wheel or arrows. Select a related design to switch to another version of the same character. |

**Collection history and pattern knowledge are tracked separately.** Sewing a plush or letting one enter your inventory permanently logs it in the handbook, including plushies received as gifts. Gifts do not teach the pattern, and learning a pattern alone does not count as owning the plush. Patterns learned in older saves remain valid; older plushies stored in chests or placed in the world are logged once you move them into your inventory.

### Two independent upgrades

Leave a finished plush in the sewing station’s work slot to choose its upgrades. New plushies start with **no held buff and no charge**.

| Upgrade | Cost | Effect |
| --- | --- | --- |
| Held buff | First time per plush: 1 amethyst shard + 2 string | Choose one of 14 vanilla level I effects. After installation, switching, disabling, or re-enabling it is free. If both hands have active buffs, the main hand wins; the off hand is used only when the main hand supplies none. |
| Totem charge | 1 Totem of Undying per charge | Stores one guard, at most one at a time. While held, it automatically blocks one fatal hit that a vanilla totem could prevent, consumes the charge, and keeps both the plush and its buff. You can also hold the plush and a totem in opposite hands and sneak-use in the air to charge it. |

Buffs and guards apply only while the plush is **held**; placing it, wearing it, keeping it in your inventory, or displaying it does not activate them. See the documents below for exact numbers, suggested pairings, and edge cases. With JEI installed, click the station’s title bar to browse recipes; its **+** button only preselects a design or buff. Materials are spent only when you confirm at the sewing station.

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
/give @s blue_archive_plushies_plus:hoshino
```

</details>

<details>
<summary><strong>客户端设置 / Client settings</strong></summary>

`config/blue_archive_plushies_plus-client.toml`

| 设置 / Setting | 默认 / Default | 作用 / Purpose |
| --- | --- | --- |
| `voiceVolume` | `0.85` | 角色语音音量，范围 0–1 / Voice volume from 0 to 1 |
| `musicParticles` | `true` | 舞蹈时的微光与星点粒子 / Sparkles while dancing |

</details>

---

### 致谢 · Credits

原始娃娃模型与贴图来自 [NKYS plush team](https://x.com/hitoriyama_san)。本项目为非官方同人作品；《蔚蓝档案》及角色权利归各自权利人所有。请尊重原资源包的使用条款。

Original plush models and textures are by the [NKYS plush team](https://x.com/hitoriyama_san). This is an unofficial fan project; Blue Archive and its characters belong to their respective owners. Please respect the original asset terms.

[素材来源 / Asset credits](CREDITS.md) · [开发与构建 / Development](docs/development.md) · [简体中文 ↑](#zh-cn) · [English ↑](#english)
