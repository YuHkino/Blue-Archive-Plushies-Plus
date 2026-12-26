# BAPP loader probes — not distribution artifacts

仅用于 Beta.5 技术验证。两个独立工程都使用 `bapp_probe`，不是 BAPP 正式包，不要同时安装、投入玩家世界或发布。构建输出、依赖缓存和 GameTest 世界不纳入版本管理。

在仓库根目录使用独立的绝对 GRADLE_USER_HOME（本次为 .local/beta5-gradle），不要改 NeoForge wrapper。首次需联网。JDK 21 编译，Forge 工具链另用 JDK 25 和 JDK 8；为 Mavenizer 设置 JDK_JAVA_OPTIONS=-Dorg.gradle.java.installations.fromEnv=JAVA8_HOME 和对应 JAVA8_HOME，仅限测试进程。

|样例|Gradle|命令（替换为对应版本的 gradle）|
|---|---|---|
|Forge|9.3.1| `gradle -p scripts/loader-probe/forge build runGameTestServer` |
|Fabric|9.2.1| `gradle -p scripts/loader-probe/fabric build runGametest` |

不要运行 client/server 任务。仅成功构建不代表游戏已加载；查验各自 run/logs/latest.log 中的测试结果、标记与版本。实测和限制见[交接](../../docs/handoffs/beta5.md)。

### Forge 编译诊断（不替代 ForgeGradle）

先用 Gradle 9.2.1 在同一隔离缓存运行 `gradle -p scripts/loader-probe/fabric namedClasspath`，再运行 `gradle -p scripts/loader-probe/forge-api compileJava`。诊断工程用 Loom 缓存中未经 Fabric API 注入的官方命名游戏类和官方 Forge universal / FML 等签名编译同一份源码，不应用 Forge 补丁，不打包、不运行。必须只有一套匹配的 1.21.1 命名缓存。named.txt 含本地绝对路径，留在忽略的 build/ 中。
