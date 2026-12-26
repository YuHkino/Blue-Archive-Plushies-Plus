# BAPP 版本记录

## 0.4.0-beta.1 — 内部测试基线，未公开发布

- 对比最终 Alpha（`v0.3.0-alpha.1-dev.32`，`c3d1ab5`）：调整构建版本、台账写入者标识和维护文档。玩法、资源、网络协议与存档格式不变。此标签不代表客户端验收或分发许可。
- 对比此前 main（dev.30，`4dc0ced`）：普通娃娃支持成组缝制与自选登记，补充伙伴存储和角色历史保护；加入四语学生资料、语音鉴赏、平板贴纸图标与连续滚动。常规构建不含录音。
- 升级前完整备份世界，客户端和服务端同步更新，在副本上验证。回退请恢复配套世界备份与旧版程序，不能仅替换 JAR。见[已知风险与验收要求](docs/BETA_REVIEW.md)。

Internal testing only. Compared with dev.32, only version metadata, the ledger writer label and documentation changed. No gameplay or save format changes. Regular builds exclude recordings. Test on a complete world copy with matching client and server versions. Restore the matching backup and binaries together for rollback.
