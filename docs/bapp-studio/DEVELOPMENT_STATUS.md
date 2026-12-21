# BAPP Studio · 当前状态与接手入口

**2026-12-21 · Phase 0 审计和设计文档已整理，等待维护者评审。Phase 1 未获开工确认。** 无可执行程序、无已发布版本、无已认证写入目标。本页是滚动状态与最近交接，非后续永久事实。

## 工作现场

| 项目 | 核实结果 |
|---|---|
| Studio 分支与工作目录 | feature/bapp-studio 的 D 盘独立树根（相对路径 .）。实际绝对路径见本机忽略文件 .local/bapp-studio/WORKSPACE.md 和 git worktree list，以 git rev-parse --show-toplevel 再核对。会话默认路径不可信。 |
| Git 基线 | 文档入库前 HEAD 为 9ab330cdbfd0d973fd4c310e179290fe7a92196d。文档与本页同批提交，不猜自身 SHA。用下方命令取实时 HEAD 和最近状态提交；执行前核对未提交改动。 |
| Mod 审计目标 | [gradle.properties](../../gradle.properties) 的 0.3.0-alpha.1-dev.21，源码 9ab330c（功能 4528c1e，资源 e14da21、c754325）。这不是固定适配版本。 |
| 目标环境 | Minecraft Java 1.21.1、NeoForge 21.1.268、JDK 21 为现行 Mod 基线。Studio 联合运行验证：无。其他版本、加载器和主题：未适配。 |
| 资源格式 | 无双方约定的版本声明；仅完成 legacy 结构审计。没有已验证的共享 Schema、写入支持表、迁移器或 Studio 版本。 |
| 上游检查 | 本地 develop 已检查至 f7f3ec72ae0db92a7d141b58cb40cbd0d00a5e44。与 9ab330c 相差一个文档及忽略规则提交，无代码或资源差异。未合并、未抓取远端。最近经 Studio 联合验证的上游：暂无。 |

**磁盘边界：** 本机源文件、虚拟环境、Gradle/pip 缓存、临时项目、GameTest、日志及工具打包均限定在该 D 盘树。只给相关进程设置路径，执行前查可用空间及实际输出位置；详见 [测试隔离](TEST_PLAN.md)。不在 C 盘会话树或原 Mod 目录开发，不把本机绝对路径写入受控文件。本机说明丢失时先按分支定位并核实，不能凭记忆创建平行工作树。

## 最近交接与下一步

- **已完成**：项目资源和 Java 消费链审计，原脚本复用分析、三栏线框、保存与兼容性设计、阶段与测试计划；本轮补齐需求、决策、版本日志、开发入口和跨任务接口建议。无单独 Studio 阶段报告，本节及 [接口交接](RESOURCE_CHANGELOG.md) 即最新交接。
- **当前**：等待 Phase 0 审核，向 Mod 维护者交接本批提交号。无运行中的功能开发。不得把已有 Mod 功能、脚本或设计线框写成 Studio 功能。
- **未实现**：F01–F12 均未交付；无 UI、读取适配器、保存事务、3D、语音编辑、测试套件、安装包或 CI。未建立新的构建缓存配置。
- **风险与协作**：原导入脚本依赖两包、批量写文件、不会维护物品标签，存在共享图覆盖风险。JeiProbe 数量、花名册测试与效果界面有限制；学院、独立配方和部分交互仍依赖 Java。原脚本来源扩展和测试调整分别待审，不能更改本体来掩盖失败。根规则忽略 tools，已指定跟踪入口；新增源码前须协调最小例外并核对实际跟踪。
- **决策**：真实资源唯一来源，先保留再编辑，按能力判定、未知只读；Python/Qt、直接 JSON 来源、共享 Schema、版本策略和跨平台规则仍为 [待审方案](DECISIONS.md)。提交文档不构成批准。
- **下一步**：按 [同步流程](IMPLEMENTATION_PLAN.md) 核对最新 develop 与授权，审核 [接口提案](COMPATIBILITY.md) 及边界。获准后从 1A 项目识别和只读浏览开始，再做 1B 安全写入、1C 新增普通款。未获批先停在文档和评审，不启动新玩法、移植或共享核心。

## 测试与证据

- 本树 9ab330c：只读扫描 34 款、四语、标签、颜色、推荐、模型和纹理，详细方法与边界见 [测试记录](TEST_PLAN.md)。本轮重跑 `python -B scripts/test_materials.py`，3/3 通过。没有运行 Studio、Gradle、GameTest、JEI、JAR 验证、音频或原包比对。
- 上游 f7f3ec7 的 docs/DEVELOPMENT_STATUS.md 报告 dev.21 的 Mod 单独测试：无 JEI 与含 JEI 19.76.1.484 各 39/39。仅历史证据，不能代替 Studio 输出的联合回归。
- 未完成视觉验证：当前无 Studio 界面或三维输出可验收。后续重点为多 DPI、双语、模型与游戏对照、Motors 字牌和冰层在第三人称、头戴、摆放、Iris 光影下的表现。默认不启动客户端，按授权由用户完成视觉验收。

## 接手顺序

1. 先查 `git worktree list`，在核实的 D 盘 Studio 根只读执行下列命令，识别实际分支、快照、工作区和暂存区。异常先停，禁止清理不明文件。
2. 阅读根 AGENTS.md 和 [Studio 入口](../../tools/bapp-studio/AGENTS.md)。本基线尚未引入上游全局入口；用 `git show develop:AGENTS.md` 或已核实的提交号只读查看。随后读本页、最新交接及其引用，不无差别加载旧记录。
3. 按任务阅读 [需求](REQUIREMENTS.md)、[设计](DESIGN.md)、[资源审计](RESOURCE_SCHEMA.md) 和 [测试](TEST_PLAN.md)。确认本地 develop 的实际提交，读取该提交的共享接口及变更；与上次检查点、共同祖先、现行实现和测试比较。若本地缺提交或上下游不一致，说明缺口，不能假设远端已同步。
4. 恢复本次目标、授权、已完成/未提交、风险与下一步。文档、代码或测试冲突先查历史和原因，在本页记录差异及待办，再决定是否继续。聊天记忆不能替代实际证据。

~~~powershell
git rev-parse --show-toplevel HEAD
git status -sb -uall
git diff --stat
git diff --cached --stat
git log -5 --oneline --decorate
git log -1 --format="%H %s" -- docs/bapp-studio/DEVELOPMENT_STATUS.md
git rev-parse develop
git log --oneline HEAD..develop
git diff --stat HEAD...develop
git show develop:docs/RESOURCE_CHANGELOG.md
~~~

## 文档责任与更新规则

- **Mod 维护者**：根 AGENTS.md、docs/ARCHITECTURE.md、ROADMAP.md、DECISIONS.md、RESOURCE_CONTRACT.md、RESOURCE_CHANGELOG.md、COMPATIBILITY.md、DEVELOPMENT_STATUS.md、development.md 和 handoffs/README.md（均在 docs 下），以及根 CREDITS.md。按任务从已核实的提交查阅，如 `git show f7f3ec7:docs/RESOURCE_CONTRACT.md`。共享规范不足时在 Studio 台账提建议、交接提交号，不自行改写或复制维护。
- **Studio 维护者**：tools/bapp-studio/AGENTS.md 与 docs/bapp-studio/。本目录同名文件只描述工具侧状态、能力与提案；[应用日志](CHANGELOG.md) 不代替接口变更。批准和实施分开记录。
- **每次重要功能、阶段收尾或决策变化**：更新本页现场、双方基线、支持与未验证项、进行中/待办、技术债、测试命令和证据、视觉结论、协作请求与下一步。同步更新有变化的决策、需求、日志和验收项，尽量与代码同批提交。复杂中断才另建本目录 handoffs/ 下的阶段记录并从本页指向最新一份。提交前检查链接、事实、暂存差异及私人文件；提交后以实际 SHA 交接。
