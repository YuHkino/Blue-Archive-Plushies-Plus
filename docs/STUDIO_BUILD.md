# Studio 对接本体构建接口 v1

1.2.0-beta.3-dev.10 扩展原有接口。内容协议仍为 [BAPP Content 1.x](STUDIO_CONTENT.md)。本体负责转换、编译和校验。Studio 可在未安装 Minecraft 的电脑上编辑，实际打包须由有可信本体、Python 和 JDK 的机器执行。

## 发现和选择

在可信本体根目录运行 `python -B scripts/build.py --targets`，读取标准输出的单个 JSON 对象。检查 interfaceVersion 等于 1，从 targets 中仅展示 buildable 为 true 的键。显示 minecraft、java、status、loaderVersion、storageSchema 和 artifact，忽略未知扩展字段。不要解析 Gradle、硬编码发行文件名、根据 scope 猜测支持状态或把样例作为完整 Fabric。

modVersion 是共同版本号。Fabric 的运行时版本还包含 suffix。旧的 `scripts/local_bundle.py --targets` 仍返回简单的目标到范围映射，未指定目标的旧打包命令仍只构建 NeoForge。

## 读取能力与错误

在可信本体执行 `python -B scripts/content.py capabilities`。返回单个 JSON，含 build.py 的目标表和如下扩展。只按支持的协议与模块版本编辑，旧适配器不识别命令时退回已知能力或只读。

| 字段 | Studio 如何使用 |
|---|---|
| protocol、major、modules | 校验工作区。variant_unlocks 支持 1、2、3，其他模块按各自数组判断 |
| effects、schools、reservedIds、locales | 效果顺序不可重排。schools 仅列内置学院，扩展由快照提供 |
| optionalModules、academyDefaults、academyLocales、academyLimit、academyNamePrefix | [学院编辑与校验](STUDIO_ACADEMIES.md)，可选模块只在实际使用时写入 requires |
| unlocks.v1、v2、v3 | 固定事件及参数、press 条件与匹配方式、完整事件表及范围。高版本保留低版本表达 |
| history、historySha256 | 角色 ID 对应 state、revision 与 visual。保存导入时的摘要，改变时提示重新对比。不要用它替代内容摘要 |
| maxTextureSide、requiredUI | PNG 宽高各 1–2048，检查块校验和、压缩数据和扫描行。四语保留 play、playing、locked 等完整键 |

`python -B scripts/content.py check .local/edited --json` 返回 ok、errors，成功另有 contentSha256。退出码非零时阻止打包。普通检查允许草稿，`--ready` 要求所有启用款式对应的学生本体有非空 fields，`--locked` 要求符合历史锁。可组合使用。示例为缺档案时的一条错误。

```json
{"ok":false,"errors":[{"code":"profile.required","file":"profiles/example.json","role":"example","field":"fields","message":"profile.required"}]}
```

按 code 定位错误，每轮最多 100 个。常见值有 json.invalid、texture.invalid、locale.required、school.invalid、role.revision、role.state、unlock.invalid、profile.required。通用错误 snapshot.read、content.invalid、voice.invalid 的部分定位字段可能为空。显示 message 供人工阅读，勿解析其措辞。修复后重跑，首次结果不保证覆盖所有联动错误。

## 一次编辑，多目标校验

```text
python -B scripts/content.py export .local/original
python -B scripts/content.py check .local/edited --json --ready
python -B scripts/content.py inspect .local/edited
python -B scripts/content.py review .local/edited --out .local/review
python -B scripts/content.py check .local/edited --locked --ready --json
python -B scripts/build.py --all --source .local/edited --gate plain --label studio-check-01
```

1. original 是基准。Studio 另存完整 edited 目录，保留未知字段和未修改资源。只读往返时对比 inspect 的 contentSha256。目录只允许协议声明的 JSON 和 PNG。录音、备份、脚本及链接放在内容目录外。
2. 核对四语、学生资料、变体事件、缝纫材料和模型引用。增删 ID、修改视觉或生命周期时，由本体维护者审核 review 输出与 scripts/compat/roles.json 的差异，并按[生命周期规则](STUDIO_LIFECYCLE.md)处理。不得自动覆盖历史锁。已发布 ID 不能靠删文件回收。锁不匹配时停在预览，打包应失败。
3. 每次选一个新标签。工具调用请用参数数组传递路径，捕获退出码与日志。退出码非零时显示诊断并停止，勿回退到旧包。单端将 --all 换为 --target 和发现的目标 ID。详细依赖与测试模式见[构建说明](BUILD_TARGETS.md)。
4. 读取 test-builds/<modVersion>/<label>/build-report.json，检查 interfaceVersion、modVersion、label、targets 的目标集合。每个目标的 contentSha256 必须等于同一快照的 inspect 值。摘要基于路径和原始字节，CRLF 与 LF 不同，勿对源文件自动格式化。目标 JAR 因平台实现不同不应比较跨端哈希。
5. 在目标子目录读取 manifest.json，按 artifacts 中的文件名与 SHA-256 逐项验证。gameTests 为空表示没有运行，plain 和 jei 为已通过的用例数。localOnly 不能作为发布许可。语音由受信任本地操作员额外传 --voices，普通构建无需语音库。

## 审核与远端构建

1. review 输出 roles.candidate.json 和 review.json。changes 仅列历史锁差异，每项有 role、before、after、fields。新增角色的 before 为空。翻译和配方等非锁字段也要检查源差异，改动会改变 contentSha256。
2. 维护者人工审核后执行 `python -B scripts/content.py approve .local/edited --review-sha256 REVIEW_SHA --out .local/approved`，将 REVIEW_SHA 替换为审核时的 reviewSha256。命令重新计算快照、历史锁和候选摘要，过期即拒绝。输出 roles.json 与 approval.json。摘要仅用于核对版本，不能代表批准人身份。Studio 不自动批准或改锁。
3. 维护者将批准的锁、配套本体默认内容与署名一起纳入可信版本，复核后再跑 --locked。旧快照缺少新锁 ID 时普通检查也可能失败，应基于新基线合并改动，或配对原本体提交复现。不要降级历史锁。
4. develop 现有路径触发仍使用内置内容。可在可信本体版本的 workflow_dispatch 同时提供 content_commit（同仓库 40 位小写提交 SHA）和 content_sha256（审核过的 64 位小写内容摘要）。指定提交的 content/ 下直接放 content.json 等完整快照，不含录音、代码、历史锁。两项须同时填写或同时留空。目标选 all 或单个完整目标。两次检出都核对摘要及历史锁，始终执行可信本体脚本。换行须与 Git 检出一致。
5. 该入口需要工作流已部署，且手动运行入口在默认分支可用。仅上传普通构建的临时 Actions 附件。Studio 编辑、推送、审批与发布权限各自独立。Forge 仍只做隔离验证，不能选为完整目标。

## 诊断与依赖

成功报告的 environment 含 commit、contentCommit、java、gradle 和 loaders。没有 Git 信息时提交可为空，提交号不反映未提交修改。失败任务在同级 failures/标签-随机串 下写 build-report.json 与 failure.log，Gradle 非零退出另保留最多 1 MiB 的 gradle.log。非法目标、重复标签等启动前拒绝不创建任务。日志可能含本机路径，仅供本地排查。

`--verified` 对完整目标启用 [Gradle 严格校验清单](../gradle/checksums/)。清单来自本地已用缓存，须独立复核后再作为发行信任依据。Windows 之外的解析结果尚未核对，远端默认不强制。Fabric 的 Loom 本地重映射副本会随构建改变，豁免该生成组，保留原始依赖校验。外置 JEI API 固定编译用文件摘要，不限制玩家的 JEI 版本。Forge 清单只用于独立工程验证。根 Wrapper 校验 Gradle 9.2.1 发行包。

公开脚本检查用 `python -B scripts/quality_gate.py --public-scripts`，只允许缺少两个私有源 ZIP 测试或语音夹具测试。完整本地门禁仍拒绝跳过。--gate plain 和 full 都会检查活动款式是否出现在 GameTest 日志中。

## 工具开发侧验收

- 未编辑导出再导入，摘要不变。修改一项已有学生四语资料，两端应同时更新。
- 新增角色后先验证未审核历史被拒绝，审核通过后验证双端 ID、模型、贴图和四语。隐藏与下架按生命周期执行，检查旧 ID 安全。
- 缺失翻译、非法事件或材料、错误版本、未知构建目标、重复标签、错误语音清单均须报告失败。传入同一内容快照分别检查单端与双端构建。
- 更换本体修订时重新查询目标。同一接口版本下只需更新目标显示，内容语义变动另行协商。
