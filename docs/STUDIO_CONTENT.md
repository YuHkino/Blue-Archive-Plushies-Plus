# Studio 对接：BAPP Content 1.0

Beta.5-dev.4：[已有角色编辑、依赖与安全下架](STUDIO_LIFECYCLE.md)。调用本体侧工具，Studio 无需读取 Java 或改动历史锁。

Beta.6 支持 [variant_unlocks v3 事件与条件](STUDIO_UNLOCKS.md)。模块声明与表版本须一致，旧七类可用 v1–v3，[press](handoffs/beta5-dev3.md) 可用 v2/v3，event 仅限 v3。遇到未知模块只读保留。

[机器清单](../scripts/compat/content-v1.json) · [运行时字段语义](RESOURCE_CONTRACT.md) · [构建边界与远程计划](STUDIO_BUILD_PLAN.md) · [实测](handoffs/beta5-content.md)

## Studio 历史版本能力记录

以 Studio 提交 `0d0bace` 中的工具说明与开发状态（0.1.0-beta.2+dev26.3.1）为准，只读核对，未操作其工作树。**对当前本体仅建议浏览，不授权保存、删除、恢复或导出。** 这是兼容性限制，不代表旧程序自动禁写。下表的工具能力仅适用于它已支持且获授权的隔离工程。

|项目|已有能力和边界|
|---|---|
|已做旧版本往返|[dev.26.3 联调](dev263-validation.md)：遥香、莉音四语短名、RGB、头部显示偏移；只改变预期 7 个文件，229 个受保护文件不变；验证动作、未知字段保留及备份恢复。不是 Beta.5 联调。|
|新增与复制|导入带 elements 的 MC JSON 和 PNG 或支持的原 ZIP；设新 ID、来源、四语名称、颜色、推荐、基础款/变体，支持复制、批量工作流。不改已有 ID，不是建模器。|
|名称、显示|四语短名、物品全名联动或覆盖、已有 display 上下文的 XYZ 旋转/平移/缩放。|
|材质与关系|按纹理槽选择裁切/半透明，至少保留一个裁切面；基础款选推荐效果，已有变体改所属基础款。不是解锁条件编辑器。|
|辅助操作|投影及三维预览、已有动作播放及指纹检查、差异预览、备份恢复、受保护删除；配方只读。本地构建和 GameTest 另需授权。|
|不能依赖|无已验证的 Beta.5 生命周期管理、学院/档案正文与继承、解锁规则、缝纫消耗、动作制作及重新绑定、鉴赏条目与字幕编辑。旧本地语音工作室对 schema 1 暂不开放。尚不支持直接读写本协议、推送并触发多端构建。|

## 接口与数据归属

首次适配时让 Studio 打开含 `content.json` 的文件夹，不解析 Gradle、本体版本号、游戏版本、加载器或 Java。仅编辑器协议及当前编辑的语义决定是否可写。本体程序修复或路径更换由目标适配器吸收。此轮只实现本体侧接口，尚未证明跨游戏版本。

- 以现有运行资源为首次导入源，`export` 生成一份独立、可移走的内容快照。选定快照后它是各构建任务唯一的角色输入；不再向原工程回写，也不把快照作为第二份资源提交到本体。传统 Gradle 仍使用原工程。正式切换前须确定唯一内容仓库和审核人，禁止两边同时改角色。
- 根清单字段及 v1 必需模块见机器清单。主版本或必需模块缺失、不认识、版本不符均停止写入。新 minor 只能增加可忽略字段。原始文件、对象扩展、列表顺序必须保留；不认识但可复制的文件仅可在工作区原样保留，当前构建拒绝清单外文件。新语义须先加模块能力，不能隐藏在可选字段。变更协议时另写迁移及回退说明。
- [学院扩展](STUDIO_ACADEMIES.md)为可选模块，使用时须同时提供 `requires.academies=1` 和 `catalog/academies.json`。
- `catalog/`：plushies（ID→来源）、buffs（家族/推荐）、colors、materials、lifecycle、schools、speakers、variant_unlocks、motions、sewing，均为同名 JSON，字段语义见运行时约定。效果顺序、格式标记、物品标签、UI 及注册代码属于本体。v1 的物品引用和模型仍采用当前语义，跨版本差异由新适配器映射或报错。
- `designs/<id>/{model,item,state}.json`：元素、物品显示、状态；有半透明槽另含 translucent.json。纹理引用 `blue_archive_plushies_plus:block/plush/<name>` 对应 `textures/<name>.png`，可共享。模型原字节涉及指纹，编辑名称勿重排模型。不得复用历史 ID，视觉变更要升 revision 并复核动作。
- `profiles/<id>.json`：资料及继承；当前变体共享本体资料，勿展开覆盖，勿补 CV。四语 `locales/{zh_cn,en_us,ja_jp,ko_kr}.json` 只含角色方块名、短名、album.file.*、已声明动作标题。动作文件为 `motions/<action>.json`。不导入语音、原包、签名、令牌或脚本。来源与授权须另行审查，不能由哈希证明。
- 数据目录必须干净（Git 元数据置于父层）；拒绝链接、额外文件、重复 JSON 键、非法路径、超过 8 MiB 单文件、128 MiB 总量或 16000 文件。内容 SHA-256 按相对路径排序，逐项输入 UTF-8 路径、零字节及文件 SHA-256 原始摘要。保留字节与换行。

## 操作顺序

本体维护者负责可信转换、校验、历史锁及目标包。Studio 端的字段表单、工作区、保存事务与发布节奏由其维护者独立负责。本文是本体提供的接入说明，不代表 Studio 端已实现。离线编辑不需要调用本体；下列命令用于本体接收变更及双方隔离联调。

在可信本体根目录，使用 Python 3.11+。以下输出目录均取新名称。统一入口 build.py 通过 content_build.py 启动 Gradle。独立内容编辑器无需安装 Minecraft；本体校验端仍需要可信核心的历史、界面与效果表。

```text
python -B scripts/content.py export .local/content-v1
python -B scripts/content.py check .local/content-v1
python -B scripts/content.py inspect .local/content-v1
python -B scripts/content.py render .local/content-v1 --out .local/resources-preview
python -B scripts/content.py review .local/content-v1 --out .local/history-review
python -B scripts/content.py check .local/content-v1 --locked
python -B scripts/content_build.py .local/content-v1 neoforge-1.21.1 .local/out-neo --offline
python -B scripts/content_build.py .local/content-v1 fabric-1.21.1 .local/out-fabric --offline
```

1. Studio 先检查协议及工作区基线摘要；编辑草稿，在新目录写出完整目录并检查差异。内容只作为数据，切勿运行其中脚本。程序退出码非零即失败，保留上次成功快照，输出错误字段，不用默认值覆盖。无损保存不了则只读。
2. 普通 check 允许待审新增。render 只生成资源覆盖层，不是完整 Mod；不要直接覆盖源码。新增或调整 revision 后由维护者核对生命周期、来源、模型/动作，按[历史锁](../scripts/role_history.py)审查候选并同步核心兼容锁，不能由内容包替换 trusted lock。锁未同步前 --locked 和两个构建均拒绝。
3. JDK 21，离线需提前准备依赖。NeoForge 和 Fabric 1.21.1 均支持完整工程。推荐使用[统一构建接口](STUDIO_BUILD.md)一次读取快照，核对同一 contentSha256 与各自产物校验值。旧 hina-probe 仅用于样例回归，Forge 尚未开放。
4. Studio 首次联调应在隔离副本做无修改往返、改名改色、增加普通款/变体、验证继承和未知字段、缺能力只读、冲突拒写和回退。远端手动构建见 [Studio 构建接口](STUDIO_BUILD.md)。使用固定本体版本和同仓库内容提交，分别核对每个完整目标的附件，禁止自动发布。

## 维护者接收清单

`inspect` 成功时 stdout 仅一个 JSON 对象：`version:1`、`contentSha256`、`locales`、`designs`。可加 `--locked`。失败时按退出码拒收，不解析异常文本作为稳定接口。检查结果是只读派生视图，不把继承结果写回内容。每款以款式 ID 为键：

|字段|语义及编辑位置|
|---|---|
|student|基础款 ID。普通角色为自身，变体由 buffs 的 variants 或独立 student 关联。不要从名字、说话人或文件前缀推断。|
|profile.fields / sections|按显示顺序列出有效行 ID。无资料时 profile 可为空对象。档案元数据见 profiles；正文按 label/value 键到四语表读取。|
|unlock / explicitUnlock|当前规则和是否显式配置。基本款纸样，普通附属变体缺省 dance，独立 student 缺省 paper。仅变体可写规则，七类触发器与参数见[变体纸样](RESOURCE_CONTRACT.md#变体纸样)。|
|sewing / explicitSewing|实际两项材料和是否使用款式覆盖。catalog/sewing.json 的 default 或 overrides[id]，每项为 item 或 tag 二选一加整数 count（1–64）。删除覆盖恢复默认。拒绝空气、受保护娃娃及其整组标签。具体物品存在性和标签展开仍须进服验证。|

例如本轮基线的 beena：student=hina，7 个 fields 和 2 个 sections；显式 paper，缝纫沿用默认羊毛标签 ×2、线 ×4。新增角色不可改写既有模型、共享翻译和历史锁。四语名称键为 `blue_archive_plushies_plus.doll.<id>` 和 `block.blue_archive_plushies_plus.<id>`，与档案正文一起同步，所有语言键集合必须一致。修改某人的共享值（如社团）先分配独立 `blue_archive_plushies_plus.album.file.club.<id>`，填齐四语，再只改该人的 value；不要全局替换共用词条。

单份档案原始 UTF-8 不超过 128 KiB。id、label、value 为 1–160 个小写字母、数字、下划线、点或连字符，后两项须用档案键前缀。fields 上限 16、sections 上限 12，输入和展开后分别检查。缺文件继承；replace 是有文件时的默认模式，extend 才按 ID 合并，remove=true 只能移除已有继承行。参考[学生资料及语音](RESOURCE_CONTRACT.md#dev32-学生资料与语音鉴赏)。当前变体无需独立正文，勿自动生成空 replace。

### 本地语音，独立于公开协议

公开快照只含 speakers 映射，不接受录音或私有清单。以下仅在权利已确认的本地环境使用；校验不生成附件，不上传任何文件。无需录音时完全省略该参数。

```text
python -B scripts/content.py check .local/content-v1 --voice-selection .local/private/selection.json
```

在内容目录外准备以下相邻文件。示例仅演示对应关系，不包含录音：

```json
{"hina":{"chat":["hina/greeting.ogg"]}}
```

上面是 selection.json；可选的 selection.library.json 以款式而非说话人为键：

```json
{"hina":{"version":1,"entries":[{"id":"greeting","category":"chat","sound":"voice/hina/greeting","captions":{"zh_cn":"你好","en_us":"Hello","ja_jp":"こんにちは","ko_kr":"안녕하세요"}}]}}
```

- dev.10 可在 selection.json 使用 `{"hina":{"library":["hina/one.ogg"]}}`。相邻 selection.library.json 必须有有效条目引用 voice/hina/one 且提供四语字幕。library 不向 chat 注入录音。仅试听用 category=preview，自动触发可选 category=idle 或 eat 并启用 syncPools。syncPools 会覆盖该款原有池，须保留仍需触发的条目。不要重复列出同一声音。
- 直接池支持 chat、hold、release、rescue。文件相对于选择清单，直接父目录名等于说话人；事件名为 voice/说话人/文件名去扩展名，只用小写字母、数字、下划线和分隔斜杠。单声道 24 kHz Vorbis，0.3 秒 < 时长 < 12 秒。检查封装字段，不代替实际听审。
- 鉴赏行 ID 稳定，四语字幕各 1–240 个 UTF-16 单元，输入及合并后最多 30 行。可选 triggers 为 idle、encounter、eat、eat_moving。仅明确需要覆盖自动池时启用 syncPools；空池语义和实际打包见[资源协议](RESOURCE_CONTRACT.md)与[开发指南](development.md)。预检不会把语音写入 render 或 content_build 产物。

### 隔离验收交付

1. 本体侧 export 一次，记录摘要。Studio 只读导入并另存副本，未编辑时摘要应相同；不把 Git 元数据、备份或语音放入内容目录。
2. 另存编辑版：改单人四语资料、变体条件和单款材料。对副本执行 check、inspect、render；核对继承、未改资源和未知字段。新增 ID 先跑不带锁检查，再走审核流程。
3. 反例：缺一路翻译、继承后超限、非法解锁参数、空气材料、缺录音或字幕必须拒收。语音反例仅在带私有参数的检查中运行。双方记录内容摘要、本体与工具版本、通过和未测范围；不要传私人目录和音频。
