# 放置娃娃语音压缩互动交接 · 2026-12-20

## 给下一位开发者 / GPT 的摘要

- 用户要求（2026-12-20）：“现在娃娃在放置状态时空手右键是播放语音，我希望播放语音的同时加上类似按压娃娃的效果，动作你可以复用播放音乐时旋转压缩的动画，但去掉旋转只保留压缩”。本次只调整世界内已放置娃娃的点击互动，不改手持揉捏、手持语音、音乐触发或录音选择。
- 服务器在 `PlushBlock.useWithoutItem` 的非潜行、主手为空分支里，为放置娃娃启动独立的瞬时 `press` 时钟，然后照旧发送 `Cue("chat")`。`PlushEntity` 沿用音乐的 block-entity update 通道，把 `pressStart`、`pressBeat`、`pressStop` 发给所有客户端；`press` 不会写入 `saveAdditional`。没有新增网络包、语音事件或资源文件。语音仍只有互动者听到，动作则和其他玩家共享同一条服务器时间线。
- `Dance.squash` 复用 `sample` 的回弹公式和体积守恒缩放，但转角固定为 0；`sample` 现在调用它，音乐原有的旋转和弹跳参数不变。`PlushRenderer` 将音乐的缩放与 `press` 的缩放分别相乘，因此只点击时只有静态摆放朝向、没有动态旋转；音乐与点击同时进行时压缩叠乘，音乐旋转照常。
- `press` 使用与唱片机相同的 12 刻节拍（0.6 秒），总长 `PRESS_TICKS = 72` 刻（3.6 秒），其中前 6 刻渐入节奏、最后 9 刻（0.45 秒）平滑收束。总长是固定的互动窗口，不随客户端随机抽到的录音长度变化：本地 377 条 `chat` 录音实测最短 0.964 秒、中位数 2.456 秒、最长 6.486 秒，3.6 秒覆盖约 88.6%。若以后要严格在录音结束时归位，需要让客户端回传实际时长或结束事件；本轮没有扩大协议范围。
- 即使玩家没有安装语音资源包、把 `voiceVolume` 设为 0 或该次语音被客户端策略跳过，点击仍会播放压缩动作（与无语音时仍显示复活动画的做法一致）。潜行收回、手持长按/松手、复活提示不触发 `press`。
- 测试版本由 `0.3.0-alpha.1-dev.2` 升为 `0.3.0-alpha.1-dev.3`（`gradle.properties` 的 `mod_version` 仍是唯一版本来源）。新增的 GameTest 覆盖点击启动、0.3 秒压至 0.73、0.6 秒回弹到 1.15、3.6 秒归位、update tag 同步以及不落盘。现有 9 项 GameTests 全通过，根包和有语音包都通过 `scripts/verify.py`。

## 修改文件与行为

| 文件（相对工作区） | 改动 |
|---|---|
| `common/src/main/java/dev/bapp/core/Dance.java` | 新增 `TAIL_TICKS = 9` 与无旋转的 `squash(tick, partial)`；`sample` 复用其缩放，音乐行为不变。 |
| `neoforge/src/main/java/dev/bapp/PlushEntity.java` | 新增 `PRESS_BEAT = 12`、`PRESS_TICKS = 72`、`press()`、`startPress(tick)`；update tag 携带 `pressStart` / `pressBeat` / `pressStop`，读取 transient 与 saved 数据互不依赖。 |
| `neoforge/src/main/java/dev/bapp/PlushBlock.java` | 已放置娃娃的非潜行空手点击在发送 `chat` 前启动 `press` 时钟。 |
| `neoforge/src/main/java/dev/bapp/client/PlushRenderer.java` | 同时采样音乐与 `press`，分别相乘高度和宽度缩放；仍保留摆放朝向对应的静态旋转。 |
| `neoforge/src/main/java/dev/bapp/test/PlushTests.java` | `danceMath` 检查 `squash` 无旋转且缩放等于 `sample`；新增 `placedChatPress` 覆盖互动、同步与不落盘。 |
| `gradle.properties` | `mod_version` 升至 `0.3.0-alpha.1-dev.3`。 |
| `README.md`、本地忽略的设计稿 | 同步测试版本、安装路径、互动说明与开发备注。 |

## 构建、校验与交付物

- 构建命令：`$env:GRADLE_USER_HOME='D:\MC mod\.gradle-home'; .\gradlew.bat clean build runGameTestServer --console=plain`。结果 `BUILD SUCCESSFUL in 29s`，`All 9 required tests passed`（1.232 秒），日志在忽略目录 `.local/voice-press-build.log`。这是对逻辑、渲染所用数学和同步的自动验证；实际手感、角色正面和压缩观感仍需进入客户端目视确认。
- `python scripts/verify.py` 对 base 和 voiced JAR 均报告 `JAR integrity and four locales OK`。`python scripts/voice_pack.py build\libs\<base>.jar voices\selection.json` 退出码 0，在 `test-builds/0.3.0-alpha.1-dev.3/` 生成 3 个文件；`No recordings for rio` 是既有缺口，`beena` 仍复用 hina 录音，665 条语音计数不变。
- 当前请安装（一次只装一个 JAR）：`test-builds/0.3.0-alpha.1-dev.3/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.3-local-ja.jar`。`dist/` 的正式发布件没有改动；旧的 dev.2 测试目录原样保留。

| 文件（位于 `test-builds/0.3.0-alpha.1-dev.3/`，除另行注明） | 字节数 | SHA-256 |
|---|---:|---|
| `build/libs/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.3.jar`（无语音种子） | 2,133,217 | `ad5f438a8b511aa1b65aed1812cc5c721b48130e69d469b7a401fe8ecfce7b21` |
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.3.jar`（无语音底包副本） | 2,133,217 | `ad5f438a8b511aa1b65aed1812cc5c721b48130e69d469b7a401fe8ecfce7b21` |
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.3-local-ja.jar`（**当前测试首选**） | 11,122,438 | `3ec982789d5e435b0285ab2ced240b0904fae00c6ecafdacc3d99d8999f9a696` |
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.3-voices-ja.zip` | 8,989,444 | `44ea8f4c412340361bc373a1386635e3ce4b7ef31b08d0f5c3fcf16d4fc65002` |

- 当前分支 `feat/held-buffs-on-main`，变更以功能提交 `feat: add voice-triggered squash for placed plushies` 本地入库；未推送远端，未合入 `origin/main`。提交哈希以 `git log -1` 为准。语音录音和所有测试 JAR 仍仅限本地测试，不提交、不发布。

## English summary

- Request: an empty-hand right-click on a placed plush should keep playing its chat voice and add a squash like squeezing the doll. Reuse the music bounce but drop its rotation. The server now starts a separate transient `press` clock on the block entity and still sends the existing `chat` cue; the clock is broadcast through the existing block-entity update tag to every client and is never saved. Voice playback remains unchanged and audible only to the interacting player.
- `Dance.squash` returns the same volume-preserving bounce height/width as `sample` with zero degrees of turn; `sample` reuses this helper without changing music behavior. `PlushRenderer` multiplies the music and press scale factors. A press alone has no dynamic spin (the static placement rotation remains); with music, the two compressions multiply and the music rotation continues.
- The press uses a 12-tick beat (0.6 s), a 6-tick ease-in, and `PRESS_TICKS = 72` ticks (3.6 s) total including the final 9-tick ease-out. It is a fixed interaction window rather than the chosen client clip's duration. In the current local bank, 377 chat clips have a median of 2.456 s and a maximum of 6.486 s; 3.6 s covers about 88.6%. Exact per-clip synchronization would require the client to report its selected clip's length or completion.
- The squash is visible even without the local voice pack or with `voiceVolume = 0`, consistent with rescue visuals remaining visible without audio. Shift pick-up and handheld actions do not start a press. `gradle.properties` is now `0.3.0-alpha.1-dev.3`; the new `placedChatPress` GameTest and expanded `danceMath` assertions pass with all 9 tests, and both JARs pass `scripts/verify.py`. Install the `-local-ja.jar` under `test-builds/0.3.0-alpha.1-dev.3/`; hashes are in the table above. Release artifacts in `dist/` are untouched, and nothing has been pushed.
