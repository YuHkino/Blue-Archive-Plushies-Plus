# 放置娃娃长按按压交接 · 2026-12-20

> 当前版本：`0.3.0-alpha.1-dev.5`。本文记录同一条“空手长按已放置娃娃”交互的修正链：dev.3 的定时一次性回弹和 dev.4 的独立缓出回弹都已被取代。面向本地 `feat/held-buffs-on-main` 分支，远端与 `dist/` 均未改动。

## 给下一位开发者 / GPT 的摘要（中文）

- **不要再维护另一套回弹曲线。** 用户先纠正过按压必须“按住保持、松手才弹”，随后反馈 dev.4 的回弹“还不够 Q 弹”，要求参考手持揉捏动画。dev.4 错在用独立的 9 刻余弦缓出直接归零，只有单调上升、没有手持的过冲与回震。dev.5 的放置按压直接调用手持 `Squeeze.sample(Kind.PRESS, …)`，它现在是按住、松开两阶段的唯一曲线来源。
- **实际手感与数值**：空手长按已放置娃娃，约 0.56 秒内按手持的余弦渐入压到原高 66%，宽度按 `1/sqrt(height)` 增大以保持体积，不旋转；只要继续按住且准星仍在这一只上，就一直保持当前压缩量，不自动回弹。松手时保留已经达到的下压幅度，从该高度连续起弹，松开秒数交给同一个手持衰减弹簧：完整压满后约 0.2 秒越过原尺寸达到约 111.8% 高（拉伸），约 0.4 秒回落到约 96% 高（二次压缩），随后较小余振，最长 1.46 秒回到静止。中途松手会按已压下的幅度等比弹回（0.15 秒就松，峰值约 101.5% 而不是 111.8%），不会跳变。百分比是 20 Hz 采样 `Squeeze` 公式的值，待真实客户端目视确认。
- **保持不变的输入/网络语义**：松手、移开准星、转向另一只、打开界面、切出窗口、主手不为空、潜行或旁观均松开。按住时轻微转视角或按 F5 后准星仍落在同一只，会继续按住。服务器时钟权威，状态对所有客户端可见；未装语音包也显示动作；与音乐同时压缩相乘，音乐旋转和 0.6 秒节拍不受影响。每次接受的新长按仍只向互动者发一次 `Cue("chat")`，原版重复使用与保持心跳不会重启或重播。离线/换维/死亡/8 刻无心跳自动松开。`holdStart`/`holdStop` 只在更新标签同步，不写入存档。
- **未变的边界**：只取手持的上下 `PRESS` 分支，不随机侧弯；空手轻点、手持揉捏与其随机左右弯、语音挑选、复活语音、音符盒/唱片机逻辑均未改。

## dev.5 修改文件（相对工作区）

| 文件 | 改动 |
|---|---|
| `common/src/main/java/dev/bapp/core/Press.java` | 删除独立 `ease`、`DEPTH=.27`、6 刻下压/9 刻回弹常数。按住时取 `Squeeze.sample(Kind.PRESS, age/20, -1)`；松手时把 `held` 冻结为 `stop-start` 刻，传 `released=(tick-stop+partial)/20` 给同一个采样函数，高度直接采用其输出。`width=1/sqrt(height)`；`RELEASE_TICKS=ceil(Squeeze.SETTLE*20)=30` 只是静止上界（实际 `Squeeze.sample` 到 1.46 秒即返回 REST）。 |
| `neoforge/src/main/java/dev/bapp/test/PlushTests.java` | `holdMath` 重写为手持等价性回归：逐帧断言按住/松手（含提前松手）高度与手持 `Squeeze.sample(Kind.PRESS,…)` 完全一致；验证约 0.56 秒到 0.66、按住保持、不超 1、伸展峰值超过 1.11、随后压缩低于 0.97、体积守恒、30 刻后 REST。`placedHoldPress` 改为 12 刻时 0.66、200 刻仍保持、松手 4 刻高度超过 1.11、8 刻低于 1、30 刻静止，并保留不重启、同步、不落盘、重新开始检查。 |
| `gradle.properties` | 单一版本源升至 `0.3.0-alpha.1-dev.5`。 |
| `README.md`、本地忽略的 `棉花娃娃Mod设计与待定事项.md`、本交接 | 同步版本、安装路径、玩法手感、公式/测试说明与 dev.5 修正原因。 |

`Squeeze.java`、`Dance.java`、`PlushRenderer.java`、`PlushBlock.java`、`PlushEntity.java`、`PressPacket.java`、`PressInput.java`、`ClientSetup.java` 在 dev.5 **无改动**；它们保留 dev.4 已验证的按住状态机与渲染乘法。`Press.squash` 仍是纯函数，`PlushRenderer` 无需知道波形来源。后续若调手感，优先改共享的 `Squeeze` 参数或更明确地统一数据源，不要再给 `Press` 添独立缓动。

## 构建、测试、校验与交付物

- 构建：`$env:GRADLE_USER_HOME='D:\MC mod\.gradle-home'; .\gradlew.bat clean build runGameTestServer --console=plain`。结果 **BUILD SUCCESSFUL in 44s**，**All 10 required tests passed**（`10 GAME TESTS COMPLETE IN 1.275 s`，日志 `held-dev5-build.log` 被忽略）。
- `python scripts/verify.py build\libs\BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.5.jar` 与对 dev.5 有语音 JAR 的校验均退出 0、输出 `JAR integrity and four locales OK`。`git diff --check` 无问题。
- `python scripts/voice_pack.py build\libs\BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.5.jar voices/selection.json` 退出 0，在忽略目录 `test-builds/0.3.0-alpha.1-dev.5/` 生成下表四个文件（含复制的无语音底包）。统计仍为 34 款、25 个角色目录、665 条：chat 377、hold 122、release 115、rescue 51。`No recordings for rio` 为既有音频缺口，`beena` 仍复用 hina，录音许可未确认；语音仅限本地，不提交、不发布。
- **当前测试首选（一次只装一个 JAR）**：`test-builds/0.3.0-alpha.1-dev.5/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.5-local-ja.jar`。`dist/` 正式发布件与旧测试版本目录未动；`build/libs/` 只是 Gradle 输出，无语音底包仅作打包种子。

| 文件（首行在 `build/libs/`，其余在 `test-builds/0.3.0-alpha.1-dev.5/`） | 字节数 | SHA-256 |
|---|---:|---|
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.5.jar`（Gradle 底包种子） | 2,140,610 | `018511096fc0980f1d34cc8597e5b994a8f9d3831419fc803cfd5aa24a4914e8` |
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.5.jar`（无语音底包副本，哈希相同） | 2,140,610 | `018511096fc0980f1d34cc8597e5b994a8f9d3831419fc803cfd5aa24a4914e8` |
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.5-local-ja.jar`（**当前测试首选**） | 11,129,831 | `02fdc333b953ae172e4c9b72cafcadcd002c65dcf12d1fae4c38deae6588d10c` |
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.5-voices-ja.zip` | 8,989,444 | `aba6f6069406e2073d05768d15b8ac034e1a889184739a4fe5c59d6da708c2e2` |

- 分支本地 `feat/held-buffs-on-main`，dev.5 是新提交 `fix: reuse handheld spring for placed plush rebound`（确切哈希见 `git log -1`），提交祖先含 dev.4 c55f342 与整合基线；**未推送远端、未合入 `origin/main`**。远端仍只到更早的 `feat/held-buffs` 777c11a。旧 dev.3/dev.4 产物与历史提交保留用于追溯，不再作为当前测试包。
- **验证范围与遗留**：GameTests 证明 dev.5 数学结果逐帧等同手持 PRESS 波形，并覆盖方块/BE 状态、同步、不落盘与重新开始；没有自动启动真实客户端，也没有自动验证鼠标抓取、F5 观感、数据包延迟或目视手感。需在实际客户端装上 dev.5 有语音 JAR 确认过冲/回震和语音仍只响一次。若反馈过冲幅度或频率，应调整共享波形来源，不要恢复 dev.4 的单调缓出。

## English summary

- **Why dev.5 exists**: after the user corrected the earlier one-shot behavior and chose rebound on release/look-away, dev.4 implemented a held squash using its own monotonic 9-tick cosine ease-out. The user then said the rebound was not bouncy enough and asked why the handheld squeeze animation was not used as reference. dev.5 removes the bespoke rebound entirely: `Press` delegates both phases to the handheld `Squeeze.sample(Kind.PRESS, …)` curve, without side bending or rotation.
- **Behavior**: holding empty-hand right-click on the same placed plush compresses over about 0.56 s to 66% height with `width=1/sqrt(height)` and stays frozen there indefinitely. On release, the attack amplitude reached so far is retained and the damped handheld spring runs with release time: a full press rebounds past rest to about 111.8% height at 0.2 s (stretch), recoils to about 96% at 0.4 s, rings down and is at rest no later than 1.46 s. Early release uses the proportionally smaller amplitude already stored, with no jump. These are formula samples, pending visual confirmation. Input, C2S intent/heartbeat, server authority, single chat cue, transient update-tag sync, auto-release guards, music multiplication and no-rotation behavior are unchanged from dev.4.
- **Changed paths**: `common/src/main/java/dev/bapp/core/Press.java` (delegation and 30-tick upper bound), `neoforge/src/main/java/dev/bapp/test/PlushTests.java` (exact handheld-equivalence and overshoot/recoil regressions), `gradle.properties` (version dev.5), plus README/design/handoff docs. No renderer, network, entity, block, client-input or music changes.
- **Verification and artifacts**: clean Gradle build plus `runGameTestServer` succeeds with all 10 GameTests passing in 1.275 s (build 44 s). Both JARs pass `scripts/verify.py`. `scripts/voice_pack.py` generates four ignored dev.5 files under `test-builds/0.3.0-alpha.1-dev.5/`; install the `-local-ja.jar` (11,129,831 bytes, SHA-256 `02fdc333b953ae172e4c9b72cafcadcd002c65dcf12d1fae4c38deae6588d10c`). Other hashes and the base seed are in the table above. Voice assets remain local-only and unverified for redistribution rights; rio still lacks recordings. `dist/` and the remote are untouched. The new commit on `feat/held-buffs-on-main` is `fix: reuse handheld spring for placed plush rebound`. Real client feel and input/network timing still need a manual in-game pass.
