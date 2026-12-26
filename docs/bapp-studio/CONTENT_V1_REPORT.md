# BAPP Content 1.0 适配：验收报告

2026-12-26，macOS，源码运行。批次 1–7 完成，批次 8 已完成评估，未实施，见 [远端构建评估](CONTENT_V1_REMOTE_BUILD.md)。

## 结论

- 没有 Mod 工程、Git、Java 和 Gradle 时，Studio 可以完成编辑、保存、恢复和导出。
- 真实 34 款内容经窗口编辑后通过本体检查，未涉及的角色、模型、贴图和动作不变。撤销全部保存后与原快照逐字节相同。
- 新增 ID 能通过本体普通检查，但本体更新历史锁之前不能通过 `--locked`，也不能打包。这是预期的保护，见 [CI-04](CONTENT_INTERFACE_REQUESTS.md)。
- 尚不能称为全部平台验收：Windows、已打包程序和游戏内效果都未测。

## 版本与摘要

| 项目 | 值 |
|---|---|
| Studio | 0.1.0-beta.2+dev26.3.1，基于提交 211a0a6，改动随本报告一并提交 |
| 被测 Studio 源码指纹 | `6b12bc259df75d87590a773b00b6f3bc2e3a212dae5d0c665457c06bc14995b0` |
| 本体 | `7ef782633bf7e9608af2c54aab85ca71b304d7e8`，Content 1.0 |
| 输入快照 SHA-256 | `5df382f81657fb95e85782754013a4103bb4642273532321a7b272b989b60369` |
| 编辑后导出 | `7abdf748f8ad193916751306c8493bcd54083615e659e6e3d85a9fc201d58734` |
| 撤销全部保存后导出 | 与输入快照相同 |

源码指纹由验收脚本计算，覆盖 Studio 的全部运行代码和两个随附脚本。

## 独立运行

验收把 Studio 单独复制到仓库之外，在 macOS 系统沙盒中启动。沙盒禁止读取本仓库（Python 依赖包除外）、禁止联网，并且只允许启动 Python 和 FFmpeg。编辑阶段没有启动任何外部程序，只有导入录音时使用了 FFmpeg。

运行时需要 `tools/bapp-studio/*.py`，以及仓库 scripts 目录中的 plush_model_repairs.py 和 voice_pack.py。

## 真实往返

操作通过真实窗口、菜单、输入框和确认框完成，由脚本驱动，系统文件选择框由脚本代答。25 项检查全部通过，见 [完整记录](evidence/content-v1-acceptance.json)。

| 项目 | 结果 |
|---|---|
| 基线 | 26 位学生、34 款、8 款变体、2 套动作，0 个问题 |
| beena | 共用 hina 的 7 个字段与 2 个段落，显式 paper 规则，默认缝纫材料 |
| hina 社团 | 四语改为专用词条，原本共用该词条的另外 3 位学生不变，beena 随 hina 更新 |
| beena 获取方式 | 改为到访 4 种群系，材料改为 1 个钻石加 3 个羊毛 |
| 新增 | 普通款 studio-nova（含四语社团）和带半透明层的变体 studio-nova-glass，共 36 款 |
| 影响范围 | 改动 13 个既有文件，新增 12 个文件，均在预期内 |
| 取消、无效输入 | 取消、缺翻译、颜色错误、重复 ID、无效副手物品、玩偶作材料、条目超限，都没有写入 |
| 外部修改 | 拒绝保存，并保留外部修改 |
| 保存中途强制退出 | 重新打开后恢复到保存前 |
| 损坏或更新的快照 | 9 种情况均可查看原因，但不能编辑或导出；本体也全部拒绝 |
| 录音 | 保存语音不改变公开内容；缺少录音时拒绝导出；内容导出中没有录音、本机路径或账户名 |

逐次撤销到基线的最后一步由脚本直接调用恢复功能，因为窗口目前只能撤销最近一次保存。

验收中发现并修正：Studio 自己保存后，状态栏误报“文件已变化”。

## 其他测试

| 测试 | 结果 |
|---|---|
| 单元测试 | 161 项通过，无跳过 |
| Mac 三维渲染 | 9/9 |
| 启动自检 | 通过 |
| [内容对照](evidence/content-v1-roundtrip.json) | 21 个正反例、8 个动作场景与本体结论一致 |
| [语音对照](evidence/content-v1-voice.json) | 41 例的结论与播放池一致 |

## 功能矩阵

| 功能 | 状态 | 限制 |
|---|---|---|
| 打开、校验、导出快照，创建工作区 | 可用 | |
| 普通款、变体、独立款式的新增、编辑、复制、批量导入 | 可用 | 已有 ID 不能改名 |
| 材质槽、显示变换、替换模型、生命周期、封存 | 可用 | 显示变换没有实时预览 |
| 学生档案与四语 | 可用 | |
| 解锁条件与缝纫材料 | 可用 | 物品和标签是否存在由游戏判断 |
| 动作导入、预览、绑定复核 | 可用 | 不能编辑关键帧或播放方式；.bbmodel 未用美术原始工程测试 |
| 私有录音、鉴赏、字幕、说话人 | 可用 | 需要 FFmpeg；未用真实录音听审，未测游戏内播放 |
| 素材来源备注 | 可用 | 只存本地，不代替授权审查 |
| 撤销与中断恢复 | 可用 | 窗口只能撤销最近一次保存，不能挑选更早记录 |
| Windows、已打包程序 | 未测 | 现有本机目录包不含内容工作区 |
| 本体构建、GameTest、游戏内效果 | 未测 | 由本体侧进行 |

## 已知风险

- **旧 Mod 工程方式可能把 0.4.0-beta 及更新的 Mod 误判为可写。** 本次按要求未修改旧适配器，README 已写明不要这样使用。
- Studio 与本体的规则检查都只核对 PNG 文件头，损坏或超大的贴图可能通过（CI-10）。
- 远端 Studio 分支比本地多 2 个仅文档提交（7a9f626、0d0bace），未合并。其中 DEVELOPMENT_STATUS.md 和两份 README 与本地改动重叠。

## 需要本体补充

均不阻塞当前编辑功能，CI-08 至 CI-11 只影响远端构建。详情与验收条件见 [接口需求](CONTENT_INTERFACE_REQUESTS.md)。

| 编号 | 需求 |
|---|---|
| CI-01 | 输出效果、学院、保留 ID 等能力清单 |
| CI-02 | 输出当前历史锁或摘要 |
| CI-03 | `check` 返回结构化错误 |
| CI-04 | 约定新款的增量审核与历史锁更新流程（影响“新增后自动构建”，建议优先） |
| CI-05 | 提供构建目标清单，区分完整包与样例 |
| CI-06 | 保护与学生资料混用前缀的界面文字 |
| CI-07 | 允许录音只用于鉴赏或进食等场景 |
| CI-08 | 构建报告加入本体提交与工具链，失败时保留日志 |
| CI-09 | 对内容快照运行 GameTest，拆分公开与私有门禁 |
| CI-10 | 检查 PNG 能否解码并限制尺寸 |
| CI-11 | 登记依赖与 Gradle 发行包的校验值 |

## 文件清单

全部位于 Studio 目录和 Studio 文档目录，没有改动模组资源、历史锁或构建脚本。

| 类别 | 文件 |
|---|---|
| 新增代码 | content_acquire、content_author、content_editor、content_forms、content_json、content_motion、content_motion_ui、content_profile、content_rules、content_sources、content_store、content_ui、content_view、content_voice、content_voice_ui（均为 .py） |
| 修改代码 | access、audio_tools、editor、extras、i18n、main、project、widgets（均为 .py） |
| 新增测试 | test_content、test_content_author、test_content_forms、test_content_motion、test_content_ui、test_content_voice、content_fixture，以及三个手动检查脚本 check_content_roundtrip、check_voice_roundtrip、check_studio_acceptance |
| 修改测试 | test_access、test_author |
| 新增文档 | CONTENT_V1_PLAN、CONTENT_V1_REPORT、CONTENT_V1_REMOTE_BUILD、CONTENT_INTERFACE_REQUESTS，evidence 下三份记录 |
| 修改文档 | 两份 README、CHANGELOG、DECISIONS、DEVELOPMENT_STATUS、EXTERNAL_WRITE_AUTHORIZATION |

access.py、test_access.py、test_author.py、EXTERNAL_WRITE_AUTHORIZATION.md，以及 audio_tools.py、extras.py 和两份 README 的一部分，是本次适配之前已有的 macOS 改动。

`.gitignore` 会忽略 `tools/` 下的新文件，`git status` 不会列出它们。后续新增文件提交时须逐个使用 `git add -f`。
