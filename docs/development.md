# Development

## Multi-loader builds

Use [build.py and supported targets](BUILD_TARGETS.md) for complete NeoForge and Fabric jobs. See the [Studio integration contract](STUDIO_BUILD.md). A regular job needs no voice library. A local voice job adds a combined JAR and an optional resource pack per target.

## Local integration build (legacy NeoForge command)

Run from the repository root with Python, JDK 21 and the populated offline Gradle cache described below. No client, Studio checkout, download of recordings or upload is involved.

```text
python -B scripts/local_bundle.py --targets
python -B scripts/local_bundle.py plain01
python -B scripts/local_bundle.py local01 --voices voices/listened32.json
python -B scripts/local_bundle.py preview01 --source reviewed-snapshot
```

Use a new lowercase label (letters, digits, hyphens and underscores). Input defaults to the current catalogue. --source accepts a complete reviewed [Content snapshot](STUDIO_CONTENT.md); the same history lock applies. --voices is optional and may be combined with --source. A private selection and its adjacent library must match the catalogue. Omit --voices if recordings are absent; a failed explicit voice request does not silently produce a partial set.

Look in test-builds/&lt;version&gt;/&lt;label&gt;/. The default output is the ordinary JAR with manifest.json (target, Java, storage schema, content requirements and digest, checks and artifact hashes) and SHA256SUMS.txt (including the manifest). With --voices the same directory also contains a local voiced JAR and a client resource ZIP. Use only **one** mod JAR: regular alone, regular plus enabled resource ZIP, or local voiced alone. Do not publish the folder. See [voice terms](VOICE_PACK.md).

This legacy command packages only NeoForge 1.21.1. Use build.py for both full targets. The isolated build verifies the JAR and converted resources, **not** GameTests, multiplayer or release readiness. Compare hashes with the manifest from the same build; language key ordering can differ from a direct Gradle build.

## Optional voice ZIP

Only for material cleared for the intended use. Ordinary JAR builds require neither recordings nor a network fetch for voices. To generate **only** a client resource ZIP locally, run:

```text
python -B scripts/voice_pack.py <voice-free.jar> <private/selection.json> <fresh-label> --pack-only
```

Use a matching 1.21.1 NeoForge seed with its original file name. This produces only a ZIP under test-builds/&lt;version&gt;/&lt;fresh-label&gt;/ and prints SHA-256. It embeds the [notice](VOICE_PACK.md); review provenance per edition before any distribution. Never upload the input manifests, source audio or combined local JAR. No upload is automated.

远端方案（未启用）：先核实每条素材、字幕和转码在拟分发地区及渠道的许可、确认署名和发布授权。当前社区来源未获确认，不分发。若获准，仅将复核后的 ZIP 作为独立可移除附件，标明兼容版本、包修订、校验值、来源与反馈入口；不进 Git 历史、默认构建、依赖清单或强制下载。发生争议先停入口、撤附件及受控镜像、暂停重传，复核链接失效并通知玩家停用；重验无声 JAR 可独立构建与启动。保留内部核查记录，不能承诺召回第三方缓存。重新分发需重新审核。

Beta.5: [content export, compatibility checks and isolated target builds](STUDIO_CONTENT.md).

Start with [AGENTS.md](../AGENTS.md) and [development status](DEVELOPMENT_STATUS.md). See [architecture](ARCHITECTURE.md), [resource interfaces](RESOURCE_CONTRACT.md) and [compatibility](COMPATIBILITY.md) before changing a boundary. The verification wrapper reads `mod_version` and fails on missing, ambiguous or mixed-profile artifacts. Run automated checks only unless the user explicitly authorizes a client run.

## Git 与并行开发

- `main` 保存验收基线，`develop` 集成日常工作。需要隔离时从最新已核实的开发基线建短期分支（Codex 默认 `codex/<主题>`）。先看 `git worktree list`，每个任务使用自己的路径和分支；并行任务不共用未提交文件。不得清理不明或 detached 工作树。
- 重要节点及时核对 `git diff`、未跟踪文件和暂存差异；在授权范围内分组提交，避免只创建分支而实际没有快照。通过提交号交接规范；另一任务自行审核引入，不在本体任务替它操作。跨工作树同步不等于自动推送。
- 合并主线前核对用户验收、兼容风险和测试记录；按授权合并、标记实际版本和清理已合入分支。删除或迁移前分别备份 Git 历史与整个工作区，验证可读；Git bundle 不含未提交或忽略文件。

## 代码与验收

- 保持改动局部，沿用相邻类命名和目录，不夹带批量格式化。使用稳定标识引用资源，玩家文本用翻译键；不要依赖本机绝对路径。重要修复补回归测试，记录未验证场景。
- 算法改动覆盖极值和时序；交互、网络、存档改动在隔离 GameTest 覆盖权限、重复请求、物品守恒、持久化与旧数据。客户端效果列人工检查清单交用户。资源改动核对输入、生成物、四语、无录音回退和成品 JAR。文档改动核对相对链接、版本及差异。

## Build profiles

Default builds include the checked-in Haruka and Rio tracks with distribution permission confirmed by the project owner. No external motion sources, recordings or Studio installation are required. Synthetic `bapp/test` clips remain excluded from JARs. `test_motion.py` validates the real default tracks. Set `BAPP_SYNTHETIC_MOTIONS=1` to test the independent synthetic clips too. The optional `-PprivateMotions` overlay remains available for local experiments, using the ignored `.local/private-motions/` directory and `verify_current.py --private-motions`. `BAPP_PRIVATE_MOTIONS=1` selects that overlay for motion tests. The overlay replaces the default catalogue and motion files. Local recordings and any other unapproved resources remain excluded from Git.

## Build and test

### Offline quality gate

Run `python -B scripts/quality_gate.py` from the repository root with JDK 21, an absolute GRADLE_USER_HOME populated for offline builds, and no motion overrides or Python optimization. Provide the local source ZIP fixtures and FFmpeg or the local OGG fixture required by test_resources. Install matching JEI and Mezz Config under `.local/validation/current/public/build/schema3/gametest-jei/mods/`. Missing fixtures or skipped tests block the full gate.

The gate runs the Python suite (at least 76), ordinary and JEI builds with fresh logs (matching runtime version, expected JEI presence, equal counts of at least 137 required passes), checks each public JAR against sources, then runs the four-start catalogue fixture in an isolated directory under .local. This is not a client test, release job or cross-schema migration test.

### Individual checks

Use JDK 21 and the checked-in Gradle wrapper. Reuse the existing dependency cache. Set JAVA_HOME to the local JDK 21 and GRADLE_USER_HOME to the existing cache path when needed. The first setup needs network access. On Windows the following commands isolate output without starting a client.

```powershell
.\gradlew.bat --offline --project-cache-dir .local/validation/current/public/cache --init-script scripts/validation.init.gradle -PvalidationProfile=public build runGameTestServer
python -B scripts/verify_current.py --build-dir .local/validation/current/public/build
python -B scripts/test_verify_current.py
python -B scripts/test_motion.py
python -B scripts/test_motion_validation.py
python -B scripts/test_hud_notice.py
python -B scripts/test_action_wheel_render.py
python -B scripts/test_materials.py
python -B scripts/test_resources.py
python -B scripts/test_tablet_input.py
python -B scripts/test_tool_items.py
```

On Linux or macOS use `./gradlew` and `python3` with the same arguments. Omit `--offline` only when dependency setup is needed. For private validation change both profile paths to private, use `-PvalidationProfile=private -PprivateMotions`, and add `--private-motions` to verification. The Python 3.9+ check inspects packaged assets. Camera angles, shading and clipping need a separate visual check. Resource tests use temporary fixtures. ZIP comparisons need the optional source ZIPs. Voice tests use FFmpeg when available and a local OGG fallback otherwise. They skip only when neither input is present.

`test_tablet_input.py` uses the local JDK to compile and execute the tablet's actual key and character handlers with widget doubles in a temporary directory. It covers focused input, rebound inventory keys, Enter, Escape and page navigation. It does not launch Minecraft or test GLFW events, input methods or widget rendering.

`test_tool_items.py` checks the reviewed tool geometry, UVs, display settings, embedded PNGs, four locales and absence of survival data sources. The JAR verifier repeats those checks. `test_motion.py` extracts the renderer's actual transform and checks sampled poses plus mixed-axis composition using JOML and a matrix-only PoseStack double. Default real tracks produce 1125 samples. Independent synthetic clips produce 768. This checks arithmetic without GPU frames or the real PoseStack normal matrix. Tests reuse JOML and Gson from GRADLE_USER_HOME, defaulting to `.gradle-home`, and require JDK 21. `test_motion_validation.py` runs 31 shared acceptance cases against the actual Java and Python readers. HUD tests cover bursts, coalescing, logout and anniversary retry. Wheel tests check actual render ordering with doubles.

`ActionControllerTests` exercises role filtering, offhand selection, placed playback without music, persistence versus transient start ticks, pin priority, range, ownership, codecs, stale offers, replacement targets and offer expiry. The classpath motion catalogue is validated at startup on a dedicated server too. Both sides must use the same mod build. Studio import/export and real network latency need separate validation. See the [motion contract](RESOURCE_CONTRACT.md#动作轮盘与-studio-导出入口).

The JEI API is compile-only. For integration tests put matching JEI and Mezz Config jars under the selected build directory's `schema3/gametest-jei/mods/`, then repeat the isolated Gradle command with `-PtestWithJei`. Verify the count and mod list in the log. The ordinary run uses a separate game directory without JEI.

## 本地验证目录生命周期

常用验证输出集中在 `.local/validation/current/public` 和 `private`，各自使用独立 Gradle 项目缓存与 GameTest 世界。依赖缓存继续复用。重跑前若需保留旧证据，将日志、测试摘要、版本和必要包体归档，不反复复制源码及整套依赖。临时 Java 测试由 TemporaryDirectory 在结束时回收。

清理时区分源码、私人素材、备份、用户存档与可再生构建。先列明目标并核对没有其他任务使用，保留必要证据和可恢复归档后再处理。拒绝访问、不明用途目录和其他工作树保持原状，报告范围限制。测试包按版本保留，公开与本地私有动作分别标识。压缩归档可能仍含私有数据，不能上传。

For the shorter same-catalogue check, use `python -B scripts/upgrade_fixture.py --current` with JDK 21 and an absolute GRADLE_USER_HOME for the offline cache. Three isolated starts of the same source create a new world, accept the pending gift, then verify the receipt and no second claim. Schema 3 deliberately rejects earlier test ledgers. Future releases must also verify upgrades from real supported release saves and full backup rollback.

Without `--current`, the same script tests catalogue evolution on schema 3 across four starts: initial inventory and gifts, added and archived designs, restart, then a later design retirement. Both paths verify physical unlinking across restart. These simulations do not prove compatibility with older released formats.

Regular GameTests cover 10,000- and 50,000-record ledger round trips, partial inventory probes, rollback, corrupt shards, and injected failures before write, before forcing the file and before replacement. The scheduled delivery test checks shard exclusion, shutdown, disconnect, a full inventory and retry against real files. `mailboxScale` measures five final-page queries after warmup with 1,000 or 10,000 sightings plus the same number of serialized death returns. `sharedClipSamples` verifies CPU sampling at 50/100/300 copies, not actual rendering or FPS. `plainScale` times creation and one inventory tick for 10,000 ordinary stacks; drop expiry is asserted separately. These are controlled interruptions, not physical power loss. The disk test writes 32 intents by default. Append `-PdiskStress` to the isolated Gradle command for 10,000 sequential writes on a background test worker (ID, token and 512 zero bytes per entry). It forces each file, reads it back and atomically replaces it. A fresh index checks every ID/token and the last payload. Look for `BAPP diskStress`: write and index reopen times are milliseconds, p50/p99/max are microseconds per write. These do not measure server TPS, production NBT sizes or a full game restart. Allow several minutes on slow storage.

For catalogue expansion regression, run `python -B scripts/expansion_fixture.py independent`, `family`, or `pages` from the repository. Each invocation prints a new isolated project under `.local/`, copies the existing JEI test jars, and adds test-only entries plus a material override. Run the same build, both GameTest modes, and JAR verifier in that project. On Windows, set `GRADLE_USER_HOME` to the repository's absolute `.gradle-home` path before changing directories to reuse the local dependency cache. These fixtures are disposable test inputs and must stay out of distributable packages.

- Keep animation math in `common` free of Minecraft imports. Keep registration, use events, save data and rendering in `neoforge`. Only 1.21.1 NeoForge is implemented.
- Stable character IDs live in `src/main/resources/bapp/plushies.json`. Preserve these across releases and reuse them for future optional voice packs. Never rename a registry ID without a world migration.
- To extend the catalogue, add the tables and all four short name translations, then run `python -B scripts/import_plush.py pack.zip classic-hoshino.zip` for a read-only plan. Review it before adding `--apply`. Loose local sources can replace individual ZIP entries, or all entries without requiring ZIPs. See the [resource contract](RESOURCE_CONTRACT.md) for mappings and conflict handling. Pass both ZIPs after the JAR to scripts/verify.py for optional geometry and display comparison. Normal builds use checked-in assets and require no original ZIP.
- Music listens for server game events and sends transient clock changes through block entity updates. Keep new music sources in the platform layer and feed their timing into the shared Dance sampler. No audio assets or microphone access are needed.
- A placed plush requires a free main hand. The server owns a transient `Press` clock. `Press.squash` samples `Squeeze.Kind.PRESS` (0.56 s to 66% height, held until release, damped spring up to 1.46 s). `PlushRenderer` combines it with the independent dance sampler. `PressInput` sends fresh/keep/release intents through `PressPacket`. The server enforces one holder and a heartbeat timeout; only a new accepted hold emits the chat cue.
- Theme colors live in `bapp/colors.json`. Voice packs provide `assets/blue_archive_plushies_plus/voices/<doll>.json` with arrays named `chat`, `hold`, `release` and `rescue`. Entries are sound event paths within the mod namespace. Define each event in sounds.json and provide matching OGG Vorbis files. See the [voice contract](RESOURCE_CONTRACT.md#可选语音接口) for optional automatic pools. Each outfit can override its own manifest.
- `src/main/resources/bapp/buffs.json` defines recommendations and variant links. `effects.json` independently preserves the 14 selectable effects and their order. `schools.json` groups base designs. Sewing costs are server data in `data/blue_archive_plushies_plus/sewing.json`, with strict runtime registry checks and reload snapshots. See the [resource contract](RESOURCE_CONTRACT.md) before extending these tables.
- Declare special faces in `src/main/resources/bapp/materials.json` by model ID and texture slot. For example, `"translucent": ["#2", "#3"]` moves those faces into `models/block/layers/<id>/translucent.json` on import. Keep the remaining faces on the cutout body. Reimport and run `python -B scripts/test_materials.py` plus the JAR verifier with both original ZIPs. New models with these materials require no Java changes. For a new pass type, extend the importer validation, verifier and the client pass enum and rendering switch together.
- ModelEvent.RegisterAdditional registers the extra models on each bake. IrisCompat queries the optional public Iris API. WorldTranslucency submits its own frame-scoped batch after the solid hand pass at the start of translucent terrain. GameTests use build/schema3/gametest to isolate the server from client mods in run/mods. They do not validate GPU output.
- Local voice builds only: `python -B scripts/voice_pack.py path/to/base.jar voices/listened32.json unused-label`. Use the voice-free seed and a fresh label under `test-builds/<version>/`. Install only the combined `-local-ja.jar`, without the seed or duplicate voice ZIP. Keep recordings, sidecars, reviews and outputs private. If inputs are missing, request the original workspace.
- Current dev.32 requires the adjacent `listened32.library.json` for captions and synchronized pools. The selection alone lists source recordings, not final playback groups. The earlier six-line example uses `selection32.json` with `selection32.library.json`. Legacy four-pool selections can still be packaged without a library. See the [contract](RESOURCE_CONTRACT.md#dev32-学生资料与语音鉴赏).
- Run `python -B scripts/test_student_files.py` and `python -B scripts/test_resources.py` for source changes. After packaging, run `python -B scripts/verify_voice_library.py path/to/combined-local-ja.jar` for inheritance, counts, captions, events, files and pool parity. Verification does not replace listening.
- See [asset credits](../CREDITS.md) before sharing.
