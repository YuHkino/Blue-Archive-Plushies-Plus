# Forge 1.21.1 · 1.2.0-beta.3-dev.2

仅用于开发验证，使用正式命名空间。禁止装入已有玩家世界、与另一个 BAPP 包混装或作为可玩版分发。当前版本独立于现有两个 2.10 完整目标。1.20.1 暂缓。

## 环境与命令

使用 JDK 21、Gradle 8.14.3、ForgeGradle 6.0.54、Forge 52.1.22、官方 1.21.1 映射。[Gradle 8.14.3 二进制分发](https://services.gradle.org/distributions/gradle-8.14.3-bin.zip)的 [SHA-256](https://services.gradle.org/distributions/gradle-8.14.3-bin.zip.sha256) 为 `bd71102213493060956ec229d946beee57158dbd89d0e62b91bca0fa2c5f3531`。将该版本的 bin 放入当前终端 PATH，确认 `gradle --version`。根项目 Wrapper 服务于现有双端，Forge 工程从仓库根目录用独立 Gradle 启动。首次准备依赖需要联网。

```powershell
$env:GRADLE_USER_HOME = Join-Path $PWD '.local/forge-gradle'
gradle -p forge --no-daemon build
gradle -p forge --no-daemon -PforgeGameTests runGameTestServer
```

在 Linux 上先设置 `export GRADLE_USER_HOME="$PWD/.local/forge-gradle"`，后两条命令相同。分别运行构建与测试，勿把两者合在一次调用。`build` 执行 `verifySkeleton`，检查 `forge/build/libs/` 的 JAR、四语、模型贴图、共享类及排除项。启用测试属性时单独合并测试类、正式类及资源的输出目录，关闭 JAR 任务并跳过客户端资源下载。测试批次使用模组 ID，实际日志必须含本轮九项成功标志。服务端测试限定当前命名空间，使用工程自己的 `forge/build/gametest`，不访问启动器和已有世界。核对输出中实际运行及通过的测试数量，不能只看 Gradle 退出状态。

## 普通娃娃验证范围

- [注册入口](src/main/java/dev/bapp/Bapp.java)按公共目录注册 34 款方块及物品。创意栏按生命周期展示。夏莱平板仍为占位物品。未接入生存制作、解锁、伙伴台账、平板 UI、舞蹈、语音及第三方联动。
- [构建文件](build.gradle)复用公共 core、StudentCatalog、RoleLifecycle、CompanionIdentity 和原模型、贴图、语言。物品模型构建时改用对应方块父模型，保留物品视角变换，源资源不变。
- 手持对空长按使用键揉捏。点击完整支撑面或干燥下半砖顶面摆放。主手空时长按已摆放的娃娃，松开回弹。主手空、潜行使用收回原件，副手可持物。头盔槽支持佩戴。
- [方块实体](src/main/java/dev/bapp/PlushEntity.java)保存单件物品及组件。含伙伴身份标记的物品禁止摆放。错配数据不能领取，保留原数据供排查。按压起止时间仅用于同步表现，持有者和按压状态不存盘。按住时每 3 tick 请求续按，9 tick 无续按自动释放。空闲时无需逐只轮询。
- [GameTest](src/gametest/java/dev/bapp/ForgeSmokeTests.java)验证实际服务端及共享规则。客户端使用烘焙模型，手持侧弯先做整体倾斜。尚未对齐完整网格形变与第三人称手持动作。不要跨加载器互换世界。
- [目标规范](../docs/BUILD_TARGETS.md)仍限制 Forge 为 `buildable=false`，现有 CI 和 `scripts/build.py --all` 只构建 NeoForge、Fabric。参见[骨架基线](../docs/handoffs/beta3-dev1.md)与[本轮记录](../docs/handoffs/forge-beta3-dev2.md)。
