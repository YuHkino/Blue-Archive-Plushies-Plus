# Studio 对接：已有款式的编辑与下架

这是本体侧 [Content 1.0](STUDIO_CONTENT.md) 的离线工具，不是 Studio 界面。Studio 可以只编辑独立快照，交给本体侧或 CI 执行检查；不需要访问游戏工程、玩家存档或历史锁。注册项变化须同步更新客户端和服务端并重启。

## 接入顺序

在本体根目录调用 [role_editor.py](../scripts/role_editor.py)，输入为完整的、可校验的内容目录。成功读取标准输出 JSON，非零退出停止操作并显示错误，不解析错误文案做自动修复。

```text
python -B scripts/content.py export snapshot --locked
python -B scripts/content.py inspect snapshot
python -B scripts/role_editor.py catalog
python -B scripts/role_editor.py dependencies snapshot hina
python -B scripts/role_editor.py can-delete snapshot hina
python -B scripts/role_editor.py plan snapshot edit hina --patch edit.json
python -B scripts/role_editor.py plan snapshot hide hina
python -B scripts/role_editor.py plan snapshot hide hina --approve <approval> --out preview
python -B scripts/role_editor.py diff snapshot preview
python -B scripts/content.py check preview
```

- inspect 的 designs 只含有资源的款式，lifecycle 按永久 ID 列出状态与修订，含 legacy。catalog.version 为 1，返回动作、结构允许的转换、编辑字段和语种。未知版本只读。
- dependencies 与 can-delete 返回同一份报告。展示父款、子款、需要开放父款的 activeDependents、说话人使用者、动作和通配动作、解锁、缝纫覆盖、贴图与档案词条的其他使用者。空列表不代表外部资源包也未引用。
- plan 默认不写入。展示 before、after、changedFiles、roles（含间接受影响款）和 reviewRequired（相对本体历史锁的差异，空数组不代表免审）。source、result 是内容摘要。确认时重放**同一命令**，追加 --approve 和返回的 **approval**，指定源目录外不存在的新目录。确认码绑定计划、输入输出摘要和历史锁，只防误操作，不是签名或权限认证。冲突后重新预览。
- diff 用于 Studio 自行生成的完整候选，包括新增、模型替换、动作、材料和解锁联动修改；检查直接前一快照和本体历史，不接受丢失 ID。批量调整须一次提交完整有效的候选，或逐步以上次输出为输入。保存原始快照用于撤销，禁止原地覆盖。

## 保留 ID 编辑

示例 edit.json（文案只作演示）：

```json
{
  "color": "00ABFF",
  "profile": {
    "club": {"zh_cn":"示例","en_us":"Example","ja_jp":"例","ko_kr":"예시"}
  }
}
```

names、itemNames 分别是角色名、物品名，各需四语；profile 按已有唯一行 ID 填四语值，继承行写入本款覆盖，共享翻译分离。新增、删除行或调整排序按完整档案协议操作。保留未知字段，不恢复 cv。school、speaker、effect 按对应表值填写；继承推荐的款式应改本体。parent 仅改已有关系的归属，不转换关系类型；须复核档案、语音、解锁及学生身份。禁止同 ID 换角。

视觉改动递增正整数 revision，并在同一完整候选中检查模型、贴图、附加层和动作。新增 ID 从 active、revision 1 开始。工具不自动更新动作指纹或批准历史变更。

## 状态与删除按钮

| 操作 | 使用条件及结果 |
| --- | --- |
| hide / restore | active 与 hidden 间切换，保留模型和实物。暂时下架首选隐藏。 |
| retire | active 或 hidden 永久退役，保留原资源，之后只能转封存，不能恢复开放。 |
| archive | 非 legacy 转 legacy。清理本款资源和关联表，保留共享贴图、历史注册与保护标签，原件改用封存显示。不可重用 ID。 |
| delete | 仅未入历史、从未分发的临时款。须 eligibleForDeletion 为真、deleteBlockers 为空，维护者另行核实并传 --confirm-unpublished；仍须预览和确认。 |

草稿是工作区概念，不增加运行时状态。不完整草稿保留在 Studio 项目内。已分发或来源不明时禁用彻底删除。现有 34 款均在锁中。不得通过删锁、改名或跳过校验规避。

隐藏或退役前先处理依赖开放父款的子款；独立纸样 Beena 可以在日奈隐藏时开放。封存或删除前必须显式处理所有子款、其他款的说话人引用和专属动作目标，不自动级联、不自动换绑。至少保留一款开放。工具不清理私人录音、外部引用或任意孤立译文；privateAudioChecked 为 false，应另查[语音包](VOICE_PACK.md)。

交付前按[维护者接收清单](STUDIO_CONTENT.md#维护者接收清单)复核完整快照；涉及历史增量时先按[生命周期约定](RESOURCE_CONTRACT.md#dev31-角色生命周期)人工审核，再做 --locked 检查与成品验证。不要把预览当成发布。升级前备份世界及对应模组，回退须配套还原。
