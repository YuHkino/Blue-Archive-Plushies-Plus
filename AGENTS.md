# BAPP 开发入口

Blue Archive Plushies Plus 是休闲收藏与陪伴 Mod。优先保证 Minecraft 1.21.1、NeoForge、Java 21 的功能完整、存档安全与开发效率。此文件适用于本体仓库，不授权操作其他工作树。

## 接手、换模型或上下文丢失时

1. 先运行 `git status -sb`、`git rev-parse HEAD`、`git worktree list`，检查根目录及目标路径适用的 AGENTS.md。确认工作树、分支和未提交改动的归属。
2. 读 [当前状态](docs/DEVELOPMENT_STATUS.md) 和 [交接索引](docs/handoffs/README.md) 指向的相关记录，按下表补读专题。用 `git log -5 --oneline --decorate`、差异、源码及测试核对。恢复目标、授权范围、已完成项、阻塞和下一步后再动手。
3. 代码说明现状，确认过的需求说明目标，旧交接只说明当时。若冲突，记录差异、核对历史；涉及设计取舍先问用户，不凭聊天记忆覆盖任何一方。评估、诊断不等于获准实装。

| 任务 | 必读 |
|---|---|
| 玩法、设计、排期 | [玩家指南](README.md)、[机制](docs/mechanics.md)、[升级](docs/buff-upgrades.md)、[决策](docs/DECISIONS.md)、[路线图](docs/ROADMAP.md) |
| 代码、移植、联机、渲染 | [架构](docs/ARCHITECTURE.md)、[兼容性](docs/COMPATIBILITY.md)、[构建与测试](docs/development.md) |
| 角色、资源、语音、Studio 协作 | [现行接口](docs/RESOURCE_CONTRACT.md)、[接口变更](docs/RESOURCE_CHANGELOG.md)、[来源与限制](CREDITS.md) |

## 工作边界

- 默认从 `develop` 开发，`main` 为验收基线。先保护他人改动，按任务暂存。只在授权范围提交；推送、发布、合并、删分支/标签、改写历史、清理文件或存档须明确许可，重大操作先备份并验证。上次授权不自动延续。
- Studio 在 `feature/bapp-studio` 独立工作树。不得写入其他工作树、擅自切换或合并其分支。通过本仓库文档提交及提交号协调，不依赖 Studio 构建或运行。
- 延续现有代码风格，通用算法与平台接入分开。适合维护者编辑的内容优先数据驱动，不把所有逻辑配置化。保留 ID、存档、资源路径与语义；破坏性变更须先确认并给迁移与回退方案。不为未来移植、系列化或工具提前大改。新功能与视觉方案先评估，按用户确认的范围实现。
- 默认只做自动测试；不启动游戏客户端，不改 PCL、实例或玩家存档。按影响运行构建、GameTest（含/不含 JEI）、资源校验；视觉体验由用户验收。文档任务检查链接、事实及差异即可。报告实测、未测及失败项，不将构建成功写成视觉通过。
- 不出售或冒认素材，不把原包、录音、本地含语音包、缓存或私人路径提交/发布。公开分发须先确认权利与用户授权。玩家可见文本同步中英日韩，字幕亦同。
- 每阶段结束遵循[状态维护清单](docs/DEVELOPMENT_STATUS.md#维护清单)，同步受影响文档。重大资源变化另给 Studio 适配说明；不要求每轮写交接。
