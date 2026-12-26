# Beta.4-dev.3 变体纸样与 Beta.5 工具边界

1. 上轮封存撤回，无标签/提交/推送。基于 develop 076e032 + 未提交工作区。当前八款的触发器见 [variant_unlocks.json](../../src/main/resources/bapp/variant_unlocks.json)。保留原 doll/<id> 键、普通与伙伴均可；不改学生归属、羁绊与增益。CV 展示留在后续待办。
2. 事件解锁与界面提示接入；群系与矿车复用 CompanionEvents 秒级采样，爆炸事件只查同世界范围内持有者，无常驻扫描任务。按压副手材料不扣除。普通环境首次 134/134。
3. 资源检查、四语、JEI、升级样例和指南同步。[Beta.5 方向评估](../STUDIO_BUILD_PLAN.md)建议角色源与平台转换器分离，仅评估，未改 Studio 或远端。
4. quality_gate.py 退出 0：脚本 58/58，普通和 JEI 各 134/134，双轮成品、upgrade-hvf3ckzn 的 before/after/restart/next 通过。NeoForge 1.21.1 普通包 2,908,327 B，SHA-256 6B7037D93413A0B77ABB16C0342436F45F94F5DA59D5866D46BC4778FF6061B4。另验 independent/family 均无需改写变体表。未启动客户端、未测双人实机、未做 Studio 往返或多端云构建。
