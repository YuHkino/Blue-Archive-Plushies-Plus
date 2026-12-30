# 1.2.0-beta.2.7 多加载器构建

前置热修 6888036 已核对远端 develop，Git 树 088e8bd 导出构建通过。NeoForge 141、Fabric 63、Python 87，NeoForge 完整性与四语通过。只推送热修。以下工作本地进行，不合并、不发布、不操作其他工作树。

第一批：gradle/targets.json 统一两端工具链、依赖、归档名和存档版本，保留旧 probe 与 blocked ID。Forge 1.20.1 仅规划。

第二批进行中：已接入 Fabric 本体、补齐 format.json、共享历史占位资源生成和角色历史锁。隔离新增角色快照 085024fc，185 项资源，真实双端构建中。

第二批通过：新增 test_independent0 的隔离快照在双端均实际构建，185 项资源字节匹配，原项目历史锁未变。

第三批通过：scripts/build.py --all --voices 成功生成 local-voice01，逐端普通包、含语音包与独立 ZIP，校验双端 623 段和全部哈希。保留各目标 ZIP 便于独立复制。

第四批进行中：目标普通包隔离、元数据、共享资源逐字节、测试资源与录音排除、GameTest 日志与 JEI 环境检查已接入。

第四批通过：新入口两端 --gate full 使用独立暂存工程。NeoForge 无/有 JEI 各 141，Fabric 各 63。92 项脚本通过。gate-fabric、gate-neoforge 和此前语音组的快照摘要同为 71d96707，已复算全部产物哈希。

第四批追加：NeoForge 隔离升级 before、after、restart、next 四次启动各 1 项通过。第五批工作流只允许普通包和核验文件，尚未上传或执行远端任务。

第五批完成：[构建手册](../BUILD_TARGETS.md)、[Studio 接口](../STUDIO_BUILD.md)和 [Actions 配置](../../.github/workflows/build.yml)已落盘。SnakeYAML 解析通过。用 6888036 归档和本轮构建文件在干净目录模拟 CI，双端分别执行 --source 和 --gate plain，141 / 63 通过，ci_plan.verify 对两端普通包及摘要核对通过。干净环境 94 项脚本中 92 通过，2 项无本地 ZIP 跳过，先前本地 92 项含两项 ZIP 均通过，新增 CI 测试后又跑 21 项相关测试全部通过。未在远端或 Linux 执行，未操作 Studio、客户端或玩家世界。

本地副本 71d96707 与 Git 归档 5df382f8 有 102 份 JSON 仅换行符不同，逐一比对语义相同。每组内两端严格匹配各自摘要，未改动摘要规则。local-voice01 普通包与 gate 两端对应普通包逐条比对无差异。外部新增角色仅在临时工程模拟，未改动正式内容与历史锁。

封存范围仅含构建接口、脚本、工作流与对接文档。远端运行结果另记于下一阶段。

首次远端 Actions 52766910872 的内容预检在两个 Java 动作测试中找不到冷缓存依赖。预检任务显式准备 JDK 21、JOML 1.10.5 与 Gson 2.10.1，按本地已验证的 SHA-256 检查。构建任务和游戏代码不变。
