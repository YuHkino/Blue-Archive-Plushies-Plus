# 手持增益时长修正交接 · 2026-12-20

> **归档位置更新 / Archive location update（2026-12-20 稍后 / later on 2026-12-20）**：本地测试版已迁到 `test-builds/<版本>/`，`scripts/voice_pack.py` 现在也只写该目录。本文下面（中英文两部分）出现的旧 `dist/...-dev.2-...`、`build/libs/...-dev.2.jar` 路径和 dev.2 有语音包的旧哈希是构建当时记录，已不再代表实际位置；当前路径与实际哈希见 `docs/handoffs/2026-12-20-test-build-isolation.md`。dev.2 无语音底包内容与哈希未变。
>
> Local test builds now live in `test-builds/<version>/`, and `scripts/voice_pack.py` writes there only. The old dev.2 `dist/` / `build/libs/` paths and old voiced-package hashes below are historical records; see the test-build isolation handoff for current paths and hashes. The voice-less dev.2 seed is unchanged.

## 给下一位开发者 / GPT 的摘要

- 用户实测手持夜视增益时远方场景闪烁。本次已把**所有**手持增益的持续时间从 80 刻提高到 **300 刻（15 秒）**，并补了防回归断言。
- 根因不是药水等级或分配表，而是原版夜视的亮度衰减窗口：
  - `neoforge-21.1.268-sources.jar` 的 `net/minecraft/client/renderer/GameRenderer.java:993-995` 中，`getNightVisionScale` 在 `!mobeffectinstance.endsWithin(200)` 时返回 `1.0F`，否则返回 `0.7F + sin((duration - partialTick) * PI * 0.2F) * 0.3F`。
  - 同包的 `MobEffectInstance.endsWithin(int)` 为 `!isInfiniteDuration() && this.duration <= p_268088_`，所以剩余 200 刻（10 秒）及以下就进入振荡。
  - 旧 `HeldBuffs.DURATION = 80` 被 `PlayerTickEvent.Post` 每刻补足为 80，剩余时间始终在阈值内，夜里亮度便以约 0.7–1.0 持续明暗变化。即便 80 刻尚未到期、效果从未真正丢失，视觉上仍会闪。
- 新 `HeldBuffs.DURATION = 300`；该常量由 `HeldBuffs.Buff.instance()` 共用，所以**抗性、速度、力量、隐身、急迫、抗火、幸运、夜视、伤害吸收、恢复、跳跃、生命提升、水下呼吸、缓降全部同步生效**。没有改动效果 ID、等级、角色分配或触发条件。
- 手持期间补足至 300 刻，正常每刻补时后的剩余约 299–300 刻，始终高于夜视阈值。摘下后不再补时，效果最迟 15 秒自然到期（此前文档写的是最迟 4 秒）。仍不会立即清除，也不会降级更高等级效果或截短同级但剩余更久的药水/信标效果；原测试保留。本次只提高了统一时长，没有增加“取下手持后立刻缩短到 4 秒”的追踪逻辑。
- 行为有变化，因此本地测试版本从 `0.3.0-alpha.1-dev.1` 升到 **`0.3.0-alpha.1-dev.2`**；`gradle.properties` 仍是唯一版本源，README 标题随之更新。`dist/` 中旧的 dev.1 有语音包保留作历史记录，**不要拿 dev.1 复测本次修复**。
- 已通过编译、8/8 GameTests、无语音底包与有语音合并包的 JAR 校验。测试验证了服务端效果时长和夜视超过 200 刻阈值；**未在图形客户端实测画面亮度**，请安装下面的 dev.2 有语音合并包，用夜视娃娃（`ayane`、`ayane-ii`、`noa`、`iori`）复测。

## 本次测试请安装

| 用途 | 产物 | 字节数 | SHA-256 |
|---|---|---:|---|
| **安装这个复测：有语音合并包** | `dist/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.2-local-ja.jar` | 11,121,828 | `ef66465477c1eb5a5dfa2972d33502fae563aeaa91deaac4de2f0c51e4ce75ce` |
| 独立语音资源包（可选） | `dist/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.2-voices-ja.zip` | 8,989,444 | `219ce42c352312a9a1ded33dcb763fc2ec1945c7d44f1b69f63070263a7cae46` |
| 无语音底包（打包种子，不是本次安装首选） | `build/libs/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.2.jar` | 2,132,607 | `ea8e8bf649c5b75673ce3b0b48b2862a9f96ee1ca720b15a2ae41efebe414f15` |

一次只装一个 JAR；旧的 dev.1 JAR 请先从实例的 `mods` 中移除。三个新产物都在本地忽略目录，未上传远端、未发布。语音仍仅限本地测试，33/34 款有清单，`rio` 仍无语音，`beena` 仍复用 hina 录音，录音发布权利仍未确认。

## 校验记录

- `gradlew.bat clean build runGameTestServer --console=plain`（`GRADLE_USER_HOME` 指向本工作区 `.gradle-home`）退出码 0；`All 8 required tests passed :)`，测试批次 1.471 秒，`BUILD SUCCESSFUL in 34s`。日志在忽略文件 `.local/held-buff-duration-build.log`。
- `PlushTests.heldBuffs` 新增两项断言：`HeldBuffs.DURATION > 200`；给 `ayane` 娃娃的模拟玩家连续应用两次后，`NIGHT_VISION` 存在且 `!endsWithin(200)`。原有主副手、变体继承、不降级、不截短、不立即清除、非手持不生效断言全部保留。
- `python scripts/verify.py build/libs/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.2.jar` 与对 `dist/...-local-ja.jar` 的同一校验均通过（`JAR integrity and four locales OK`）。
- 新底包 `mods.toml` 内嵌版本 `0.3.0-alpha.1-dev.2`；用 JDK 21 的 `javap -constants` 查新底包 `dev.bapp.HeldBuffs`，确认 `public static final int DURATION = 300`。
- 新有语音合并包 896 个无重复条目；新底包 197 个条目全部逐字节一致，追加 699 个语音条目（665 个 `.ogg`、1 个 `sounds.json` 内的 665 个事件、33 个 `voices/*.json`）。语音片段总数与分布仍为 665 条：chat 377、hold 122、release 115、rescue 51。

## 改了哪些文件

受 Git 管理：

- `neoforge/src/main/java/dev/bapp/HeldBuffs.java`：`DURATION` 80→300，补充夜视 200 刻窗口的根因注释；没有改变合并、补时或跳过更强/更久药水的逻辑。
- `neoforge/src/main/java/dev/bapp/test/PlushTests.java`：新增时长阈值和夜视手持回归断言。
- `README.md`：标题改为 dev.2；手持增益说明改为 15 秒/300 刻并记录夜视原因；英文开发说明同步为 300 刻及 200 刻阈值。
- `gradle.properties`：`mod_version` 改为 `0.3.0-alpha.1-dev.2`。
- 新增本双语交接 `docs/handoffs/2026-12-20-held-buff-duration.md`。

本地忽略、未提交：

- `棉花娃娃Mod设计与待定事项.md`：同步 D 方案说明、当前开发/版本状态并追加本次时长修正记录。
- `build/libs/` 的新无语音底包、`dist/` 的新有语音合并包和语音资源包（见上表）；`build/` 是 `clean` 重建结果，旧 dev.1 无语音底包不再留在 `build/libs/`，旧 dev.1 的 `dist/` 有语音产物未动。
- `.local/held-buff-duration-build.log`：本轮完整构建测试日志。

未改 `buffs.json`、语言文件、数据资产、其他玩法代码或远端。

## 复现

```powershell
$env:GRADLE_USER_HOME = 'D:\MC mod\.gradle-home'
.\gradlew.bat clean build runGameTestServer --console=plain
python scripts/verify.py build/libs/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.2.jar
python scripts/voice_pack.py build/libs/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.2.jar voices/selection.json
python scripts/verify.py dist/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.2-local-ja.jar
```

`scripts/voice_pack.py` 会打印 `No recordings for rio`，这是现有已知的覆盖缺口，不是本次回归。GameTests 和 JAR 校验通过不等于客户端视觉验收；最终请以装有 dev.2 有语音包的客户端夜视实测为准。

---

# Held-buff duration fix handoff — 2026-12-20

## For the next developer / GPT

- The user reported that holding a Night Vision plush made distant scenery flicker. This change raises the shared duration of **every** held buff from 80 ticks to **300 ticks (15 seconds)** and adds a regression guard.
- Root cause: in `GameRenderer.getNightVisionScale` (`net/minecraft/client/renderer/GameRenderer.java:993-995` in the NeoForge 21.1.268 sources JAR), brightness is `1.0F` only when `!mobeffectinstance.endsWithin(200)`. Otherwise it is `0.7F + sin((duration - partialTick) * PI * 0.2F) * 0.3F`. `MobEffectInstance.endsWithin(200)` is true when the remaining duration is at most 200 ticks (10 seconds). The old `HeldBuffs.DURATION = 80` was topped back up to 80 every tick from `PlayerTickEvent.Post`, so the effect remained permanently inside that fade window. It never actually expired while held, but rendered brightness kept pulsing.
- `HeldBuffs.DURATION` is now `300`. `HeldBuffs.Buff.instance()` shares that constant for all effects, so resistance, speed, strength, invisibility, haste, fire resistance, luck, Night Vision, absorption, regeneration, jump boost, health boost, water breathing and slow falling all change together. No effect IDs, amplifiers, character assignments or trigger conditions were changed.
- While held, the effect is topped up to 300 ticks; after the normal tick it sits around 299–300 ticks, above the 200-tick threshold. After removing the doll, the effect is left to expire naturally, now within at most 15 seconds instead of 4. It is still not removed immediately, and stronger effects or same-level potion/beacon effects with more remaining time are still never shortened or downgraded. A separate “shorten to 4 seconds on release only when owned by the doll” tracker was deliberately not added.
- Because behavior changed, the local test version is bumped to **`0.3.0-alpha.1-dev.2`** in the single-source `gradle.properties:5`, and the README title is updated. Old dev.1 voiced artifacts remain in ignored `dist/` for history; **do not retest this fix with dev.1**.
- Compilation, all 8 GameTests, and JAR verification for both the base and voiced packages pass. GameTests cover the server-side duration and the Night Vision threshold; **the graphical brightness was not visually tested here**. Install the dev.2 voiced JAR below and retest Night Vision with `ayane`, `ayane-ii`, `noa` or `iori`.

## Install this for the retest

| Purpose | Artifact | Bytes | SHA-256 |
|---|---|---:|---|
| **Install this voiced local test JAR** | `dist/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.2-local-ja.jar` | 11,121,828 | `ef66465477c1eb5a5dfa2972d33502fae563aeaa91deaac4de2f0c51e4ce75ce` |
| Optional standalone voice resource pack | `dist/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.2-voices-ja.zip` | 8,989,444 | `219ce42c352312a9a1ded33dcb763fc2ec1945c7d44f1b69f63070263a7cae46` |
| Voice-less packaging seed (not the preferred test install) | `build/libs/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.2.jar` | 2,132,607 | `ea8e8bf649c5b75673ce3b0b48b2862a9f96ee1ca720b15a2ae41efebe414f15` |

Install only one JAR at a time; remove the older dev.1 JAR from the instance's `mods` folder first. All three new outputs are in ignored local directories and were neither pushed nor released. Voice remains local-testing only: 33 of 34 dolls have manifests, `rio` is still missing voice, `beena` still reuses hina recordings, and voice redistribution rights are still unconfirmed.

## Verification

- `gradlew.bat clean build runGameTestServer --console=plain` with `GRADLE_USER_HOME` pointing at the workspace `.gradle-home` exited 0: `All 8 required tests passed :)`, test batch 1.471 s, `BUILD SUCCESSFUL in 34s`. Full log: ignored `.local/held-buff-duration-build.log`.
- `PlushTests.heldBuffs` now also asserts `HeldBuffs.DURATION > 200`, and that a mock player holding the `ayane` doll receives `NIGHT_VISION` with `!endsWithin(200)` even after applying the buff twice. Existing assertions for both hands, variant inheritance, stronger potion preservation, longer same-level potion preservation, natural lingering after release, and non-held non-eligibility remain intact.
- `python scripts/verify.py` passes for the new base JAR and the new voiced combined JAR (`JAR integrity and four locales OK`).
- The new base JAR's `mods.toml` reports `0.3.0-alpha.1-dev.2`. `javap -constants` (JDK 21) on its `dev.bapp.HeldBuffs` confirms `public static final int DURATION = 300`.
- The voiced JAR has 896 unique entries: all 197 entries of the new base JAR are byte-identical, plus 699 added voice entries (665 `.ogg` files, one `sounds.json` declaring 665 events, and 33 `voices/*.json` manifests). Clip totals and distribution are unchanged: chat 377, hold 122, release 115, rescue 51.

## Files changed

Tracked and committed together with this note:

- `neoforge/src/main/java/dev/bapp/HeldBuffs.java`: `DURATION` 80→300, plus the comment explaining vanilla's 200-tick fade window. Merge, refresh and stronger/longer-potion-skip logic are unchanged.
- `neoforge/src/main/java/dev/bapp/test/PlushTests.java`: duration-threshold and held Night Vision regression assertions.
- `README.md`: version heading dev.2; Chinese player notes now say 15 s / 300 ticks and explain the Night Vision fade window; English development notes likewise say 300 ticks and the 200-tick threshold.
- `gradle.properties`: `mod_version=0.3.0-alpha.1-dev.2`.
- Added this bilingual handoff at `docs/handoffs/2026-12-20-held-buff-duration.md`.

Local and ignored, not committed:

- `棉花娃娃Mod设计与待定事项.md`: updated option D wording, current version state and appended the fix log.
- New voice-less base JAR under `build/libs/`, new voiced combined JAR and voice ZIP under `dist/` (hashes above). `clean` rebuilt `build/`, so the old dev.1 base JAR is no longer in `build/libs/`; existing dev.1 voiced artifacts in `dist/` were left untouched.
- `.local/held-buff-duration-build.log`: complete build and GameTest output for this round.

No changes to `buffs.json`, locale files, data assets, other gameplay code or any remote.

## Reproduce

```powershell
$env:GRADLE_USER_HOME = 'D:\MC mod\.gradle-home'
.\gradlew.bat clean build runGameTestServer --console=plain
python scripts/verify.py build/libs/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.2.jar
python scripts/voice_pack.py build/libs/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.2.jar voices/selection.json
python scripts/verify.py dist/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.2-local-ja.jar
```

`scripts/voice_pack.py` prints `No recordings for rio`; that is the existing known coverage gap, not a regression from this fix. Passing GameTests and JAR checks is not client visual acceptance; final confirmation needs a dev.2 voiced-client Night Vision test.
