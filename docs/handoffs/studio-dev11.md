# 1.2.0-beta.3-dev.11 · MR-12 学院数据驱动化

1. [可选资源模块](../STUDIO_ACADEMIES.md)已确定，原清单不强制升级，内置五个学院从同一份资源读取。
2. 三端共享 TabletAcademies 和名册。扩展从类路径一次读取，变体按基础款筛选。Fabric、Forge 资源白名单已补充。
3. 学院按钮保留原左右键，箭头展开列表并支持滚轮、方向键、确认和取消。学生详情复用翻译键。
4. 接入 capabilities、inspect、双向转换、check --json、分配清除和四语检查。改名时 role_editor.py diff 也能定位继承该院的变体。
5. 三端扩展构建及专服通过。Forge 原始快照曾被 verifySkeleton 误判缺少可选文件，已改为仅在源目录存在扩展时加入打包与校验列表。修复后两种 Forge 包均通过，旧快照三端复测通过。

## 隔离验证

- 基线 develop b543de7。以下数据来自含本地 Forge dev.8 的开发工作区。封存只包含学院相关改动，独立的 Forge dev.8 和 dev.9 诊断不随本次提交。专项只改本体。发行包版本、注册 ID、历史锁、存档和网络均未改动。
- 扩展测试使用 scripts/test_academies.py 的 fixture，在副本内把日奈、小雪分配给测试学院 trinity，Beena 和小雪变体跟随。另有 10 个占位学院，含全部筛选共 17 项。正式内容未新增学院或更改归属，测试包不可分发。
- 本地 .local/dev11/dual.log 的 NeoForge 普通与 JEI 各 141/141，Fabric 各 63/63。Forge 独立工程无 JEI 56/56，日志确认 hina trinity。三端 JAR 校验均含四语译名、归属、清单和新菜单类。
- dev.10 原快照摘要 5df382f81657fb95e85782754013a4103bb4642273532321a7b272b989b60369。无 JEI 专服 NeoForge 141/141、Fabric 63/63、Forge 56/56。Forge 日志为 hina gehenna。原始与扩展快照双端检查 SHA256SUMS，三端核对包内必需定义、扩展文件有无及归属内容。原始内容本地包在 test-builds/1.2.0-beta.2.10/dev11-original 与 .local/dev11/forge-original/forge/build/libs 中。
- 公开脚本 112/112、Spotless 通过。测试用真实 Java 读取器和菜单逻辑配合模拟输入与绘制对象，覆盖 6 项和 17 项的循环、滚动、确认、取消和悬停。未启动游戏客户端、未联调 Studio，实机验收按[清单](../STUDIO_ACADEMIES.md#游戏内验收)执行。
