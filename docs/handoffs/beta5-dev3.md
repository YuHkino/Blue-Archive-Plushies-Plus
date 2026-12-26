# Beta.5-dev.3 变体事件编辑

基线 9b5c8a6，保留 dev.2 未提交工作。仅本体与命令行工具，不改 Studio 工作树。原八款出厂配置仍为 v1；不会强制现有 Studio 工程升级。

## 1. 命令行规则编辑

在可信本体根运行，选择新目录。输入为内容快照，不执行内容目录的代码。

```text
python -B scripts/content.py export .local/source-v1 --locked
python -B scripts/variant_editor.py set .local/source-v1 ayane-ii scripts/fixtures/press-night.json --out .local/night
python -B scripts/content.py inspect .local/night --locked
python -B scripts/variant_editor.py reset .local/night ayane-ii --out .local/default
python -B scripts/variant_editor.py catalog
```

set 的第三个参数是只含一条规则的 UTF-8 JSON 文件。已有七种规则见[接口](../RESOURCE_CONTRACT.md#变体纸样)。只能编辑已关联的款式，新增变体应先在 buffs 里建立关系。reset 删除覆盖，variants 恢复 dance，student 恢复 paper，**不是恢复出厂配置**。要回退到编辑前版本直接使用旧快照。若以后某个目标不支持模块 2，必须使用可读的旧快照，不能静默丢条件。

## 2. 组合按压规则

示例见[测试输入](../../scripts/fixtures/press-night.json)。v2 同时设置 content.json 的 requires.variant_unlocks 和 catalog/variant_unlocks.json 的 version 为整数 2。首次使用 press 自动升级这两处；reset 不擅自降级。内容主协议仍为 1.0，v2 兼容原有七类。旧工具不认识 v2 时仅浏览。

触发时主手为空，玩家按压摆好的基础款。match 为 all（全部）或 any（至少一个）。conditions 从 music（舞蹈节拍有效）、snow（玩家在细雪里）、rain（玩家位置实际淋雨）、night（当前世界为夜晚）、offhand（副手物品）中选 1–5 个不同值。仅选 offhand 时必须附带 item，限定非空气原版注册物品，不消耗。多个条件在同一次事件检查，无历史计数、无脚本、无额外逐刻轮询。全部由服务端判定；不同变体可同时满足。已解锁纸样不收回。按条件名排序后计入目录通信指纹，客户端与服务端同步部署。提示用 + 表示全部、/ 表示任选。

## 3. Studio 交接

catalog 标准输出为 JSON，version 是清单格式而非模组号。supported 指明解锁模块版本；events 中 module 为最低版本，event 为来源，fields 声明类型、数值上下限或枚举值。requiredWhen.conditions 表示集合包含该值时必填，否则禁止。labels 按四语提供提示模板，普通事件以 ID 查找；组合用 press_all/press_any 和 condition.<id>。%s 按本体、参数顺序填写，组合副手提示只填物品名。defaults 描述无覆盖的行为。清单是目标能力，不要放进内容目录，不让编辑器猜测未知事件。CLI 是本体联调参考，不是 Studio 的启动依赖。

## 可选语音

使用 [dev.2 打包流程](../development.md#optional-voice-zip)。不要把声音文件、选择清单或 ZIP 提交到 Git。待确认权利和远端附件位置后，单独提供 ZIP、SHA-256、来源说明和撤下入口，不触发普通包发布。

## 验证记录

- 出厂目录 NeoForge 1.21.1：无 JEI 和 JEI 19.76.1.484 各 137/137，含组合按压 all/any、物品保留、重复条件拒绝。两次 verify_current 通过。

- 69 项 Python 通过。命令行编辑示例只改副本的 content.json 和解锁表；组合规则快照经锁检查、资源转换、反向导出及隔离 NeoForge 构建，成品与四语核对通过。出厂八款保持原样。
- 本地语音预检和独立 ZIP 通过，623 段、33 款播放池与鉴赏清单，莉音无匹配录音；已包含双语说明，未上传。不把 ZIP 可生成视为已取得分发许可。
- 未覆盖：自定义整包客户端/服务端联机、不同天气实机反馈、GUI 长提示排版、真实语音听感及 Studio UI。原厂 GameTest 中存在固定八款预期；不能直接拿原厂断言验收一套刻意改写过出厂条件的第三方目录。
