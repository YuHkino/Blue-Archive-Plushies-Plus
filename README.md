# Blue Archive Plushies Plus

A fan-made Minecraft 1.21.1 mod for NeoForge. Sew 34 Blue Archive plush designs, choose an optional vanilla buff and charge each plush separately with a Totem of Undying. Squeeze, wear or display your plushies and watch them dance together near playing jukeboxes and repeated note blocks. Includes Simplified Chinese, English, Japanese and Korean.

## 0.3.0-alpha.1-dev.14 测试版

本轮加入娃娃收藏册和新纸样贴图。[查看配方与操作](docs/buff-upgrades.md) · [开发交接](docs/handoffs/2026-12-20-dev14-handbook.md)。本地试玩请单独安装 `test-builds/0.3.0-alpha.1-dev.14/` 中的 `-local-ja.jar`。

### 娃娃收藏册

用 1 本书和 1 张空白纸样无序合成，手持对空右击。也可使用 `/give @s blue_archive_plushies_plus:plush_handbook`。

- 通过全部、已收集、未收集、变体筛选。用滚轮、左右方向键或页码旁箭头翻页。选择卡片后左右拖动大图旋转，右击大图复位。
- 点击标题栏的问号或详情底部的缝纫机查看通用攻略。变体页会写明要与哪只基础娃娃互动，点击右下角的关联娃娃可以直接跳转。
- 制作完成或娃娃进入玩家物品栏后登记，赠送、放置后仍保留。纸样和收藏分开记录。旧档已学会的纸样继续有效，原来在箱中或地上的娃娃需收进背包登记。进度按玩家保存，每次打开刷新。

Craft a book with a blank pattern and use the handbook in the air. Browse 34 designs, drag the preview to rotate it, and click a related design to find its unlock instructions. Obtained plushies and learned patterns are tracked separately per player.

### JEI 配方查询

- 不安装 JEI 也能正常使用缝纫机。测试组合为 JEI 19.76.1.484 与 Mezz Config 0.7.5，二者均需自行提供。多人服无需为本功能加装 JEI。
- 安装后可点击缝纫机界面顶部标题栏，或在 JEI 中查询缝纫机用途。缝制页左侧显示解锁提示，普通款用空白纸样学习，特殊款提示需要互动的基础娃娃。缝制时不重复消耗纸样。
- 在缝纫机里打开配方后按「＋」可选中款式或增益。升级和充能优先使用工作槽内的娃娃，槽为空时可以从背包移入唯一一只娃娃。有多只时请手动放入。材料留在背包，由缝纫机在你确认操作时扣除。

JEI is optional. Open the sewing station and click its title bar to browse sewing, buff upgrades and totem charging. The transfer button selects a design or effect and can move a single plush into the work slot. Confirm at the station to spend materials.

### 充能与守护

- 一手拿娃娃，另一手拿原版不死图腾，潜行对空使用。生存模式消耗一枚图腾，最多储存一次。旧版娃娃默认未充能，物品提示显示状态。
- 手持已充能的娃娃受到可被原版图腾抵挡的致命伤时，保留娃娃并消耗充能，恢复到 1 点生命并获得原版再生、伤害吸收和抗火。原版图腾先于娃娃消耗，两只已充能娃娃优先主手。虚空和强制击杀等绕过无敌的伤害不会触发。
- 摆放、头戴或收在背包中不触发守护。收回仍保留充能和自定义名称。
- 已经充能的娃娃再次搭配图腾潜行使用时不再消耗图腾，并提示已经充能。

### 缝纫机与手持增益

- 第一款普通纸样免费自选，其他普通款用空白纸样学习。对正在跳舞的基础款娃娃空手按压可解锁对应变体。每次制作需要 2 块羊毛和 4 根线。
- 新娃娃默认没有增益。首次用 1 个紫水晶碎片和 2 根线开启一只娃娃的增益槽，之后可免费替换或关闭。旧版娃娃通过标准存档加载时继承原效果。
- 双手只取一个增益。主手有启用的增益时优先，否则检查副手。头戴和摆放均不生效。切换时清理娃娃授予的旧效果。
- 下表是按角色设定给出的推荐，所有娃娃均可自由选择表中任一种效果。

| 增益（I 级） | 娃娃 ID | 暂定关联 |
|---|---|---|
| 抗性提升 `resistance` | `hoshino`、`hoshino-wandering`、`hoshino-classic` | 可靠的守护者 |
| 速度 `speed` | `shiroko`、`toki` | 骑行与利落的行动力 |
| 力量 `strength` | `hina`、`nonomi`、`aru`、`aru-shocked`、`beena`、`karin`、`neru` | 火力、臂力与领袖气场 |
| 隐身 `invisibility` | `mutsuki`、`mutsuki-ii`、`kayoko` | 恶作剧与暗中行动 |
| 急迫 `haste` | `yuuka`、`yuuka-motors`、`serika`、`rio`、`akane` | 效率、工程与多份打工 |
| 抗火 `fire_resistance` | `haruka` | 与火和危险料理为伴 |
| 幸运 `luck` | `koyuki`、`koyuki-ice` | 乐天派的运气 |
| 夜视 `night_vision` | `ayane`、`ayane-ii`、`noa`、`iori` | 侦察、洞察与狙击 |
| 伤害吸收 `absorption` | `ako` | 支援与保护同伴 |
| 生命恢复 `regeneration` | `chinatsu`、`misaki` | 医护与坚韧恢复 |
| 跳跃提升 `jump_boost` | `asuna` | 活力充沛 |
| 生命提升 `health_boost` | `atsuko` | 坚韧的生命力 |
| 水下呼吸 `water_breathing` | `saori` | 防毒面具与生存 |
| 缓降 `slow_falling` | `hiyori` | 轻柔、谨慎 |

### 模型显示修正（dev.6–dev.11）

- 优香 Motors：帽子上的 `HAYASE` 字母原先贴在一个零厚度元素的北面，背面却映射着同深度的不透明布面。现在只保留朝外的字母面，并把它略微移到帽体表面之前，避免字母被背面或帽体重叠覆盖而闪烁。
- 冰冻小雪的布偶本体走普通镂空材质，12 个冰层面走半透明材质。开启 Iris 光影时，只将放置的冰层延后到世界半透明阶段提交。阴影阶段保留本体，不让外壳投下实心阴影。两层共用按压、旋转和回弹变换。实际遮挡仍需在游戏中确认。
- 两款模型的贴图内容和其余几何未改，另外 32 款娃娃仍使用原来的镂空渲染层。

### 声音与粒子

- 基础包不含角色录音。启用对应声音资源包后，空手点击已放置的娃娃或对空轻点可说话。空手长按已放置的娃娃会播放一次对话语音并开始按压，直接复用手持上下按压的 `Squeeze` 曲线（只取上下压弹，不随机侧弯）：约 0.56 秒压到原高度的 66%，宽按 `1/sqrt(height)` 增大、总体积不变，不旋转。只要继续按住右键且准星仍在同一只娃娃上，就一直保持当前压缩量、不自动回弹；中途松手则从已压下的幅度开始回弹。松开右键、移开准星或转向其他娃娃后，保留蓄下的形变并运行与手持相同的衰减弹簧：约 0.2 秒后先越过原尺寸拉伸到约 112% 高，约 0.4 秒时再次压缩到约 96%，随后余振减弱，最长 1.46 秒恢复静止。中途松手按当时已压下的幅度等比弹回。转动视角后准星若仍落在同一只娃娃上不会松压，按 F5 切换镜头也一样；打开界面、切出窗口或主手不再为空时会松开。动作使用服务器共享时钟，对所有客户端可见，未安装语音包时也会按压；播放音乐时两种压缩叠加，音乐旋转照常。保持期间会持续向服务器发送保持信号，信号中断超过 8 刻则自动松开。每次长按只触发一次对话语音，按住期间不会重复触发。握住 0.6 秒触发按压语音，松手时若上一句仍在播放则跳过反应。仅互动者听到。复活语音独立抽取并优先播放。
- 主题色微光与白色星点在舞蹈时错峰出现。整个视野共用 12 个音乐粒子名额。游戏粒子选项调到最少时关闭。
- 客户端配置位于实例的 `config/blue_archive_plushies_plus-client.toml`。将 `musicParticles` 设为 false 可单独关闭音乐粒子。`voiceVolume` 取值 0 到 1，默认 0.85。没有语音资源时仍可看到复活、空手按压动画和主题色粒子。

物品栏和快捷栏的娃娃图标使用正面光照，世界内渲染仍受环境光影响。

放置时采用原始模型尺寸，相比 0.1.0 边长增大 25%。手持和头戴沿用资源包中各角色的显示设置。

Java 21，开发及测试使用 NeoForge 21.1.268。正式发布件在 `dist/`；本地测试版在 `test-builds/<版本>/`，其中 `-local-ja.jar` 是本地测试首选（一次只装一个 JAR；`build/libs/` 只是 Gradle 的临时输出）。多人游戏时服务端和客户端均需安装，模型已内置。

- 在创造模式 Blue Archive Plushies Plus 页获取全部 34 款娃娃（含变体和独立版星野）。也可使用 `/give @s blue_archive_plushies_plus:hoshino`，可用 ID 见 [角色清单](src/main/resources/bapp/plushies.json)。
- 对空长按使用键，松开回弹。上下按压、左弯和右弯按 50%、25%、25% 随机选择。动作由各客户端独立抽取。
- 右击完整支撑面或干燥下半砖的顶面，按玩家朝向分 16 档摆放。双手留空，潜行右击收回。生存模式破坏也可掉落。
- 拖进头盔槽即可佩戴，无护甲加成。手持和头戴不会随音乐跳舞。
- 在娃娃 16 格内播放唱片。每 0.6 秒回弹一次，五拍转一圈。这个节奏沿用预览，暂不分析各首唱片的音频。弹出唱片或自然播放完毕后，娃娃会平滑归位。
- 连续触发音符盒三次起舞。以第一处音符盒为中心，16 格内的音符合并为一组。间隔少于 2 游戏刻按和弦处理，超过 24 刻视为停奏。按第二、三次间隔定拍，过快时每两拍或四拍弹一次。范围重叠时优先跟随先开始的唱片。
- 同一音源使用服务器共享时钟。摆放时间不影响节拍，旋转以各自摆放朝向为基准，想要始终面朝同一方向可朝同一方向摆放。
- 纸样解锁和收藏按玩家保存。陪伴系统暂未开放。

## Development

Use JDK 21 and the checked-in Gradle wrapper. The first run needs network access. On Windows run

```powershell
.\gradlew.bat build runGameTestServer
Get-ChildItem build/libs/*dev.14.jar | ForEach-Object { python scripts/verify.py $_.FullName }
```

On Linux or macOS use `./gradlew build runGameTestServer` and `python3 scripts/verify.py build/libs/*dev.14.jar`. The Python 3.9+ check inspects the packaged assets. GameTests cover server behavior and motion math. Camera angles, shading and clipping need a separate visual check.

The JEI API is compile-only. For the optional integration test, put the matching NeoForge JEI and Mezz Config jars under `build/gametest-jei/mods/`, then run `./gradlew runGameTestServer -PtestWithJei`. Verify the test count in the log. The normal test run uses a separate directory without JEI.

- Keep animation math in `common` free of Minecraft imports. Keep registration, use events, save data and rendering in `neoforge`. Only 1.21.1 NeoForge is implemented.
- Stable character IDs live in `src/main/resources/bapp/plushies.json`. Preserve these across releases and reuse them for future optional voice packs. Never rename a registry ID without a world migration.
- To extend the original pack import, add a mapping and all four short name translations, then run `python scripts/import_plush.py pack.zip classic-hoshino.zip`. Pass both ZIPs after the JAR to scripts/verify.py for the optional geometry and display comparison. Normal builds use checked-in assets and require no original ZIP.
- Music listens for server game events and sends transient clock changes through block entity updates. Keep new music sources in the platform layer and feed their timing into the shared Dance sampler. No audio assets or microphone access are needed.
- An empty-hand hold on a placed plush uses a transient server-owned `Press` clock: a monotone eased 6-tick compression to 0.73, a plateau for as long as the hold lasts, and a 9-tick eased release. It preserves volume, never turns, and is never saved; `PlushRenderer` multiplies its scale with the independent music sampler. `PressInput` on the client watches use-key state, aimed block and invalidation, then sends fresh/keep/release intents through `PressPacket`. The server enforces one holder, a heartbeat timeout, and emits `Cue("chat")` only when a new hold is accepted; repeated vanilla use packets and heartbeats do not replay voice.
- Theme colors live in `bapp/colors.json`. Voice packs provide `assets/blue_archive_plushies_plus/voices/<doll>.json` with arrays named `chat`, `hold`, `release` and `rescue`. Entries are sound event paths within the mod namespace. Define each event in sounds.json and provide matching OGG Vorbis files. Each outfit can override its own manifest.
- `src/main/resources/bapp/buffs.json` defines recommendations, the selectable effect list and variant links. Keep client and server ordering identical. The current screen supports 14 unique effects. See [the handoff](docs/handoffs/2026-12-20-dev12-sewing-buff-upgrades.md) before extending it.
- Declare special faces in `src/main/resources/bapp/materials.json` by model ID and texture slot. For example, `"translucent": ["#2", "#3"]` moves those faces into `models/block/layers/<id>/translucent.json` on import. Keep the remaining faces on the cutout body. Reimport and run `python -B scripts/test_materials.py` plus the JAR verifier with both original ZIPs. New models with these materials require no Java changes. For a new pass type, extend the importer validation, verifier and the client pass enum and rendering switch together.
- ModelEvent.RegisterAdditional registers the extra models on each bake. IrisCompat queries the optional public Iris API. WorldTranslucency submits its own frame-scoped batch after the solid hand pass at the start of translucent terrain. GameTests use build/gametest to isolate the server from client mods in run/mods. They do not validate GPU output.
- For local testing with eligible recordings, run `python scripts/voice_pack.py path/to/base.jar path/to/selection.json`. The selection maps actor names to the four pools of relative OGG paths, each inside a folder named for the actor. Use mono 24 kHz files. The script takes the version from the base JAR name, creates the ignored `test-builds/<version>/` folder, copies the voice-less base JAR there as the packaging seed, and writes the standalone voice resource pack and combined local JAR beside it. `dist/` is reserved for release artifacts, and `build/libs/` is only Gradle's transient output. Install only one JAR. **Local test handoffs should use the voiced combined `-local-ja.jar` from `test-builds/<version>/`; the plain JAR in the same folder is the voice-less packaging seed.** The checked local selection currently covers 33 of 34 dolls (`rio` has no manifest yet), and `beena` reuses hina's recordings. Recordings and local builds stay outside Git (except the folder's README) and must not be released until voice rights are confirmed.
- See [asset credits](CREDITS.md) before sharing.
