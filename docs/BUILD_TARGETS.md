# 多加载器构建与验收

从 1.2.0-beta.2.7 起，在可信本体根目录使用 Python 3.11+、JDK 21 和仓库 Gradle Wrapper。构建不启动客户端，不读取玩家世界。角色资源由 [Content 协议](STUDIO_CONTENT.md) 管理，工具接入见 [Studio 构建接口](STUDIO_BUILD.md)。

## 命令

```text
python -B scripts/build.py --targets
python -B scripts/build.py --all
python -B scripts/build.py --target fabric-1.21.1 --gate plain
python -B scripts/build.py --all --gate full --label acceptance-01
python -B scripts/build.py --all --source .local/reviewed --label reviewed-01
python -B scripts/build.py --all --voices voices/listened32.json --label voiced-01
```

默认离线。首次准备 Gradle 插件和依赖可显式加 `--online`，不会下载录音。按需设置绝对路径 `BAPP_NEOFORGE_GRADLE_HOME` 和 `BAPP_FABRIC_GRADLE_HOME`，未设置时沿用 Gradle 默认环境。离线 Fabric 若缺少编译用 JEI API，可用 `BAPP_FABRIC_JEI_API` 指向可信的 1.21.1 common-api JAR。只供构建使用，玩家无需安装 JEI。

| 目标 | 工程 | Java | 存档格式 | 状态 |
|---|---|---|---|---|
| neoforge-1.21.1 | 根目录 | 21 | 3 | 完整 |
| fabric-1.21.1 | fabric | 21 | 2 | 完整构建，实验支持，保留 +fabric.experimental |
| forge-1.20.1 | [beta.4 规划](ROADMAP.md#forge-1201) | 17 规划 | 待定 | 不参与构建 |
| fabric-1.21.1-hina-probe | 旧样例 | 21 | 无 | 仅底层兼容命令 |
| forge-1.21.1 | [独立工程](../forge/README.md) | 21 | 无 | 娃娃、缝纫、解锁、伙伴交接、平板、动作渲染、语音和可选联动开发验证，不参与完整构建 |

`--all` 在本机顺序运行可构建目标，避免并行占满内存。每个任务有独立源码、输出与测试世界，复用可信依赖缓存。双端共用角色内容，联机与存档仍按同一加载器和版本隔离。

## 检查级别

- 默认构建普通版，检查内容协议、历史锁、目标元数据、正式入口、署名、公共资源、录音与测试资产隔离。NeoForge 额外运行 verify_current。任一目标失败时不交付整批结果。
- `--gate plain` 加跑无 JEI 的服务端 GameTest。`--gate full` 依次跑无 JEI 和有 JEI 两轮，核对版本、实际载入的 JEI、完整用例数量和日志。仅用于符合随包用例预期的内容。自定义角色改动可能需要同步更新测试样例。
- full 需预先设置对应的 `BAPP_NEOFORGE_JEI_MODS` 或 `BAPP_FABRIC_JEI_MODS`。每个变量指向独立可信目录的绝对路径，仅放该端 JEI 与必需的 mezz_config 运行时 JAR。已测 JEI 19.76.1.484。请勿指向玩家 mods。缺少夹具时应失败。
- 封存前另执行 `python -B -m unittest discover -s scripts` 及 `python -B scripts/upgrade_fixture.py`。后者需要 NeoForge 离线缓存，使用临时世界检查存档演进。原 NeoForge 深度门禁 `scripts/quality_gate.py` 保留。视觉、多人联机和第三方设备操作仍需实机验收。

## 产物与回退

输出于 `test-builds/<modVersion>/<label>/`。标签默认使用 UTC 时间和随机后缀，可自定 1–64 个小写字母、数字、下划线或短横线，不覆盖已有目录。根目录包含 build-report.json 和 SHA256SUMS.txt，每个目标子目录包含普通 JAR、manifest.json、SHA256SUMS.txt。Windows 可用 Get-FileHash 校验，在类 Unix 系统进入输出目录运行 `sha256sum -c SHA256SUMS.txt`。

只有显式传入本地语音清单才会增加同目标的 -local-ja.jar 和 -voices-ja.zip。每端只装一个 JAR。普通版可另启用 ZIP，内置版不叠加 ZIP。[分发规则](development.md#asset-distribution)仍适用。回退时切回同端上一个已验收包及配套世界备份，勿跨端交换存档。

## 远端普通版

[工作流](../.github/workflows/build.yml)定义 develop 指定路径变更触发和手动选择。默认从可信提交导出快照；手动运行可按 [Studio 构建说明](STUDIO_BUILD.md) 指定同仓库内容提交及审核摘要。预检任务校验快照，按注册表生成矩阵。构建任务各自在相同来源重新准备快照，核对预检摘要，执行普通包和无 JEI 测试。只上传白名单内的普通 JAR 和报告作为 7 天 Actions 附件，不创建 Release，不上传语音。每个目标独立报告，单端通过不代表整批成功。工作流文件须存在于默认分支才能使用 [GitHub 手动运行入口](https://docs.github.com/en/actions/how-tos/manage-workflow-runs/manually-run-a-workflow)。工作区文件尚未推送时，远端不会执行。

## 后续接入 Forge

1. 先完成 Forge 1.21.1 的功能移植。使用独立 Gradle，复用公共算法与同版接口。
2. 独立验证物品组件、模型、标签、配方、网络和存档。1.20.1 在 beta.4 独立验证，跨版本转换另行评估。
3. 在 [目标表](../gradle/targets.json) 和受信任适配器中显式增加任务、元数据校验与测试规则。验证普通版、语音版、独立包和新增角色后再启用完整目标，更新手选项与门禁。仅改 JSON 无法启用未实现的平台。
