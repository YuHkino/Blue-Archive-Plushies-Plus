# 0.4.0-beta.1 技术复审与验收清单

以最终 Alpha `c3d1ab5` 为基线，承接原 dev.33 评审。Beta.1 只改版本元数据与文档，下列项目均未据此视为已修复。仅在隔离世界或完整备份的副本上验证。

Beta.2 勾选表示实现与专项自动回归完成，非实机验收。结果和剩余手测见[专项检查点](handoffs/beta2.md)。

## 范围和结论

对仓库跟踪的 130 个 Java、28 个 Python、4 个 Gradle 脚本、包装脚本及配置共 167 个文本文件做全量静态扫描，按模块复核注册与配置、客户端隔离、交互和渲染、身份及物品消耗、网络字段、存储与线程、资源工具和测试。对高风险分支追踪调用链。不是逐行正确性证明，未审计第三方二进制、其他工作树或本地私有包；自动测试见[当前状态](DEVELOPMENT_STATUS.md#验证与验收)。

## P1 · 正式版前解决

- [x] 01 存档：SaveFormat 只检查已存在字段的类型，CompanionLedger 可将缺失分支读为空。对完整新版台账逐项移除关键字段，要求拒绝覆盖或保留原始隔离数据；兼容旧版迁移。
- [x] 02 身份：DollKind 的异常代次在 Companions 中可被读作零。背包、掉落物、展示框及方块统一区分合法旧版、确认过期与无法判断。后者不能自动清除。
- [x] 03 离线：CompanionPresence.remember 的同号记录以后一次扫描为准。交换背包、末影箱、嵌套容器顺序，验证保留最高可信代次，冲突隔离。
- [x] 04 自定义缝制：SewingCosts 只按物品匹配并直接扣除；默认羊毛和线不受影响。拒绝非空或不可核实的容器，统一预览和批量扣除测试。
- [x] 05 平板：PartnerDelete 拒绝时可能无回复，PartnerPage 等待期间屏蔽退出。增加失败反馈、请求关联和超时核实；不可逆操作不得自动重试。

## P2 · Beta 阶段修复或记录延期依据

- [ ] 01 Registration 与 HandbookItem：凭据一次有效，伙伴分页仍保留旧凭据。测试连续收录、超过 1200 tick、满背包失败后刷新及主页统计。
- [ ] 02 TabletAction：已区分读写并返回限流结果，仍需实机测试进入后立即领取。
- [ ] 03 MailPage：Beta.4 已关联请求与票据，仍需在高延迟联机下验证迟到回复不覆盖选择、草稿或后续页面。
- [x] 04 CompanionLocate：款式 ID 与目录统一限制为 128，往返测试 32、33、128 字符及长维度名。
- [x] 05 voice_library 与 StudentCatalog：工具与运行时均拒绝 206 字符声音路径，上限 192。统一路径、文件大小、继承、空池和布尔类型规则。
- [x] 06 CompanionJournal：[发送与签收实测](handoffs/beta4-perf.md)完成，43/1024 次超过 50 ms。[分段复测](handoffs/beta4-triage.md)中 37 次慢操作均以强刷为主。保留强刷和回读，双人验收复核 tick 耗时。
- [ ] 07 ServiceDesk、CompanionProfiles、ReturnQueue：已测个人首屏排序与台账增长；仍需邮件与归还队列长期负载、容量预警，按实测决定索引策略。
- [ ] 08 CompanionRecovery：不完整离线扫描可能阻塞无关恢复。先提供来源诊断和重扫路径，不能直接放宽保护。

## P3 · 持续维护

- [x] 01 SaveFormat 的 last_writer 读取模组元数据并由 GameTest 对照构建版本。
- [ ] 02 平板提示：验证清除、注销反馈至少显示一个可读周期。
- [ ] 03 AmbientVoices：先确认可播声音与玩家状态，再选定候选和消耗冷却。
- [x] 04 Feedback：整份语音池解析完成后替换，防止异常文件污染部分状态。
- [x] 05 verify_current：把档案、图标、语言和版本的成品比对固化为测试。
- [x] 06 构建：统一普通、JEI、资源和兼容门禁。verify.py 等使用 assert，运行校验时不得启用 Python 优化模式。
- [ ] 07 维护：优先统一身份判定和请求状态；不为拆分类而改写既有存档或接口。

## 复审补充

- [ ] 规则待确认：关闭 allowCompanionRegistration 后，SewingMenu 和 Registration 会限制新登记；PlushBlock 与 FramePlacement 的创造模式副本分离仍可由 Companions.separate 为已登记伙伴的副本创建新档案。需先确认是否保留例外，再分别测试方块和展示框。不能直接取消编号分离。
- [x] 文档：补齐 partnerSerialDisplay、companionLocateEffect、companionLocateHud；明确羁绊印章目标、SERVER 与 COMMON 配置范围和语音来源边界。详见[玩家指南](PLAYER_GUIDE.md)及[致谢](../CREDITS.md)。

进入正式版前还需完整客户端和多人验收（缩放、档案滚动与裁剪、领取结果、定位、动作、光影、无录音回退）、备份恢复演练和分发范围确认。Studio 往返未联调，本清单不授权修改其他工作树。
