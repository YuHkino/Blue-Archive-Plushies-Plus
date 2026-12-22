# BAPP Studio · 当前状态与接手入口

**2026-12-22 · 0.1.0-beta.2 已交付本机 Windows 试用包。** [中文说明](../../tools/bapp-studio/README.md) · [English](../../tools/bapp-studio/README.en.md)。未正式发布。

## 工作现场

| 项目 | 核实结果 |
|---|---|
| Studio 分支与工作目录 | feature/bapp-studio 的 D 盘独立树根（相对路径 .）。实际绝对路径见本机忽略文件 .local/bapp-studio/WORKSPACE.md 和 git worktree list，以 git rev-parse --show-toplevel 再核对。会话默认路径不可信。 |
| Git 基线 | Phase 0 为 5486bd5，beta.1 代码 2ccd28b，英文说明 f1f9337，beta.2 为 a4dbb2a。[本体修改建议](MOD_CHANGE_REQUESTS.md)待评审，未更改本体。 |
| Mod 审计目标 | 远端 develop 已核对至 [dev.26.3](UPSTREAM_AUDIT_DEV26.3.md)，提交 2894d1e0。Studio 当前代码仍基于 9ab330c 的 dev.21，尚未完成 dev.26.3 往返适配。 |
| 目标环境 | Minecraft Java 1.21.1、NeoForge 21.1.268、JDK 21。已完成无 JEI 基线、独立新款与额外变体的隔离联测，结果见下。其他目标未适配。 |
| 资源格式 | dev.26.3 已提供 `bapp/format.json` 的 `resource_schema: 1`，并增加效果、学院、说话人、散装来源、缝纫成本及动作接口。Studio 尚未完成这些接口的读写适配。 |
| 上游检查 | 远端 `origin/develop` 已核对至 2894d1e0。未合并到 Studio 分支，也未写入 `D:\MC mod`。重新审计记录见 [dev.26.3 审计](UPSTREAM_AUDIT_DEV26.3.md)。 |

**磁盘边界：** 本机源文件、虚拟环境、Gradle/pip 缓存、临时项目、GameTest、日志及工具打包均限定在该 D 盘树。只给相关进程设置路径，执行前查可用空间及实际输出位置；详见 [测试隔离](TEST_PLAN.md)。不在 C 盘会话树或原 Mod 目录开发，不把本机绝对路径写入受控文件。本机说明丢失时先按分支定位并核实，不能凭记忆创建平行工作树。

## 最近交接与下一步

### dev.26.3 适配阶段

- **A：识别与保护** 已提交 `ef13d3a`。Studio 能识别 `resource_schema`，未知或不完整清单进入只读保护。
- **B：资源读取与验证** 已提交 `a6bb9d0`。Studio 读取并验证效果、学院、说话人、缝纫材料及重复键基础规则。
- **C：模型与动作检查** 已提交 `8d2d7f6`。Studio 展示本地模型来源和动作清单，并监视相关文件变化。
- **D：受控写入** 当前代码已完成基础门禁和隔离测试，尚未完成 dev.26.3 Mod 构建、GameTest 和客户端视觉验收，因此暂不创建 `0.1.0-beta.3` 版本节点。
- **三维预览原型** 已加入中央视图，支持 Minecraft JSON 模型的交互旋转、缩放和复位。动作目录按目标角色匹配，当前支持根轨道近似播放，部件轨道和游戏内渲染仍待专门验收。
- **外部写入** 采用一次性显式授权设计，见 [外部项目写入授权](EXTERNAL_WRITE_AUTHORIZATION.md)。当前外部项目仍只读。

- **已完成**：浏览与双语、四语名/全名、主题色、推荐、显示变换、特殊材质及变体、追加角色与批量表格、临时树验证、差异与事务保存、备份恢复、未发布款删除、双语历史管理与名称/颜色精细恢复、本地语音处理、配方浏览、Git/Gradle 工具、深浅主题及 Windows 目录包。详见 [应用日志](CHANGELOG.md)。
- **当前**：beta.2 删除与历史管理已落地，详见 [D12–13](DECISIONS.md)。当前基线 34 款均受本地 Git 历史保护。只在 D 盘隔离副本进行写测试；未替用户删除角色或清理实际历史。工具运行环境沿用 Python 3.13.12 / PySide6-Essentials 6.9.3 / PyInstaller 6.22.3。
- **未实现或未认证**：独立配方写入、`plush_sources.json` 完整重导、动作资源往返、动作部件轨道精确预览、共享格式迁移、旧 ID 变更、真实游戏渲染和视觉验收、跨平台分发、CI。三维预览仍不模拟 Iris、动态光照和透明排序。语音只用于已授权本地测试，不生成发布资源。
- **风险与协作**：原导入脚本依赖两包、批量写文件、不会维护物品标签，存在共享图覆盖风险。JeiProbe 数量、花名册测试与效果界面有限制；学院、独立配方和部分交互仍依赖 Java。原脚本来源扩展和测试调整分别待审，不能更改本体来掩盖失败。根规则忽略 tools，新文件必须逐个核对并明确跟踪，不能盲目添加整个目录。
- **决策**：见 [D09–13](DECISIONS.md)。先输出旧格式能读的成品；旧脚本不能根据松散 JSON 来源重新生成。
- **下一步**：在隔离的 dev.26.3 项目副本中运行 D 阶段联合验证，确认新增、修改、恢复、资源校验、Mod 构建、无 JEI/含 JEI GameTest 及客户端视觉结果。通过后再创建 `0.1.0-beta.3`。

## 测试与证据

- 0.1.0-beta.2：Studio 25/25、材质 3/3。隔离副本新增 → 删除 → 恢复 → 撤销恢复后，构建、无 JEI GameTest 39/39、JAR 四语验证通过。目录包离屏自检退出码 0。已检查双语历史窗口及删除确认界面。详见 [测试记录](TEST_PLAN.md)。
- 0.1.0-beta.1：Studio 18/18、原材质 3/3、隔离基线及新增独立款 GameTest 均 39/39；星野第三变体 38/39（family 固定数量）。三份 JAR 均通过 verify。打包 EXE 清除 Python 路径离屏自检退出码 0。详见 [测试记录](TEST_PLAN.md)。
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
