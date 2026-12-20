# 有语音本地测试版交接 · 2026-12-20

> **归档位置更新 / Archive location update（2026-12-20 稍后 / later on 2026-12-20）**：本地测试版已统一迁到 `test-builds/<版本>/`；本文中的 `dist/...dev.1...` 是当时路径，现有文件在 `test-builds/0.3.0-alpha.1-dev.1/`，内容与哈希未变。新的 `scripts/voice_pack.py` 只写 `test-builds/<版本>/`，见 `docs/handoffs/2026-12-20-test-build-isolation.md`。
>
> Local test builds now live in `test-builds/<version>/`. The `dist/...dev.1...` paths in this historical note now correspond to files in `test-builds/0.3.0-alpha.1-dev.1/` with unchanged contents and hashes. The updated packer writes only to `test-builds/<version>/`; see the test-build isolation handoff.

**约定更新：以后本地交付的测试版默认提供“有语音版本”。** 基础无语音 JAR 只作为发布底包保留；只要记录条件满足，就要用本地日语语音包生成合并 JAR 后交付。

## 给下一位开发者 / GPT 的摘要

- 此前 `build/libs/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.1.jar` **确实是无声版**：没有任何 `sounds.json`、`voices/*.json` 或 `.ogg`。
- 本次已用 `python scripts/voice_pack.py build/libs/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.1.jar voices/selection.json` 生成有语音合并版。它只在本地忽略目录 `dist/` 中，**未推送、未发布、未改基础 JAR**。
- 当前测试请安装 **`dist/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.1-local-ja.jar`**（一次只装一个 JAR）。`build/libs/` 的无语音基础 JAR 仍保留，用于后续重新打包。
- 语音仍仅限本地测试：`voices/` 的录音版权/发布许可尚未确认，`dist/` 和录音素材均被忽略，不应提交或上传。

## 当前有语音产物

| 产物 | 字节数 | SHA-256 |
|---|---:|---|
| `dist/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.1-local-ja.jar` | 11,121,828 | `352b2e9df53b898286ec6fe75b41998900622ffe645b0c665d9619cb1abe9dcd` |
| `dist/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.1-voices-ja.zip`（独立资源包） | 8,989,444 | `d55ff650cc5f0a9953e11478f85ec6aed5de0c2822d156f19db6c4cdf364ded7` |

无语音底包 `build/libs/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.1.jar` 保持原样，2,132,607 字节，SHA-256 `21371ce472207d87b6e6bb748a551029d2a03fd2a1d1f82976f67e1df031b6e3`。

## 语音内容与核对

- 合并 JAR 共 896 个不重复条目：底包 197 个条目逐字节保持不变，另追加 699 个语音条目（665 个 `.ogg`、665 个 `sounds.json` 事件、33 个 `voices/<doll>.json`）。
- 选中片段共 665 条：chat 377、hold 122、release 115、rescue 51。独立语音资源包除多一个 `pack.mcmeta` 外，全部语音条目的内容与合并 JAR 相同。
- **覆盖 33/34 款娃娃，`rio` 目前没有录音清单**。`beena` 仍按既有 `scripts/voice_pack.py` 的映射复用 hina 的语音，不是独立配音。需要补齐时另改 `voices/selection.json` 与录音素材，不要静默冒充全覆盖。
- 已做 ZIP 完整性与重复条目检查；`python scripts/verify.py` 对无语音底包和有语音合并包均通过（34 款模型资源与四语校验 OK）。本次仅打包，未重跑 GameTests，也未改源码或构建配置；此前的 8/8 测试对应未变的基础包。

## 本次改了哪些文件

- 新增本说明 `docs/handoffs/2026-12-20-voiced-test-build.md`（受 Git 管理）。
- 更新 `README.md` 的本地语音构建说明：写明本地测试默认交付有语音合并 JAR，并注明当前覆盖范围。
- 更新本地忽略的设计稿 `棉花娃娃Mod设计与待定事项.md`，追加有语音测试约定与当前产物路径。
- 在本地忽略的 `dist/` 中新增上述 `-local-ja.jar` 与 `-voices-ja.zip`。未改 `build/libs/` 底包、源码、语言源文件、其他既有 `dist/` 发布件，也未改远端。此前的本地清理归档保持不动。

## 复现

在 `D:\MC mod` 中先按 README 正常构建无语音底包，然后执行：

```powershell
python scripts/voice_pack.py build/libs/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.1.jar voices/selection.json
```

版本号变化时替换底包名。脚本只读取本地 `voices/`，输出到忽略目录 `dist/`。

---

# Voiced local test build handoff — 2026-12-20

**Policy update: local test deliveries should now default to the voiced build.** Keep the plain base JAR as the voice-less build seed. Whenever the local recordings are available, generate the combined local-ja JAR before handing over a test build.

## For the next developer / GPT

- The earlier `build/libs/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.1.jar` is indeed **voice-less** (no `sounds.json`, voice manifests, or `.ogg` files).
- A voiced combined test JAR was generated with `python scripts/voice_pack.py build/libs/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.1.jar voices/selection.json`. It is an ignored local artifact in `dist/`; nothing was pushed or released, and the base JAR was not modified.
- For current testing, install **`dist/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.1-local-ja.jar`** (install only one JAR at a time). The voice-less JAR remains in `build/libs/` as the packaging seed.
- Voiced artifacts remain local-testing only: rights to redistribute the local recordings have not been confirmed. Both `voices/` and `dist/` are ignored and must not be pushed.

## Artifacts and verification

- Combined JAR: `dist/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.1-local-ja.jar`, 11,121,828 bytes, SHA-256 `352b2e9df53b898286ec6fe75b41998900622ffe645b0c665d9619cb1abe9dcd`.
- Standalone voice pack: `dist/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.1-voices-ja.zip`, 8,989,444 bytes, SHA-256 `d55ff650cc5f0a9953e11478f85ec6aed5de0c2822d156f19db6c4cdf364ded7`.
- Base voice-less JAR: `build/libs/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.1.jar`, 2,132,607 bytes, SHA-256 `21371ce472207d87b6e6bb748a551029d2a03fd2a1d1f82976f67e1df031b6e3`.
- The combined JAR has 896 unique entries: all 197 base entries are byte-identical, plus 699 added voice entries (665 OGG files, 665 sound events, 33 doll manifests). Selected clips: chat 377, hold 122, release 115, rescue 51.
- **33 of 34 dolls have voice manifests; `rio` has none yet.** `beena` reuses hina's selected recordings through the existing mapping in `scripts/voice_pack.py`; it is not a separately voiced actor. Update `voices/selection.json` and the recordings deliberately if this coverage changes.
- ZIP integrity and duplicate checks passed. `scripts/verify.py` passes for both base and voiced JARs (34 plush designs and four locales OK). Packaging alone did not change or rebuild the JAR base; GameTests were not rerun for this step (the unchanged base already had 8/8 passing tests).

## Files changed by this handoff

- Added this tracked note, `docs/handoffs/2026-12-20-voiced-test-build.md`.
- Updated the local voice-build paragraph in tracked `README.md` to record the voiced-default test delivery rule and the current partial coverage.
- Appended the voiced-build note to ignored local `棉花娃娃Mod设计与待定事项.md`.
- Added only the two local ignored artifacts above to `dist/`. No source, canonical locale, base JAR, prior `dist/` release artifact, or remote was modified. The earlier cleanup archive is untouched.
