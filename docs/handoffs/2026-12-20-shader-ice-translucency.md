# 冰冻小雪半透明冰层 · 光影兼容交接（dev.7，历史） · 2026-12-20

> **已被 [dev.8 的 Iris 缓冲解包修复](2026-12-20-iris-translucent-ice-unwrap.md) 取代。** 用户实测 dev.7 加载 Photon v1.4 后冰层仍不透明；反编译确认 Iris 会把方块实体缓冲申请的 `RenderType.translucent()` 又归入不透明方块程序。以下保留 dev.7 的诊断与交付记录，不再代表当前代码。

> 当前版本：`0.3.0-alpha.1-dev.7`。本地分支 `feat/held-buffs-on-main`；`dist/` 与远端未改。语音包仍仅限本地测试。本文件是 [dev.6 渲染修正交接](2026-12-20-plush-rendering-fixes.md) 的后续；Motors 字牌的修复未改动。

## 给下一位开发者 / GPT 的摘要（中文）

- **用户反馈**：dev.6 修正后「原版模式正常，光影情况下仍然被覆盖」。指冰冻小雪的 `ice2` 冰层在启用光影时仍像不透明壳一样遮住内部娃娃。Motors 字牌此前已用 `cutout` 单面字牌修复，本次未触碰。
- **原因判断**：dev.6 在 `PlushRenderer.draw` 选用了 `RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS)`。这是实体渲染层；光影/Oculus/Iris 会把实体与方块送入不同的 G-buffer 程序，实体层在部分光影或延迟管线下不能像原版那样得到正确的半透明混合，于是冰层仍覆盖娃娃。原版世界方块的染色玻璃、冰和水走 `RenderType.translucent()`（`TRANSLUCENT`，`DefaultVertexFormat.BLOCK`，普通方块半透明通道），光影会按世界透明物处理它。本次把冰冻小雪的半透明层改为 `RenderType.translucent()`。
- **朝向配套修正**：标准方块半透明层会 cull（背面剔除），而原包的六片 `ice2` 外罩都是「只有一个朝内的大面 + 若干零面积边面」，dev.6 的无剔除 `entityTranslucent` 才能看到它们。若不调整，换层后外罩会被剔除。`scripts/plush_model_repairs.py` 现在把六片外罩各整理成单一朝外面，UV、贴图与已外移的位置均保留：
  - 元素 247（底面，y=-0.55）：`up → down`，UV `[7.25, 5, 0, 0]`
  - 元素 248（顶面，y=13.05）：`down → up`，UV `[7.25, 5, 0, 10]`
  - 元素 249（东面，x=15.30）：`west → east`，UV `[0, 0, 5, 6.75]`
  - 元素 250（西面，x=0.70）：`east → west`，UV `[0, 0, 5, 6.75]`
  - 元素 251（北面，z=2.95）：`south → north`，UV `[0, 0, 7.25, 6.75]`
  - 元素 252（南面，z=13.05）：`north → south`，UV `[0, 0, 7.25, 6.75]`
  - `ice2` 的规则冰纹纹理在这六面间只是重复铺样，改变朝向保留矩形 UV 即可；没有编辑任何 PNG 像素或 alpha。`ice1.png` 的透明缺口仍随 `ice2` 一起进入同一半透明层（整份 `koyuki-ice` 模型由 NeoForge 烘焙成该层）。
- **可重复导入**：`repair_model(FROZEN_KOYUKI, model)` 现在可安全重复调用：外罩坐标接受原始值或已外移值，外罩面接受原始朝内集合或已修正的单面朝外键。原包原始 JSON 走完整修复；已修正的仓库 JSON 可再次归一化。`scripts/verify.py` 除位置外，还逐片断言 `faces` 只有一个朝外键且纹理为 `#3`。其余 32 款仍为 `minecraft:cutout`，Motors 未变。
- **渲染器**：`neoforge/src/main/java/dev/bapp/client/PlushRenderer.java` 的 `draw` 仍用 `model.getRenderTypes(state, RandomSource.create(42), ModelData.EMPTY).contains(RenderType.translucent())` 检测；含透明层的模型取得 `RenderType.translucent()`，其他继续 `RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS)`。两种均经同一个 `buffers.getBuffer(layer)` 和 `ItemRenderer.renderModelLists`，手持、物品展示与世界中的放置娃娃共用，`SoftVertices` 弯折包装未改。`TextureAtlas` 导入保留给透明模型的 cutout 分支使用。
- **原因确定性**：这是根据渲染通道差异实施的修复，尚未由本机光影复现证明。本机 `run/` 没有安装 Oculus/Iris，`run/shaderpacks` 不存在，无法看到用户的光影结果。请用户在 dev.7 中复测；若仍被遮盖，请提供加载器（NeoForge/Oculus/Iris 版本）、光影包名称和截图/最新日志，重点查看 `koyuki-ice` 来自 `gbuffers_block`、`gbuffers_water` 还是实体透明程序。可考虑的后备方案是让冰冻小雪在光影下改为 cutout 或抖动透明，但那会改变观感，本次未采用。

## dev.7 修改文件

| 文件 | 改动 |
|---|---|
| `neoforge/src/main/java/dev/bapp/client/PlushRenderer.java` | 半透明分支 `RenderType.entityTranslucent(...)` → `RenderType.translucent()`，并加注释；仅此一处逻辑变化。 |
| `scripts/plush_model_repairs.py` | 新增 `ICE_SHELL_FACE_FLIPS`（六组朝内→朝外面）；外罩位置修正可重复调用；校验并只保留朝外的 `#3` 面；保留原 UV。 |
| `scripts/verify.py` | 导入新常量；逐片校验只剩朝外面且纹理 `#3`；其他先前检查保留（含 render_type、Motors 单面/UV、位置及可选原包重导对比）。 |
| `src/main/resources/assets/blue_archive_plushies_plus/models/block/koyuki-ice.json` | 仅元素 247–252 的 `faces` 改为各自朝外的单面（UV 不变）；`render_type` 仍 `minecraft:translucent`，位置与其余几何、贴图均未变。 |
| `gradle.properties` | 单一版本源 `mod_version=0.3.0-alpha.1-dev.7`。 |
| `README.md` | 标题、安装路径与版本说明升到 dev.7；模型修正段落说明方块半透明层与光影兼容。 |
| `docs/handoffs/2026-12-20-shader-ice-translucency.md`（本文件，新增）；旧 dev.6 交接顶部加历史/取代提示；忽略的设计稿追加 dev.7 记录 | 中英交接与项目说明。 |

`dist/`、`voices/`、所有贴图、其他模型、`common/`、GameTests、网络与语音逻辑未改。没有提交或推送远端。

## 构建、测试、校验与交付物

- 构建：`$env:GRADLE_USER_HOME='D:\MC mod\.gradle-home'; .\gradlew.bat clean build runGameTestServer --console=plain *> shader-translucency-build.log`。退出码 0，`BUILD SUCCESSFUL in 34s`，`10 GAME TESTS COMPLETE IN 1.446 s`，`All 10 required tests passed`。日志在忽略的根目录日志文件中。
- `python scripts\verify.py build\libs\BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.7.jar` 退出 0：34 款模型逐项 `elements OK`，`JAR integrity and four locales OK`。
- 可选原包校验：用根目录的 `§lBlue Archive Plushies Resource Pack v1.5.1.zip` 与 `§lBA Takanashi Hoshino Plush Resourcepack.zip` 运行同脚本，退出 0，34/34 `original settings and geometry match`，包括对原始几何调用更新后的 `repair_model` 再与打包后的 JSON 比较。注意根目录另有 Hiyori 资源包，不能用宽泛的 `*Resource Pack v1*` 误选为主包。
- `python scripts\voice_pack.py build\libs\BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.7.jar voices\selection.json` 退出 0；忽略目录 `test-builds/0.3.0-alpha.1-dev.7/` 生成 dev.7 三文件（底包副本、带本地语音合并包、独立语音 ZIP）。统计不变：34 个娃娃、25 个演员目录、665 条语音（chat 377 / hold 122 / release 115 / rescue 51）；`No recordings for rio`，`beena` 复用 hina。录音许可未确认，语音仅供本地测试，不推送、不发布。
- 首选人工测试包（一次只装一个 JAR）：`test-builds/0.3.0-alpha.1-dev.7/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.7-local-ja.jar`，11,130,021 字节，SHA-256 `d0fcc6f2f8c7af7645b9ac2b74e5c15970e5d07878e285a0e03555faa88e99f3`。该合并包也通过 `scripts/verify.py`。

| 文件（`build/libs/` 与 `test-builds/0.3.0-alpha.1-dev.7/`） | 字节数 | SHA-256 |
|---|---:|---|
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.7.jar`（无语音底包） | 2,140,800 | `ff5fae3d834d532113e14ad07fc9bc197ddf54270802eadc3da76752afbdc4a6` |
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.7-local-ja.jar`（首选，含本地语音） | 11,130,021 | `d0fcc6f2f8c7af7645b9ac2b74e5c15970e5d07878e285a0e03555faa88e99f3` |
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.7-voices-ja.zip` | 8,989,444 | `165dca2de6ae95a1af5c9abd3ce31f70ae732440ba4d80059a874b68af899495` |

- **验证边界与手测重点**：干净 Gradle 编译、10/10 GameTests（服务端逻辑，不渲染客户端画面）、JAR 资源结构、原包重导与本地语音打包均通过。未在真实带光影的客户端自动或目视验证；请用户先确认原版观感不回退（冰纹仍可见、内部娃娃可见），再在光影下确认冰层透明且不再盖住娃娃，同时看手持与摆放两种展示。若仍有问题，需要加载器/光影包/截图而不是继续盲调。dev.6 之前的 `dist/` 产物与远端分支保持原样。
- **Git**：分支 `feat/held-buffs-on-main`，提交标题 `fix: render frozen Koyuki ice through block translucency`；确切哈希以 `git log -1` 为准。未推送、未改 `origin/main`、未改 `dist/`。

## English handoff

- **Feedback**: after dev.6 the user reported that stock rendering was fixed, but with shaders enabled the frozen Koyuki doll was still covered. The Motors `HAYASE` decal fix is unchanged.
- **Change**: dev.6 used `RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS)` for the ice. That is an entity layer; shaderpack pipelines can route it differently and fail to blend it like world blocks. dev.7 uses the standard terrain translucent layer `RenderType.translucent()` instead, while other models keep `RenderType.entityCutoutNoCull(...)`. This is a channel-level fix based on the observed difference; no shaderpack was installed locally to reproduce it.
- **Geometry**: vanilla block translucency culls back faces. Each of the six source `ice2` overlays had only an inward-facing main quad. `scripts/plush_model_repairs.py` now keeps one outward face per overlay (247 bottom `up→down`, 248 top `down→up`, 249 east `west→east`, 250 west `east→west`, 251 north `south→north`, 252 south `north→south`) with the original UV rectangles and texture `#3`. Their outward offsets from dev.6, all pixels/alpha and other geometry are unchanged. `repair_model` is idempotent for these positions and faces, and `scripts/verify.py` asserts the outward single-face shape.
- **Verification**: clean Gradle build with `BUILD SUCCESSFUL in 34s`; all 10 GameTests passed in 1.446 s; normal JAR verification passed 34 models plus integrity/locales; optional original-ZIP comparison passed 34/34; the local voiced dev.7 package built and the merged `-local-ja.jar` passed verification. Selected manual-test JAR: `test-builds/0.3.0-alpha.1-dev.7/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.7-local-ja.jar`, 11,130,021 bytes, SHA-256 `d0fcc6f2f8c7af7645b9ac2b74e5c15970e5d07878e285a0e03555faa88e99f3`. Voice recordings remain local-only; `dist/`, `voices/` and the remote are untouched. Real in-game shader verification and final visual confirmation remain outstanding.
