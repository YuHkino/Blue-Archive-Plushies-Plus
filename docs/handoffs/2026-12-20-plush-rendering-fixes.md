# 优香 Motors 帽标与冰冻小雪渲染修正交接 · 2026-12-20

> 历史版本：`0.3.0-alpha.1-dev.6`。本地分支 `feat/held-buffs-on-main`；`dist/` 与远端未改。所有改动都保留原始贴图内容。
>
> **已被 dev.7 部分取代：** 用户确认原版显示正常，但光影下冰冻小雪仍被冰层覆盖。dev.7 将半透明层从 `RenderType.entityTranslucent(...)` 改为标准方块半透明层 `RenderType.translucent()`，并把六片外罩改为朝外的单面。请优先阅读 [dev.7 光影兼容交接](2026-12-20-shader-ice-translucency.md)；本文件保留 dev.6 的历史诊断与构建记录。

## 给下一位开发者 / GPT 的摘要（中文）

- **用户反馈**：冰冻小雪棉花娃娃渲染可能有问题；优香 Motors 帽子上的字母会闪烁。要求「尝试修复」。
- **Motors 帽标根因**：`yuuka-motors.json` 第 193 个元素（零基索引 192）是零厚度 `HAYASE` 字牌。北面映射透明底红字（UV `[4.5,2,6.5,2.49975]`），南面映射同深度的不透明深色布面；旧渲染层 `entityCutoutNoCull` 不剔除背面，正反两面在同一位置深度竞争。字牌原在 z=5.245，距离帽体正面 z=5.25 仅 0.005 模型单位。
- **Motors 修法**：只保留该元素朝外的北面，将 z 改为 5.2（前移 0.045 模型单位，约 0.0028 格）；UV、旋转、其余 205 个元素与贴图不动。没有全局关闭 `NoCull`，避免影响其他依赖单面几何的模型。
- **冰冻小雪根因**：`ice2.png` 为 RGBA 128×128，全部像素 alpha=153（半透明）；`ice1.png` 以不透明像素与透明缺口为主。旧 `cutout` 仅按阈值裁剪 alpha，不能表达 153/255 的混合，冰层会显示成不透明或缺失正确叠加效果。另有六片 `#3` 冰纹外罩与实心 `#2` 冰块表面共面，可能深度冲突。
- **冰冻小雪修法**：模型 `render_type` 改为 `minecraft:translucent`。六片外罩（元素 247–252）沿各自法线移到实心冰块外侧 0.05 模型单位：底 y=-0.55、顶 y=13.05、东 x=15.30、西 x=0.70、前 z=2.95、后 z=13.05（后罩原先在内部 z=12.75）。没有修改像素或 alpha。
- **渲染层选择**：`PlushRenderer.draw` 通过 NeoForge 的 `model.getRenderTypes(state, RandomSource.create(42), ModelData.EMPTY).contains(RenderType.translucent())` 判断；半透明模型取 `RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS)`，其余仍取 `RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS)`。两种层都来自 `buffers.getBuffer`，放置展示与手持/物品渲染共用同一 `draw`；`SoftVertices` 只转发到同一条 buffer，不改变层。
- **可重复导入**：新增无第三方依赖的 `scripts/plush_model_repairs.py`，`scripts/import_plush.py` 与 `scripts/verify.py` 共用。它在导入原始 ZIP 时原地修正这两个模型并返回 render_type。直接使用 `render_type` 的地方只有导入和校验；`scripts/verify.py` 还校验最终 JAR 内的字母 UV、单面字牌、半透明类型与外罩位置；带原始 ZIP 的可选导入比对也通过（34/34）。

## dev.6 修改文件

| 文件 | 改动 |
|---|---|
| `neoforge/src/main/java/dev/bapp/client/PlushRenderer.java` | 按烘焙模型的 render type 选择半透明或无剔除镂空层；新增 `RandomSource`、`ModelData` 导入。 |
| `scripts/plush_model_repairs.py`（新增） | 记录并执行两处有校验的导入修复，导出元素索引/偏移常量供校验复用。 |
| `scripts/import_plush.py` | 导入时调用 `repair_model` 并保存返回的 render_type。 |
| `scripts/verify.py` | 检查 render_type、Motors 单面字牌与 UV、冰冻小雪外罩位置；可选原包比对先应用同一修复。 |
| `.../models/block/yuuka-motors.json`、`koyuki-ice.json` | 仅上述几何与渲染类型发生变化；JSON 仍为仓库内的紧凑文本。 |
| `gradle.properties`、`README.md`、本地忽略的 `棉花娃娃Mod设计与待定事项.md`、本交接 | 单一版本源升至 dev.6；同步行为、诊断、测试和交接。 |

`common/` 的数学、GameTests、网络包、状态机、语音与资源包选择逻辑无改动；旧 dev.1–dev.5 产物和提交保留追溯。

## 构建、测试、校验与交付物

- 构建：`$env:GRADLE_USER_HOME='D:\MC mod\.gradle-home'; .\gradlew.bat clean build runGameTestServer --console=plain` → `BUILD SUCCESSFUL in 28s`，`All 10 required tests passed`，`10 GAME TESTS COMPLETE IN 1.085 s`。日志 `render-fixes-build.log` 被忽略。
- `python scripts/verify.py build\libs\BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.6.jar` 退出 0。传入 `Blue Archive Plushies Resource Pack v1.5.1` 与 `BA Takanashi Hoshino` 两个原始 ZIP 的可选校验也退出 0，34 款全部 `original settings and geometry match`。
- `python scripts/voice_pack.py build\libs\...dev.6.jar voices/selection.json` 退出 0，在忽略目录 `test-builds/0.3.0-alpha.1-dev.6/` 生成四个文件（含复制的无语音底包）。统计 34 款、25 个角色目录、665 条：chat 377、hold 122、release 115、rescue 51；`No recordings for rio` 为既有音频缺口，`beena` 仍复用 hina。录音许可未确认，语音仅限本地，不提交、不发布。
- **当前测试首选（一次只装一个 JAR）**：`test-builds/0.3.0-alpha.1-dev.6/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.6-local-ja.jar`；该文件也通过 `scripts/verify.py`。

| 文件（首行在 `build/libs/`，其余在 `test-builds/0.3.0-alpha.1-dev.6/`） | 字节数 | SHA-256 |
|---|---:|---|
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.6.jar`（Gradle 无语音底包 / 打包种子） | 2,140,876 | `c7fb896ef2599f8ba42b2f47ba7db0f198a1b02c78cbde05b7c3e01d6c29651e` |
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.6.jar`（无语音底包副本） | 2,140,876 | 与上行相同 |
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.6-local-ja.jar`（**当前测试首选**） | 11,130,097 | `a16b77b3afd698b1233c566d56cb81f4d90d400a70f69badd5bbfebec15671a0` |
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.6-voices-ja.zip` | 8,989,444 | `440d14ea59c76e53bad9c6a2de5d6aa73e52821fd360e1ad0d65d06abb66a3f6` |

- **验证范围与遗留**：干净的 Gradle 编译、10 项 GameTests、JAR 结构/资源校验与可选原包导入比对通过。没有自动启动真实客户端；半透明冰层在游戏中的最终排序、颜色和帽标字牌的实际观感需安装 dev.6 本地语音测试包目视确认。如仍闪烁，应取截图并检查具体面/模组渲染排序，不要直接删字牌或改原始贴图。
- **Git 状态**：提交为 `fix: repair Motors label and frozen Koyuki ice rendering`（确切哈希见 `git log -1`），分支 `feat/held-buffs-on-main`，不推送远端、不更新 `origin/main`、不动 `dist/`。

## English summary

- **Motors label**: element 192 of `yuuka-motors` was a zero-thickness `HAYASE` decal with letters on its north face and opaque fabric mapped on its coplanar south face. `entityCutoutNoCull` drew both, causing depth competition; the decal also sat only 0.005 model units in front of the cap. dev.6 keeps only the outward north face and moves it to z=5.2; UVs, all other elements and textures are unchanged.
- **Frozen Koyuki ice**: `ice2.png` is RGBA with alpha 153 on every pixel, so the old cutout layer could not blend it; six translucent overlays also sat coplanar with the opaque ice cube. `koyuki-ice` now uses `minecraft:translucent`, and overlays 247–252 sit 0.05 model units outside the ice block (bottom y=-0.55, top y=13.05, east x=15.30, west x=0.70, front z=2.95, back z=13.05).
- **Renderer**: `PlushRenderer.draw` selects `RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS)` when the baked model's NeoForge render types contain `RenderType.translucent()`, otherwise the previous `entityCutoutNoCull` layer. Shared `draw` covers held and placed rendering. `scripts/plush_model_repairs.py` centralizes both import repairs for the offline importer and the packaged-JAR verifier.
- **Verification**: clean Gradle build (`BUILD SUCCESSFUL in 28s`), all 10 GameTests pass in 1.085 s; normal and optional original-ZIP `scripts/verify.py` pass. `voice_pack.py` generated the ignored dev.6 local-voiced artifacts. Current preferred manual-test JAR: `test-builds/0.3.0-alpha.1-dev.6/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.6-local-ja.jar` (11,130,097 bytes; SHA-256 `a16b77b3afd698b1233c566d56cb81f4d90d400a70f69badd5bbfebec15671a0`). Voice recordings and ignored local builds remain unpublished; rio still has no recordings. Real in-game visual confirmation is still required. Branch `feat/held-buffs-on-main`; commit title `fix: repair Motors label and frozen Koyuki ice rendering`; remote and `dist/` untouched.
