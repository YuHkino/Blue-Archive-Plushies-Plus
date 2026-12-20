# 放置娃娃长按按压交接 · 2026-12-20

> 当前版本：`0.3.0-alpha.1-dev.4`。本文取代同文件早先的 dev.3 一次性回弹说明；历史见 Git 与下方“背景”。面向本地 `feat/held-buffs-on-main` 分支，远端与 `dist/` 均未改动。

## 给下一位开发者 / GPT 的摘要（中文）

- **用户纠正的可能误解**：“现在娃娃在放置状态时空手右键是播放语音，我希望播放语音的同时加上类似按压娃娃的效果，动作你可以复用播放音乐时旋转压缩的动画，但去掉旋转只保留压缩”之后，dev.3 做成了固定 3.6 秒的“压扁—回弹—再压扁”的一次性动画，无论右键是否仍按着。用户随后明确：“我指的效果是空手时右键长按会压缩，长按保持不动时仍时压缩状态，只有松手或视角切换时才回弹，你是这么做的吗”。因此 dev.3 语义错误；用户选择“准星移开娃娃就回弹”。dev.4 改为真正的按住保持，请勿恢复定时循环。
- **实际手感**：空手右键按住已放置的娃娃 → 6 刻（0.3 秒）内单调压到原高度 73%，宽度按 `1/sqrt(height)` 变宽以保持体积，不旋转；只要仍按住右键且准星落在同一只娃娃上，就无限期保持这个压缩姿态。松开右键、移开准星、转向另一只娃娃、打开界面、切出窗口或主手不为空 → 9 刻（0.45 秒）内平滑回到原尺寸；从下压中途松开也从当下高度平滑回弹。转动视角但准星仍指着同一只娃娃不会松压；按 F5 只要准星仍落在同一只也一样。与音乐重叠时两个体积守恒缩放相乘，音乐的旋转和独立节拍不变。
- **语音**：每次成功开始一次长按，服务器仍只向互动者发送一次原有 `Cue("chat")`，所以会正常播放一句对话语音；按住时的原版每 4 刻重复使用、保持心跳和重复开始尝试都不会重播语音。是否真的出声仍由客户端原有 `Feedback`/`FeedbackPolicy`/语音资源包决定；没有语音包也会看到按压。对空轻点、手持揉捏/音效、复活语音、唱片机/音符盒逻辑未改。

## 修改文件（相对工作区）

| 文件 | 改动 |
|---|---|
| `common/src/main/java/dev/bapp/core/Press.java`（新增） | 纯 Java 长按采样：`start`/`stop`、`IDLE=(-1,-1)`、`ATTACK_TICKS=6`、`RELEASE_TICKS=9`、`DEPTH=.27`、`Pose(height,width)`。单调余弦缓入至 `.73`，按住保持，松手按 `1 - .27 ease(age/6) * (1 - ease(tail/9))` 回弹；`width=1/sqrt(height)`，无旋转。 |
| `common/src/main/java/dev/bapp/core/Dance.java` | 删除仅供 dev.3 一次回弹用的 `squash`；把原高度/体积公式直接内联回 `sample`，音乐弹跳、节拍、旋转、收束行为不变。 |
| `neoforge/src/main/java/dev/bapp/PressPacket.java`（新增） | C2S `press` 载荷 `(BlockPos pos, boolean holding, boolean fresh)`，在 `Bapp` 注册 `playToServer`。服务器只把它当作意图：检查交互距离，`fresh` 才尝试开始并播放一次 `Cue("chat")`；`keep` 只续心跳；`holding=false` 结束。 |
| `neoforge/src/main/java/dev/bapp/client/PressInput.java`（新增） | 每个客户端刻轮询输入。只有无界面、鼠标已锁定、右键按下、非潜行/旁观/正在使用物品、空主手且 `mc.hitResult` 的方块是 `PlushBlock` 才算目标 BlockPos。进入/换目标发送 `fresh` 开始并先向旧目标发结束；同一目标发 `keep`；目标为空发结束。即使暂停也执行，避免松键后卡在压缩状态。 |
| `neoforge/src/main/java/dev/bapp/client/ClientSetup.java` | `update` 中先调用 `PressInput.tick(mc)`（在暂停/空世界提前返回之前），随后才是原有手持揉捏和反馈逻辑。 |
| `neoforge/src/main/java/dev/bapp/PlushBlock.java` | 服务端 ticker 每刻调用 `plush.tickHold(world)`，音乐仍每 2 刻更新。空手非潜行使用改为调用 `plush.startPress(player, now)`，仅当返回 true（新开始）才发 `Cue("chat")`；潜行收回不变。 |
| `neoforge/src/main/java/dev/bapp/PlushEntity.java` | 移除旧 `Dance press`/`PRESS_BEAT`/`PRESS_TICKS`；新增瞬时 `Press press`、持有者 UUID、`pressSeen` 与 `HOLD_GRACE=8`。`startPress` 已加压时不重启；同一持有者只刷新心跳且返回 false，别人不能抢。`keepPress`、`stopPress`、服务端 `tickHold`（离线、离开该维度、死亡、旁观、潜行、主手不空或心跳超过 8 刻自动松开）。更新标签改发 `holdStart`/`holdStop`，从标签读回；仍不写入 `saveAdditional`。 |
| `neoforge/src/main/java/dev/bapp/test/PlushTests.java` | `danceMath` 去掉已删除的 `squash` 断言，保留音乐范围/体积/落地检查；新增 `holdMath` 验证单调下压、6 刻到 0.73、长时间保持不动、体积、无过冲、9 刻回弹和提前松手连续；`placedChatPress` 重写为 `placedHoldPress` 验证方块点击开始、重复使用不重启、200 刻后仍 .73、平滑回弹、update tag 同步、不落盘及回弹后可再次开始。 |
| `gradle.properties` | 单一版本源 `mod_version` 升至 `0.3.0-alpha.1-dev.4`。 |
| `README.md`、本地忽略的设计稿、本交接 | 同步版本、安装路径、玩法说明、渲染/输入/网络设计与验证记录。 |

`PlushRenderer` 无需改动：仍将音乐 `Dance.sample` 与 `Press.squash` 的高度、宽度分别相乘。音乐与保持可按在不同 ticker 更新，压缩相乘，旋转只来自音乐。`PlushBlock` 仍先服务端权威启动（覆盖极短点击），`PressInput` 下一次客户端刻的 `fresh` 会幂等失败，不会重复语音；若短到轮询没看到按下，则服务器在 8 刻心跳超时后自动松开并回弹。

## 构建、测试、校验与交付物

- 构建：`$env:GRADLE_USER_HOME='D:\MC mod\.gradle-home'; .\gradlew.bat clean build runGameTestServer --console=plain`。最终结果 **BUILD SUCCESSFUL in 27s**，**All 10 required tests passed**（10 项批跑 1.430 秒）。构建日志在工作区根的 `held-dev4-build.log`（被忽略，不入库）。
- `python scripts/verify.py build\libs\BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.4.jar` 以及有语音 JAR 均以退出码 0 输出 `JAR integrity and four locales OK`。
- `python scripts/voice_pack.py build\libs\BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.4.jar voices/selection.json` 退出码 0，在忽略目录 `test-builds/0.3.0-alpha.1-dev.4/` 生成下表四个文件（含复制的无语音底包）。`No recordings for rio` 是既有音频缺口；仍为 665 条日语录音、33/34 款；`beena` 仍复用 hina，录音许可仍未确认。语音仅本地测试，不提交、不发布。
- **当前请安装（一次只装一个 JAR）**：`test-builds/0.3.0-alpha.1-dev.4/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.4-local-ja.jar`。`dist/` 的正式发布底包未动，旧测试版本目录原样保留。

| 文件（除首行在 `build/libs/`，其余在 `test-builds/0.3.0-alpha.1-dev.4/`） | 字节数 | SHA-256 |
|---|---:|---|
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.4.jar`（Gradle 底包种子） | 2,140,629 | `c6ff3a063ad36fcd9d499a738f7ce2f9b7f4a5948fc37d5e7b6e85ec1fcc8c0a` |
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.4.jar`（无语音底包副本，与种子哈希相同） | 2,140,629 | `c6ff3a063ad36fcd9d499a738f7ce2f9b7f4a5948fc37d5e7b6e85ec1fcc8c0a` |
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.4-local-ja.jar`（**当前测试首选**） | 11,129,850 | `48720306d4f4cb01870662ef824f0907d39795fbd8d2037e1809f339d24eab9d` |
| `BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.4-voices-ja.zip` | 8,989,444 | `8a632cbd239d5e0841b5f291b98f45e4dfa696f4d5c811c977478e8020cb27a3` |

- 分支：本地 `feat/held-buffs-on-main`，从 `origin/main` 212f471 整合的既有链上继续；dev.4 代码与文档作为新提交 `fix: hold placed plush squash until release`（确切哈希见 `git log -1`）。**未推送远端，未合入 `origin/main`**。远端仅保留更早的 `feat/held-buffs` 777c11a。
- **验证范围与遗留**：GameTests 覆盖纯数学、放置方块启动、重复使用不重启、平滑回弹、同步、不落盘；没有自动覆盖真实客户端的 `PressInput` 按键/鼠标抓取/F5 画面、数据包收发往返、多人延迟与目视结果。仍需进入实际客户端确认手感、镜头切换/失焦、与音乐叠加的观看效果和日语语音只播一次；若发现边界问题，优先在这个提交上继续改。

## English summary

- **Correction**: dev.3 implemented the earlier "squash while speaking" request as a fixed 3.6-second squash/bounce cycle independent of input. The user clarified that holding right-click on a placed plush empty-handed must compress it and keep it compressed while the button and aim stay, rebounding only on release or when the view leaves that doll. Selecting the recommended option, the user said looking away from the doll should rebound. dev.4 replaces the timed cycle with input-driven hold state; do not revive the old behavior.
- **Current behavior**: a monotone eased 6-tick (0.3 s) press reaches height 0.73 with width `1/sqrt(height)` (volume preserved, no turn) and remains at that plateau indefinitely while empty-hand right-click stays down and the crosshair remains on the same placed doll. Releasing the button, looking at a different block/doll, opening a screen, losing mouse grab, changing the main hand away from empty, sneaking or spectator mode produces a smooth 9-tick (0.45 s) rebound. Rotating the camera while the ray still hits the same doll does not release; F5 also keeps the hold only while it still aims at the same doll. Music stays independent; the two volume-preserving scales multiply and the music still rotates.
- **Architecture**: new common `dev.bapp.core.Press` owns the pure squash clock; `Dance.sample` keeps the original music bounce with the formula inlined and no longer has `Dance.squash`. New C2S `dev.bapp.PressPacket(pos, holding, fresh)` carries intent; `dev.bapp.client.PressInput` polls input every client tick (even when paused so it can release). On acceptance `PlushEntity.startPress(player, tick)` owns one holder and only a new press emits the existing single `Cue("chat")`; vanilla repeated use and keep heartbeats never restart the clock or replay voice. The server's block ticker checks `tickHold` every tick and releases on logout/dimension/death/spectator/sneak/nonempty main hand or 8 ticks without heartbeat. `holdStart`/`holdStop` are synced in the transient BlockEntity update tag and never saved. `PlushRenderer` is unchanged; `PlushBlock`, `ClientSetup`, `Bapp`, tests, version and docs are updated as listed above.
- **Verification and artifacts**: `gradle clean build runGameTestServer` succeeds with all 10 GameTests passing (1.430 s); `scripts/verify.py` passes for both JARs; `scripts/voice_pack.py` exits 0 and adds four ignored files under `test-builds/0.3.0-alpha.1-dev.4/`. Install the `-local-ja.jar` listed in the table above (11,129,850 bytes, SHA-256 `48720306d4f4cb01870662ef824f0907d39795fbd8d2037e1809f339d24eab9d`), not the plain JAR. `dist/` and the remote are unchanged; this is a new local commit `fix: hold placed plush squash until release` on `feat/held-buffs-on-main`. Automated tests do not exercise real client input/packet round-trip or visual/audio checks; those remain for an in-game manual pass. Voice material stays local-only pending rights review.
