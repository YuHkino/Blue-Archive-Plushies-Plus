# BAPP Studio · 当前状态与接手入口

**2026-12-21 · Phase 1A 本地预览 0.1.0-alpha.2 已支持简体中文 / English。** [启动说明](../../tools/bapp-studio/README.md)。仅浏览，无正式发布或写入认证。

## 工作现场

| 项目 | 核实结果 |
|---|---|
| Studio 分支与工作目录 | feature/bapp-studio 的 D 盘独立树根（相对路径 .）。实际绝对路径见本机忽略文件 .local/bapp-studio/WORKSPACE.md 和 git worktree list，以 git rev-parse --show-toplevel 再核对。会话默认路径不可信。 |
| Git 基线 | Phase 0 提交 5486bd5，1A 初版 7f573b5，双语版源码与本页同批维护。实际 HEAD 与状态提交按下方命令查询，不猜自身 SHA。 |
| Mod 审计目标 | [gradle.properties](../../gradle.properties) 的 0.3.0-alpha.1-dev.21，源码 9ab330c（功能 4528c1e，资源 e14da21、c754325）。这不是固定适配版本。 |
| 目标环境 | Minecraft Java 1.21.1、NeoForge 21.1.268、JDK 21 为现行 Mod 基线。Studio 联合运行验证：无。其他版本、加载器和主题：未适配。 |
| 资源格式 | 只读识别现行无清单格式；未验证双方共享 Schema、迁移或写入。 |
| 上游检查 | 本地 develop 已检查至 f7f3ec72ae0db92a7d141b58cb40cbd0d00a5e44。与 9ab330c 相差一个文档及忽略规则提交，无代码或资源差异。未合并、未抓取远端。最近经 Studio 联合验证的上游：暂无。 |

**磁盘边界：** 本机源文件、虚拟环境、Gradle/pip 缓存、临时项目、GameTest、日志及工具打包均限定在该 D 盘树。只给相关进程设置路径，执行前查可用空间及实际输出位置；详见 [测试隔离](TEST_PLAN.md)。不在 C 盘会话树或原 Mod 目录开发，不把本机绝对路径写入受控文件。本机说明丢失时先按分支定位并核实，不能凭记忆创建平行工作树。

## 最近交接与下一步

- **已完成**：Phase 0 调研及 1A 只读试用版。项目切换、四语及 ID/来源检索、变体树与跳转、属性、路径复制、PNG 检查、静态投影、外改提醒、F5 与基础资源诊断。见 [应用日志](CHANGELOG.md)。
- **当前**：按反馈完成 1A 中英界面切换和偏好记忆。CPython 3.13.12、PySide6-Essentials 6.9.3，D 盘 .venv 与 .dev-cache。只读，不写入 Mod 资源。
- **未实现**：属性写回、安全保存、导入新款、自由旋转与展示变换、真实游戏渲染、语音与配方管理、主题切换、打包、CI。
- **风险与协作**：原导入脚本依赖两包、批量写文件、不会维护物品标签，存在共享图覆盖风险。JeiProbe 数量、花名册测试与效果界面有限制；学院、独立配方和部分交互仍依赖 Java。原脚本来源扩展和测试调整分别待审，不能更改本体来掩盖失败。根规则忽略 tools，新文件必须逐个核对并明确跟踪，不能盲目添加整个目录。
- **决策**：1A 选用 Python + Qt Widgets、单个只读适配器和静态投影，详见 [D07–08](DECISIONS.md)。直接源、共享规则、版本策略、自动迁移仍待审核。
- **下一步**：收集试用反馈，复核 [上游协作](RESOURCE_CHANGELOG.md) 和 [实施计划](IMPLEMENTATION_PLAN.md)。另获授权后再做 1B 安全编辑与 1C 新增角色，勿把预览当写入许可。

## 测试与证据

- 本机 1A（Mod 基线 9ab330c）：读到 34 款、6687 条元素、38062 面。Studio unittest 10/10、原材质脚本 3/3 通过；包含四角度非空投影、PNG 解码、隔离副本无写入哈希、中英切换与重启、英文诊断、变体、非法输入、缺图、切换失败及外改重载。已检查 Qt 窗口与截图。未运行 Gradle、游戏、JEI、JAR 校验或音频测试。
- 上游 f7f3ec7 的 docs/DEVELOPMENT_STATUS.md 报告 dev.21 的 Mod 单独测试：无 JEI 与含 JEI 19.76.1.484 各 39/39。仅历史证据，不能代替 Studio 输出的联合回归。
- 视觉边界：已查看桌面模型投影、原图与文件页截图；未验证用户实际显示器下的交互和客户端渲染。面排序、透明叠层、光影、局部遮挡与游戏可能不同。默认不启动游戏。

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
