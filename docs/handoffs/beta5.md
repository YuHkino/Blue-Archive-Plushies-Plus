# Beta.5 · 多加载器可行性验证（非移植版）

## 1. 依赖盘点

develop 076e032 + Beta.4-dev.2 工作区，起点 100 个跟踪文件变化和 14 个未跟踪文件。仅隔离样例；NeoForge 正式构建、版本、资源和存档不动。

- common 10 个 Java 文件，无 Minecraft 或 NeoForge 引用，可直接验证 Press、Dance 等纯规则。两个源目录目前同编译，非独立公共模块。
- neoforge 排除 test 后 94 个（基础目录 63、客户端 24、JEI 5、Mixin 2），其中 91 引用 Minecraft，35 引用 NeoForge，27 引用 MC 客户端，4 直接引用 JEI，统计有交叉。Beta.2 的 96 个与 3 个 Mixin 是历史值。
- 10 个文件接入 RegisterPayloadHandlersEvent。Patterns、DropTracker、CompanionPresence 依赖 getPersistentData；玩家、掉落物和展示框的持久化、死亡复制、卸载与回收须分别验证。不能仅替换 import。高风险另有交接原子性、模型注入、平台界面与 JEI。
- 最小样例只验证一款、注册、配方、摆放、交互与状态存取；不用完整伙伴台账，不承诺三端互连或旧世界直接互换。

## 2. 隔离工程

scripts/loader-probe 下两套独立 settings 和 build，根工程不 include，不引入 Studio。Gradle 用户目录 .local/beta5-gradle。Fabric Loom 1.14.10 / Loader 0.18.4 / API 0.116.19+1.21.1 用 Gradle 9.2.1；Forge 52.1.22 / ForgeGradle 7.0.42 拒绝 9.2.1，独立准备官方 9.3.1 并核对 SHA-256。Forge 映射辅助任务另需 Java 8，在 .local 内使用校验过的 Zulu 8，Mavenizer 另选 JDK 25，模组目标均为 Java 21。遇到网络重置与 Loom 解包失败，重试后两端均取得映射。构建结果待核实。

Fabric 空入口工程 build 成功，remapJar 1522 字节（非玩法验证）。Forge 经获取 JDK 8 后进入 modifyAccess，ZipFS 报只读错误，未通过，保留失败日志；核对后重试。开始第三批共享样例，不将空入口包当作有效适配。

## 3. 纵向验证

Fabric 0.18.4 / API 0.116.19+1.21.1、Minecraft 1.21.1、Java 21：build 与 runGametest 成功，开发环境日志含 bapp_probe 0.1.0、BAPP_PROBE_PASS、All 1 required tests passed。成品 114329 字节，含本体日奈方块模型、贴图以及 common 的 Press/Squeeze。首次空测试目录未有 server.properties，框架随后正常启动；未启动普通游戏客户端或接受 EULA。

- 服务器加载注册表，用测试专用白羊毛 + 线无序配方匹配并合成，模拟玩家通过 BlockItem 在石块上摆放并消耗物品，交互切换 pressed，验证共用按压计算，写出并回读压缩 NBT（本次 78 字节），恢复后交互释放。
- 样例是隔离命名空间的普通方块，非缝纫台、伙伴或完整模型渲染。GameTest 使用开发类路径，JAR 仅检查打包内容。未验证发行包安装、世界重启、转赠、档案、实体存储、网络、JEI 或客户端。
- Forge modifyAccess 两次 ZipFS 只读失败，发生于编译 Mod 前，不能据此断定 Forge 不支持本项目。

- Forge 官方 52.1.22 universal、FML、EventBus 6.2.33 等配合官方命名的 1.21.1 游戏类通过 compileJava，生成 ForgeProbe、ForgeTests、DollProbe。发现并修正 Forge 的 GameTestDontPrefix 注解差异；排除了带 Fabric API 接口注入的项目级游戏 JAR。此为签名检查，不应用 Forge 补丁，不代表映射打包或 GameTest 运行。重试完整构建前须在可写的独立开发环境解决 modifyAccess.log 中的 ZipFileSystem.checkWritable 错误，不能用另一加载器的包替代。
- 两个本体夹具原会递归复制 scripts 下新增的约 109 MB 本地样例与构建输出；现只排除 loader-probe，check_isolation.py 模拟复制测试两项通过。未改本体 src、Gradle、模组版本、玩家世界或 Studio。

## 4. 同步维护成本

本次共享示例逻辑 75 行、直接复用两项 common 规则，Fabric 入口与测试 24 行、Forge 30 行。简单物品与方块可以共用逻辑；不能按样例比例推算全量移植工时。冷环境 Fabric 配置成功一轮 6m25s、后续样例 build + 开发服测试 1m29s；Forge 工具准备失败，不估算完整流水线时长。

|工作|一次维护|各端重复成本|
|---|---|---|
|内容|款式 ID、原始模型贴图、四语、纯规则与样例数据|每端资源打包、模型渲染和输入验收|
|核心功能|交接不变量、消息语义、格式版本，不能误当成已有公共实现|注册、菜单、网络、生命周期、持久化、容器与 JEI 各 3 套接入|
|每次候选|同一源码与版本，独立 JAR|从本体 2 组变成至少 6 组无/有 JEI 自动测试，再加 3 组本端客户端/专服、重启、回退及光影测试|

建议先以普通摆件为界，不抽统一平台框架。下次评估需补足两端同一条真实缝纫 → 伙伴登记 → 交接 → 重启 → 找回，以及资源重载和按压同步，再记录维护耗时。

## 5. 结论

**NeoForge 继续 RC 前验收。Fabric 最小服务端链路可行；Forge 仅签名通过，完整工具链受阻。暂不全面移植，不承诺同步发版。** Beta.5 是评估专项名，不是新本体包。先在隔离环境打通 Forge 样例；若要扩大玩法验证，优先已有可运行证据的 Fabric。三端连续两个候选通过[兼容矩阵](../COMPATIBILITY.md#三加载器同步更新评估)后再决策。客户端、发行包、存档互通、跨端联机均未验证。

[独立工程与命令](../../scripts/loader-probe/README.md) · [Forge 1.21.1](https://files.minecraftforge.net/net/minecraftforge/forge/index_1.21.1.html) · [Fabric 开发入口](https://fabricmc.net/develop/)。当前全部改动仅在工作区。
