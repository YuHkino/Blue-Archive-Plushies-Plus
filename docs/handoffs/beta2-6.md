# 1.2.0-beta.2.6 缝纫与邮件

以未提交的 Beta.2.5 工作区为基础，已校验备份。共用原 NeoForge 缝纫面板与交互，保留各端菜单、价格、配方及权限。修复空邮箱分栏及历史入口。

## 交互与边界 / Interaction and scope

- 两端 [SewingPanel](../../common/minecraft-1.21.1/src/main/java/dev/bapp/client/SewingPanel.java) 使用原 NeoForge 274 × 222 蓝白布局。每页 18 款，滚轮或箭头翻页，选中后再点学习或缝制。工作槽放入可升级伙伴后切换为 14 个效果与充能操作。Fabric 的副手槽仍为 37，新增独立短标签。服务端处理、配方消耗、槽位编号、存档及网络包不变。
- [MailPage](../../common/minecraft-1.21.1/src/main/java/dev/bapp/client/MailPage.java) 空页使用完整单栏卡片与现有邮件图标，区分加载、无邮件和无历史。Fabric 顶栏分开显示待处理、赠送记录、已寄出和赠送娃娃，刷新保留筛选。去向异常时才提示联系管理员。正在等待写操作时拦截重复点击，超时关闭并提示重新核对。新增文本已同步中英日韩。
- Both loaders use the same sewing panel. Select a design before confirming production. Fabric keeps its dedicated offhand slot, registration and JEI previews. Empty mailboxes and empty gift histories show distinct actions.

## 验证 / Verification

Java 21 双端离线构建正常。无 JEI 和有 JEI 的两轮各通过 NeoForge 141 项、Fabric 62 项。87 项脚本通过。覆盖 18 款翻页边界、最多 1000 款索引、Fabric 38 槽布局、邮箱空页点击、记录筛选与刷新。普通包完整性和四语检查通过，两份本地含语音版各校验 623 段录音。未启动客户端。

- [ ] 原截图的 GUI 比例和 JEI 侧栏下检查标题、头像、材料数量、工作槽与副手，测试 Shift 快移和 JEI 预选。
- [ ] 验证选款不扣费，确认后才学习或制作。切换普通与伙伴，核对数量、增益、充能。
- [ ] 分别检查无记录、等待、已寄出、正常来信和异常状态。双人对寄、撤回与签收，确认不会重复领取。

## Fabric 副手升级入口热修

副手收录后原先仍停留在制作页。新增四语「放入升级」按钮和工作槽提示，使用原版快移进入能力与守护页，不自动登记、不自动购买。保留原版本号与协议。新增星野收录、快移、安装、免费重装和关窗返还测试，创造与生存均覆盖。Fabric 有、无 JEI 各通过 63 项，本地 bufffixfabric 含语音包已校验。仍需实机确认按钮显示和点击。

## Fabric 清除个人档案后列表残留

修复前两项测试复现清除回包仍有记录、33 条清除一条后仍有第二页。主页、伙伴列表统一按请求玩家的 erasedFor 标记过滤，先过滤再搜索、排序和分页，保留登记和实物。已覆盖副手携带、音乐、编号搜索、主动拥抱重建。Fabric 有、无 JEI 各 63 项通过。profilefixfabric 含语音测试包包含前一项缝纫机修复，实机显示待验。
