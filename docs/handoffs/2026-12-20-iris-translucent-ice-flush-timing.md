# Iris 光影下冰冻小雪遮挡手持物修复 · 交接 · 2026-12-20

> 当前版本：`0.3.0-alpha.1-dev.9`。本地分支 `feat/held-buffs-on-main`；`dist/`、`voices/` 与远端未改。语音包仍仅限本地测试。本文件接续 [dev.8 的 Iris 缓冲解包](2026-12-20-iris-translucent-ice-unwrap.md)。dev.9 没有再改模型、贴图、增益、语音或按压逻辑。

## 给下一位开发者 / GPT 的摘要（中文）

- **用户反馈**：dev.8 在 Photon v1.4 下已经能透出冰冻小雪的内部娃娃，但用户截图显示一个淡蓝色半透明冰块浮在右手和手持娃娃前面。用户指出“这完全是把它放置到玩家视角之上”，这是 dev.8 的真实回归，不是用户配置错误；此前只验收了冰层可见性，没有验收它与近景手持物的前后关系。
- **根因**：dev.8 把放置态冰层的 `RenderType.translucent()` 请求交给 Iris 的 `BufferSourceWrapper.getOriginal()` 返回的**原始 `MultiBufferSource.BufferSource`**。该缓冲的默认 `endBatch()` 在原版 `LevelRenderer.renderLevel`（1.21.1 源码行号约 1173）执行，早于 Iris 在同一方法 `"translucent"` 注入点执行的 `pipeline.beginHand()`、`HandRenderer.renderSolid` 和 `beginTranslucents()`。因此冰层先写进 Photon 的 `colortex13`，没有被手遮挡，后续合成时叠在手持模型上。无光影的原版中整个元素世界都早于双手绘制，合成阶段用深度判断，故旧路径没有这个现象。
- **dev.9 改法**：新增客户端 Mixin `dev.bapp.mixin.LevelRendererMixin`，在 `LevelRenderer.renderSectionLayer` 的 `HEAD` 调用 `PlushRenderer.beforeTranslucentLayer(layer)`。`PlushRenderer.draw` 仅对“已放置 + 模型含半透明层 + Iris 包装成功解包”的情况记录原始 `MultiBufferSource.BufferSource` 到 `pendingIrisTranslucent`。当层是 `RenderType.translucent()`、存在待处理缓冲且 Iris 的活动管线 `shouldOverrideShaders()` 为真时，才调用 `original.endBatch(layer)` 并清空标记。原版 1.21.1 的调用点在 Iris `iris$beginTranslucents` 之后（手与延迟缓冲已经处理），冰层因而按通常的世界半透明顺序与深度绘制；无光影、手持、物品界面、其它 32 款娃娃不改变路径。
- **为什么仍安全**：新增的 `bapp.mixins.json` 只在客户端加载一个 `@Mixin(LevelRenderer.class)`，`defaultRequire: 1`；Mixin 位于独立 `dev.bapp.mixin` 包，避免之前把 mixin 放进 `dev.bapp.client` 时被自身配置匹配到普通类的报错。没有编译期 Iris 依赖，仍通过反射探测。未改模型、贴图、数据包、存档或配置。
- **验证状态**：干净构建和 10/10 GameTests 通过；两只 JAR 通过 `scripts/verify.py`，dev.9 带语音包已重新打包并安装到 PCL 实例。GameTests 不渲染实际帧，因此 **Photon v1.4 下冰层是否不再盖住右手/手持娃娃、是否仍正常透出内部娃娃，仍需用户完全重启后在游戏内验收**。其他光影包未测试；不要据此声称所有光影兼容。
- **Git**：本地 `feat/held-buffs-on-main`，提交主题 `fix: flush Iris ice before translucent terrain`，尚未推送。确切哈希用 `git log -1` 查看。

## dev.9 修改文件

| 文件 | 改动 |
|---|---|
| `neoforge/src/main/java/dev/bapp/client/PlushRenderer.java` | 增加 `pendingIrisTranslucent`、`beforeTranslucentLayer(RenderType)`、`irisShadersActive()`；`draw` 在 Iris 解包成功后登记原始 `BufferSource`；注释记录真实提交时序。 |
| `neoforge/src/main/java/dev/bapp/mixin/LevelRendererMixin.java`（新增） | 在 `renderSectionLayer` 的 `HEAD` 调用 `PlushRenderer.beforeTranslucentLayer(layer)`。 |
| `src/main/resources/bapp.mixins.json`（新增） | 客户端 Mixin 配置：`package: dev.bapp.mixin`、`LevelRendererMixin`、`defaultRequire: 1`。 |
| `src/main/resources/META-INF/neoforge.mods.toml` | 增加 `[[mixins]] config="bapp.mixins.json"`。 |
| `gradle.properties` | `mod_version=0.3.0-alpha.1-dev.9`。 |
| `README.md`、`棉花娃娃Mod设计与待定事项.md`、旧交接顶部说明、本文件 | 中英交接与说明；不改正式版本 `dist/`。 |

## 构建、测试、校验与交付物

- 构建：`$env:JAVA_HOME='C:\Program Files\Java\jdk-21.0.11'; $env:GRADLE_USER_HOME='D:\MC mod\.gradle-home'; .\gradlew.bat clean build runGameTestServer --offline --console=plain`，日志 `.local/dev9-final-build.log`。退出码 0；`BUILD SUCCESSFUL in 27s`；`10 GAME TESTS COMPLETE IN 1.168 s`，`All 10 required tests passed :)`。开发客户端曾加载到主菜单且无 Mixin 报错（`.local/dev9-client2.log`）；这不代替光影画面测试。
- `python scripts\verify.py build\libs\BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.9.jar` 和对带语音合并包执行同脚本均退出 0：34 款模型逐项 `elements OK`，`JAR integrity and four locales OK`。检查 JAR 含 `bapp.mixins.json` 与 `dev/bapp/mixin/LevelRendererMixin.class`，`mods.toml` 内嵌版本为 dev.9。
- `python scripts\voice_pack.py build\libs\BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.9.jar voices\selection.json` 退出 0；`test-builds/0.3.0-alpha.1-dev.9/` 生成三件。仍为 34 个娃娃、25 个演员目录、665 条语音（chat 377 / hold 122 / release 115 / rescue 51）；`rio` 暂无语音，`beena` 复用 hina。语音权利未确认，仅本地测试。
- 首选人工测试包：`test-builds/0.3.0-alpha.1-dev.9/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.9-local-ja.jar`，11,132,519 字节，SHA-256 `962c1e7326dd9258cbe5bc901e13d1d89b29805741bf519b7976d0674a4f7294`。已替换实例 `D:\pcl2\.minecraft\versions\1.21.1-NeoForge_21.1.268\mods\BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.9-local-ja.jar`，哈希一致。
- 旧 dev.8 带语音 JAR 已备份到 `.local/archive/2026-12-20/game-mods-dev8/`。一次只装一个 Blue Archive Plushies Plus JAR。

| 文件（`build/libs/` 与 `test-builds/0.3.0-alpha.1-dev.9/`） | 字节数 | SHA-256 |
|---|---:|---|
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.9.jar`（无语音底包） | 2,143,298 | `01c2e19779847dc3e8dbf3a5dedb2b4ac08af9799ba87d7b7db52503a84f4611` |
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.9-local-ja.jar`（首选，含本地语音） | 11,132,519 | `962c1e7326dd9258cbe5bc901e13d1d89b29805741bf519b7976d0674a4f7294` |
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.9-voices-ja.zip` | 8,989,444 | `a9572666d9b15555a218f8a2e2a2fb8873a87cd187ecee7d34cc8443f2501cc7` |

## 手测重点

1. 完全退出旧进程，再用已安装 dev.9 的实例启动；确认 F3 或日志里不是 dev.8。
2. Photon v1.4、第一人称、右手手持娃娃，对着放置的冰冻小雪：冰层应被右手/手持娃娃正常遮挡，同时内部粉发娃娃与冰纹仍可见；转身让人物位于冰块后方时也应正常遮挡。
3. 切回无光影、F5 其他视角、手持/物品栏图标、其它娃娃，确认原有效果不变。若仍异常，记录截图、光影包/版本、最新 `logs/latest.log` 的 Iris 程序与加载 JAR；不要盲目再改混合或遮罩。

## English handoff

- **Feedback**: under Photon v1.4, dev.8 made the placed frozen Koyuki doll visible through its translucent ice, but the same ice cube drew in front of the right hand and held plush, as shown by the user's screenshot. This is a genuine regression in dev.8; the earlier acceptance checked transparency but not occlusion against nearby first-person geometry.
- **Root cause**: dev.8 requested `RenderType.translucent()` from the original vanilla `MultiBufferSource.BufferSource` returned by Iris's wrapper. That buffer's normal `endBatch()` runs inside `LevelRenderer.renderLevel` before Iris's `"translucent"` injection and `beginHand()`/`beginTranslucents()`. The ice therefore entered Photon's `colortex13` without hand occlusion and later composited over the held model. Vanilla without shaders draws the whole element world before hands, so its normal depth/compositing order did not expose the bug.
- **Fix**: a new client-only `LevelRendererMixin` calls `PlushRenderer.beforeTranslucentLayer(layer)` at `HEAD` of `LevelRenderer.renderSectionLayer`. `PlushRenderer.draw` records the original `BufferSource` only for an Iris-unwrapped, placed, translucent model. When the layer is `RenderType.translucent()`, that pending buffer exists, and Iris's active pipeline returns true from `shouldOverrideShaders()`, the hook ends that batch there. In 1.21.1 this is after Iris has drawn the hand and run its deferred stage, so the translucent ice participates in normal world depth testing. Without active Iris shaders, or for handheld/GUI/non-translucent models, the original path is unchanged. `bapp.mixins.json` is registered through `[[mixins]]` in `neoforge.mods.toml`; the mixin lives in its own `dev.bapp.mixin` package. There is still no hard Iris dependency or build dependency.
- **Verification**: clean Gradle build succeeded in 27 s; 10/10 GameTests passed in 1.168 s; `scripts/verify.py` passed for the plain and voiced JARs. The packaged JARs contain the mixin config and class and embed dev.9. The voiced test JAR was rebuilt and installed in the PCL instance; dev.8 was backed up under `.local/archive/2026-12-20/game-mods-dev8/`. GameTests do not render frames. **The user must fully restart and visually confirm in the actual Photon v1.4 setup** that placed ice no longer covers the right hand/held doll and still shows the interior doll. Other shaderpacks are untested. No source changes beyond the mixin-backed timing fix, version and documentation; no model, texture, saved data, config, `dist/`, `voices/` or remote changes. The local commit is on `feat/held-buffs-on-main` and has not been pushed.
