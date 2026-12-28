# Fabric 1.21.1 接手记录

本体基于 develop `114be16`。从 [3375bf7](fabric-3375bf7.md) 导入独立 Fabric 工程，前三批封存为 `1.2.0-beta.2-dev.1` 开发检查点。两端沿用根版本，Fabric 仍附加 +fabric.experimental。下文第三批包摘要属于改版本前的测试包。

## 第一步 · 共享 1.21.1 实现

`common/src/main/java` 继续只放纯逻辑。`common/minecraft-1.21.1/src/main/java` 由 NeoForge 和 Fabric 各自编译，含角色生命周期、缝纫台、材料分配及编码、变体解析与条件判断。平台仍提供方块实体、玩家附件、容器检查、菜单和网络封装。Forge 1.20.1 不直接继承 1.21.1 的组件或网络接口。

## 第二步 · Fabric 目录、缝纫与解锁

按角色 ID 和目录顺序校验菜单，服务端发送已解析的材料快照，客户端不决定成本。旧菜单在价格表重载后失效。目录按行滚动，每个操作映射回完整目录索引。变体同时识别 buffs 中的 variants 和 student，保留原有玩家附件键。具体支持范围见 [Fabric 工程说明](../../fabric/README.md)。

## 前两批自动验证

- Java 21、MC 1.21.1，根工程 `python -B scripts/quality_gate.py` 通过。Python 81 项，NeoForge 不带及带 JEI 各 141 项，普通包校验和角色目录四阶段重启通过。
- Fabric Loom 在受限环境遇到只读文件系统错误。使用本地依赖缓存重试 `gradlew.bat --offline -p fabric build runGametest`，11 项服务端测试通过。新增滚动目录计算、材料包往返与目录不匹配拒绝、v2 组合和 v3 移动竹筏条件等检查。
- 另在隔离副本临时增加 3 款活动、1 款隐藏和 1 款退役数据，变体解锁表升至 v3，给第 37 款指定 5 张纸和 2 根羽毛。服务端验证隐藏和退役项不占目录，最后一行索引能学习和缝制第 37 款，扣料正确。通过 student 关联的两款分别用松手揉捏、音乐与副手地图组合解锁。未把临时数据写入正式资源。
- 本地 Fabric 实验包沿用 `1.1.0-beta.3+fabric.experimental`，34 款、四语和共享规则文件核对通过，含 CREDITS，无测试入口、测试类、内嵌模组或 OGG。没有随版本号继承 NeoForge 第三方音乐适配。

## 第三批 · 身份、台账与存档安全

- [CompanionIdentity](../../common/minecraft-1.21.1/src/main/java/dev/bapp/CompanionIdentity.java) 从 NeoForge 提取原有字段读写约定、编号结构检查、不可堆叠及耐火保护、七位显示码、登记行创建与匹配。NeoForge 台账结构和物品键不变，启动时增加 Fabric 存档标记拦截。
- [FabricPartners](../../fabric/src/main/java/dev/bapp/FabricPartners.java) 只接受主动登记。默认普通缝制不编号。缝纫台支持伙伴缝制和副手拆一登记，保留自定义名称。由服务端校验纸样、位置、库存、支付方案和登记条件。登记人与当前携带者分别判断，转手不自动变更登记。
- [FabricLedger](../../fabric/src/main/java/dev/bapp/FabricLedger.java) 由主世界 SavedData 管理。独立格式 1，记录写入版本、世界标记、角色历史、identities、anchors 和 quarantine。保存使用同目录临时文件及原子替换。启动检查世界标记、格式、迁移状态、角色历史、登记与摆放关系，禁止用空数据覆盖无法解析的存档。完整备份与入口见 [Fabric 指南](../../fabric/README.md#伙伴登记与存档)。
- 方块实体保存原物品，客户端更新只含动画时钟。摆放校验当前在线玩家直接库存、菜单光标及已登记位置。创造模式摆放也消耗原件。匹配的位置才能解除摆放记录。无法解析或身份冲突的摆件不产生普通替代品，被移除时保留异常载荷用于排查。
- 首轮回归发现用命令放置的普通摆件没有物品载荷，导致按压失败。已恢复新建普通摆件的默认物品，位置有登记的情况仍须通过身份校验。

### 第三批验证

- Fabric 17 项 GameTest 通过，包括材料不足、满背包、副手拆分、伪造登记人、重复编号、跨维度共享、生存和创造摆放、收回、掉落、位置落盘、异常载荷保留和损坏台账保护。在同一隔离测试目录连续执行两次 `gradlew.bat -p fabric runGametest`，第二次日志须出现 `BAPP Fabric verified previous process identity`。本轮已核对跨进程读回，不等同于真实玩家登录或区块跨重启实测。
- NeoForge 运行 `python -B scripts/quality_gate.py`，Python 81 项，无 JEI 与含 JEI 各 141 项，包体检查和目录变更前后四次启动全部通过。
- 故障启动试验使用独立源码与世界副本，保留有效台账并替换测试副本的世界标记。服务端在 preflight 阶段以 world marker mismatch 拒绝启动，进程按预期非零退出，原台账 SHA-256 不变。
- 已核对 Fabric 包内共享身份类、四语键、署名和测试代码排除，NeoForge 包内无 Fabric 入口或实现。第三批本地 Fabric 包 SHA-256 为 `8391ec1fe5eb701eb93f218cc1de4451d63a922ef94ac41149e95b3bde87b416`。
- 仅隔离新世界。未扫描离线玩家、未加载容器或第三方库存，不承诺消除所有复制品。台账替换不提供玩家与区块跨文件事务，台账与世界标记同时丢失时无法仅靠文件判断旧世界。未运行客户端、真实双人联机或断电测试。个人羁绊、平板、正式转赠、遗失找回与服务台交接日志留待后续批次。
