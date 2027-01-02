# 交接索引

1.2 [Beta.3-dev.11 学院扩展](studio-dev11.md) · [Beta.3-dev.10 Studio 接口](studio-dev10.md) · [Beta.3-dev.7 Forge 语音与联动](forge-beta3-dev7.md) · [Beta.3-dev.6 Forge 渲染与动作](forge-beta3-dev6.md) · [Beta.3-dev.5 Forge 夏莱平板](forge-beta3-dev5.md) · [Beta.3-dev.4 Forge 伙伴与交接](forge-beta3-dev4.md) · [Beta.3-dev.3 Forge 缝纫与解锁](forge-beta3-dev3.md) · [Beta.3-dev.2 Forge 普通娃娃](forge-beta3-dev2.md) · [Beta.3-dev.1 Forge 1.21.1](beta3-dev1.md) · [Beta.2.10 公共逻辑收敛](beta2-10.md) · [Beta.2.9 Java 可读性](beta2-9.md) · [Beta.2.7 统一构建](beta2-7.md) · [Beta.2.6 缝纫与邮件](beta2-6.md) · [Beta.2.5 语音字幕](beta2-5.md) · [Beta.2.4 双端公共平板](beta2-4.md) · [Beta.2.2 Fabric 体验对齐](beta2-2.md) · [Beta.2.1 双端对齐与差异清单](beta2-1.md) · [Beta.2 完整测试与 JEI 兼容](beta2-acceptance.md) · [Fabric 第八批功能收敛](fabric-batch8.md) · [Fabric 第七批语音与音乐](fabric-batch7.md) · [Fabric 第六批渲染与动作](fabric-batch6.md) · [Fabric 第五批夏莱平板](fabric-batch5.md) · [Fabric 第四批伙伴与交接](fabric-batch4.md) · [Fabric 前三批](fabric-development.md) · [Fabric 3375bf7 进度与后续适配评估](fabric-3375bf7.md)。

1.1 [可选音乐联动与隔离测试](music-1.1.md)。

Beta.6 [变体解锁与 Studio 对接](beta6.md)。

Beta.5-dev.5 [整合验收与 RC 实测清单](beta5-dev5.md)。

Beta.5-dev.4 [角色生命周期与隔离验收](beta5-dev4.md)。

Beta.5-dev.3 [变体事件编辑与 Studio 交接](beta5-dev3.md)。

Beta.5-dev.2 [发布前收尾、独立语音与变体事件提案](beta5-dev2.md)。

Beta.5-dev.1 [角色内容与构建](beta5-content.md) · Beta.4-dev.3 [变体数据与 Studio 方向](beta4-dev3.md) · Beta.5 [多加载器样例与评估](beta5.md)；Beta.4-dev.2 [静止摆件渲染专项](beta4-render.md)；Beta.4-dev.1 [性能取舍与验收](beta4-triage.md) · [性能评测](beta4-perf.md) · [资源、协议、存档与门禁](beta4.md)；Beta.3-dev.3 [伙伴交互与性能](beta3-dev3.md)；Beta.3-dev.2 [实物解绑与格式 3](beta3-dev2.md)；Beta.3 [身份轻量化](beta3.md)；Beta.2 [五批检查点](beta2.md)。

先读 [当前状态](../DEVELOPMENT_STATUS.md)。这里保留当时证据，文件同日时按版本和 Git 先后判断，不按文件名猜新旧。

**当前功能冻结版**：[0.4.0-beta.5](../DEVELOPMENT_STATUS.md) · [技术整改清单](../BETA_REVIEW.md)。最终 Alpha 记录：[dev.31–32 存档、学生档案、语音与预览（含新会话提示）](2026-12-26-dev32.md)。以下是此前的提交记录。

- 最新：[dev.30 首席伙伴、星标与定位](2026-12-23-dev30.md)。此前为 [dev.29 失物恢复代次保护](2026-12-23-dev29.md)、[dev.28 手动收录](2026-12-23-dev28.md)、[dev.27 伙伴档案、展示框与客户端体验](2026-12-23-dev27.md)、[dev.26.1 整改与 Studio 交接](2026-12-22-dev261.md)及 [dev.22 资源扩展与接手续作](2026-12-22-dev22-resources.md)。dev.16–21 没有逐版报告，以状态页、[资源变更日志](../RESOURCE_CHANGELOG.md)和 `git log --oneline cd5b94c..9ab330c` 为准。
- 历史：[dev.14 主线](2026-12-20-dev14-main.md)、[旧收藏册](2026-12-20-dev14-handbook.md)、[JEI](2026-12-20-dev13-jei.md)、[缝纫与升级](2026-12-20-dev12-sewing-buff-upgrades.md)、[Iris 提交时机](2026-12-20-iris-translucent-ice-flush-timing.md)、[测试包隔离](2026-12-20-test-build-isolation.md)。
- 旧分支建议不再适用。长期保留 main 与 develop，按任务隔离短期分支/工作树，版本以经核实的标签保存。dev.15、dev.18 未形成独立快照；不要伪造。Studio 分支独立管理，另见 [入口](../../AGENTS.md)。

不要求每轮写报告。用户要求、多人交接或复杂中断时可用 `YYYY-MM-DD-主题.md`，写明基线/分支、目标和授权、变更与未提交内容、测试结果和复现方式、风险、阻塞及下一步。不要记录凭据和私人路径。重大接口变化优先复用资源变更日志，引用即可。
