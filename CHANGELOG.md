# BAPP 版本记录

## 1.0.0-rc.1 — Release candidate / 公开候选版

- First public candidate for Minecraft Java 1.21.1, NeoForge 21.1.268 and Java 21. The regular JAR includes 34 designs and four languages, with no character voice recordings. Install the same build on both ends.
- 首个公开候选版，沿用 Beta.6 的玩法、角色、网络协议和存档格式。仅发布普通版。请先备份，使用新世界或格式 3 的独立副本。Beta.1 格式 2 台账不能直接升级。实机和多人验收尚未完成。
- The first stable release is planned as 1.0.0. Test with a new world or a backed-up schema-3 copy. Beta.1 schema-2 ledgers cannot be upgraded directly. Client and multiplayer acceptance is pending.

## 0.4.0-beta.6 — Variant events / 变体事件封存

- `v0.4.0-beta.6` · b5f20e6. Optional v3 unlock rules support 31 actions and 22 filters. The eight built-in rules remain unchanged.
- 新增[变体事件与 Studio 对接](docs/STUDIO_UNLOCKS.md)，保留 v1/v2 和已有纸样进度。

## 0.4.0-beta.5 — 功能冻结 / Feature freeze · Unreleased

- 冻结 34 款娃娃及 8 款变体的默认规则，后续以缺陷修复和 [RC 验收](docs/handoffs/beta5-dev5.md)为主。 / The 34 designs and eight default variant rules are frozen. Work now focuses on fixes and RC testing.
- 仅限 Minecraft 1.21.1 NeoForge 内部测试。请使用新世界或格式 3 的隔离副本，先完整备份。 / Internal testing on Minecraft 1.21.1 NeoForge only. Back up first and use a fresh world or isolated schema-3 copy.

## 0.4.0-beta.5-dev.5 — 整合验收，未发布 / Unreleased

- [本地构建](docs/development.md#local-integration-build)：普通 JAR 可单独构建；可选内置语音 JAR、独立 ZIP、兼容性清单与 SHA-256。 / Build the regular JAR independently or add a local voiced JAR and voice ZIP. Both modes include a manifest and checksums.
- 新增角色编辑与事件联合往返测试，提高回归门槛。未新增加载器、未更改玩法或存档格式。 / Tested lifecycle and event edits together and raised regression thresholds. No new loader, gameplay or save format changes.

## 0.4.0-beta.5-dev.4 — 角色维护，未发布 / Unreleased

- [角色编辑与依赖检查](docs/STUDIO_LIFECYCLE.md)：预览修改、隐藏、恢复、退役与封存。现有 34 款保持开放。 / Preview edits, hiding, restoration, retirement and archival with dependency checks. All 34 designs remain active.

## 0.4.0-beta.5-dev.3 — 变体事件编辑，未发布 / Unreleased

- [规则编辑器](docs/handoffs/beta5-dev3.md)：支持组合按压条件及四语提示，保留八款原规则。 / Added a CLI editor and optional all/any press conditions with localized hints. The eight original rules remain unchanged.

## 0.4.0-beta.5-dev.2 — 发布前收尾，未发布 / Unreleased

- 修正自动语音无可用事件时的选择与冷却；补充创造模式登记关闭、格式 3 兼容测试。 / Fixed automatic voice eligibility and cooldowns; added creative registration and schema 3 regression checks.
- 可单独生成本地语音资源 ZIP，普通 JAR 不含录音。 / Optional local voice ZIP generation; regular builds stay voice-free.

## 0.4.0-beta.5-dev.1 — 内容协议，未发布 / Unreleased

- 学生档案移除日语 CV 一栏。语音、字幕和署名不变。 / Removed the JP voice actor row from profiles. Audio, captions and credits are unchanged.
- 新增[角色内容转换与分目标本地构建](docs/STUDIO_CONTENT.md)。 / Added portable content validation and local target builds. Fabric is a single-design probe only.

## 0.4.0-beta.4-dev.3 — 变体纸样，未发布 / Unreleased

- 变体纸样按款式设置条件，旧纸样保留。平板、缝纫台与 JEI 共用提示。联机双方同步更新。
- Variant patterns now have individual rules. Existing unlocks persist. The tablet, sewing station and JEI share hints. Update both ends together.

## 0.4.0-beta.4-dev.2 — 静止摆件渲染，未发布 / Unreleased

- 普通静止摆件绘制时复用光照参数，减少每帧临时分配。不减少模型面数，不调整显示距离；互动与特殊渲染沿用原路径。
- Reuse lighting inputs for ordinary idle placed plushies to reduce temporary allocations. Model detail and view distance are unchanged. Interactions and special rendering keep their existing paths.

## 0.4.0-beta.4-dev.1 — 接口与兼容性，未发布 / Unreleased

- 统一语音清单和播放池校验，支持显式清空同步池。邮件操作关联请求，定位支持最长 128 字符的款式 ID。联机双方须同步更新。
- 保持台账格式 3，增强读取预检，自动记录写入版本。增加普通与 JEI 构建、成品比对和目录重启门禁。
- Voice manifests and playback pools share stricter validation; synced pools can be explicitly empty. Mail responses are request-bound and location supports design IDs up to 128 characters. Update both ends together.
- Ledger schema 3 remains unchanged. Added load checks, automatic writer version tracking and an offline gate for ordinary/JEI builds, packaged resources and catalogue restarts.

## 0.4.0-beta.3-dev.3 — 伙伴交互与性能，未发布

- 可连续收录，筛选不覆盖首页伙伴总数；解除时复核副手快照，保护未知增益。邮件分页减少物品解析和复制，动画按轨道复用采样。存档格式仍为 3，平板协议 8，联机双方同步更新。
- Internal test only. Repeat adoption without reopening the tablet. Unlinking rechecks the original. Mail pages decode fewer items, and identical animation samples are reused. Schema 3, tablet protocol 8; update both sides together.

## 0.4.0-beta.3-dev.2 — 实物解除，未发布

- 保留伙伴 UUID，取消代次、离线背包索引和永久注销表。副手两次确认解除后保留普通娃娃。仅本轮测试使用新世界，旧台账不迁移。
- Internal test only. Unlink the original in your offhand to keep an ordinary plush. Schema 3 requires a fresh test world. Future releases must support previous release saves.

## 0.4.0-beta.3-dev.1 — 伙伴身份轻量化，未发布

- 普通娃娃不编号，伙伴保留 UUID。制作信息随实物，时长、距离和羁绊按玩家记录。在线携带反查、注销清理和翻页不再重复遍历或排序无变化的历史档案。
- 未知遗失仅保留线索，移除 restore 和 salvage；inspect 和 reconcile 用于检查与核实实物。交接日志保存校验凭证，不再保存可重建的物品副本。正式版前不保证旧档兼容，请使用新世界。

Companion IDs remain stable. Maker details travel with the item; bond, time and distance stay personal. Transfers keep receipts, not duplicate item snapshots. Only real parcels can be claimed. The restore and salvage commands were removed. Use a fresh test world.

## 0.4.0-beta.2-dev.1 — 技术加固工作版，未发布

- 格式 2 台账缺失必需分支时停止加载；异常编号物品保留，离线时按编号保留最高可信代次。遇到加载拒绝请保全现场，核对版本并恢复完整备份，勿删除台账重建。
- 自定义缝制不扣除检测到内容或无法核实的容器。伙伴操作协议 8 → 9，双端须同步更新。等待写操作时退出或超时不代表撤销，重新打开平板核实状态后再操作。

Internal build. Incomplete schema-2 ledgers stop loading; ambiguous companions are preserved and offline evidence keeps the highest trusted generation. Custom sewing rejects filled or unreadable storage. Update both ends together (partner actions 8 → 9). Closing or timing out does not cancel a submitted change. Reopen the tablet to verify the result.

## 0.4.0-beta.1 — 内部测试基线，未公开发布

- 对比最终 Alpha（`v0.3.0-alpha.1-dev.32`，`c3d1ab5`）：调整构建版本、台账写入者标识和维护文档。玩法、资源、网络协议与存档格式不变。此标签不代表客户端验收或分发许可。
- 对比此前 main（dev.30，`4dc0ced`）：普通娃娃支持成组缝制与自选登记，补充伙伴存储和角色历史保护；加入四语学生资料、语音鉴赏、平板贴纸图标与连续滚动。常规构建不含录音。
- 升级前完整备份世界，客户端和服务端同步更新，在副本上验证。回退请恢复配套世界备份与旧版程序，不能仅替换 JAR。见[已知风险与验收要求](docs/BETA_REVIEW.md)。

Internal testing only. Compared with dev.32, only version metadata, the ledger writer label and documentation changed. No gameplay or save format changes. Regular builds exclude recordings. Test on a complete world copy with matching client and server versions. Restore the matching backup and binaries together for rollback.
