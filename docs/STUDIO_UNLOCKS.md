# Studio 对接 · 变体纸样 v3

适用于 BAPP 0.4.0-beta.6 的 NeoForge 1.21.1 目标。由本体维护运行时、转换器和能力清单。Studio 只需可信目标提供的静态清单和 BAPP Content 1.0 快照。此文描述本体接口，不表示 Studio 已完成联调。

## 读写契约

1. 在可信本体根执行 `python -B scripts/variant_editor.py catalog`，将 UTF-8 JSON 输出作为目标能力快照交给 Studio。不要执行用户选中的内容工程内代码。清单格式 version 仍为 1，supported 为解锁模块列表。旧 events 保留 v1/v2，新增 eventRules 描述 v3。清单本身不放入角色内容。缺少 eventRules 的目标不能导出 event。
2. [本体能力源](../src/main/resources/bapp/unlock_events.json)同时供 Java 和 Python 读取。使用 actions 的 source 决定本体位置，value 指定必填参数类型，未声明时禁止传参。filters 内 actions 为允许的行为，省略表示通用。flag 只能写 true，取消时移除键。enum 只接受 values 中的值，integer 为闭区间整数，不接受字符串、布尔、小数。ranges 给出成对上下界，低值不得大于高值。
3. 从 inspect 的 explicitUnlock 和原始行分别记录是否覆盖、具体写法。没改动时保留原文，禁止把缺行补成显式规则或把旧规则批量转换。variants 缺行默认 dance，独立 student 默认 paper。只重置指定行，禁止自动降版。旧七类和 v2 press 在 v3 内继续有效，旧字段依然严格校验。
4. 仅在需要新事件时预览差异，确认后把 content.json 的 requires.variant_unlocks 与 catalog/variant_unlocks.json 的 version 同时置为整数 3。每个变体 ID 一行。禁止基础款、悬空 ID 或开放事件款指向非开放本体。只支持低版本的目标只读保留未知表，阻止错误导出，不能忽略过滤条件。
5. 条件为不重复键的扁平对象。无过滤时同时省略 match 和 conditions。有过滤时两者必需，1–5 项。all 全满足，any 至少一项，均须先发生行为。不得使用数组、嵌套规则、表达式、命令或额外字段。行为、参数、匹配方式和排序后的条件参与联机指纹，客户端和服务端使用相同构建。未配置 event 时沿用旧签名。规则是构建资源，不能通过 /reload 替换。
6. labels 按四语返回键名去掉命名空间前缀的模板。使用本体名称、held（source 为 held 且非 hold）、action.<行为>、all/any、filter.<条件> 组合。枚举取 option.<值>，其余按物品、方块、生物、群系显示名或原始 ID 填入 %s。条件按键名排序，分隔符为 + 或 /。不要解析提示文本反推资源。

## 选择行为

| action | 本体位置与采样 | value |
|---|---|---|
| press | 主手空、不潜行，开始按压已摆放本体。持续按住不重判 | 无 |
| ride | 任一手持本体，采样时正在直接乘坐 | 见载具表 |
| hold、swim、dive、glide、sprint、crouch、climb | 手持、游泳、水下、滑翔、疾跑、潜行、附着可攀爬方块 | 无 |
| burning、freezing、levitating | 手持且着火、冰冻计数大于零、具有飘浮效果 | 无 |
| explosion | 手持，爆炸触发时玩家到爆心距离含边界，不要求受伤 | 半径 1–32 |
| fish、trade、travel | 手持，钓起非空战利品、村民交易、跨维度后 | 无 |
| craft、smelt、eat、drink | 手持，合成产物、取出熔炼产物、完成吃或喝的使用动作 | 原版物品 ID |
| tame、breed、kill | 手持，驯服对象、繁殖出的幼体、由玩家击杀的目标 | 原版实体 ID |
| mine | 手持，触发方块破坏事件，不要求掉落 | 原版方块 ID |
| squeeze、place、pin、retrieve | 实际揉捏至少 4 tick 后松手、摆放、用定姿针锁定、潜行收回的本体 | 无 |
| rescue | 实际触发成功守护的本体 | 无 |
| wear | 头部装备槽中的本体 | 无 |
| bond | 手持自己已登记的伙伴，当前羁绊达到指定等级 | 最低等级 1–5 |

角色普通款也能解锁，只有 bond 要求已登记。状态类复用每名玩家每 20 tick 抽样，背包不算，短暂状态可能错过。白天上车保持乘坐到夜晚也能解锁。交易等瞬时事件检查当时双手，工具可在另一只手。服务端排除死亡和旁观玩家，可取消的事件在 LOWEST 阶段检查取消状态。双手同款只发现一次，不额外扣料。已学纸样不撤回。群系累计仅沿用原 biomes 规则，v3 的 biome 是当次位置过滤，不改旧计数。

| ride.value | 范围 |
|---|---|
| any、minecart、watercraft | 任意直接载具、矿车家族、船筏家族 |
| boat、chest_boat、raft、chest_raft | 非竹普通船、非竹运输船、竹筏、运输竹筏 |
| horse、donkey、mule、skeleton_horse、zombie_horse | 对应具体实体，不把骆驼算作马 |
| camel、llama、pig、strider | 骆驼、羊驼含行商羊驼、猪、炽足兽 |

## 可选过滤

| 键 | 判定与限制 |
|---|---|
| music、offhand、disc、neighbor、pinned | 仅 press。摆件有效节拍、副手物品 ID、当前优先唱片机的唱片物品 ID、水平四邻有不同款娃娃、已定姿。除两个物品字段外均为 true。 |
| moving、driver、passenger | 仅 ride，值为 true。载具水平速度平方大于 0.0001、玩家是游戏认定的控制乘客、有额外直接乘客（含生物）。不是每种坐骑都有驾驶者。 |
| time | day/night 使用世界判定。dawn 为 23000–23999 或 0–999，dusk 为 11500–13499，midnight 为 17500–18499。 |
| weather、sky | clear 无雨、thunder 全局雷暴、rain 玩家位置淋雨、snow 玩家位置露天降雪。open 或 covered 按玩家位置能否看见天空。 |
| moon | 0–7，0 满月、4 新月。若须夜晚需另加 time。 |
| min_y、max_y、min_light、max_light | 玩家方块 Y 坐标 −2048 到 2047、当地亮度 0–15，含边界。any 中上下限也是独立条件，区间建议 all。 |
| fluid、powder、below | 玩家在 water 或 lava、身处细雪 true、玩家方块位置正下方的方块 ID。 |
| biome、biome_tag、dimension | 玩家当时所在群系、群系标签或维度的带命名空间 ID，标签不带 #。travel 取到达位置。 |

物品、方块、实体限定 minecraft 命名空间、非 air，路径为小写字母数字及 _ . -。运行时查注册表，离线校验只检查语法。动态世界 ID 和标签按实际世界匹配。Studio 应按目标清单筛选合理值，例如 disc 只提供唱片，eat 只提供可吃物品。注册存在不保证事件可达。请提示僵尸马等普通生存难以获得的选择。

## 隔离往返

以下使用未占用的新目录。首次 set 由 CLI 自动升级两处模块号。Studio 先做差异预览。

```powershell
python -B scripts/content.py export .local/b6-source --locked
python -B scripts/variant_editor.py set .local/b6-source yuuka-motors scripts/fixtures/ride-night.json --out .local/b6-night
python -B scripts/content.py inspect .local/b6-night --locked
python -B scripts/variant_editor.py reset .local/b6-night yuuka-motors --out .local/b6-default
```

[夜间矿车正例](../scripts/fixtures/ride-night.json)是单条规则。reset 删除行后回到家族默认，不会恢复曾经显式指定的 minecart。恢复旧配置请还原快照。另一个例子要求拿着本体在雨夜乘船或竹筏。

```json
{"trigger":"event","action":"ride","value":"watercraft","match":"all","conditions":{"time":"night","weather":"rain"}}
```

反例包括给旧 minecart 添加 conditions、给 ride 添加 music、给 fish 写 value、moon 为 8、缺 match、conditions 为空。自动样例见 [test_variant_events.py](../scripts/test_variant_events.py)。联合验收要比较打开保存、只改材料、取消修改、升级与重置的差异，逐项核对四语提示、输出 JAR 和双人服务端结果。禁止直接改出厂文件做测试。
