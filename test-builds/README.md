# 本地测试版 / Local test builds

此目录集中存放本地测试版，与 `dist/` 中的正式发布件、`build/libs/` 中的 Gradle 临时输出隔离。除本说明外，目录内容被 `.gitignore` 排除；不要提交、上传或发布其中的 JAR、ZIP 或语音内容。

This directory is only for local test builds. They stay separate from release artifacts in `dist/` and transient Gradle output in `build/libs/`. Everything here except this README is ignored by Git; never commit, upload or publish these builds or their local voice content.

## 目录结构 / Layout

`test-builds/<mod_version>/` — 每个测试版本独立一个子目录。A separate folder per test version.

- `<base>.jar` — 无语音底包，只是打包种子，不是测试安装首选。 The voice-less packaging seed.
- `<base>-local-ja.jar` — 有本地日语语音的合并包，本地测试首选；一次只装一个 JAR。 Preferred local test install.
- `<base>-voices-ja.zip` — 可选的独立语音资源包。 Optional standalone voice resource pack.

`<base>` 是底包文件名 `BlueArchivePlushiesPlus-neoforge-1.21.1-<mod_version>`。旧版目录可能只保留当时已存在的有语音产物。Older folders may contain only the voiced artifacts that still existed when this layout was introduced.

## 后续测试版 / Future test builds

1. 构建并运行测试：`.\gradlew.bat build runGameTestServer`
2. 校验底包：`python scripts\verify.py build\libs\<base>.jar`
3. 打包有语音测试版：`python scripts\voice_pack.py build\libs\<base>.jar voices\selection.json`
4. 校验测试 JAR：`python scripts\verify.py test-builds\<mod_version>\<base>-local-ja.jar`

`scripts/voice_pack.py` 会从底包名读取版本，自动创建 `test-builds/<mod_version>/`，把无语音底包复制进去作打包种子，并在同一目录写出 `-local-ja.jar` 和 `-voices-ja.zip`。测试构建不要写入 `dist/`。`build/libs/` 里的同名底包只是下一次打包的 Gradle 输出，不作为交付位置。

`scripts/voice_pack.py` derives the version from the base JAR name, creates `test-builds/<mod_version>/`, copies the voice-less seed there, and writes the voiced JAR and optional voice ZIP beside it. Test builds must not be written to `dist/`. The base JAR that Gradle generates in `build/libs/` is transient build output, not a handoff location.

本地语音仅限测试；当前覆盖 33/34 款（`rio` 无清单，`beena` 复用 hina 录音），录音发布权利尚未确认。
