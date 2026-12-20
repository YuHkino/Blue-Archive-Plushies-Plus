# Iris 光影下冰冻小雪半透明兼容 · 交接 · 2026-12-20

> 当前版本：`0.3.0-alpha.1-dev.8`。本地分支 `feat/held-buffs-on-main`；`dist/`、`voices/` 与远端未改。语音包仍仅限本地测试。本文件接续 [dev.7 方块半透明层尝试](2026-12-20-shader-ice-translucency.md)；Motors 字牌和模型几何未再改动。
>
> **后续（dev.9）**：用户实测发现 dev.8 的冰层会盖在右手和手持娃娃之前；已由 [dev.9 的提交时机修复](2026-12-20-iris-translucent-ice-flush-timing.md) 取代。以下保留 dev.8 当时记录，最新行为与当前安装包以 dev.9 交接为准。

## 给下一位开发者 / GPT 的摘要（中文）

- **用户反馈**：dev.7 仍被覆盖；用户确认加载的是 Photon v1.4，并通过截图展示：空手对着放置的冰冻小雪时显示为淡蓝不透明方块，看不到内部娃娃。
- **已确认环境**：实例 `D:\pcl2\.minecraft\versions\1.21.1-NeoForge_21.1.268`，Minecraft 1.21.1、NeoForge 21.1.268（Java 21）、Iris NeoForge `1.8.14-beta.1+mc1.21.1`、Photon `photon_v1.4.zip`；反馈问题时安装的是 dev.7 带语音测试包。之前 dev.7 的交接如实写过“无本机光影验证”，本次利用真实安装的 Iris/Photon 文件完成证据核对。用户随后完全重启加载 dev.8 并确认：**Photon v1.4 下放置的冰冻小雪已正常，手持效果也正常；其他光影包尚未测试**。
- **dev.7 为什么不够**：Iris 把**所有**在方块实体渲染器（BER）中申请的 `RenderType` 包装成 `OuterWrappedRenderType` 并挂上 `BlockEntityRenderStateShard`；渲染时处于 `BLOCK_ENTITIES` 阶段，`MixinGameRenderer.iris$overrideTranslucentShader` 会把请求的 `RenderType.translucent()` 重定向到 `ShaderKey.MOVING_BLOCK` / `ProgramId.Block`（不透明方块程序）。Photon 的 `gbuffers_all_translucent` 共用着色器只是表面；实际被换成了不启用混合的 `gbuffers_block`，因此 ice2 的 alpha=153 被当不透明输出。Photon `shaders.properties` 在 `MC_VERSION <= 12111` 还明确禁用了独立的 `gbuffers_block_translucent`。dev.6 的 `entityTranslucent` 走另一条也不混合的路径。结论均来自本机 jar 的 `javap -c -p` 反汇编，而不是猜测配色或模型。
- **dev.8 改法**：`PlushRenderer.draw` 新增 `placed` 参数。世界放置态且模型含半透明层时，先通过反射检查传进来的 `MultiBufferSource` 是否是 Iris 的 `net.irisshaders.iris.layer.BufferSourceWrapper`（public 类、public 无参 `getOriginal(): MultiBufferSource`，实测该 jar）。是则调用 `getOriginal()` 取得未包装的原始缓冲，再 `getBuffer(RenderType.translucent())`；顶点在 Iris 的方块实体阶段之后由世界半透明通道正常提交。手持/物品界面（`placed=false`）、非半透明/其余 32 款模型、无 Iris 的原版路径都照旧。Iris 包装类名/方法不存在或反射抛异常时安全回退，无硬依赖，不需要在 `build.gradle` 加 Iris 仓库。仅这一处 Java 逻辑和版本/文档变化，无模型或贴图改动。
- **为什么安全边界有限**：反射只碰可选兼容路径；类由游戏 ModLauncher 类加载器加载，使用与 `PlushRenderer` 相同的类加载器按全限定名探测。`BufferSourceWrapper.getOriginal` 的返回类型是 `MultiBufferSource`，不涉及访问私有字段。若未来 Iris 改包名或方法签名，会回退旧行为而不会崩溃。
- **验收状态**：干净 Gradle 构建 `BUILD SUCCESSFUL in 41s`；10/10 GameTests 通过（1.475 s）；底包和带本地语音合并包通过 `scripts/verify.py`。已把 `0.3.0-alpha.1-dev.8` 带语音测试包替换进实例 `mods/`，旧 dev.7 JAR 备份到 `.local/archive/2026-12-20/game-mods-dev7/`。用户完全重启后实测确认：Photon v1.4 下放置的冰冻小雪正常显示，手持效果正常。其它光影包没有测试，不能据此保证所有光影/版本兼容。若在别的光影被盖住，不要继续盲改，先记录光影包与版本、看最新 `logs/latest.log` 的 Iris 程序分配并用 F3 确认实际加载的 jar 版本，再考虑把冰冻小雪的透明度改为 Iris 可稳定支持的 cutout/抖动采样备选（观感会变，须先征求用户意见）。

## dev.8 修改文件

| 文件 | 改动 |
|---|---|
| `neoforge/src/main/java/dev/bapp/client/PlushRenderer.java` | 新增 `IRIS_BUFFER_WRAPPER`、`IRIS_GET_ORIGINAL`（延迟缓存的公开方法）、`findIrisGetOriginal()`、`irisOriginal(MultiBufferSource)`；`draw(..., boolean placed)` 仅对 `translucent && placed` 解包 Iris `BufferSourceWrapper`。手持变形 `SoftVertices`、cutout 层和正常缓冲路径未改。 |
| `gradle.properties` | 单一版本源 `mod_version=0.3.0-alpha.1-dev.8`。 |
| `README.md` | 版本标题/下载路径升到 dev.8，模型修正段落记录 Iris 包装层原因与本修复。 |
| `docs/handoffs/2026-12-20-iris-translucent-ice-unwrap.md`（本文件，新增）；`docs/handoffs/2026-12-20-shader-ice-translucency.md` 顶部加“已被 dev.8 取代”；忽略的设计稿追加 dev.8 记录 | 中英交接与项目说明。 |

## 构建、测试、校验与交付物

- 构建：`$env:GRADLE_USER_HOME='D:\MC mod\.gradle-home'; .\gradlew.bat clean build runGameTestServer *> .local\dev8-build.log`。退出码 0；`BUILD SUCCESSFUL in 41s`；`10 GAME TESTS COMPLETE IN 1.475 s`，`All 10 required tests passed :)`。
- `python scripts\verify.py build\libs\BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.8.jar` 与对带语音合并包执行同脚本均退出 0：34 款模型逐项 `elements OK`，`JAR integrity and four locales OK`。
- `python scripts\voice_pack.py build\libs\BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.8.jar voices\selection.json` 退出 0；忽略目录 `test-builds/0.3.0-alpha.1-dev.8/` 生成三文件。统计仍是 34 个娃娃、25 个演员目录、665 条语音（chat 377 / hold 122 / release 115 / rescue 51）；`No recordings for rio`，`beena` 复用 hina。录音权利未确认，语音包仅本地测试。
- 首选人工测试包（一次只装一个 JAR）：`test-builds/0.3.0-alpha.1-dev.8/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.8-local-ja.jar`，11,130,767 字节，SHA-256 `ff93c45c23cbb5718da0459a00384a347e1fb1417874c88d79007c4278aeb314`。已复制到实例 `mods/`（同哈希）。

| 文件（`build/libs/` 与 `test-builds/0.3.0-alpha.1-dev.8/`） | 字节数 | SHA-256 |
|---|---:|---|
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.8.jar`（无语音底包） | 2,141,546 | `748b94f2d4253ad6a801c6e072dcc971519092fcf05f0a6723a260483f9cc2b3` |
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.8-local-ja.jar`（首选，含本地语音） | 11,130,767 | `ff93c45c23cbb5718da0459a00384a347e1fb1417874c88d79007c4278aeb314` |
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.8-voices-ja.zip` | 8,989,444 | `ae0b81b76edff7e85e4c99c9b01186348b6a75662c3ca6ebeab6f20d971434b3` |

- **验证边界与手测重点**：以上是编译/服务端测试/资源校验；GameTests 不含实际光影渲染。用户需要先退出当前仍运行 dev.7 的进程再启动，进入世界后观察 Photon v1.4 下放置态冰冻小雪能否透出内部娃娃和冰纹，同时检查无光影和其它娃娃是否正常。如果仍旧不透明，记录实际版本/遮罩来源，而不是假定反射成功。
- **Git**：本地分支 `feat/held-buffs-on-main`，提交标题 `fix: unwrap Iris block-entity buffers for translucent ice`；未推送、未改 `origin/main`、`dist/` 或 `voices/`。确切哈希见 `git log -1`。

## English handoff

- **Feedback and confirmed setup**: Photon v1.4 still rendered the placed frozen Koyuki doll as an opaque pale-blue cube in dev.7. The local instance has Minecraft 1.21.1, NeoForge 21.1.268, Iris NeoForge 1.8.14-beta.1, the Photon v1.4 shaderpack and the voiced dev.7 test JAR. Dev.7 had not been visually tested inside a shaderpack.
- **Confirmed root cause (Iris bytecode)**: Iris's `MixinBlockEntityRenderDispatcher` wraps every buffer requested inside a block-entity renderer in `BufferSourceWrapper`, and `getBuffer(layer)` turns the layer into `OuterWrappedRenderType` tagged with `BlockEntityRenderStateShard`. While that dynamic layer renders, `ShaderKey`/`MixinGameRenderer` remaps `RenderType.translucent()` to the opaque `MOVING_BLOCK` / `ProgramId.Block` program. Photon also disables separate `gbuffers_block_translucent` for `MC_VERSION <= 12111`. The shared translucent vertex source alone does not put the draw on a blended program, so dev.7's standard terrain layer was still overwritten. Dev.6's `entityTranslucent` took another non-blended path.
- **Fix**: `PlushRenderer.draw` now receives a `placed` flag. For a placed translucent model only, it checks whether the incoming `MultiBufferSource` is Iris's public `net.irisshaders.iris.layer.BufferSourceWrapper`; if so, it reflectively calls its public no-arg `getOriginal()` and requests `RenderType.translucent()` from the unwrapped source. That skips Iris's block-entity layer remap and reaches the real world translucent pass. Handheld/GUI paths, other 32 models and vanilla-without-Iris keep the original buffers. Missing class/method or reflection failure falls back to the original buffer. No hard Iris dependency or Gradle change; no models, textures, settings or saved data were altered.
- **Verification**: clean build succeeded in 41 s; 10/10 GameTests passed in 1.475 s; `scripts/verify.py` passed for the base and voiced dev.8 JAR (34 models, integrity, four locales); voice packaging rebuilt dev.8 with the same 34 dolls / 25 actor dirs / 665 clips and `rio` still missing. Preferred manual-test JAR: `test-builds/0.3.0-alpha.1-dev.8/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.8-local-ja.jar`, 11,130,767 bytes, SHA-256 `ff93c45c23cbb5718da0459a00384a347e1fb1417874c88d79007c4278aeb314`. It has been copied over the instance's mods folder; the old dev.7 jar is backed up under `.local/archive/2026-12-20/game-mods-dev7/`.
- **Acceptance**: after a complete restart the user confirmed that placed frozen Koyuki is fixed under Photon v1.4 and that the handheld rendering remains normal. No other shaderpack has been tested, so compatibility beyond this Iris/Photon setup is not claimed. If another pack remains opaque, record the pack/version and the loaded JAR, inspect Iris draw programs in `logs/latest.log`, and ask before trading the translucent look for a cutout/dither fallback. Nothing was pushed; `dist/`, `voices/` and the remote remain untouched.
