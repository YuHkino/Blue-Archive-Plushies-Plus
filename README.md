# Blue Archive Plushies Plus

A fan-made Minecraft 1.21.1 mod for NeoForge. Hold 34 Blue Archive plush designs, including variants, for character-themed vanilla buffs. Squeeze, wear and display them too; placed plushies dance together near playing jukeboxes and repeated note blocks, and respond to an empty-hand hold with a speaking squash. Includes Simplified Chinese, English, Japanese and Korean.

## 0.3.0-alpha.1-dev.9 测试版

基于 `0.3.0-alpha` 的分支测试版本，新增手持增益和放置娃娃的空手长按按压语音，dev.6 修正优香 Motors 与冰冻小雪的模型渲染，dev.7 改用标准方块半透明层，dev.8 绕过 Iris 对方块实体缓冲的透明通道重定向以兼容 Photon 光影；dev.9 修正 dev.8 的提交时机，让放置态冰层先于手持物绘制并正确被手遮挡；正式发布版本号在验收合并时确定。本地测试版统一放在 `test-builds/<版本>/`，与正式发布件隔离；当前请安装 `test-builds/0.3.0-alpha.1-dev.9/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.9-local-ja.jar`。

### 充能与守护

- 一手拿娃娃，另一手拿原版不死图腾，潜行对空使用。生存模式消耗一枚图腾，最多储存一次。旧版娃娃默认未充能，物品提示显示状态。
- 手持已充能的娃娃受到可被原版图腾抵挡的致命伤时，保留娃娃并消耗充能，恢复到 1 点生命并获得原版再生、伤害吸收和抗火。原版图腾先于娃娃消耗，两只已充能娃娃优先主手。虚空和强制击杀等绕过无敌的伤害不会触发。
- 摆放、头戴或收在背包中不触发守护。收回仍保留充能和自定义名称。
- 已经充能的娃娃再次搭配图腾潜行使用时不再消耗图腾，并提示已经充能。

### 手持增益（首版暂定）

- 主手或副手拿着娃娃即可获得对应的原版状态效果，无需充能；头戴、摆放、放进展示框或背包均不生效。两手提供不同效果时同时生效；同一种效果只保留等级最高的一份，两只手不叠加。变体沿用本体增益。
- 取下后效果最迟在 15 秒（300 游戏刻）内自然到期，不会立刻清除，也不会清除其他来源的效果。已有更高等级的同类效果时不会降级；同级且剩余时间更长的药水或信标效果不会被截短。手持期间会补足至 15 秒；所有增益共用这一时长，避开夜视在剩余不超过 10 秒（200 游戏刻）时的亮度闪烁区间。首版全部为 I 级。
- 下表是按角色原作战力、职责和性格拟定的暂定关联，并非官方设定；具体分配与等级仍可调整。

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

### 模型显示修正（dev.6–dev.9）

- 优香 Motors：帽子上的 `HAYASE` 字母原先贴在一个零厚度元素的北面，背面却映射着同深度的不透明布面。现在只保留朝外的字母面，并把它略微移到帽体表面之前，避免字母被背面或帽体重叠覆盖而闪烁。
- 冰冻小雪：冰层外罩使用半透明冰纹贴图，现已改用半透明渲染层，不再是全不透明或直接镂空；六片透明外罩也略微移到实心冰块外侧，避免共面深度冲突，让冰霜花纹和内部娃娃正常显示。dev.7 将半透明冰层从实体渲染通道改为原版世界方块的半透明通道，并把六片外罩整理成朝外的单面。dev.8 发现 Iris 会把方块实体渲染器里申请的任意层重新标记成方块实体通道，于是 Photon 等光影仍把冰层当不透明方块绘制；现在只对已放置的冰冻小雪绕过这层包装，使用原始缓冲请求方块半透明层，手持和其他娃娃的路径不变。用户实测确认 dev.8 在 Photon v1.4 下冰层可透出内部娃娃，但随后反馈冰层会叠在右手和手持娃娃之上。dev.9 的原因是：原始缓冲中的冰层在 Iris 的 `beginHand()` 和延迟缓冲提交之前就提前刷出；现在通过客户端 Mixin 在原版方块半透明层 `renderSectionLayer(RenderType.translucent())` 开始时才刷新这批冰层，使它们位于 Iris 的手部和延迟通道之后，并按正常深度测试被右手或手持娃娃遮挡。无 Iris 光影、手持和其他 32 款模型仍走原路径。dev.9 的自动化测试通过，但真实光影下的遮挡与观感仍待在游戏中验收。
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
- 陪伴、合成和收藏进度尚未开放。缝纫机和收藏册仅保留美术资源。

## Development

Use JDK 21 and the checked-in Gradle wrapper. The first run needs network access. On Windows run

```powershell
.\gradlew.bat build runGameTestServer
Get-ChildItem build/libs/*.jar | ForEach-Object { python scripts/verify.py $_.FullName }
```

On Linux or macOS use `./gradlew build runGameTestServer` and `python3 scripts/verify.py build/libs/*.jar`. The Python 3.9+ check inspects the packaged assets. GameTests cover server behavior and motion math. Camera angles, shading and clipping need a separate visual check.

- Keep animation math in `common` free of Minecraft imports. Keep registration, use events, save data and rendering in `neoforge`. Only 1.21.1 NeoForge is implemented.
- Stable character IDs live in `src/main/resources/bapp/plushies.json`. Preserve these across releases and reuse them for future optional voice packs. Never rename a registry ID without a world migration.
- To extend the original pack import, add a mapping and all four short name translations, then run `python scripts/import_plush.py pack.zip classic-hoshino.zip`. Pass both ZIPs after the JAR to scripts/verify.py for the optional geometry and display comparison. Normal builds use checked-in assets and require no original ZIP.
- Music listens for server game events and sends transient clock changes through block entity updates. Keep new music sources in the platform layer and feed their timing into the shared Dance sampler. No audio assets or microphone access are needed.
- An empty-hand hold on a placed plush uses a transient server-owned `Press` clock: a monotone eased 6-tick compression to 0.73, a plateau for as long as the hold lasts, and a 9-tick eased release. It preserves volume, never turns, and is never saved; `PlushRenderer` multiplies its scale with the independent music sampler. `PressInput` on the client watches use-key state, aimed block and invalidation, then sends fresh/keep/release intents through `PressPacket`. The server enforces one holder, a heartbeat timeout, and emits `Cue("chat")` only when a new hold is accepted; repeated vanilla use packets and heartbeats do not replay voice.
- Theme colors live in `bapp/colors.json`. Voice packs provide `assets/blue_archive_plushies_plus/voices/<doll>.json` with arrays named `chat`, `hold`, `release` and `rescue`. Entries are sound event paths within the mod namespace. Define each event in sounds.json and provide matching OGG Vorbis files. Each outfit can override its own manifest.
- Held buffs live in `src/main/resources/bapp/buffs.json`: one entry per base design with an effect id, amplifier and optional `variants`. Startup and `scripts/verify.py` reject missing, duplicate or unknown plush IDs; startup also rejects unknown effect IDs. Every held effect is refreshed to 300 ticks while in hand, above vanilla's 200-tick Night Vision fade window. Update this README and the four `buff` translations when changing the table.
- Frozen Koyuki's ice uses the standard world translucent layer. Iris wraps every render layer requested inside a block-entity renderer, so `PlushRenderer` reflectively unwraps only the placed, translucent ice buffer; under Iris its pending `RenderType.translucent()` batch must not be flushed at the normal buffer-source batch point, which runs before the hand and the deferred pass. A client-only Mixin calls `PlushRenderer.beforeTranslucentLayer` at the start of `LevelRenderer.renderSectionLayer` for `translucent` terrain; that point is after Iris has drawn the hand and completed its deferred pass. Without an active Iris pipeline, or for handheld, GUI and non-translucent models, the vanilla path is unchanged. The compatibility path is reflective and optional, so a future Iris change falls back rather than introducing a required dependency. `scripts/verify.py` and the GameTests do not render a frame under a shaderpack; verify placement/occlusion in the game after changing this.
- For local testing with eligible recordings, run `python scripts/voice_pack.py path/to/base.jar path/to/selection.json`. The selection maps actor names to the four pools of relative OGG paths, each inside a folder named for the actor. Use mono 24 kHz files. The script takes the version from the base JAR name, creates the ignored `test-builds/<version>/` folder, copies the voice-less base JAR there as the packaging seed, and writes the standalone voice resource pack and combined local JAR beside it. `dist/` is reserved for release artifacts, and `build/libs/` is only Gradle's transient output. Install only one JAR. **Local test handoffs should use the voiced combined `-local-ja.jar` from `test-builds/<version>/`; the plain JAR in the same folder is the voice-less packaging seed.** The checked local selection currently covers 33 of 34 dolls (`rio` has no manifest yet), and `beena` reuses hina's recordings. Recordings and local builds stay outside Git (except the folder's README) and must not be released until voice rights are confirmed.
- See [asset credits](CREDITS.md) before sharing.
