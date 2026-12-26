# BAPP Studio 开发入口

新开发者或 AI 首次接手请读 [AI 开发交接 / Contributor handoff](../../docs/bapp-studio/AI_HANDOFF.md)。新克隆没有原作者的本机说明文件；以实际根目录及已核实的上游提交为准，没有本地 develop 时可用 origin/develop 的已核实 SHA。

仅补充根 AGENTS.md。处理 Studio 文档时也主动读本页；从仓库根启动的会话不一定自动发现子目录规则。任何接手、换模型或上下文丢失，先恢复现场，不依据聊天记忆写入。

1. 先查 `git worktree list`。定位 D 盘 feature/bapp-studio 独立树，显式在该根运行 `git rev-parse --show-toplevel HEAD`、`git status -sb -uall`。核对本机忽略文件 .local/bapp-studio/WORKSPACE.md（若有）。路径、分支或改动归属不明则停止写入。
2. 读适用的根及子目录 AGENTS.md，再读 [Studio 状态与最近交接](../../docs/bapp-studio/DEVELOPMENT_STATUS.md)。根规范未同步时用 `git show develop:AGENTS.md` 及同一提交的共享索引，只读核对；不能取得时先确认。不要在其他工作树执行任务。
3. 按状态页核对上游接口记录、最近提交、差异和实际代码，明确授权、阻塞、上次实测与下一步。文档与实现冲突先查证并记录；未确认方案不视为批准。
4. 所有开发、临时副本、测试、缓存和打包留在 D 盘本树；仅设子进程环境。禁止在原开发目录或 C 盘会话树写入。维护者选项目的产品能力不是开发测试授权。
5. 只实现 Mod 可读取的配置。复用可信脚本，不执行所选仓库的代码；保留身份、未知内容和未受影响文件。写入须经计划、验证、差异确认、冲突复核和可恢复事务。未知环境只读。
6. 重要功能、阶段结束或决策变化，同步更新状态及受影响文档，检查测试证据和暂存范围。仅按授权本地提交；不改共享规范、不自动合并、推送或发布。

## 按需阅读

- [需求与范围](../../docs/bapp-studio/REQUIREMENTS.md) · [设计](../../docs/bapp-studio/DESIGN.md) · [决策](../../docs/bapp-studio/DECISIONS.md)
- [资源审计](../../docs/bapp-studio/RESOURCE_SCHEMA.md) · [兼容提案](../../docs/bapp-studio/COMPATIBILITY.md) · [接口交接](../../docs/bapp-studio/RESOURCE_CHANGELOG.md)
- [阶段与同步](../../docs/bapp-studio/IMPLEMENTATION_PLAN.md) · [测试](../../docs/bapp-studio/TEST_PLAN.md) · [Studio 变更](../../docs/bapp-studio/CHANGELOG.md)
