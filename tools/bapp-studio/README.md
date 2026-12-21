# BAPP Studio · 0.1.0-beta.1

维护者本地测试版，简体中文 / English。开发现场请先读 [入口](AGENTS.md) 与 [状态](../../docs/bapp-studio/DEVELOPMENT_STATUS.md)。

## 快速上手

1. 本机直接运行工作树下 .local/bapp-studio/0.1.0-beta.1/BAPP-Studio/BAPP-Studio.exe，保留相邻 _internal 目录。也可双击源码启动器。不要运行临时打包目录里的中间版本。
2. 确认底部项目路径、分支。仅工具所属工作树的 feature/bapp-studio 且通过当前布局和基础检查时开放编辑；其他项目、无 Git 或资源异常只读。不支持的目标会拒绝载入，失败保留上次快照。先备份重要资料，编辑时避免其他工具同时写资源。
3. 右下角「编辑角色」可修改四语短名、RGB、推荐强化和半透明槽。基础款选择推荐效果，现有变体只能换基础款。已有 ID 不能改。物品全名按默认规则联动，原有自定义全名保留。高级属性可单独覆盖全名和已有 display 上下文的旋转、平移、缩放三分量；输入空格分隔的 XYZ。可能与原包不同，需游戏内复查。
4. 「新增角色」选含 elements 的 Minecraft JSON，PNG 放同目录或按纹理相对路径放置；也可选原 ZIP，填 totem_of_undying/ 之后的路径，不含 .json，独立包用 classic/ 前缀。填小写 ID、来源、四语名称、颜色和推荐，选择基础款则生成变体。半透明框示例 #2 #3，必须保留非透明主体。工作台可复制已有款式（共享原贴图，不覆盖贴图）或批量维护（表格内修改四语及颜色，追加多个 JSON 后填写新行）。只使用有权使用的素材。
5. 「验证并预览差异」在临时树生成，查看文件清单、文本差异及单款投影，返回可继续编辑；输入框支持 Ctrl+Z。确认后才写资源。留意删除数：取消半透明会移除对应层，恢复新增操作也会删除新增文件。确认后 F5 复查。差异按行显示，长 JSON 按结构展开，二进制显示摘要。
6. 「工作台 → 从备份恢复」选择 .local/bapp-studio/backups 下对应时间目录，再看差异并确认。每次都有原文件和 plan.json；恢复本身也生成备份。发生外改冲突先保留现场，不强制覆盖。中途失败自动反向回滚；进程中断后重新打开默认项目，检查 pending 恢复提示。若出现第三方改动、备份损坏或无法自动恢复，停止编辑，按清单人工比对原件与 Git。多文件操作不是文件系统级原子事务。
7. 工作台还可切换主题、查看 Git 与只读配方、手动运行可信本地 Gradle 和 GameTest。需要 JDK 21 和首次联网。构建在本 Studio 树运行，缓存位于 .dev-cache，结束前不要关闭日志窗口。此入口不安装 JEI、不启动游戏客户端、不上传文件。

**兼容边界**：不要对含独立 JSON 的项目直接重跑旧双 ZIP 全量导入器。请自行保留原始 JSON 和贴图，现有脚本不能还原这些输入。模型不支持任意父模型、原始 bbmodel 或游戏光影。单独显示变换修改不回写原始包。新增款式会影响固定计数测试；特别是为星野增加第三个变体，当前 handbookNavigation 的 family 断言会失败。JeiProbe 仍预期 34 款。请在目标版本完成游戏与 JEI 联测再考虑发布。

## 仅本地语音

工作台 → 语音工作室。PATH 需提供 ffmpeg、ffplay；不随 EXE 分发。确认权利后按已有脚本的说话人分组，为 chat、hold、release、rescue 各添加至少一条，可试听与移出。选择无语音基础 JAR 打包。转换为单声道 24 kHz Vorbis，要求时长严格在 0.3 至 12 秒之间。输出到 .local/bapp-studio/voice 独立目录，含 selection.json、转码文件以及 test-builds 中的独立 ZIP、基础包副本和本地 JAR。可再载入该清单，未打包选择仅在本次运行中保留。不会向正式 sounds.json 追加数据；禁止提交或公开分发录音、原包和本地产物。

## 界面语言 / Language

首次启动默认简体中文。在右上角语言菜单选择 English 或简体中文，立即切换。偏好保存在 Studio 所在工作树的 `.local/bapp-studio/preferences.ini`，不写入所选项目的资源。角色名优先使用对应语言，仍支持中英日韩四语搜索。

Run the local EXE with its _internal folder or [BAPP-Studio.bat](BAPP-Studio.bat) after setup. Choose **English** at the top right. Ctrl+O opens a project, Ctrl+F searches all four languages, F5 reloads. External projects are read-only. On the Studio feature tree, use Edit or New, check the diff, then confirm. For New, choose Minecraft JSON with adjacent PNGs or the original ZIP plus model path. Keep source files. Tools provides batch edits, restore, local voice packs (authorized audio only), recipes, Git, build/test logs and theme switching.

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

## 浏览

- Ctrl+F 按 ID、四语短名或来源过滤。展开基础款查看变体，点击右栏关联项跳转。
- 点击斜视、正面、侧面、背面查看真实几何与 PNG 的静态正交投影。滚轮缩放，拖动平移，双击复位。点击纹理槽查看原图；棋盘格是透明背景。资源文件页可复制完整路径。
- 投影以面深度近似排序，复杂遮挡、透明叠层、背面和光照可能与游戏不同，不模拟 display、Iris 或动态形变。元素数按成品各层合计，纹理槽统计不含 particle。
- 检测到资源外改时按 F5 重读；监听只作提示，不替代手动刷新。检查资源会从磁盘重读，核对基础结构、引用和 PNG 解码；不替代注册表、JAR 或客户端验收。

## 自动化

在工作树根运行以下命令。测试在忽略目录 .dev-cache/studio-tests 中建立临时副本，使用 Qt offscreen；不需要额外的 Qt 测试框架或启动游戏。

~~~powershell
.\.venv\Scripts\python.exe -B -m unittest discover -s tools/bapp-studio/tests -v
.\.venv\Scripts\python.exe -B scripts/test_materials.py
~~~

## Windows 目录包

在上述隔离环境设置 PYINSTALLER_CONFIG_DIR 指向工作树 .dev-cache/pyinstaller，安装开发依赖 PyInstaller 6.22.3。输出选择新目录，勿覆盖使用中的包。从 Studio 树根运行：

~~~powershell
.\.venv\Scripts\python.exe -B -m PyInstaller --windowed --onedir --name BAPP-Studio --paths scripts --distpath .local/bapp-studio/0.1.0-beta.1 --workpath .dev-cache/freeze --specpath .dev-cache tools/bapp-studio/main.py
~~~

这是本地使用的目录包，不是安装程序。包内含 Qt、Python 和两个已审查的脚本模块，不捆绑 Mod 素材、开发项目、FFmpeg 或 JDK。更换脚本后须重新打包。权利说明见 [CREDITS](../../CREDITS.md)。
