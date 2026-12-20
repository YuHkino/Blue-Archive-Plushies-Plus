<div align="center">

# Blue Archive Plushies Plus

**把喜欢的娃娃缝出来，戴在头上，或者让它们跟着唱片一起跳舞。**<br>
Sew your favorite plush, wear it on your head, or put on a record and watch the whole group dance.

**Minecraft Java 1.21.1**　·　**NeoForge 21.1.268**　·　**Java 21**　·　`0.3.0-alpha.1-dev.14`

[简体中文](#zh-cn)　·　[English](#english)　·　[开发文档 / Development](docs/development.md)　·　[致谢 / Credits](CREDITS.md)

<img src="docs/media/squeeze.gif" width="35%" alt="手持白子侧弯回弹 / Shiroko springs back after a squeeze"> <img src="docs/media/dance.gif" width="61.6%" alt="三只娃娃同步旋转回弹 / Three plushies dancing in sync">

<sub>手持揉捏与同步舞蹈 · 动作样片 / Squeeze and dance animation previews</sub>

</div>

<p align="center"><img src="docs/media/first-stitch.svg" width="97%" alt="电子缝纫机合成图和第一只娃娃的材料 / Sewing station crafting grid and first plush materials"></p>

<a name="zh-cn"></a>

## 简体中文

这是一个非官方的《蔚蓝档案》Minecraft 同人模组。共 **27 款普通娃娃和 7 款变体**。第一款普通纸样可以免费自选，喜欢的角色也能自由搭配增益。界面支持简体中文、英语、日语和韩语。

### 安装

1. 在 Minecraft Java **1.21.1** 中使用 **Java 21** 和 **NeoForge**。测试版本为 **21.1.268**。
2. 将一个模组 JAR 放进实例的 `mods/` 文件夹，更新时移除旧版。联机时客户端和服务端安装相同版本。模型和贴图已内置。
3. 从源码构建可在项目根目录运行 Windows 的 `.\gradlew.bat build` 或 macOS / Linux 的 `./gradlew build`，然后在 `build/libs/` 取出 JAR。源码 ZIP 不能直接当模组安装。

**可选内容**　JEI 可查询配方，未安装也能使用缝纫机。已测试 JEI 19.76.1.484 搭配 Mezz Config 0.7.5。基础包不含角色录音，启用兼容的语音资源包后，互动和复活可触发语音。

### 缝出第一只娃娃

1. **做缝纫机**　按上图在工作台摆放 2 个铁锭、1 份红石粉和 3 块木板。放下电子缝纫机，右击打开。
2. **挑选角色**　留空工作槽，选中一款普通娃娃并点击学习。首款纸样免费，之后每款需要 1 张空白纸样，用纸和线各 1 个无序合成。学会后可反复制作。
3. **点击制作**　背包里准备 2 块羊毛和 4 根线，羊毛可混色。成品出现在工作槽。取走它即可继续缝制，留在槽内则可以升级。

### 和娃娃互动

| 想做什么 | 操作 |
| --- | --- |
| 揉捏 | 手持对空长按使用键，松开回弹，随机出现上下按压或左右侧弯。也可以空手按住摆好的娃娃。 |
| 摆放与收回 | 右击完整支撑面或干燥下半砖的顶面。收回时双手留空，潜行右击。 |
| 头戴 | 拖进头盔槽。纯装饰，不提供护甲、手持增益或图腾守护。 |
| 同步舞蹈 | 在 16 格内播放唱片，或连续触发音符盒至少 3 次。不同时间摆放的娃娃会跟随同一音源同步旋转和贴地回弹。想让朝向也一致，摆放时请面朝同一方向。 |
| 解锁变体 | 放下对应基础款，等它起舞后空手右击按压。星野一次解锁两款，优香、小雪、绫音、睦月和爱露各一款。原娃娃会保留。 |
| 查攻略与收藏 | 书和空白纸样各 1 个无序合成收藏册。手持对空右击，按收集状态筛选，拖动大图旋转，点击关联款式查看来源。 |

**收藏和纸样分开记录。** 制作或把娃娃放入背包即可永久登记，收到赠品也算收藏。旧存档里的纸样继续有效，箱子里或地上的娃娃收进背包即可补录。

### 两项独立升级

| 升级 | 花费 | 效果 |
| --- | --- | --- |
| 手持增益 | 首次每只消耗 1 个紫水晶碎片和 2 根线 | 14 种原版 I 级效果任选一种，之后可免费更换或关闭。双手都有增益时优先主手。主手未启用增益时才使用副手。 |
| 图腾充能 | 每次消耗 1 个不死图腾 | 最多储存一次。手持时抵挡一次原版图腾可防的致命伤，保留娃娃和已选增益。也可一手拿娃娃、一手拿图腾，潜行对空使用。 |

新娃娃默认两项都没有。使用 JEI 时，点击缝纫机标题栏查询配方，「＋」用于预选款式或增益，确认操作后才扣料。

[详细配方](docs/buff-upgrades.md) · [角色推荐与机制](docs/mechanics.md) · [角色 ID](src/main/resources/bapp/plushies.json) · [English ↓](#english)

---

<div align="center">

<img src="docs/media/riverbank.png" width="800" alt="河边摆放的六只娃娃，包括冰冻小雪 / Six plushies on the riverbank, including frozen Koyuki">

<sub>早期版本游戏实拍，模型比例与材质后续有调整 / In-game screenshot from an earlier build. Scale and materials have since changed.</sub>

</div>

## English

Blue Archive Plushies Plus is an unofficial fan mod for Minecraft Java Edition. Collect **27 standard plushies and 7 variants**. Choose your first standard pattern for free and pair any character with your preferred buff. The interface supports English, Simplified Chinese, Japanese and Korean.

### Installation

1. Use **Minecraft Java 1.21.1** with **Java 21** and **NeoForge**. The tested NeoForge build is **21.1.268**.
2. Put one mod JAR in your instance’s `mods/` folder. Remove older versions first. In multiplayer, install the same version on the client and server. Models and textures are included.
3. Building from source? Run `.\gradlew.bat build` on Windows or `./gradlew build` on macOS or Linux from the project root. Install the JAR from `build/libs/`. The source ZIP is not an installable mod.

**Optional extras**　The sewing station works without JEI. For recipe browsing, we tested JEI 19.76.1.484 with Mezz Config 0.7.5. The base JAR ships without recordings. A compatible voice resource pack adds lines for interactions and rescues.

### Sew your first plush

1. **Craft the station.** Put iron ingots in the top-left and middle-left slots, redstone dust in the middle-right slot, and three planks along the bottom. Place the station and right-click it.
2. **Pick a design.** Leave the work slot empty, choose a standard design and select **Learn**. Your first standard pattern is free. Each additional one costs a blank pattern, crafted shapelessly from one paper and one string. Learned patterns are reusable.
3. **Select Sew.** Keep two wool blocks of any colors and four string in your inventory. Take the finished plush from the work slot to sew another, or leave it there to upgrade it.

### Play and collect

| Action | How it works |
| --- | --- |
| Squeeze | Hold Use in the air, then release. The plush squashes or bends sideways and springs back. You can also press a placed plush with an empty hand. |
| Place or pick up | Right-click a full support surface or a dry bottom slab. To pick it up, sneak and right-click with both hands empty. |
| Wear | Put it in the helmet slot. Worn plushies are cosmetic and grant no armor, buffs or rescues. |
| Dance together | Play a record within 16 blocks or trigger a note block at least three times in succession. Plushies sharing a music source spin and bounce in sync, even if placed later. Place them facing the same way to align their turns. |
| Unlock variants | Press a dancing base plush with an empty hand. Hoshino unlocks two variants. Yuuka, Koyuki, Ayane, Mutsuki and Aru each unlock one. You keep the original. |
| Open the handbook | Craft a book with a blank pattern, then use it in the air. Filter the roster, drag the preview to rotate it and click related designs for unlock hints. |

**Collection history and pattern knowledge are separate.** Sewing a plush or having it in your inventory logs it permanently. Gifts count without teaching the pattern. Existing patterns carry over. Move older plushies from storage or the world into your inventory to register them.

### Two independent upgrades

| Upgrade | Cost | Effect |
| --- | --- | --- |
| Held buff | One amethyst shard and two string per plush, paid once | Choose one of 14 level I vanilla effects. Switch or disable it for free. The main hand takes priority if its buff is active, otherwise the off hand can supply one. |
| Totem charge | One Totem of Undying per charge | Stores one rescue against damage a vanilla totem can prevent. Hold the plush to use it. The plush and its buff survive. You can also hold the plush and totem in opposite hands and sneak-use in the air to charge. |

New plushies start with both upgrades off. With JEI installed, click the station title bar to browse recipes. The **+** button can select a design or buff. Materials are spent only when you confirm at the station.

<details>
<summary><strong>创造模式指令 / Creative commands</strong></summary>

```mcfunction
/give @s blue_archive_plushies_plus:sewing_station
/give @s blue_archive_plushies_plus:blank_pattern
/give @s blue_archive_plushies_plus:plush_handbook
/give @s blue_archive_plushies_plus:hoshino
```

[完整角色 ID / All design IDs](src/main/resources/bapp/plushies.json)

</details>

<details>
<summary><strong>声音与粒子设置 / Voice and particle settings</strong></summary>

`config/blue_archive_plushies_plus-client.toml`

| 设置 / Setting | 默认 / Default | 作用 / Purpose |
| --- | --- | --- |
| `voiceVolume` | `0.85` | 角色音量，范围 0–1 / Voice volume from 0 to 1 |
| `musicParticles` | `true` | 舞蹈微光与星点 / Sparkles while dancing |

</details>

---

### 致谢 · Credits

原始娃娃模型与贴图来自 [NKYS plush team](https://x.com/hitoriyama_san)。本项目为非官方同人作品，《蔚蓝档案》及角色权利归各自权利人所有。请尊重原资源包条款。

Original plush models and textures by the [NKYS plush team](https://x.com/hitoriyama_san). Blue Archive and its characters belong to their respective owners. Please respect the original asset terms.

[素材来源 / Asset credits](CREDITS.md) · [开发与构建 / Development](docs/development.md) · [简体中文 ↑](#zh-cn) · [English ↑](#english)
