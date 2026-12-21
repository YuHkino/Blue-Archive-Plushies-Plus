# BAPP Studio · 0.1.0-alpha.2

Phase 1A 本地试用版，简体中文 / English。**只读**：显示现有 BAPP 资源，不修改角色、不构建 Mod、不启动 Minecraft。开发现场请先读 [入口](AGENTS.md) 与 [状态](../../docs/bapp-studio/DEVELOPMENT_STATUS.md)。

## 界面语言 / Language

首次启动默认简体中文。在右上角语言菜单选择 English 或简体中文，立即切换。偏好保存在 Studio 所在工作树的 `.local/bapp-studio/preferences.ini`，不写入所选项目的资源。角色名优先使用对应语言，仍支持中英日韩四语搜索。

Run [BAPP-Studio.bat](BAPP-Studio.bat) after setup. Select **English** from the top-right language menu beside 只读模式. Studio remembers your choice. Press Ctrl+O to open a local BAPP project, Ctrl+F to search in any of the four supported languages, or F5 to reload. This preview is read-only.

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

不捆绑素材，权利说明见 [CREDITS](../../CREDITS.md)。本版本不是独立安装包。
