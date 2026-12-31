# Forge 1.21.1 · 1.2.0-beta.3-dev.1

仅用于开发验证，使用正式命名空间。禁止装入已有玩家世界、与另一个 BAPP 包混装或作为可玩版分发。当前版本独立于现有两个 2.10 完整目标。1.20.1 暂缓。

## 环境与命令

使用 JDK 21、Gradle 8.14.3、ForgeGradle 6.0.54、Forge 52.1.22、官方 1.21.1 映射。[Gradle 8.14.3 二进制分发](https://services.gradle.org/distributions/gradle-8.14.3-bin.zip)的 [SHA-256](https://services.gradle.org/distributions/gradle-8.14.3-bin.zip.sha256) 为 `bd71102213493060956ec229d946beee57158dbd89d0e62b91bca0fa2c5f3531`。将该版本的 bin 放入当前终端 PATH，确认 `gradle --version`。根项目 Wrapper 服务于现有双端，Forge 工程从仓库根目录用独立 Gradle 启动。首次准备依赖需要联网。

```powershell
$env:GRADLE_USER_HOME = Join-Path $PWD '.local/forge-gradle'
gradle -p forge --no-daemon build
gradle -p forge --no-daemon -PforgeGameTests runGameTestServer
```

在 Linux 上先设置 `export GRADLE_USER_HOME="$PWD/.local/forge-gradle"`，后两条命令相同。分别运行构建与测试，勿把两者合在一次调用。`build` 执行 `verifySkeleton`，检查 `forge/build/libs/` 的 JAR、四语、模型贴图、共享类及排除项。启用测试属性时单独合并测试类、正式类及资源的输出目录，关闭 JAR 任务并跳过客户端资源下载。测试批次使用模组 ID，实际日志必须含本轮四项成功标志。服务端测试限定当前命名空间，使用工程自己的 `forge/build/gametest`，不访问启动器和已有世界。核对输出中实际运行及通过的测试数量，不能只看 Gradle 退出状态。

## 边界

- [入口](src/main/java/dev/bapp/Bapp.java)以 Forge 事件总线注册日奈方块、同名方块物品和夏莱平板。日奈使用静态模型。未接入完整碰撞、动作、音频、平板界面、合成或网络。
- [构建文件](build.gradle)引用整个纯 Java core 和同版 `StudentCatalog`、`CompanionIdentity`。原资源按白名单复制。仅物品渲染入口使用本地父模型，避免依赖尚未移植的自定义渲染器。
- [GameTest](src/gametest/java/dev/bapp/ForgeSmokeTests.java)覆盖注册放置、物品组件保存还原、绑定与按压算法、日奈档案读取。组件往返不能证明台账恢复、身份唯一性或跨加载器存档兼容。
- 完整构建接口返回 `buildable=false`。`scripts/build.py --all` 和现有 CI 仍只构建 NeoForge 和 Fabric。接入条件见[目标规范](../docs/BUILD_TARGETS.md)，本地实测见[阶段记录](../docs/handoffs/beta3-dev1.md)。
