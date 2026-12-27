# BAPP Studio · 当前状态与接手入口

## 本体 Beta.6 解锁专项 · Studio 0.1.0-beta.5-preview.2

批量维护可读性修复（本地 preview.2）。显式设置明暗主题隔行、表头、编辑器及网格颜色，按内容调整列宽。用出厂 34 款、深红色系统交替行模拟值复测中文浅色和英文深色，100%、125%、150% 六组实测均通过。test_content_author.py 22/22。新包使用独立出厂副本，原预览版工作区不自动迁移。

- 1/5 已从 b5f20e6915521adad01bc8830ed14fb6d165e949 隔离归档导出并缓存可信清单 assets/unlocks.json，核对 eventRules 与本体 JSON 完全一致。清单 v1、Content 1.0、解锁 v1–3、本体 0.4.0-beta.6 独立识别。MR-10 本体已交付。
- 2/5 已接入动态行为、参数、可增删条件、匹配、四语提示和 JSON 预览。用冻结快照临时工作区实例化表单，切换 ride 并添加 moving 后读回成功。
- 3/5 接入 v1–v3 读取、保存、重置与目标构建器。夜间矿车用例实测 v1→v3 仅改两个声明所在文件，重开可写且可导出。切换家族类型导致隐式默认值变化时新增明确确认。
- 4/5 完成参数类型、区间、限制组合、未知语义只读与离线未验证提示。test_content_events.py 7/7 通过。最终 Content 114 通过、1 项符号链接权限跳过，构建中心 4/4。
- 5/5 目标 CLI 5/5，682 个动作过滤对与本体一致；6 份内容经锁定转换后反向导出零字节差异。两批 10 个示例经 Studio 构建中心离线构建，JAR 内规则逐字节一致，能力及四语标签核对通过。Windows 双语双主题长提示复测通过。未进行实机或多人认证。见 [测试记录](TEST_PLAN.md)。

**已确认的维护范围**：从本体 0.4.0-beta.5（68348d5）起向后适配，见[需求](REQUIREMENTS.md)。此次仅调整维护范围，未改变 beta.4.1 的实际读写和构建能力。

外部开发者和 AI 从[接手指南](AI_HANDOFF.md)开始。下方工作树、未提交改动及包体描述是原开发环境的历史快照，不是新克隆的必备条件。

**2026-12-27 · Studio 0.1.0-beta.4.1，本地 Windows x64 验收包，未发布。** [中文说明](../../tools/bapp-studio/README.md) · [English](../../tools/bapp-studio/README.en.md) · [实测边界](TEST_PLAN.md)。

本轮从 2845247 修复 Qt 弹层样式与定位。Windows 三档缩放共 132 个视图，Content 回归通过 107 项、跳过 1 项。仅改 Studio UI，沿用 beta.4 的格式与本体联测基线。下方 beta.4 记录保留为历史。下一步在多屏混合 DPI 环境复验。

**交接结论：新版 Mod 工程只读；编辑 Content 工作区 → 保存 → 构建中心联合验证 → 本地离线构建。** 编辑、内容有效、历史审核通过是不同状态。

## 工作现场

| 项目 | 核实结果 |
|---|---|
| Studio 分支与工作目录 | feature/bapp-studio 的 D 盘独立树根（相对路径 .）。实际绝对路径见本机忽略文件 .local/bapp-studio/WORKSPACE.md 和 git worktree list，以 git rev-parse --show-toplevel 再核对。会话默认路径不可信。 |
| Git 基线 | 本轮从 feature/bapp-studio cad6e71 起步；用 git log -1 -- tools/bapp-studio/version.py 定位版本提交。保留现场原有物品标签差异，不纳入提交。 |
| Mod 审计目标 | Studio 树内 dev.21；旧工程联测见下方 dev.26.3 历史。新联测用独立克隆 68348d5（0.4.0-beta.5），不是把本体分支合进 Studio。 |
| 目标环境 | Windows x64，Minecraft 1.21.1 NeoForge / JDK 21；已验证离线 JAR 和语音 ZIP。不是客户端、JEI 或其他加载器认证。 |
| 资源格式 | Content 1.0，解锁 v1/v2。未知或声明不一致只读；不改存档、历史锁及旧工程边界。 |
| 上游检查 | 开始时 main、develop 与 v0.4.0-beta.5 指向 68348d5；远端 Studio 2195732。下一轮重新核查。 |

**磁盘边界：** 本机源文件、虚拟环境、Gradle/pip 缓存、临时项目、GameTest、日志及工具打包均限定在该 D 盘树。只给相关进程设置路径，执行前查可用空间及实际输出位置；详见 [测试隔离](TEST_PLAN.md)。不在 C 盘会话树或原 Mod 目录开发，不把本机绝对路径写入受控文件。本机说明丢失时先按分支定位并核实，不能凭记忆创建平行工作树。

## 最近交接与下一步

本地 .local/bapp-studio/BAPP-Studio-0.1.0-beta.4-windows-x64.zip 含双语说明和控件图标；不含本体、Git、外部构建解释器、JDK、音频及快照。此前公开 Content 1.0 快照可继续使用。构建中心、角色依赖、语音覆盖、v2 与主题已落地，见 [变更记录](CHANGELOG.md)。

下一步：干净机器实测路径、DPI 和游戏内流程，补充断电后临时目录提示。升级冻结提交需重新审核本体和构建验收；暂不启用新加载器。未授权发布、推送、改共享规范或本体。

## 历史记录（以下状态与提示词仅对应当时提交，勿作为当前指令）

### BAPP Content 1.0 适配（2026-12-26）

批次 1–8 完成：独立工作区、协议兼容、无损往返，角色与变体的新增、编辑、复制和批量导入，四语学生档案，解锁条件与缝纫材料，私有语音、鉴赏与字幕，动作导入、预览与绑定复核。隔离往返验收 25 项通过，见 [验收报告](CONTENT_V1_REPORT.md)。远端构建只完成[评估](CONTENT_V1_REMOTE_BUILD.md)，未实施。对接本体 7ef7826。下一步与证据见 [适配计划](CONTENT_V1_PLAN.md)，本体待办见 [接口需求](CONTENT_INTERFACE_REQUESTS.md)。

旧 Mod 工程方式未改动，新版只读保护（路线 P0）仍未完成，本页开头的只读限制继续适用。内容工作区是独立入口，不写入 Mod 工程。

### macOS 源码运行（2026-12-26）

授权、语音和构建三处已适配 macOS，单测 64 例中 63 通过、FFmpeg 缺失跳过 1 项。下一步：在 Windows 复测，在 macOS 补验真实语音转码和 Gradle 构建。范围与证据见 [应用日志](CHANGELOG.md)。

### 2026-12-26 · 仓库交接报告

- 本轮只核对 Git、接口、实现和已有日志。工作树原有 `src/main/resources/data/blue_archive_plushies_plus/tags/item/plushies.json` 排版差异，解析后内容一致，未暂存。保留原样，不自动清理、暂存或随同步带入。
- 可用范围：双语维护、角色及变体导入、学院与材质、差异与可逆历史、会话授权、交互 3D 和动作预览。仅按下述已验证目标使用；配方只读，Schema 1 语音窗口未开放。Windows 包仍是 dev26.3-unified，不是新版 Mod 的配套发布包。
- [历史实测](TEST_PLAN.md)：Studio 58 通过、1 因 FFmpeg 跳过，后续授权专项 7/7；dev.26.3 无 JEI 两组各 62/62。上游 076e032 的 docs/DEVELOPMENT_STATUS.md 记录本体普通和含 JEI 各 121/121、Python 53 项通过，明确未联调 Studio。两组证据不能合并。未重跑测试，未验客户端、真实存档或干净机。
- 首个交付应是新版只读保护的失败用例和修复，然后才讨论放开写入。旧记录中的“未推送”“上游仍为 dev.26.3”“待本体评审”均为当时状态。[原始建议书](MOD_CHANGE_REQUESTS.md)仅留作来源。

### 旧交接提示词（已由 AI_HANDOFF.md 取代）

~~~text
接手 BAPP Studio。先 git worktree list，定位 D 盘 feature/bapp-studio，核对根目录、HEAD、暂存和未提交改动；保护现有标签排版，不操作其他树。按 tools/bapp-studio/AGENTS.md 和 develop:AGENTS.md 阅读状态、接口台账、近期路线。核实 211a0a6 之后的 Studio 变化及 076e032 之后的本体接口，不凭聊天判断。
先在 Studio 树内的隔离副本复现 schema 1 新旧布局写入权限差异，检查新增、编辑、删除、历史恢复、导出及确认后外改。先报告证据和最小补丁范围；获准开发时仅推进路线 P0，保留旧版回归。不得改本体、历史锁、存档或共享规范，不拉取合并、不推送发布。返回双方 SHA、文件范围、测试通过/失败/跳过、剩余风险与下一步。
~~~

### 历史交接 · 2026-12-23

第三步在本树 .dev-cache/joint-dev26.3 的独立 Git 克隆执行真实授权、基础款与变体导入、学院修改、删除及恢复，未受影响的 234 个文件字节不变。原始 34 款基线和新增至 36 款后的 build、无 JEI GameTest 均 62/62 通过。六面合成夹具的 Windows GL 9/9 通过。测试不依赖修改 Mod 源码或弱化原断言。含 JEI 缺完整运行包，下载因自动审批认为外部二进制执行风险而拒绝，未绕行。游戏内视觉未执行。

当前本机输出目录为 .local/bapp-studio/dev26.3-unified，旧包保留。独立测试克隆切到 studio-test/dev26.3-preview，供手动授权测试，未写其资源。原物品标签的用户改动保持原样。新增构建标识用于区分旧 beta.2，不代表完成 beta.3 验收。最终单测、包体和恢复后的验证结果见测试记录。

第三步交付前全量单测 59 例中 58 通过、FFmpeg 缺失跳过 1 项。随后补充授权确认期间的身份变化保护，授权专项 7/7 通过。最终重新打包的 EXE 启动与 Windows 图形自检均退出 0，包体约 103.33 MiB。第三步本地回溯节点以本页对应 Git 提交为准，未推送或合并。

第二步节点 393ff05 统一主三维、四向相机、缩略图和确认图，移除旧投影渲染器。矩形缓冲区覆盖整个 Canvas，按 DPI 和比例渲染。Windows 图形回归 9/9、无 GPU 专项 11/11、编辑批量专项 1/1。已检查真实 Windows 中英文和矩形截图，游戏内视觉仍未验。

第一步节点 2877149 实现外部隔离克隆的会话授权及存储层身份复核。当时全量 56 例中 55 通过，FFmpeg 缺失跳过 1 项。源清单改为读取仓库根 models，原始来源纳入冲突快照且禁止写入。schema 1 语音窗口暂禁用，缝制配方展示实际数据。远端 develop 仍为 2894d1e0。原物品标签排版改动不纳入本轮提交。

### dev.26.3 适配阶段

- **A：识别与保护** 已提交 `ef13d3a`。Studio 能识别 `resource_schema`，未知或不完整清单进入只读保护。
- **B：资源读取与验证** 已提交 `a6bb9d0`。Studio 读取并验证效果、学院、说话人、缝纫材料及重复键基础规则。
- **C：模型与动作检查** 已提交 `8d2d7f6`。Studio 展示本地模型来源和动作清单，并监视相关文件变化。
- **D：受控写入** 已完成会话门禁及 dev.26.3 基础往返、构建和无 JEI GameTest。含 JEI 和客户端视觉未验，尚不创建 `0.1.0-beta.3` 版本节点。
- **三维预览修复** 已使用 Qt OpenGL 深度缓冲统一交互视图、四向相机、缩略图及确认图片，删除旧静态投影。支持双面薄片、透明孔洞、基本半透明混合与固定静止取景。画面覆盖整个矩形内容区。左键旋转、右键/中键平移、滚轮缩放、双击复位。动作按时间采样根及部件轨道，核验模型指纹并区分 ONCE/MUSIC_LOOP。
- **外部写入** 默认只读，独立 Git 克隆（Windows 限 D 盘，macOS 不限位置）的专用分支可显式授权，见 [外部项目写入授权](EXTERNAL_WRITE_AUTHORIZATION.md)。分支、HEAD 或外部资源变化使授权失效。原共享工作树与受保护分支拒写。

- **已完成**：浏览与双语、四语名/全名、主题色、推荐、显示变换、特殊材质及变体、追加角色与批量表格、临时树验证、差异与事务保存、备份恢复、未发布款删除、双语历史管理与名称/颜色精细恢复、本地语音处理、配方浏览、Git/Gradle 工具、深浅主题及 Windows 目录包。详见 [应用日志](CHANGELOG.md)。
- **当前**：beta.2 删除与历史管理已落地，详见 [D12–13](DECISIONS.md)。当前基线 34 款均受本地 Git 历史保护。只在 D 盘隔离副本进行写测试；未替用户删除角色或清理实际历史。工具运行环境沿用 Python 3.13.12 / PySide6-Essentials 6.9.3 / PyInstaller 6.22.3。
- **未实现或未认证**：独立配方写入、`plush_sources.json` 完整重导、动作资源往返、共享格式迁移、旧 ID 变更、display 预览、真实游戏渲染和客户端视觉验收、跨平台分发、CI。三维预览仍不模拟 Iris、动态光照和相交半透明面的精确排序。语音只用于已授权本地测试，不生成发布资源。
- **风险与协作**：本树保留 dev.21 的旧 CLI，不能直接对新版项目重跑。dev.26.3 已提供来源、学院、缝制材料及动态目录测试，Studio 只开放已完成的适配功能。当前学院限五类，配方限两项，语音回退编辑未完成。跨版本能力不能由一次构建推定。根规则忽略 tools，新文件必须明确跟踪。
- **决策**：见 [D09–13](DECISIONS.md)。先输出旧格式能读的成品；旧脚本不能根据松散 JSON 来源重新生成。
- **下一步**：取得可信 JEI 运行包的提供或下载执行授权后补齐含 JEI 回归，客户端视觉由用户验收。语音回退编辑、来源留存及配方写入分别按实际接口推进，未完成前维持清晰能力限制。通过约定验收后再创建 `0.1.0-beta.3`。
- **历史预览修复包**：`.local/bapp-studio/preview-fix/BAPP-Studio/` 与 character-options 包保留供回退。最新包见上方本轮记录。本轮仅修改 Studio 代码、测试与专属文档，原有物品标签的未提交排版改动保持原样，不纳入提交。

### 学院与纹理槽更新

- 用户确认保留现有四语，落实学院归属及纹理槽表格。新增、复制和编辑窗口可展示缩略图、引用、缺失状态及裁切/半透明选择，批量表格仍沿用 slots 文本列。
- 学院写入只对完整且通过检查的 schema 1 项目开放，支持现有五类，变体继承基础款，旧布局禁用。删除未发布新款同步清理该款学院映射并经事务备份。当前自身项目仍为旧布局，因此自身项目的学院控件禁用属于预期。
- 自定义学院需要本体支持，尚未实施。Display Transform 新预览、语音事件回退适配、独立成本写入和模型来源留存仍未完成，统一预览已在后续节点 393ff05 实现。具体取舍见 [决策](DECISIONS.md#学院与新增角色选项校准)。
- Studio 版本继续为 beta.2 未发布更新，不将本轮 UI 与隔离资源测试视为 dev.26.3 联合认证。测试证据见 [测试计划](TEST_PLAN.md)。原有物品标签改动保持不变。
- 从 `4c13355` 开始本轮更新。全量 51 例中 50 通过、FFmpeg 测试 1 项跳过，材质 3/3。新本机目录包为 `.local/bapp-studio/character-options/BAPP-Studio/`，保留旧包并通过离屏启动自检。Windows 中英文截图已检查，尚未运行本轮 Mod 联合及客户端验证。

## 测试与证据

- 三维预览修复：图形回归 7/7、最终预览专项 10/10，原材质 3/3。一次全量回归 39 例，38 通过、FFmpeg 不在 PATH 的语音测试 1 项跳过。已检查八向、八时刻与双语截图，EXE 普通和实际动作自检退出 0。未进行 Minecraft 客户端对照，详见 [本轮证据](TEST_PLAN.md#三维预览修复实测)。
- 0.1.0-beta.2：Studio 25/25、材质 3/3。隔离副本新增 → 删除 → 恢复 → 撤销恢复后，构建、无 JEI GameTest 39/39、JAR 四语验证通过。目录包离屏自检退出码 0。已检查双语历史窗口及删除确认界面。详见 [测试记录](TEST_PLAN.md)。
- 0.1.0-beta.1：Studio 18/18、原材质 3/3、隔离基线及新增独立款 GameTest 均 39/39；星野第三变体 38/39（family 固定数量）。三份 JAR 均通过 verify。打包 EXE 清除 Python 路径离屏自检退出码 0。详见 [测试记录](TEST_PLAN.md)。
- 上游 f7f3ec7 的 docs/DEVELOPMENT_STATUS.md 报告 dev.21 的 Mod 单独测试：无 JEI 与含 JEI 19.76.1.484 各 39/39。仅历史证据，不能代替 Studio 输出的联合回归。
- 视觉边界：已查看桌面模型投影、原图与文件页截图；未验证用户实际显示器下的交互和客户端渲染。面排序、透明叠层、光影、局部遮挡与游戏可能不同。默认不启动游戏。

## 接手顺序

1. 先查 `git worktree list`，在核实的 D 盘 Studio 根只读执行下列命令，识别实际分支、快照、工作区和暂存区。异常先停，禁止清理不明文件。
2. 阅读根 AGENTS.md 和 [Studio 入口](../../tools/bapp-studio/AGENTS.md)。本基线尚未引入上游全局入口；用 `git show develop:AGENTS.md` 或已核实的提交号只读查看。随后读本页、最新交接及其引用，不无差别加载旧记录。
3. 按任务阅读 [需求](REQUIREMENTS.md)、[设计](DESIGN.md)、[资源审计](RESOURCE_SCHEMA.md) 和 [测试](TEST_PLAN.md)。确认本地 develop 的实际提交，读取该提交的共享接口及变更；与上次检查点、共同祖先、现行实现和测试比较。若本地缺提交或上下游不一致，说明缺口，不能假设远端已同步。
4. 恢复本次目标、授权、已完成/未提交、风险与下一步。文档、代码或测试冲突先查历史和原因，在本页记录差异及待办，再决定是否继续。聊天记忆不能替代实际证据。

~~~powershell
git rev-parse --show-toplevel HEAD
git status -sb -uall
git diff --stat
git diff --cached --stat
git log -5 --oneline --decorate
git log -1 --format="%H %s" -- docs/bapp-studio/DEVELOPMENT_STATUS.md
git rev-parse develop
git log --oneline HEAD..develop
git diff --stat HEAD...develop
git show develop:docs/RESOURCE_CHANGELOG.md
~~~

## 文档责任与更新规则

- **Mod 维护者**：根 AGENTS.md、docs/ARCHITECTURE.md、ROADMAP.md、DECISIONS.md、RESOURCE_CONTRACT.md、RESOURCE_CHANGELOG.md、COMPATIBILITY.md、DEVELOPMENT_STATUS.md、development.md 和 handoffs/README.md（均在 docs 下），以及根 CREDITS.md。按任务从已核实的提交查阅，如 `git show f7f3ec7:docs/RESOURCE_CONTRACT.md`。共享规范不足时在 Studio 台账提建议、交接提交号，不自行改写或复制维护。
- **Studio 维护者**：tools/bapp-studio/AGENTS.md 与 docs/bapp-studio/。本目录同名文件只描述工具侧状态、能力与提案；[应用日志](CHANGELOG.md) 不代替接口变更。批准和实施分开记录。
- **每次重要功能、阶段收尾或决策变化**：更新本页现场、双方基线、支持与未验证项、进行中/待办、技术债、测试命令和证据、视觉结论、协作请求与下一步。同步更新有变化的决策、需求、日志和验收项，尽量与代码同批提交。复杂中断才另建本目录 handoffs/ 下的阶段记录并从本页指向最新一份。提交前检查链接、事实、暂存差异及私人文件；提交后以实际 SHA 交接。
