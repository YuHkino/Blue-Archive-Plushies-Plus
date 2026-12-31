# Forge 1.21.1 开发骨架 · 1.2.0-beta.3-dev.1

2.10 封存于 develop 3c4de6885f82457dc38dce5b74acca9c0353c318。Git 树 f3c49718d99a83afe1fac1f9651b9550c968c86d 干净导出后复用依赖缓存，NeoForge 与 Fabric 有无 JEI 分别各 141、63 项通过，Spotless 通过，脚本 96 通过、2 个可选原始 ZIP 用例跳过。与同快照工作区包相比仅 5 个模型 JSON 的行尾不同。其他文档改动未纳入。

Forge 仅本地隔离验证。暂不改三端正式构建矩阵，不公开发布，不使用现有存档。用户明确优先 1.21.1，1.20.1 暂缓，仅在忽略目录做过下载准备。旧 loader-probe 针对 1.21.1，有签名编译证据，完整构建曾受 ZipFS 只读阻塞。

第一批。锁定 Java 21、Minecraft 1.21.1、Forge 52.1.22，独立 forge 工程和缓存。沿用旧探针版本先实测 ForgeGradle，根工程不 include。

第二批。ForgeGradle 7 复现 modifyAccess 失败。相同目录 Java 8 ZipFS 新建归档后只读，Java 21 正常。改用 ForgeGradle 6.0.54、Gradle 8.14.3 独立构建，空工程配置成功。接入公共 core、StudentCatalog、CompanionIdentity，注册 hina 与 schale_tablet。

第三批。Forge 目标标为 skeleton，完整构建仍只允许现有双端。共用四语、平板模型和贴图、日奈方块模型及档案。新增四个专服测试，尚待运行。2.10 远端 Actions 52908341159 通过。

第四批进行中。Java 21 通过映射、补丁及首次构建。首次专服类和资源目录分离导致无法发现入口，合并后已加载。Forge 52 按 batch 过滤，用命名空间显式设置批次，停用专服不需要的客户端资源下载。新增实际成功日志和执行超时检查，避免仅依据进程退出码。

第四批完成。Forge 52.1.22 专用 GameTest 服务器实际加载 BAPP，4/4 通过。第五批使用 2.10 干净导出源码叠加仅九个 Forge 文件验证首次普通构建及隔离测试。

第五批完成。使用独立缓存、Gradle 8.14.3 和 JDK 21，在 2.10 源码归档中仅叠加 forge 工程，离线 build 与 verifySkeleton 成功，隔离 GameTest 再次 4/4。检查包内元数据和资源，无测试类、测试结构、语音或其他加载器描述。干净副本本次 JAR 为 225532 字节，SHA-256 为 9e23b99b3ec2360d50de32c94d2a83991fbcd131432f25fb9d48e8daea1e1134。该值只标识本次构建。首次准备依赖已联网，未验证完全空缓存的离线安装。

本地 98 项脚本与 Spotless 通过。双端源码、资源、根构建、版本和 Wrapper 与 3c4de68 一致。改动仅涉及独立骨架、目标描述、非完整目标拒绝测试、格式范围和文档。双端游戏测试沿用 2.10 的干净源码结果。2.10 [远端构建](https://github.com/YuHkino/Blue-Archive-Plushies-Plus/actions/runs/52908341159)通过。

## 限制和下一批

- [工程和命令](../../forge/README.md)。构建出现 CompanionIdentity 已弃用 API 及 Gradle 未来版本兼容性提示，暂不为此改动公共行为或升级插件。
- 未启动客户端、未在生产加载器安装成品、未测真人联机。不能用此包打开现有世界。没有伙伴台账、完整交互、配方同步或完整视觉表现，不能视为玩家版。
- 后续先完成单款角色获取、摆放和收回，验证组件无损后再扩展更多角色。完整功能验收前保持统一构建接口关闭。
