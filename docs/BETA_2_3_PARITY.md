# 双端差异审计 / Loader parity audit

**BAPP 1.2.0-beta.2.3-dev.2 · Minecraft 1.21.1 · Java 21**

> 本文记录历史版本。平板现状见[公共 UI](handoffs/beta2-4.md)。For the current tablet, see the [shared UI notes](handoffs/beta2-4.md).

审计范围为当时源码、普通成品和自动化测试。优先级表示影响范围。实机显示、音频、断线与真人联机尚待验收。两端独立建档，不支持跨加载器迁移。旧平板没有映射，请先阅读[升级说明](COMPATIBILITY.md#tablet-id)。

Scope covers the current code, regular JARs and automated checks. Priority reflects impact. Client visuals, audio, disconnects and multiplayer need hands-on testing. Keep worlds separate. Old tablets have no alias. Back up first and craft a replacement using a book and a blank pattern.

## 结论 / Findings

优先核对学校与收集筛选、单只伙伴星标。两端共享自绘粒子以及角色和配方数据，交互与存档仍走各自的实现。下一步建议先补两项平板功能，再按实际反馈处理定位或界面差异。

Check school and collection filters and per-companion favorites first. Both builds share particle artwork, design data and recipes. Loader-specific interaction and persistence remain. Address these two tablet gaps first, then prioritize locator and layout differences using playtest feedback.

### A01 · 名册筛选 / Roster filters · 高 / High

| [NeoForge](https://github.com/YuHkino/Blue-Archive-Plushies-Plus/blob/fb79bf582b9438c597f0ed5e3b0891dfa9c082be/neoforge/src/main/java/dev/bapp/TabletRoster.java) | [Fabric](https://github.com/YuHkino/Blue-Archive-Plushies-Plus/blob/fb79bf582b9438c597f0ed5e3b0891dfa9c082be/fabric/src/main/java/dev/bapp/TabletScreen.java) |
|---|---|
| 按学校、已收集、未收集、变体、收藏筛选。 | 支持名称、ID 和收藏筛选，用菱形标示持有状态。缺少学校、未收集、变体等独立筛选。 |
| Filters by school, owned, missing, variant and favorite. | Search by name or ID and filter favorites. Diamonds indicate ownership. No dedicated school, missing or variant filters. |

### A02 · 伙伴星标 / Partner favorites · 高 / High

| [NeoForge](https://github.com/YuHkino/Blue-Archive-Plushies-Plus/blob/fb79bf582b9438c597f0ed5e3b0891dfa9c082be/neoforge/src/main/java/dev/bapp/client/PartnerPage.java) | [Fabric](https://github.com/YuHkino/Blue-Archive-Plushies-Plus/blob/fb79bf582b9438c597f0ed5e3b0891dfa9c082be/fabric/src/main/java/dev/bapp/TabletScreen.java) |
|---|---|
| 可按单只伙伴标星，影响排序和主页展示。 | 图鉴星标按款式保存，没有按 UUID 选择展示伙伴的控件。 |
| Star a specific companion to affect order and home selection. | Roster favorites apply to designs. No per-UUID control to select the featured partner. |

### A03 · 平板与档案 / Tablet and profiles · 中 / Medium

| [NeoForge](https://github.com/YuHkino/Blue-Archive-Plushies-Plus/blob/fb79bf582b9438c597f0ed5e3b0891dfa9c082be/neoforge/src/main/java/dev/bapp/client/TabletScreen.java) | [Fabric](https://github.com/YuHkino/Blue-Archive-Plushies-Plus/blob/fb79bf582b9438c597f0ed5e3b0891dfa9c082be/fabric/src/main/java/dev/bapp/TabletScreen.java) |
|---|---|
| 使用面板贴图、独立子页和原版进度及模组配置入口。 | 主要面板由代码绘制，使用滚动列表与平板内偏好页。六个应用图标共用。 |
| Uses the panel texture, separate pages and native advancement and mod settings entry points. | Draws the panel in code, with scrollable lists and in-tablet preferences. Shares the six app icons. |

### A04 · 数据分批 / Paging · 低 / Low

| [NeoForge](../neoforge/src/main/java/dev/bapp/CompanionProfiles.java) | [Fabric](../fabric/src/main/java/dev/bapp/TabletPages.java) |
|---|---|
| 伙伴每批最多 64，邮件 128。 | 两者每批最多 32。每批上限不代表总容量。 |
| Up to 64 companions or 128 mail entries per page. | Both use batches of 32. These are page sizes, not storage limits. |

### A05 · 定位范围 / Tracking · 中 / Medium

| [NeoForge](../neoforge/src/main/java/dev/bapp/CompanionLocate.java) | [Fabric](../fabric/src/main/java/dev/bapp/PartnerLocator.java) |
|---|---|
| 定位消息支持最多 64 个标记。额外槽位可通过 NeoForge 物品接口读取。 | 最多 16 个标记，未匹配摆件或实体时查首个容器。额外槽位需注册只读适配器。 |
| Location packets allow up to 64 markers. Extra slots can use NeoForge item handlers. | Up to 16 markers. Looks for the first container when no placed or entity target matches. Extra slots need a read-only adapter. |

### A06 · 粒子触发 / Particle triggers · 中 / Medium

| [NeoForge](../neoforge/src/main/java/dev/bapp/client/Feedback.java) | [Fabric](../fabric/src/main/java/dev/bapp/FabricParticles.java) |
|---|---|
| 音乐用音符与星星，救援用星环。音乐密度三档。 | 共用同一粒子类、两张贴图和救援星环。保留按压反馈，爱心改成自绘星星。音乐与按压共用标准密度预算。 |
| Notes and stars during music, a rescue ring and three music density presets. | Shares the particle class, both sprites and rescue ring. Presses now show custom stars instead of hearts. Music and pressing share the standard density budget. |

### A07 · 配置方式 / Configuration · 低 / Low

| [NeoForge](../neoforge/src/main/java/dev/bapp/client/Feedback.java) | [Fabric](../fabric/src/main/java/dev/bapp/TabletPreferences.java) |
|---|---|
| NeoForge 配置项可调粒子密度、距离、上限和大小。 | 视觉选项保存在 bapp-tablet.properties。细粒子参数通过文件修改，服务端规则在 bapp.properties。 |
| NeoForge config exposes density, distance, limit and scale. | Visual preferences use bapp-tablet.properties. Edit particle options there. Server rules use bapp.properties. |

### A08 · 存档与恢复 / Storage and recovery · 中 / Medium

| [NeoForge](../neoforge/src/main/java/dev/bapp/CompanionLedger.java) | [Fabric](../fabric/src/main/java/dev/bapp/FabricLedger.java) |
|---|---|
| 格式 3，分片和交接日志，提供日志诊断。 | 读格式 1 和 2，写格式 2。单台账、签收凭据、最多 128 条近期操作。清理预览只针对失效返还索引。 |
| Schema 3, sharded data and handover journal diagnostics. | Reads schemas 1 and 2, writes 2. One ledger, delivery receipts and up to 128 recent operations. Cleanup preview targets stale return indexes. |

### A09 · 展示框与创造 / Frames and creative mode · 中 / Medium

| [NeoForge](../neoforge/src/main/java/dev/bapp/FramePlacement.java) | [Fabric](../fabric/src/main/java/dev/bapp/FrameGuard.java) |
|---|---|
| 由 NeoForge 事件与台账约束原件和副本。 | 使用事件与 Mixin 记录已加载展示框。两端都要实测放入、取样、破坏和区块重载。 |
| NeoForge events and ledger checks protect originals and copies. | Uses events and mixins for loaded frames. Test insertion, picking, breaking and chunk reload on each loader. |

### A10 · 缝纫和 JEI / Sewing and JEI · 低 / Low

| [NeoForge](../neoforge/src/main/java/dev/bapp/client/SewingScreen.java) | [Fabric](../fabric/src/main/java/dev/bapp/FabricJei.java) |
|---|---|
| 独立工作槽与 JEI 接入。特殊版本兼容性取决于可用 API。 | 同样有工作槽、数量调节、增益、充能和印章说明。两端的界面与转移实现独立，仍须鼠标实测。 |
| Work slot and JEI integration. Compatibility depends on the installed API. | Also supports a work slot, quantity control, upgrades, charging and stamp guides. Separate screens and transfers need mouse testing. |

### A11 · 语音与音乐 / Voice and music · 中 / Medium

| [NeoForge](../neoforge/src/main/java/dev/bapp/client/AmbientVoices.java) | [Fabric](../fabric/src/main/java/dev/bapp/client/Feedback.java) |
|---|---|
| 使用本端客户端事件与配置。 | 使用 Fabric 事件与独立音频状态。两端共用语音素材与调度策略，实际播放、字幕与外部设备同步待听测。 |
| Uses NeoForge client events and settings. | Uses Fabric events and separate audio state. The voice assets and scheduling policy are shared. Listen for subtitle timing and device sync on both. |

## 粒子与配置 / Particle controls

两端共用 [AccentParticle](../common/minecraft-1.21.1/src/main/java/dev/bapp/client/AccentParticle.java)。音乐每三个粒子中有一颗星，其余为音符。Fabric 按压优先显示星星。救援星环使用角色主题色与金色。原版粒子设为最少时不生成这些特效。按压和音乐只在客户端采样。一次救援只向符合条件的每个观察者发送一个事件。

Both loaders share the renderer. Every third music accent is a star, with notes in between. Fabric presses favor stars. Rescue rings mix the design color with gold. Minimal particles suppress these effects. Press and music effects are local. Each eligible observer gets a single event per rescue.

Fabric 关闭游戏后编辑 `config/bapp-tablet.properties`，重启生效。NeoForge 使用自身的客户端配置。
Close Fabric before editing `config/bapp-tablet.properties` and restart to apply. NeoForge uses its own client config.

| Fabric key | 默认 / Default | 范围与用途 / Range and use |
|---|---|---|
| musicParticles | true | 音乐 / Music |
| pressParticles | true | 按压 / Press |
| rescueParticles | true | 救援 / Rescue |
| musicParticleLimit | 12 | 1–48，音乐与按压共享存活上限 / Shared live cap for music and presses |
| musicParticleDistance | 24 | 4–64 格，音乐与按压 / Blocks for music and presses |
| rescueParticleCount | 16 | 2–48，救援单次总数 / Particles per rescue at full density |
| particleSizePercent | 100 | 50–200%，显示大小 / Sprite scale |

## 自动验证 / Automated checks

NeoForge 无 JEI 和带 JEI 各 141/141，Fabric 各 61/61，脚本 83/83。公共命名空间下的资源和游戏数据逐字节相同。Fabric 新增粒子类型、精灵与救援消息编解码测试。以上检查不涵盖客户端实际显示。

With and without JEI, NeoForge passed 141/141 and Fabric 61/61 per run. All 83 script tests passed. Assets and game data under the shared namespace match byte for byte. Fabric checks include particle registration, sprites and the rescue packet codec. Rendering remains a manual check.

## 验收范围 / Verification scope

两个加载器均需实测配方书、平板首次进度、工作槽返还、赠送与重启。分别检查无 JEI、带 JEI、两个外部音乐模组和独立语音安装。粒子请在仅装本体与必要前置时先看原版唱片机，再验证外部音源。不要把已知的第三方配方解析错误当作音乐设备工作正常的证据。

On both loaders test the recipe book, initial tablet advancement, work slot returns, gifts and restarts. Check with and without JEI, with both external music mods and with a separate voice pack. Start particle testing with vanilla jukeboxes and required dependencies only. Verify device behavior separately from any known third-party recipe errors.
