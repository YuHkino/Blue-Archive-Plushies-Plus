# 测试版本目录隔离交接 · 2026-12-20

## 给下一位开发者 / GPT 的摘要

- 用户要求（2026-12-20）：“后续测试版单独创建文件夹和主文件隔离一下，现在以构建的也放进去”。现在**本地测试版唯一交付位置是 `test-builds/<mod_version>/`**，与 `dist/` 的正式发布件、`build/libs/` 的 Gradle 临时输出分开。`test-builds/README.md` 是唯一被跟踪的文件（中英双语），同目录下任何 JAR、ZIP 和其他文件都被忽略。
- `scripts/voice_pack.py` 默认输出由 `dist/` 改为 `test-builds/<version>/`：从底包文件名 `BlueArchivePlushiesPlus-neoforge-1.21.1-<version>.jar` 读取版本，自动创建版本目录；先把无语音底包复制到该目录作打包种子，再生成 `-local-ja.jar`（首选测试安装）与 `-voices-ja.zip`（可选独立语音包）。它不再向 `dist/` 写入，也不修改传入的底包。旧的二参数调用方式不变；底包命名不符合规则时会直接报错退出。`rio` 仍无录音，`beena` 仍复用 hina。
- `.gitignore` 只放行 `test-builds/README.md` 并忽略该目录下全部产物；`README.md` 的安装说明、开发步骤同步更新。旧的两份交接文档顶部已加归档位置说明，历史记录保留；本地忽略的设计稿追加了“测试版目录隔离”小节。
- 未改 Java 逻辑、版本、GameTest 或语言文件。未重新运行 Gradle 构建；本轮用同一 dev.2 底包实际运行了更新后的打包脚本，并完成两个 JAR 的 `scripts/verify.py` 校验。

## 已迁入的现有测试产物

`dist/` 原有 6 个 `-local-ja.jar` / `-voices-ja.zip` 是本地语音测试产物，全部迁入；`build/libs/` 现有 dev.2 无语音底包也迁入。以下大小与 SHA-256 是迁移后的实测值。

| 新位置（相对工作区） | 字节数 | SHA-256 |
|---|---:|---|
| `test-builds/0.3.0-alpha/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha-local-ja.jar` | 11,114,666 | `98e0763ba7712482d3be02f7c7f3966196b788f630c57d0d5fded8f6cbecc098` |
| `test-builds/0.3.0-alpha/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha-voices-ja.zip` | 8,989,444 | `96eb411326d815e7eac0a1e3af24d98ab777a4ca1e9ea8718538abbee479bc8b` |
| `test-builds/0.3.0-alpha.1-dev.1/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.1-local-ja.jar` | 11,121,828 | `352b2e9df53b898286ec6fe75b41998900622ffe645b0c665d9619cb1abe9dcd` |
| `test-builds/0.3.0-alpha.1-dev.1/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.1-voices-ja.zip` | 8,989,444 | `d55ff650cc5f0a9953e11478f85ec6aed5de0c2822d156f19db6c4cdf364ded7` |
| `test-builds/0.3.0-alpha.1-dev.2/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.2.jar`（无语音底包） | 2,132,607 | `ea8e8bf649c5b75673ce3b0b48b2862a9f96ee1ca720b15a2ae41efebe414f15` |
| `test-builds/0.3.0-alpha.1-dev.2/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.2-local-ja.jar`（**当前测试首选**） | 11,121,828 | `8e04207c10ff0bbe227d4ebf68ad513ab5aa528bb37ddd8c7403411a871a1fa7` |
| `test-builds/0.3.0-alpha.1-dev.2/BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.2-voices-ja.zip` | 8,989,444 | `5c4cc415ed54f70ac8b07da853dca7fb995f1faaf11eb763475005fa63ecd3e3` |

- `0.3.0-alpha` 与 `0.3.0-alpha.1-dev.1` 的现存产物只有有语音 JAR 和独立语音 ZIP，迁移前后哈希逐一相同；旧底包已不在，不补造。历史交接中的旧文件哈希仍适用于 dev.1 与 alpha 有语音产物。
- 迁移时七个文件的哈希先记录、后搬迁、再比对，全部一致。随后为验证新脚本的默认落点，用**同一 dev.2 底包**在其版本目录内重新打包。生成的条目集合、大小、语音覆盖和 `verify.py` 结果一致，但 Python `zipfile` 会用本次打包时间写条目时间戳，所以 dev.2 的 `-local-ja.jar` 与 `-voices-ja.zip` **字节哈希已更新为上表的值**；旧交接中的 `ef664654...` 与 `219ce42c...` 是重打包前历史哈希，不应再用于 dev.2 语音包校验。dev.2 底包哈希保持不变。
- 迁移后 `dist/` 只剩 5 个正式发布底包（`0.1.0-alpha`、`0.1.1-alpha`、`0.1.2-alpha`、`0.2.0-alpha`、`0.3.0-alpha`），不再含 `local-ja` 或 `voices-ja`；`build/libs/` 为空。以后运行 Gradle 仍会在 `build/libs/` 生成临时底包，这是正常中间产物，不是交付位置；运行 `voice_pack.py` 会把它复制到 `test-builds/<version>/`。

## 后续操作与校验

```powershell
.\gradlew.bat build runGameTestServer
python scripts\verify.py build\libs\<base>.jar
python scripts\voice_pack.py build\libs\<base>.jar voices\selection.json
python scripts\verify.py test-builds\<mod_version>\<base>-local-ja.jar
```

本轮实际运行 `python scripts\voice_pack.py test-builds\0.3.0-alpha.1-dev.2\BlueArchivePlushiesPlus-neoforge-1.21.1-0.3.0-alpha.1-dev.2.jar voices\selection.json`：退出码 0，脚本只打印 `No recordings for rio` 的已知缺口，并写出 `test-builds/0.3.0-alpha.1-dev.2/` 下的两个有语音产物；统计为 34 款、25 个声音演员/源、665 条语音（chat 377、hold 122、release 115、rescue 51）。对 dev.2 底包和 `-local-ja.jar` 运行 `scripts/verify.py` 均为 `JAR integrity and four locales OK`；脚本也校验了包内条目与独立 ZIP 一致。语音发布权利仍未确认，测试产物和录音只留在本地，不提交、不上传、不发布。

## English summary

- At the user's request, local test builds now live only under `test-builds/<mod_version>/`, separate from release artifacts in `dist/` and Gradle's transient output in `build/libs/`. `test-builds/README.md` is the only tracked file in that folder; all packages beneath it are ignored.
- `scripts/voice_pack.py` now derives `<version>` from `BlueArchivePlushiesPlus-neoforge-1.21.1-<version>.jar`, creates `test-builds/<version>/`, copies the voice-less base JAR there as a packaging seed, and writes the combined `-local-ja.jar` and standalone `-voices-ja.zip` beside it. Its existing two-argument interface is unchanged; malformed base names fail fast. It no longer writes to `dist/` or modifies the supplied base JAR. Known voice gaps remain: `rio` is uncovered and `beena` reuses hina's clips.
- `.gitignore` allows only `test-builds/README.md` in the new folder. The main README now points installs and future packaging there. The two earlier handoffs carry archive-location notes at the top, and the ignored local design document has an appended section.
- No Java behavior, version, GameTests or translations changed. No Gradle rebuild was needed: the updated packer was exercised against the existing dev.2 seed, then both dev.2 JARs passed `scripts/verify.py`.
- Seven existing test artifacts were moved: two for `0.3.0-alpha`, two for `0.3.0-alpha.1-dev.1`, and three for `0.3.0-alpha.1-dev.2` (voice-less seed, voiced JAR, standalone voice ZIP). Sizes and SHA-256 values are in the table above. Alpha and dev.1 hashes were identical before and after the move. While exercising the updated packer, the dev.2 voiced JAR and voice ZIP were regenerated from the same seed, so their ZIP timestamps and therefore their byte hashes changed to the values above; the old dev.2 voiced hashes in the earlier handoff are historical. The dev.2 seed hash is unchanged.
- `dist/` now contains only five release base JARs (`0.1.0-alpha`, `0.1.1-alpha`, `0.1.2-alpha`, `0.2.0-alpha`, `0.3.0-alpha`), with no `local-ja` or `voices-ja` files. `build/libs/` is empty after the move; later Gradle runs may recreate a transient seed there, which is not a handoff location.
- Validation: the updated packer exited 0 and emitted the expected coverage counts (34 catalogue dolls, 25 source actors, 665 clips: chat 377, hold 122, release 115, rescue 51). `scripts/verify.py` reported `JAR integrity and four locales OK` for both the dev.2 seed and combined JAR. Voice recordings and test packages remain local-only until redistribution rights are confirmed.
