# BAPP Studio · 0.1.0-beta.2

[开发者及 AI 接手指南](../../docs/bapp-studio/AI_HANDOFF.md) · Mod 0.4.0-beta.1 及未验证的新布局仅建议浏览，请勿授权写入或恢复。下述本机包与测试克隆不随 Git 分发。

当前本机更新标识为 `0.1.0-beta.2+dev26.3.1`，目录包位于 `.local/bapp-studio/dev26.3-unified/BAPP-Studio/`。启动旁边的 `Open-dev26.3.bat` 可直接打开干净的 dev.26.3 测试克隆，再从只读菜单授权。该克隆使用专用 `studio-test/dev26.3-preview` 分支，未修改原 Mod 工作目录。保留旧目录包供回退。含 JEI 与游戏内视觉验收仍待完成，因此未提升为 beta.3。

**简体中文** | [English](README.en.md)

维护者本地测试版，简体中文 / English。开发现场请先读 [入口](AGENTS.md) 与 [状态](../../docs/bapp-studio/DEVELOPMENT_STATUS.md)。

## 选择工作方式

| 方式 | 适合 | 需要 |
|---|---|---|
| **内容工作区（推荐）** | 编辑 BAPP Content 1.0 的角色、资料、解锁、材料、动作和本地语音 | 只需要一份内容快照。不需要 Mod 工程、Git、Java 或 Gradle |
| 旧版 Mod 工程 | 维护 dev.26.3 及更早的工程 | 独立 Git 克隆和专用分支，见[快速上手](#快速上手) |

> **不要用旧版工程方式编辑 0.4.0-beta 或更新的 Mod。** 当前程序可能把它误判为可写。请改用内容工作区。

## 内容工作区

当前本机目录包不含此功能，请从源码启动（[Windows](#首次准备环境)、[macOS](#在-macos-上从源码运行)）。

### 开始

1. 向本体维护者索取内容快照，即含 `content.json` 的文件夹。维护者可在 Mod 工程中运行 `python scripts/content.py export 新文件夹` 生成。
2. 启动 Studio，按 Ctrl+O（macOS 为 ⌘O）选择该文件夹，或把路径作为第一个启动参数。快照始终只读。
3. 打开「只读 → 创建可编辑工作区…」，选择一个还不存在的文件夹。它须在 Mod 工程之外。Studio 复制内容，不改动原快照。
4. 以后直接打开工作区文件夹即可继续。

### 编辑

以下入口在右下角按钮或「工作台」菜单中，作用于左侧选中的角色。

| 想做的事 | 入口 | 说明 |
|---|---|---|
| 新增普通款 | 新增角色 | 选择含 elements 的 JSON 或 ZIP，填四语名称、颜色、强化和学院 |
| 新增变体 | 新增角色，在「继承自」选学生 | 勾选「独立款式」则保留自己的强化，仍共用学生档案 |
| 修改外观 | 编辑角色 | 可换模型、材质槽和显示变换。外观变化时会询问是否提升修订号 |
| 复制、批量维护 | 复制为新款、批量维护 | 批量窗口可修改名称和颜色，或追加多个模型 |
| 学生档案 | 学生档案… | 四种语言同屏编辑。共用词条默认只改当前学生，勾选后才影响其他学生 |
| 解锁与材料 | 获取方式与材料…、默认缝纫材料… | 变体可选七种解锁条件。材料固定两项 |
| 动作 | 动作管理… | 导入动作 JSON 或 Blockbench 工程，设置名称、款式和顺序。不能编辑关键帧 |
| 移除角色 | 移除或封存角色… | 基线中已有的 ID 转为封存，不能重新开放。自己新增的 ID 会彻底删除，可撤销 |
| 语音 | 语音与鉴赏（本地）… | 导入录音、字幕和播放场景。需要 FFmpeg |
| 素材授权 | 素材来源（本地）… | 记录作者与授权，只存本地 |

### 保存与恢复

- 每次点击「验证并预览差异」都会先检查全部内容，再列出文件差异。确认前不会写入。
- 换模型后，绑定它的部件动作会失效，保存前需要播放并逐个部件确认。放弃复核则模型和动作都不保存。
- 其他程序改过文件时会拒绝保存。先放弃草稿，按 F5 重新加载后再改。
- 「撤销最近一次保存…」可撤销上一次保存，再执行一次会恢复它。目前窗口中不能挑选更早的记录。
- 保存中途退出后，再次打开会询问是否回退到保存前。
- 工作区是普通文件夹，重要修改前可整体复制备份。

### 交给本体

1. 选择「导出内容快照…」，保存到一个新文件夹，并把窗口显示的 SHA-256 一并交给维护者。
2. 维护者运行 `python scripts/content.py check 文件夹`。新增 ID、换过的外观和封存的角色还需要本体审核历史记录，之后 `--locked` 检查和打包才会通过。Studio 不会修改历史锁。

导出只含公开内容。录音、字幕和素材来源保存在工作区的 `private/`，不会随内容导出。需要在本机打包语音时使用「导出私有语音…」，不要公开分发。

### 看到“只读”时

打开「工作台（或只读）→ 内容兼容性…」查看原因。协议主版本或必需模块更新、导入时内容已有错误、工作区位于 Mod 工程内，都会变为只读。只读内容仍可浏览。

## 从远端获取可编辑副本

分支提供源码，不含本机 EXE。GitHub 的 ZIP 不含 Git 历史，只能浏览。首次安装请在 D 盘空闲位置打开 PowerShell，使用 Git 完整克隆到新目录，不要覆盖已有工作树：

~~~powershell
git clone --branch feature/bapp-studio https://github.com/YuHkino/Blue-Archive-Plushies-Plus.git BAPP-Studio
Set-Location BAPP-Studio
git branch --track main origin/main
git branch --track develop origin/develop
~~~

最后两行仅在新克隆中为删除保护建立本地历史引用，不切换分支。已克隆过请勿重复执行。继续按[首次准备环境](#首次准备环境)安装，再双击 [BAPP-Studio.bat](BAPP-Studio.bat)。

## 快速上手

1. 本机运行上述最新目录包中的 BAPP-Studio.exe，保留相邻 _internal 目录。也可双击源码启动器。不要运行临时打包目录里的中间版本。
2. 确认底部项目路径、分支。自身 feature/bapp-studio 通过检查后可编辑。外部项目默认只读，独立 Git 测试克隆（Windows 上须在 D 盘，macOS 不限位置）在专用分支可通过「只读 → 授权本次隔离编辑…」开启。核对路径、HEAD、版本和备份位置，输入目录名并勾选。main、master、develop 及其他共享工作树拒绝授权。切换项目、分支、HEAD 或外部资源变化后重新授权。无 Git、未知规范或资源异常保持只读。
3. 右下角「编辑角色」可修改现有四语短名、RGB、推荐强化和纹理槽材质。基础款选择推荐效果，现有变体只能换基础款。已有 ID 不能改。物品全名按默认规则联动，原有自定义全名保留。高级属性可单独覆盖全名和已有 display 上下文的旋转、平移、缩放三分量，输入空格分隔的 XYZ。可能与原包不同，需游戏内复查。
4. 「新增角色」选含 elements 的 Minecraft JSON，PNG 放同目录或按纹理相对路径放置。也可选原 ZIP，填 totem_of_undying/ 之后的路径，不含 .json，独立包用 classic/ 前缀。填小写 ID、来源、四语名称、颜色和推荐，选择基础款则生成变体。点击「读取模型纹理槽」，核对缩略图和引用，为使用中的槽位选择「裁切」或「半透明」。必须保留至少一个裁切面。工作台可复制已有款式（共享原贴图，不覆盖贴图）或批量维护（表格内修改四语及颜色，追加多个 JSON 后填写新行）。只使用有权使用的素材。
5. 「验证并预览差异」在临时树生成，查看文件清单、文本差异及单款投影，返回可继续编辑；输入框支持 Ctrl+Z。确认后才写资源。留意删除数：取消半透明会移除对应层，恢复新增操作也会删除新增文件。确认后 F5 复查。差异按行显示，长 JSON 按结构展开，二进制显示摘要。
6. 打开「工作台 → 历史记录与恢复」，选中一条记录，点击「恢复此操作…」，核对反向差异并确认。恢复前也会自动备份，方便撤销这次恢复。
7. 工作台还可切换主题、查看 Git 与只读配方、手动运行可信本地 Gradle 和 GameTest。需要 JDK 21 和首次联网。构建目标是当前已授权项目，仍会另行确认脚本执行，缓存位于目标的 .dev-cache。结束前不要关闭日志窗口。此入口不安装 JEI、不启动游戏客户端、不上传文件。schema 1 的语音编辑尚未完成回退适配，暂不开放。

**兼容边界**：不要对含独立 JSON 的项目直接重跑旧双 ZIP 全量导入器。请自行保留原始 JSON 和贴图，现有脚本不能还原这些输入。模型不支持任意父模型、原始 bbmodel 或游戏光影。单独显示变换修改不回写原始包。新增款式会影响固定计数测试；特别是为星野增加第三个变体，当前 handbookNavigation 的 family 断言会失败。JeiProbe 仍预期 34 款。请在目标版本完成游戏与 JEI 联测再考虑发布。

## 删除未发布角色

1. 尚未保存的新角色直接放弃草稿。已保存的角色可在左侧列表右键选择「删除角色…」，或从工作台、编辑窗口进入。先保存或放弃正在编辑的草稿。
2. 只删除**从未发布且没有旧存档依赖**的 ID。需要 PATH 中有 Git 和完整本地历史。Studio 检查本地 main、develop、标签和远端跟踪引用的目录历史；已收录的 ID 受保护，无法核实时也会拒绝。不会联网查询，也不能判断所有私人发布或存档。现有 34 款均受保护。
3. 基础款还有变体时不能删除。请先检查变体，必要时另行调整归属。删除变体会解除其基础款关联。检测到项目语音清单、其他资源或源码中的明确引用时会阻止删除；不会自动改 Java、存档或清理本地录音。扫描不能识别所有动态引用。
4. 核对配置、四语、标签、模型和贴图差异。仅移除可由备份清单核实为新建、内容未变且未检测到其他引用的专属 PNG；共享、有附加元数据或来源不明的贴图保留。输入完整注册 ID，再点「确认删除并保存」。操作前备份默认锁定。若恢复旧备份会移除角色，同样需要通过保护检查并输入 ID。
5. 按 F5 复查，执行「检查资源」和构建测试。想撤销删除时，在历史记录中对该条「删除」选择「恢复此操作…」。锁定只防清理，不阻止恢复。

## 历史记录与恢复

- 按时间从新到旧列出操作、角色、文件数、大小及状态。选中记录可看原操作差异，点击「打开目录」查看本地文件。beta.1 的时间目录按「旧版备份」读取，不会补写元数据；旧版只有原件和摘要，恢复前可查看反向差异。
- **恢复此操作**只反转该次保存涉及的文件，不是整个项目的时间快照。如果这些文件后来变过，完整恢复会被拦截。确认恢复会新增一条标明来源的「恢复」记录；要撤销恢复，选中这条新记录再恢复。返回或无变化不会创建备份。
- **恢复名称和颜色**：适用于 beta.2 记录中未改变角色目录的名称或颜色修改。选择一个 ID，只恢复该次变更中的短名、物品全名和颜色。其他角色后续改动保留；选中字段已再次变化时拒绝覆盖。模型、变体和强化不在此范围。
- **清理所选**：可用 Ctrl / Shift 多选。默认建议保留最近 100 条，可自行调整；「选中更早记录」只选择范围外的普通记录。总量达到 1 GiB 时提示，不自动删除。锁定记录需先确认解锁；中断、异常和已回滚记录不可清理。清理永久删除所选备份，不能撤销，不更改项目资源。清理导入记录也可能使 Studio 日后无法确认贴图归属。
- 备份位于 `.local/bapp-studio/backups/`，包含受影响文件的原件及 `plan.json`。多文件写入失败时尝试反向回滚，不能保证整个操作在文件系统层面一次完成。意外退出后重新打开默认项目并核对恢复提示。遇到外部冲突、损坏或恢复失败时停止编辑，按清单、原件和 Git 人工核对，不强制覆盖。

## 仅本地语音

工作台 → 语音工作室。PATH 需提供 ffmpeg、ffplay；不随 EXE 分发。确认权利后按已有脚本的说话人分组，为 chat、hold、release、rescue 各添加至少一条，可试听与移出。选择无语音基础 JAR 打包。转换为单声道 24 kHz Vorbis，要求时长严格在 0.3 至 12 秒之间。输出到 .local/bapp-studio/voice 独立目录，含 selection.json、转码文件以及 test-builds 中的独立 ZIP、基础包副本和本地 JAR。可再载入该清单，未打包选择仅在本次运行中保留。不会向正式 sounds.json 追加数据；禁止提交或公开分发录音、原包和本地产物。

## 界面语言 / Language

首次启动默认简体中文。在右上角语言菜单选择 English 或简体中文，立即切换。偏好保存在 Studio 所在工作树的 `.local/bapp-studio/preferences.ini`，不写入所选项目的资源。角色名优先使用对应语言，仍支持中英日韩四语搜索。

## 启动

本机已配置工作树根 .venv 时，双击 [BAPP-Studio.bat](BAPP-Studio.bat)。启动失败时在 Studio 工作树根用 PowerShell 前台运行，查看报错：

~~~powershell
.\.venv\Scripts\python.exe -B tools/bapp-studio/main.py
~~~

默认打开脚本所在的 BAPP 根。点击顶部文件夹或 Ctrl+O 切换；也可将项目根作为第一个命令行参数。仅打开可信本地目录。当前识别已审计的 Minecraft 1.21.1、NeoForge 21.1.268 工程布局；其他目标不作兼容承诺。程序不会执行所选项目的脚本。无 Git 时可浏览；未识别项目或解析失败会显示原因，已有项目保留旧快照。

## 首次准备环境

在已确认的 D 盘 Studio 工作树根使用 64 位 Python 3.13（本机验证 3.13.12）。以下临时变量仅作用于当前 PowerShell 会话及子进程；新环境才需执行。可用已安装的 uv 代替 venv/pip，并将 UV_CACHE_DIR 指向同一 .dev-cache 下。

~~~powershell
New-Item -ItemType Directory -Force .dev-cache/temp
$env:TEMP = "$PWD\.dev-cache\temp"
$env:TMP = $env:TEMP
$env:PIP_CACHE_DIR = "$PWD\.dev-cache\pip"
python -B -m venv .venv
.\.venv\Scripts\python.exe -B -m pip install -r tools/bapp-studio/requirements.txt
~~~

## 在 macOS 上从源码运行

macOS 仅支持源码运行，不提供打包版。在工作树根使用 Python 3.12 或 3.13，PySide6 6.9.3 不支持 3.14：

~~~bash
python3.12 -m venv .venv
.venv/bin/python -m pip install -r tools/bapp-studio/requirements.txt
.venv/bin/python -B tools/bapp-studio/main.py
.venv/bin/python -B -m unittest discover -s tools/bapp-studio/tests -v
QT_QPA_PLATFORM=cocoa .venv/bin/python -B tools/bapp-studio/tests/check_viewport_gl.py -v
~~~

- 语音功能需要 ffmpeg 和 ffplay，ffmpeg 须含 libvorbis 编码器。Homebrew 的普通 `ffmpeg` 不含它，请安装 `ffmpeg-full`。Studio 会自动查找 Homebrew 的安装位置。
- 构建功能依次查找 JAVA_HOME、~/Library/Java/JavaVirtualMachines 和 /Library/Java/JavaVirtualMachines，只采用 release 文件标明为 21 的 JDK。

## 浏览

- Ctrl+F 按 ID、四语短名或来源过滤。展开基础款查看变体，点击右栏关联项跳转。
- 「三维模型」使用 OpenGL 深度缓冲。左键拖动旋转，右键或中键拖动平移，也支持 Shift + 左键平移；滚轮缩放，双击复位。旋转速度随视口尺寸调整。采用固定静止模型包围球取景，动作不会被自动居中抵消；动作移出视野时可缩小或平移寻找。不读取 Blockbench 的个人快捷键设置。
- 在三维视图底部选择动作，再点击「播放动作」。默认「无动作」。dev.26.3 中遥香和莉音分别提供 `sakurono_haruka` 和 `sakurono_rio`。支持根轨道与经过模型指纹核验的部件轨道，ONCE 播放一次后回到静止模型，MUSIC_LOOP 循环播放；「停止动作」暂停，重新播放从头开始。换角色、动作或视图会停止播放。界面切换语言保留相机、动作和播放位置。
- 指纹不符、部件范围无效或其他非法动作以不可选项目显示，悬停查看原因。不会自动改写指纹。部件动作依当前 Mod 规范仅支持单层 cutout 模型。
- 斜视、正面、侧面、背面现在是同一三维视图的相机预设，切换保留缩放、平移和动作时间。画面按整个矩形预览内容区渲染，支持高 DPI，放大和平移可利用页面边缘。原独立「模型投影」入口已整合，缩略图和确认图片使用相同深度渲染器。
- 三维视图支持透明孔洞、最近邻贴图与双面薄片，半透明面按深度混合。相交半透明面的排序、共面重叠、游戏光照仍可能有差异，不模拟 display、Iris 或游戏默认舞蹈。无可用 OpenGL 时显示明确错误，仍可检查原始贴图、编辑和安全保存，确认窗口可能没有模型图片。点击纹理槽查看 PNG，棋盘格表示透明背景。元素数按成品各层合计，纹理槽统计不含 particle。
- 检测到资源外改时按 F5 重读；监听只作提示，不替代手动刷新。检查资源会从磁盘重读，核对基础结构、引用和 PNG 解码；不替代注册表、JAR 或客户端验收。

## 学院归属与纹理槽

本轮未发布更新在新增、复制和编辑窗口加入学院选择与纹理槽表格，四种角色语言保持不变。本机新包位于 `.local/bapp-studio/character-options/BAPP-Studio/`，保留相邻 `_internal` 文件夹。源码启动器使用最新代码，旧 EXE 需要重新打包才能包含更新。

- 完整且通过检查的 schema 1 项目可为基础款选择阿拜多斯、格黑娜、千年、阿里乌斯或其他。变体继承基础款学院，未指定的基础款归为其他。旧布局禁用此项，保持 Mod 原有学院规则。自定义学院尚不支持，需要 Mod 读取端、花名册筛选和翻译共同扩展。
- 纹理表展示 PNG 缩略图、槽位和引用。悬停查看完整路径或错误。未用于模型面的槽位只供查看。修改 JSON/ZIP 路径或 ZIP 内来源后重新读取，保存预览也会重读输入，缺失贴图仍会阻止保存。
- 裁切适用于布料及透明孔洞，半透明适用于玻璃等部分透明效果。按槽位切换不会修改 PNG 或覆盖共享贴图，保存时复用现有材质分层。至少保留一个裁切面。取消半透明可能移除层文件，确认前检查差异和删除清单。
- 批量表格暂时沿用原有 `slots` 文本列。贴图手工重新关联、现有 ID 模型替换、来源留存和 Display Transform 实时预览尚未实现。

## 自动化

在工作树根运行以下命令。测试在忽略目录 .dev-cache/studio-tests 中建立临时副本，使用 Qt offscreen；不需要额外的 Qt 测试框架或启动游戏。

~~~powershell
.\.venv\Scripts\python.exe -B -m unittest discover -s tools/bapp-studio/tests -v
.\.venv\Scripts\python.exe -B scripts/test_materials.py
~~~

图形回归需单独使用本机 Windows 图形驱动，不能以 Qt offscreen 的空画面作为通过证据。可选 `--project` 指向隔离项目，`--evidence` 指向 D 盘截图目录。

~~~powershell
$env:QT_QPA_PLATFORM = "windows"
.\.venv\Scripts\python.exe -B tools/bapp-studio/tests/check_viewport_gl.py -v
~~~

此前预览修复包位于 `.local/bapp-studio/preview-fix/BAPP-Studio/`，保留供回退。最新包和验收边界见本文开头。

## Windows 目录包

在上述隔离环境设置 PYINSTALLER_CONFIG_DIR 指向工作树 .dev-cache/pyinstaller，安装开发依赖 PyInstaller 6.22.3。输出选择新目录，勿覆盖使用中的包。从 Studio 树根运行：

~~~powershell
.\.venv\Scripts\python.exe -B -m PyInstaller --windowed --onedir --name BAPP-Studio --paths scripts --distpath .local/bapp-studio/0.1.0-beta.2 --workpath .dev-cache/freeze --specpath .dev-cache tools/bapp-studio/main.py
~~~

这是本地使用的目录包，不是安装程序。包内含 Qt、Python 和两个已审查的脚本模块，不捆绑 Mod 素材、开发项目、FFmpeg 或 JDK。更换脚本后须重新打包。权利说明见 [CREDITS](../../CREDITS.md)。
