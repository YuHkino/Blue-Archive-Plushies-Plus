# MR-12 学院扩展 · 1.2.0-beta.3-dev.11

Content 1.x 增加可选的 academies 模块。未使用扩展时，沿用原清单与四语键，导出不强制升级。读取未知必需模块的工具应只读打开、保留原文件并拒绝覆盖保存。

## 数据归属

- 本体自带 [五个基础定义](../src/main/resources/bapp/academy_defaults.json)。Studio 从 capabilities 获取，保留其 ID 和旧翻译键。any 仅代表全部，不能写入定义或归属。
- 在 content.json 已有 requires 中追加 `"academies": 1`，同时添加 catalog/academies.json。清单只写扩展，既不覆盖内置学院，也不直接分配学生。转换目标为 bapp/academies.json。
- catalog/schools.json 仍然只写基础款 ID 到学院 ID 的映射。未分配归入 other，变体跟随本体。未知引用拒绝打包。删除前先改派或移除归属，再同步移除定义和四语键。仍使用原版的运行时兼容规则处理整张归属表缺失的老资源。

## 最小新增样例

```json
{
  "version": 1,
  "academies": [
    {"id":"trinity","name":"academy.blue_archive_plushies_plus.trinity","order":500,"color":"#F4DDA5"}
  ]
}
```

id 匹配 `[a-z][a-z0-9_]{0,47}`。name 必须是 `academy.blue_archive_plushies_plus.` 加本条 ID。最多 128 个扩展。可选 order 为 0 至 9999 的整数，默认 500，同序按 ID 排列。color 可省略，指定时必须为 #RRGGBB，供筛选列表作色标。每个名称在 locales 的 zh_cn、en_us、ja_jp、ko_kr 分别填入非空单行译名，例如圣三一综合学园、Trinity General School、トリニティ総合学園、트리니티 종합학원。仅演示时可在副本分配测试学生，不改正式设定。

## Studio 对接顺序

1. 读取 `python -B scripts/content.py capabilities`。确认 modules.academies 包含 1，optionalModules 包含 academies。schools 沿用内置 ID 集合，academyDefaults 给出内置定义，academyLocales 按语言和翻译键提供其译名。扩展上限及键前缀从 academyLimit 和 academyNamePrefix 读取。能力缺失时，不允许新增或保存带扩展的工作区。
2. 将扩展与内置定义合并展示，保留扩展字段与原顺序。只对扩展开放改名、排序、配色、删除。名称键不能自定义或挪用公共 UI 键。译文不可为空、换行或带首尾空白。ID 是稳定引用，改 ID 按新建、改派、删除处理。全量检查引用，包括隐藏和退役的基础款。归属批量编辑只操作基础款，变体显示继承值。
3. 新增一项时写入上述模块与清单，在四个 locales 文件各加入同名翻译键，例如 en_us 中加入 `"academy.blue_archive_plushies_plus.trinity": "Trinity General School"`。在 catalog/schools.json 中为测试基础款设置值 trinity。清除时删除映射，单款编辑工具支持补丁 `{"school":null}`。不允许向 schools.json 写入 null。
4. 对完整新目录运行以下预检。inspect.academies 给出合并后的显示顺序（不含 any），designs[款式].school 为实际有效归属。以此核对基础款和变体。通过后沿用[构建与审核流程](STUDIO_BUILD.md)。历史锁未变化也需复核内容摘要。
5. 删除最后一项后可同时移除模块声明与扩展文件，避免空扩展令旧工具无法编辑。删除清单时不能保留失效引用和孤立的扩展译名。旧适配器不得丢弃未知模块后另存覆盖。

```text
python -B scripts/content.py check SNAPSHOT --json --ready --locked
python -B scripts/content.py inspect SNAPSHOT
python -B scripts/role_editor.py diff ORIGINAL SNAPSHOT
python -B scripts/content.py render SNAPSHOT --out NEW_RESOURCES
```

check --json 的 academy.module 指向声明不匹配，academy.format、academy.row、academy.id、academy.duplicate、academy.name、academy.order、academy.color 分别定位结构与行字段。academy.translation 和 academy.orphan 指向语言文件，school.base 指向不允许指定归属的款式，school.invalid 指向引用未知学院的角色。按 file、role、field 定位。详情见 [自动化往返及无效样例](../scripts/test_academies.py)。

## 游戏内验收

- 名册底部学院名仍可左键向后、右键向前循环。箭头打开最多九行的列表，支持滚轮和上下键，单击或 Enter 确认，Esc 或点外部取消。悬停查看完整名称。
- 在副本中用超过九项、长名称、相同排序值和不同颜色测试首尾滚动。切换四种语言，确认筛选、搜索、收藏、学生档案、变体继承和空结果恢复。关闭列表不能误点后方的赠礼或页面操作。
- 扩展在打包时合入，游戏启动后按类路径读取，未引入运行时数据包热重载、存档字段或联机消息。客户端与服务器应使用相同快照。
