# 1.2.0-beta.3-dev.10 · Studio 接口进度

1. capabilities 复用资源规则、历史锁和构建注册表，完整目标仍只有 NeoForge 和 Fabric。保留现有三端运行版本号。
2. 内容原有 13 项测试通过。加入 PNG 校验、三项公共键与 check --json。
3. review 增加差异及双摘要，approve 重新计算并生成独立候选目录，不覆盖仓库锁。
4. Wrapper SHA-256、按目标启用的严格依赖校验、环境记录和失败日志已接入。映射 JAR 在沙箱写入失败后用隔离项目重试。
5. 35 款样例三端目录测试通过。语音 library 仅允许档案引用的声音，保留原有四个直接事件。手动工作流支持明确指定同仓库内容提交与摘要。

## 本地验收

基线 develop 903b9fc，本次仅封存工具和目录测试改动。下述三端样例验证在包含本地 dev.8 改动的工作区进行，dev.8、dev.9 等独立改动不随本次提交。对接步骤见 [Studio 构建接口](../STUDIO_BUILD.md)。正式目录及历史锁仍为 34 款。专项编号只标识工具版本，NeoForge 和 Fabric 保留 beta.2.10，Forge 保留 beta.3-dev.8。没有调整运行时玩法或存档协议。

- Python 公开门禁 105/105，无跳过。Spotless、工作流 YAML 解析、链接和差异检查通过。包含失败报告、归档不误删公共键、压缩贴图、四语漏键、独立语音池、远端快照摘要不符拒绝等回归。
- 在 .local/dev10/ 中复制白子为 test_new。原锁拒绝打包，review 只列新款，approve 在新目录生成的锁与隔离工程一致。仅在测试工程使用该锁。首次 Forge 发现缺失基础档案，补齐后重测，并在 --ready 和带 GameTest 的构建中提前检查。
- .local/dev10/complete 快照摘要 b077b56164c8e397340f9a1a437f7b228ffd5ccf233d199b9a6a744688c20a1e。NeoForge 无 JEI / 有 JEI 各 141/141，Fabric 各 63/63。两端启用 --verified，独立核对报告、快照摘要、产物白名单及 SHA256SUMS。详见 neo-complete.log、fab5.log。
- Forge 1.21.1 独立开发工程构建通过。补齐档案后严格依赖校验下无 JEI 运行 56/56，日志覆盖 35 个 ID，见 fgt2.log。该端不在 --all 内，本轮未重跑 Forge 的 JEI 组合。
- Fabric 初次严格检查拒绝 Loom 重新生成的 51 个副本。仅豁免重映射组并重新验证，原始 Fabric API 仍有校验值。依赖清单来自 Windows 开发缓存，尚待跨平台和独立来源复核。工作流不默认启用 --verified。
- 未运行远端 Actions、客户端、多人和完整私有门禁。未修改 Studio 工作树。后续仅在获得授权后验证远端。
