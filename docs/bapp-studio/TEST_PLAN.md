# BAPP Studio · 测试计划与 Phase 0 证据

## 本体 Beta.6 解锁专项 · Studio 源码

目标 b5f20e6915521adad01bc8830ed14fb6d165e949。Windows x64，JDK 21.0.11，Minecraft 1.21.1 NeoForge，Gradle 9.2.1 离线。Studio 工作树起点 ca0b364。以 git archive 隔离目标，避免读取或执行用户内容目录中的脚本。旧版 EXE 不包含这些变更。

1. 在目标副本执行 scripts/variant_editor.py catalog，按 JSON 比较内置快照，eventRules 对照 unlock_events.json。清单版本 1 与解锁模块 1–3 分开。脚本测试 test_variant_events.py 5/5。逐对向 Studio unlock_error 和目标 resource_rules.validate_unlocks 输入相同值，31×22 的 682 对均一致，其中允许 442，拒绝 240。此为单过滤组合，不涵盖全部多条件排列。
2. Studio unittest discover 指向 tools/bapp-studio/tests，按 test_content*.py 运行 115 项，114 通过，符号链接权限跳过 1 项。test_build.py 4/4。test_content_events.py 包括控件回填、非法值、互斥上下文、上限、默认及显式规则、只改材料、取消、重开、新建变体、未知语义与重置。
3. 目标 scripts/content.py export 导出锁定快照。Studio tests/check_event_roundtrip.py 接受公开快照和全新目录两个参数。Windows 中英和明暗主题各留一张长提示截图。实测夜间矿车、雨夜海洋船筏、下界炽足兽、高度限制滑翔、吃苹果、喝牛奶、驯狼、指定唱片与相邻娃娃及定姿、羁绊、救援，含 all 和 any。旧 v1 原样导出，v2 press 保留，v1 直接升级与 v2 升级均验证。
4. 本机 .dev-cache/unlock6 下 round/v1、round/v2、night、round/events0、round/events7、round/reset 经过目标 content.convert(release=True)、write_new、content.export 反向读取，逐文件比较每份 180 个输入文件全部相同。Windows GUI 进程因 ACL 另用 .dev-cache/u6win 隔离归档，trial 与 final 的两份事件导出逐字节相同。final 存截图。测试数据只用于隔离验证。
5. Studio studio_build.run plain 对两组样本执行目标 content check、历史锁、本地离线构建、verify_current 和 resource-parity。核对 JAR 内 bapp/variant_unlocks.json 字节、unlock_events.json 内容及四语 unlock 模板。output/events0 JAR SHA256 6f8e9821996fa83477a717bc21501dd6a10e7c5e10e46e10fda15374fbbc2ca3，output/events7 为 bdda4c275884e8d90da6d3d5d27e4bdf867bad522d0e32faf45bf82a23c3a8aa。

本轮没有运行客户端、多人、GameTest 或 JEI 实机。ID 建议为本地示例，动态注册、真实触发、联机签名及存档进度需另验。未发现需修改本体协议的阻塞。

## 2026-12-27 · beta.4.1 弹层

使用 Windows Qt 平台，从树根运行 .venv/Scripts/python.exe -B tools/bapp-studio/tests/check_popups.py <公开快照目录> <新证据目录>。临时目录指向 D 盘树内。每档新进程，QT_SCALE_FACTOR 为目标倍率除以系统倍率，本机 125% 下取 0.8、1、1.2。按实际 DPR 分目录留图。

- 中英 × 浅深 × 100/125/150% × 11 个视图共 132 张。语言、工作台、角色右键、档案添加、语音空列表、长下拉、输入框、向上菜单、确认框、颜色选择和 60 项菜单。实开 Qt 控件，检查弹层上下边缘中点，带锚点时核对屏幕边界和重叠不超过 1 逻辑像素。人工核对三张总览。初测超长菜单覆盖按钮，修复后全矩阵通过。
- 截取控件并按实际坐标合成，关闭测试动画。未覆盖 Windows 合成器阴影、系统文件选择器、混合 DPI 多屏和全部业务数据。Qt 内置对话框的部分按钮沿用 Qt 默认英文。
- test_content*.py 运行 108 项，107 通过，符号链接权限不足跳过 1。未重跑 Mod 构建。
- Windows x64 ZIP 解压后 EXE 哈希与原件一致。仅保留系统 PATH，两个公开样本分别运行 --content-smoke-test，解锁 v1/v2 均退出 0，临时副本保存、恢复与导出摘要检查通过。ZIP SHA256 为 0CD657A5D347BCBAD978E8B675FFFA64DD14E7E9482BDAB5A6F66D5226949390。

## 2026-12-27 · beta.4 Windows x64 验收

Studio 从 cad6e71 开发，冻结本体 68348d5，D 盘 .dev-cache/beta4 隔离数据；不读用户录音、不写真实工作区。Python 3.13.12 / PySide6 Essentials 6.9.3 / PyInstaller 6.22.3 / JDK 21 / Gradle 9.2.1。运行方式见 [交接](AI_HANDOFF.md) 与 [使用说明](../../tools/bapp-studio/README.md)。

- test_*.py 分组与复跑去重：177 项，173 通过，3 项平台条件和 1 项符号链接权限跳过。新增 v2 正反例、声明不符只读、继承语音统计、双语窗口、目录保护、伪造归档和损坏产物。沙箱中一次 Qt 测试进程提前退出，独立重跑该组 66 项通过 65、跳过 1；最后再跑构建和工作区界面 11/11。材质 3/3，Windows GL 9/9。
- 独立应用副本运行 check_studio_acceptance.py 25/25（acceptA/report.json），check_content_roundtrip.py 21/21 和 8 个动作判定符合预期，check_voice_roundtrip.py 41/41，公开导出不含私有数据。输入公开摘要 5df382f81657fb95e85782754013a4103bb4642273532321a7b272b989b60369。
- 实际新建副本，使用 AcquireForm 保存 ayane-ii 的 press/all/night + offhand/minecraft:map；仅改两份解锁声明/规则文件。在 Qt 事件循环执行 Center 依赖、公开检查与 plain，JAR 四语和资源校验通过，直接读 bapp/variant_unlocks.json 确认 version=2 和规则一致、无 OGG。原先轮询测试因线程饥饿中止，改用 QEventLoop 等待完成。测试环境不得用持续 QTest.qWait 轮询工作线程。
- 合成声样本工作区验证 check_voice、pack、voices。检查独立 ZIP 权利声明、三件套产物清单与哈希；同名目录拒绝覆盖。本轮未执行客户端、JEI、GameTest、跨平台或干净机器认证，未打包真实语音。
- 人工检查 Windows Qt 后端的中英文、明暗主题（解锁、语音、构建）。离屏字体不能当作 Windows 视觉证据。包内核对两份说明、两枚 SVG；无语音和 JAR。ZIP SHA-256 1961cff8bc0bc15886de0e610eeddcd5acb2d3f77ccd4df35e51acb632159b92。独立解压，仅系统 PATH：--content-smoke-test 对 v1/v2 导出快照均返回 0，--preview-smoke-test 对 v2 返回 0。传入可写工作区的 content 子目录会被识别为工作区，非预期的只读输入（退出 10）。这些自检不等于通过 EXE 手动构建；真实构建联测运行的是同源 Python 代码。

## 2026-12-27 · beta.3 Windows 本地验收

以 feature/bapp-studio 2195732 上的 beta.3 修改、Python 3.13.12、PySide6 Essentials 6.9.3 和独立本体克隆 989b0b2 为准。下方其他版本数字为历史记录。

- 按模块分组执行 test_*.py 并复跑变更模块：169 项中 165 通过，3 项平台条件及 1 项符号链接权限跳过。额外重复批处理保存 6/6，历史窗口可选较早记录并保留后续无关翻译；scripts/test_materials.py 3/3。
- 本机 .dev-cache/beta3 下 roundtrip/report.json：21/21，34 款、26 学生、8 变体，动作 8/8；voice/report.json：41/41，合成音频与公开导出隔离。Windows GL 9/9。独立副本的内容摘要见 [接口台账](RESOURCE_CHANGELOG.md)。
- 用 PyInstaller 6.22.3 构建 onedir，复制 README.md 和 README.en.md，整体压缩并解压到新目录。仅保留系统 PATH，Qt windows 后端依次执行 BAPP-Studio.exe --content-smoke-test SNAPSHOT 和 --preview-smoke-test SNAPSHOT，均退出 0。独立快照通过本体 check --locked。ZIP SHA-256：623e325230347ac5371bb0ff82565f3b5d898bcc6aaa0cc80820887798e80eb6。
- Windows 离屏 UI 与本体 CLI 联合验收 25/25（.dev-cache/beta3/acceptF/report.json）。覆盖新款和变体、错误 ID 禁止确认删除、撤销重做、强制中断后恢复、私有语音隔离、本体对新增 ID 拒绝免审交付。复原摘要等于基线。曾有一次沙箱内离屏子进程退出 0xC0000008，未能确定原因；同一脚本在沙箱外新目录完整通过，若复发保留调用栈。
- 复现 UI 联测：仅复制受控 tools/bapp-studio 与 scripts 下的 plush_model_repairs.py、voice_pack.py 到隔离源目录；从该副本运行 tests/check_studio_acceptance.py CORE NEW_OUTPUT EXPECTED_SHA256（输出与隔离源并列，使用全新目录）。审核的是本体命令结果，不以 Studio 自检代替。
- 本轮未改 Mod 资源或 Java，未重跑 Gradle、GameTest、JEI、游戏内视觉、macOS 或全新 Windows 主机；不沿用旧轮结果。

## 会话授权与统一预览实测

- 最终全量单测 59 例中 58 通过，1 项因缺少 FFmpeg 跳过。授权 UI、目录切换、保存中其他文件变化、无 GPU 保存均有回归。最终日志为本机 .dev-cache/unified-preview/unit-tests.log。编辑窗口测试使用注入图片验证展示流程，实际像素检查由独立 Windows GL 回归保留。
- 全量回归后补充了授权确认期间 Git 身份变化的拒绝检查，相关授权专项 7/7 通过。最终重新打包后清除 PYTHONPATH/PYTHONHOME，PATH 仅保留 Windows 系统目录与 Git，EXE 的 --smoke-test 和 Windows 平台 --preview-smoke-test 均退出 0。包体约 103.33 MiB，D 盘剩余约 200.40 GiB。该检查未代替干净机安装验收。
- dev.26.3 提交 2894d1e0、Minecraft 1.21.1、NeoForge 21.1.268、JDK 21.0.11。在独立 .dev-cache/joint-dev26.3 Git 克隆中执行真实授权和事务。新增基础款与变体从 34 款变为 36 款，覆盖模型及 PNG、裁切与半透明、四语、学院及变体继承、修改、删除、恢复、重复导入一致性。保存计划涉及 22 个文件，234 个未受影响文件字节保持一致。恢复后 Git 资源差异为空，副本回到 34 款。
- 原始基线、新增资源、恢复后三个状态的 build runGameTestServer 均通过，无 JEI GameTest 各 62/62。新增六面夹具的 JAR 通过四语与资源校验，Windows GL 9/9。对应日志保留在本机 .dev-cache/unified-preview/joint-logs。初次合成模型仅提供前后两面，侧视无像素符合输入，已改用六面输入重新执行同等检查，未放宽断言。
- 上游 test_resources.py 的 11 项中 8 通过，3 项因缺本地原包或 FFmpeg/音频夹具跳过，test_materials.py 3/3 通过。没有以跳过项宣称原包或音频认证。
- 含 JEI 未执行。缓存仅有 API JAR，缺运行包。官方 Maven 下载先发生 TLS 错误，重试被自动审批以外部二进制执行风险拒绝，未改用其他通道或 API 包冒充。游戏客户端与真实存档视觉未测，预览仍有相交透明面、共面和光照限制。

- 第一步全量 56 例，55 通过，FFmpeg 缺失跳过 1。覆盖未授权拒写、受保护分支、Git 身份变化、外部修改、保存恢复以及根模型来源快照。节点 2877149。
- Windows OpenGL 回归 9/9，包括全部角色八向、实际动作、逐像素交叉遮挡、透明孔洞、薄片双面及矩形边缘。640×160 与 160×640 画布均验证移到中央方形以外的几何仍可见，尺寸比例不变。四向预设保留相机及时间，缩略图与统一渲染结果相同。已查看真实 Windows 截图，证据位于本机忽略目录 .dev-cache/unified-preview/windows。
- 无 GPU 时的 UI 测试改为验证原始贴图与安全保存仍可用。实际逐角度像素覆盖继续在独立 Windows GL 回归执行，不以无图形环境替代视觉测试。

## 学院与纹理槽更新实测

- 最终全量回归 51 例，50 通过，1 项因当前 PATH 无 FFmpeg 跳过，无失败。新增专项 11 例覆盖学院保存与恢复、未关联项保留、新基础款、变体继承、旧布局禁用、自定义值拒绝、未发布新款删除与恢复、纹理槽选择、别名解析、缺失贴图、全部半透明拒绝、重复导入一致性及双语界面。原材质回归 3/3 通过。
- 对 develop `2894d1e0` 的实际 dev.26.3 测试项目读取资源快照，在 Studio D 盘忽略目录中另建临时树。学院修改只产生 schools.json 差异，保存及恢复后与初始快照一致。来源项目资源保持不变。未更改该项目分支或工作目录内容。
- 使用 Windows Qt 平台生成并查看中英文窗口截图，确认学院与槽位控件、缩略图、材质选择及布局。截图保存在忽略目录 `.dev-cache/character-options/windows`，offscreen 截图单独保存，不能用于字体与实际显示验收。未进行 Minecraft 客户端材质或学院筛选视觉验证。
- 新 Windows 目录包放在 `.local/bapp-studio/character-options/BAPP-Studio/`，约 103 MiB，保留旧包。清空 Python 路径且 PATH 仅保留 Windows 系统目录的离屏启动自检退出 0，覆盖编辑、新增、批量、语音、历史窗口加载。
- 本轮只改 Studio，未运行 Mod 构建、GameTest 或 JEI，不提升 dev.26.3 联合认证。既有项目写入门禁保持不变，旧布局无法配置学院。语音映射新适配、自定义学院、Display Transform 预览、模型来源留存及渲染整合仍未实现。

## 三维预览修复实测

- 使用 Windows 本机 OpenGL 上下文实测，驱动返回 OpenGL 4.6。`tests/check_viewport_gl.py` 7/7 通过，覆盖遮挡不依赖提交顺序、相交面逐像素遮挡、双面薄片、透明孔洞、半透明与不透明深度关系、缩小找回移出视野的几何、当前全量角色八向非空检查，以及 dev.26.3 两份实际动作与部件轨道的画面变化。像素非空仅作为基本回归，未将其等同视觉正确。
- dev.26.3 隔离副本以 `2894d1e0` 为基线，读取 `haruka`、`rio` 的已入库动作，逐一核验模型指纹。实际 QTimer 播放超过一秒后图像哈希改变，yaw、pan、zoom 保持不变。测试未向所选项目写资源，测试副本 Git 状态仍干净。
- `tests/test_viewport.py` 最终 10/10 通过，覆盖首帧前单位变换、旋转取景与位移保留、部件变换顺序、指纹错配、非法轨道、鼠标按键、ONCE/MUSIC_LOOP、换角色停止、双语切换保留播放与相机、非法动作禁用、无 GPU 时英文诊断和静态视图可用，以及异常几何不会中断角色选择。追加最后一个异常几何用例前的一次全量回归为 39 例，38 通过、1 跳过，无失败。
- 已查看本机生成的八方向联系图、动作八时刻联系图和中英文窗口截图，确认遮挡与动作有可见变化。截图仅保存在忽略的 `.dev-cache/preview-fix`。未与 Minecraft 客户端逐帧对照，不认证 Iris、display、相交半透明排序、共面重叠或游戏光照。
- 复现出的旧问题包括定时器推进约 1.32 秒图像不变，以及自动取景抵消根位移。新实现按绘制时刻采样，并固定静止取景。Qt offscreen 无法建立本机 OpenGL 上下文，图形测试单独使用 `QT_QPA_PLATFORM=windows`；无图形上下文时只验证错误与降级入口。
- Windows 目录包位于 `.local/bapp-studio/preview-fix`，约 103 MiB，保留旧 beta.2 包。清除 PYTHONPATH/PYTHONHOME 且 PATH 仅保留 Windows 系统目录后，`--preview-smoke-test <隔离 dev.26.3 根>` 退出 0，核验实际模型像素及两份动作画面变化。普通 `--smoke-test` 退出 0，另验现有编辑、历史及双语窗口。此自检不等同干净机或游戏客户端验收。
- 复测命令见中英文使用说明。原材质回归 3/3。未修改 Mod 代码与资源，不在本轮重跑 Gradle、GameTest 或 JEI，也不据此升级为 beta.3。FFmpeg 未在本轮进程 PATH 中，原语音产物测试报告跳过，不计为通过。

## dev.26.3 适配阶段实测

- A/B：schema 1 缺少必要清单时进入只读，完整清单可被解析，非法清单会阻止写入。
- C：本地模型来源和动作清单加入项目快照及文件监视，路径越界和缺失文件会产生诊断。
- D：schema 1 完整清单的角色修改计划保留 `format.json`、`sewing.json` 等新接口文件。当前只完成 Studio 隔离测试，尚未运行 dev.26.3 Mod 构建、GameTest 或客户端视觉验收。
- 早期三维原型只验证模型图像与定时器运行，未验证姿态实际变化，不能作为动作可用证据。缺陷及后续修复见上节。
- 回归：Studio 28/28 通过。

## 0.1.0-beta.2 实测（2026-12-22）

- Studio unittest 25/25，原材质 3/3。新增 7 项覆盖受保护 ID、基础款与变体、Java 与语音引用、共享及先存同名贴图、删除并恢复、恢复再撤销、键级冲突、旧格式与清理保护、双语 UI 和输入 ID 确认。旧版运行目录只读核对，清理及锁定测试仅用临时数据。
- D 盘 .dev-cache/joint-beta2 临时副本没有 Git 元数据，测试把 Studio 实际本地 Git 核验出的保护集合注入副本。新增独立测试款并生成半透明层，删除后确认锁定；恢复后所有资源字节与添加后相同，再撤销恢复。最终目录回到 34 款，无多余文件。JDK 21、Minecraft 1.21.1、NeoForge 21.1.268，Gradle build runGameTestServer 39/39，scripts/verify.py 对该 JAR 验证通过。未执行含 JEI 或游戏视觉验收，不覆盖早前的花名册固定数量限制。
- Windows 目录包自检：移除 Python 环境路径，QT_QPA_PLATFORM=offscreen，BAPP-Studio.exe --smoke-test 退出 0。另查历史窗口中英文及深浅主题，在隔离副本打开确认框后取消，实测角色未被移除。未做干净机安装或真实存档迁移。

## 本机 Beta 实测（2026-12-21）

- Studio unittest 18/18，scripts/test_materials.py 3/3。覆盖浏览、隔离编辑、组合复制和表格、名称和显示变换、输入拒绝、导入分层、计划确定性、原字节恢复、外改、注入中途失败、模拟中断与未知嵌套键；合成静音 WAV 经 FFmpeg 与原语音模块生成并核对四池、变体、ZIP 和本地 JAR。未试听真人录音。
- D 盘 .dev-cache 下三个独立副本，源基线 9ab330c，JDK 21.0.11、Minecraft 1.21.1 / NeoForge 21.1.268。Gradle build runGameTestServer，不安装 JEI；分别对 build/libs 运行 scripts/verify.py。初次 NeoForm recompile 失败，重试成功。
  - joint：原始 34 款，构建、JAR 校验及 GameTest 39/39 通过。
  - joint-import：通过 author.prepare 和 Plan.commit 从测试 JSON、PNG 新增独立基础款，带 cutout 和 translucent，35 款，构建、JAR 校验及 GameTest 39/39 通过。
  - joint-added：复制为星野第三个变体，35 款。构建和 JAR 校验通过；GameTest 38/39，handbookNavigation 在 HandbookTests.java:80 固定要求 related().size()==2。测试未改，不能据独立款结果宣布变体通过。JeiProbe.java:23 同样固定数量，未实测含 JEI 环境。
- 离屏检查浅色、深色和编辑窗口。清空 Python 路径、PATH 只保留系统目录，运行 Windows 目录包 BAPP-Studio.exe --smoke-test，打开项目、构造新增/编辑/批量/语音窗口及语言主题切换，退出 0。不等同干净机安装、正式签名、真人试听、原双包全量重建或客户端视觉验收。

## Phase 1A 实测（2026-12-21）

按 [启动及测试说明](../../tools/bapp-studio/README.md) 用 Python 3.13.12 / Qt 6.9.3 执行 10/10 通过，材质回归 3/3。覆盖真实全量读取、四向静态投影非空、PNG 解码、树筛选与跳转、变体在基础款之前、重复键及非法 ID/目标、缺图、失败保留旧快照、外改提示和重读、双语往返切换、筛选与预览状态保持、偏好重启读取、英文缺图及重复键诊断、隔离副本文件哈希不变。Qt offscreen 检查模型、贴图、窄窗和资源文件视图。非空不等于逐像素正确。未执行写入、联合构建或游戏视觉验收。

## Phase 0 已执行与未执行

对 D 盘 Studio 独立工作树 的 9ab330c 源树进行只读遍历，按 [资源规范](RESOURCE_SCHEMA.md) 中的键、路径和派生格式交叉比对。没有启动 Minecraft 或修改任何 Mod 资源。

| 实测项 | 结果 |
|---|---|
| catalogue / buffs / colors / 物品标签 | 34 款，27 基础、7 变体；展开覆盖、颜色键、标签成员与目录相符。14 个去重效果，行均为 minecraft 前缀、amplifier 0；颜色六位。未实际加载游戏注册表。 |
| 本地化 | 四个文件各解析出 324 个键，逐款短名与方块名存在，四种派生拼接均一致。这不是重复键专项测试。 |
| 资源引用 | 检查 34 个空变体状态映射、34 个物品 parent、gui_light、head 和粒子映射；34 主体 + 1 附层，6687 条元素、38062 面；槽解析、角度、坐标范围、分层归属、命名空间与贴图文件存在性检查未发现异常。 |
| PNG | 引用去重 33、目录 33；签名检查通过，有五组跨款共享引用。未解码像素或确认视觉。 |
| 材质脚本 | 在工作树根运行 python -B scripts/test_materials.py，3/3 通过。 |
| Java 测试清点 | 静态计数 39 个 @GameTest：PlushTests 12、SewingTests 10、HandbookTests 3、CompanionTests 7、DeskTests 7。JeiProbe 是可选环境下被调用的探针，不另算一次测试。此为源码计数，非运行通过数。 |

未运行 Gradle、GameTest、JEI、JAR verify、原包比对、音频打包、GUI 或客户端目视验证。Phase 0 无 Mod 资源变更，项目根未见原始 ZIP；未从其他开发目录取样。下列条目为后续验收要求，不能据此宣称已通过。

## 隔离与夹具

1. 在开发根下使用忽略目录 .dev-cache/studio-tests/<run-id>/，每次独立复制受控源码、模型、资源、构建文件、wrapper、scripts，不复制 .git、世界、私有录音、缓存、旧产物或测试目录自身。禁止可写硬链接或越界联接。分支识别用完全独立的临时仓库测试。拒绝以 原 Mod 工作目录 或 C 盘会话目录为测试写入目标。
2. 只给子进程指定 GRADLE_USER_HOME、PIP_CACHE_DIR、TEMP、TMP、TMPDIR、PYTHONPYCACHEPREFIX、必要的 JVM 临时目录和打包缓存，均在 D 盘开发根内。虚拟环境放 .venv，Studio 打包使用自身的 work/dist，避免仓库正式 dist。运行前核查目标盘、权限及剩余空间；不改系统或用户变量，不自动下载私有素材。
3. 固定最小合法自制方块 + 小 PNG、合成测试音、无语音全量副本、独立变体样例和含未知键的未来结构。冻结旧基线用于回归，当前数量、版本、语言和映射预期从输入清单独立获得，不把 dev.21 作为查找条件。原包金样仅在本地具备许可和文件时运行，禁止提交。
4. 每用例记录前后全文件 SHA-256、相对路径和计划，比较允许写集之外每个字节，检查计划与实际增删一致。只允许删除本次验证过归属的临时文件；失败留日志和可复现步骤，不混用上次输出。

## 自动化与人工矩阵

| 编号 | 输入和操作 | 必须满足 |
|---|---|---|
| P01 识别 | 合法项目、无 Git、detached、非项目、无权限、缺配置、未知格式、含空格与中文路径 | 版本和真实路径正确；无 Git 降级，未知格式只读；无执行项目代码及无打开写入。 |
| P02 读取 | 全量目录、同名前缀与四语查询，按变体/错误筛选 | 保序，逐 ID 对照源与父映射，不将 beena 当 hina 变体；变体在父款之前也能解析。 |
| P03 新增 | 自制普通模型 + PNG，选四语/颜色/池内效果；检查差异、取消、再次确认、重开 | 取消零写；确认后集合仅增加预期 ID，8 个共享文件局部更新，3 个模型/状态产物及所需图和源，标签精确同步，无 Java 改动。 |
| P04 修改 | 单语言、已有自定义全名、未知嵌套键、CRLF、次序、空白和非角色翻译 | 只改目标，保留未知字节或阻断有损写入；撤销/重做与保存后反向计划可核实。 |
| P05 非法标识 | 重复原始键、非法 JSON、大小写路径冲突、保留物品 ID、非法命名空间、重命名旧 ID | 报角色/路径/字段和修复动作，阻止写入，不以后值覆盖前值。 |
| P06 模型 | 两 ZIP 与直接源，缺纹理、别名环、坏 PNG、超限图、零厚度面、负 UV、非法角度、越界、缺 head、未知 loader | 合法信息保留；错误不生成半套文件；同名同内容复用，异内容隔离，新图不改变共享者。 |
| P07 分层 | 混合面、空/重复/未用槽、整身透明、未知层、删除规则、两款定向修复及错误上游几何 | 原脚本测试仍通过，逐面多重集一致；冰层 12 面、Motors 字牌 UV/朝向正确；孤层不能静默删除。 |
| P08 强化与变体 | 无父/双父/循环、未覆盖、缺推荐、非法效果、等级 >0、第 15 项、唯一效果被移除、两端顺序不同 | 阻止无效与不兼容变更；本地无远端摘要时显示未核验。旧配对、能力和迁移行为不退化。 |
| P09 保存冲突 | 编辑后外改、预览后外改、首次创建前同名文件出现、源 PNG 被换、双窗口、目录被替换为联接 | 检测冲突、保留草稿、旧确认失效；不得覆盖第三方或越界。 |
| P10 故障注入 | 在备份、暂存、第 k 次替换、删除、后验、提交标记前后模拟失败、磁盘满、锁定、进程终止 | 所有 k 均验证恢复前后哈希。重启可继续恢复、二次恢复幂等；第三方变更转人工，拒绝丢失备份。 |
| P11 确定性 | 相同输入连续导入两次、源与输出混淆、不同目录和区域设置、批量混合冲突 | 第二次无文件差异；无重复修复或重复语言键；批量先做完整计划。 |
| P12 安全 | ZIP 绝对/穿越/重复成员、压缩炸弹、设备名、替代数据流、伪装脚本、软链接及硬链接 | 拒绝恶意路径、超限和非受信执行，根外哨兵文件不变。 |
| P13 语音 | 合成单声道 24 kHz Vorbis、错误编码、立体声、临界时长、漏池、重名、缺事件、已有 sounds、路径越界、无授权 | 能试听及复检，事件和 OGG 引用闭合；JAR/ZIP 成员唯一、底包不变，拒绝未授权输出和写入正式资源。 |
| P14 配方 | 现行全局配方与可选 JEI；未来按批准方案测试覆盖、标签、重载、旧修订 | 当前没有任何伪配方输出；学习、支付、升级、充能、JEI 预选互不越权。 |
| P15 桌面 | 中文/英语，100/150/200% DPI，窄窗、键盘、取消、未保存关闭、外改、长任务、无 GPU | 焦点与错误可达，草稿不丢，旧异步结果不覆盖当前项目；预览明确降级。 |
| P16 打包 | Windows 干净机、无开发工具、无网络、只读安装目录、含空格路径 | 独立启动、读取、检查和受控保存；不捆绑项目私有数据、测试库和发布密钥，记录包体与启动时长。 |

## Mod 集成门禁

只在已准备好 D 盘隔离副本和子进程环境后，从副本根执行。先跑原始基线，再跑含新增款副本。以下为 PowerShell 步骤，任一失败保留日志并停止通过判定。

~~~powershell
python -B scripts/test_materials.py
if ($LASTEXITCODE) { throw 'materials failed' }
.\gradlew.bat build runGameTestServer
if ($LASTEXITCODE) { throw 'build or GameTest failed' }
$versionLine = @(Get-Content gradle.properties | Where-Object { $_ -match '^mod_version=' })
if ($versionLine.Count -ne 1) { throw 'invalid version' }
$version = $versionLine[0].Split('=',2)[1].Trim()
$jar = @(Get-ChildItem build/libs -File -Filter '*.jar' | Where-Object { $_.BaseName.EndsWith("-$version") })
if (!$version -or $jar.Count -ne 1) { throw 'ambiguous base JAR' }
python -B scripts/verify.py $jar[0].FullName
if ($LASTEXITCODE) { throw 'JAR verification failed' }
~~~

- 另在具备两个原包的受控环境执行 `python -B scripts/verify.py <jar> <main.zip> <classic.zip>`，比较源 display、修复后逐面几何。直接 JSON 扩展也必须有对应等强度来源检查。不得开启优化导致 assert 失效。
- 普通测试目录 build/gametest 不安装 JEI；另备匹配的 NeoForge JEI 与 Mezz Config 于 build/gametest-jei/mods，再运行 `.\gradlew.bat runGameTestServer -PtestWithJei`。检查日志中的命名空间、实际发现数、必需用例成功数及探针输出，不能仅看退出码。新增第 35 款会撞到现有 JeiProbe 的 34 条断言，详见 [审批项 B](IMPLEMENTATION_PLAN.md)。未解决前不能声称完整集成通过。
- 游戏回归：新增款应可在创造页和 /give 找到，生存学习、混色缝制与不足零扣费，强化/关闭/充能、放置收回、主手按压、头戴、舞蹈、定姿及服务台赠送恢复不丢状态。花名册检查名称、搜索、默认学院、分页、收藏、父子跳转；音乐中按父款解锁变体。用自建旧版世界副本跨版本复测旧 ID、离线玩家、已放置实体、能力、伙伴序号与托管包裹；不接触真实存档。
- **视觉验收独立签字**：自制方向/UV 标记模型、普通款、Motors、冰冻小雪及新增款，对照 Studio 与真实客户端的正侧背、GUI、左右手、头戴、地面、展示框、完整方块/半砖、压缩回弹与舞动。检查字牌闪烁、冰层内外遮挡、阴影、透明边缘和裁切。分别记录无光影及 Iris + 具体光影包版本、GPU、截图与观察者；无对应环境标“未验证”。GameTest 不能替代此项。
- 交付记录包含基线、Studio 版本、输入摘要、工具版本、运行命令、日志位置、失败/阻塞与视觉证据。变更资源不得以删测试、跳过失败或仅对原始样例通过来验收。

## 联合兼容自动化（提案，尚未执行）

按 [兼容协议](COMPATIBILITY.md) 和 [接口台账](RESOURCE_CHANGELOG.md) 组织用例。矩阵横轴为 Studio 上次已验证版、当前候选版；纵轴为获支持的旧 Mod 提交、上次已验证 develop 提交、拟同步提交及合成未来格式。每格预先声明“可写 / 限域 / 只读 / 仅诊断”，不可用的历史组合记录未覆盖。旧 Studio 无法识别新协议时不要假定它会拒写，只在一次性副本或操作系统只读环境中测量并发布限制。

| 编号 | 场景 | 断言 |
|---|---|---|
| C01 | 无清单旧版、仅改 Mod 版本、增减合成样例数量、基础款后置、非特例 ID | 按真实结构匹配已审适配器，不依赖当前数量或发布后缀；未知旧版只读，不能靠删除清单绕过。 |
| C02 | 已知版本、过低 Studio 版本、预发布、未知 minor/major、修订或摘要异常、缺能力 | 逐格验证权限及原因；元数据不能提升写权限；无网络依然可探测。 |
| C03 | 路径移动、类型/默认/枚举变化、仅 Java 或脚本读取语义改变、声明与文件不符 | 报出变更证据和受影响消费者；撤销旧写令牌。仅新增合法数据时刷新依赖，不误当格式升级。 |
| C04 | 开放扩展、未知嵌套数组、数值精度与转义、独立新文件、封闭枚举、模型重生成 | 无操作逐字节一致；只改授权区域；不能判定继承或无法无损重建则拒绝。 |
| C05 | Schema 表单新增受支持标量、未知控件、无消费者字段、恶意引用 | 只绑定白名单命令，默认值不自动写入；拒绝联网、脚本及外部路径；表单约束与 CLI 同源。 |
| C06 | UI、CLI、后台任务、保存快捷键与恢复入口尝试写只读项目 | 文件系统调用审计及前后目录哈希均证明无写入，包括临时文件、备份和锁；无构建、无隐式迁移。 |
| C07 | 多步迁移、路径歧义、目标读取端不支持、迁移中断、回滚后重试、再次迁移 | dry-run 不动源，逐步验证后再确认；失败恢复原字节或转人工，目标版本再次执行无差异。 |
| C08 | 相同夹具经 Studio、CLI、JAR 校验和 Mod 加载 | 可比规则的代码、路径和接受结果一致；运行时回退与发布必填等有意差异按 profile 分别断言。 |
| C09 | 模拟上游新增字段与 Studio 同时改翻译、合并无文本冲突但语义变化、脏工作树 | 脏树停止，未授权不整合；合并后新字段不丢失，旧草稿禁止提交；失败不提升支持表。 |

### 一次联合运行的数据流

1. 按确切提交建立互不共享写入的 D 盘副本。校验 Schema 元规范、本地引用闭合、样例及规则包修订；运行原有基线测试。冻结快照只为旧回归，新实例预期由独立夹具与输入推导，不从待测生成器复制答案。
2. 候选 Studio 以无界面核心在副本读取全量，执行无改动往返、普通新款、翻译修改和受支持的变体/材质操作；以 CLI 对同一输入独立生成和比较。保留计划、实际写集和摘要，再跑 P01–P12 中相关用例和现有脚本。
3. 用**对应 Mod 提交**消费该副本输出，执行上文 build、普通及 JEI GameTest、JAR verifier 和有条件的来源对照。建议另审真实 Java 读取探针，断言新增 ID 对应的方块、物品、颜色、推荐、变体、花名册和缝纫输出，不只断言数量。非法夹具按预期拒绝或已记录回退测试，不能把任意构建失败当作正确拒绝。
4. 对迁移另外验证旧读取端与新输出的实际兼容边界；不支持反向读取时给出部署顺序。客户端显示、透明材质、声音与存档照常走专项验证。不得因无 GPU、无 JEI 或缺原包而将未执行项记为通过。
5. 汇总 Mod/Studio SHA 与版本、规则摘要、格式、能力、操作、结果、失败原因、日志及批准记录。失败或漂移使候选组合不获写认证，已认证旧组合保留。先提供本地独立测试入口；新增 CI、修改现有 GameTest 或发布门禁需另审。

## Minecraft × 加载器目标矩阵（设计，未执行）

[需求](REQUIREMENTS.md) T01–T08 的测试在原有兼容自动化之外增加目标维度。先列真实且批准的组合，再对每行运行适用的 Studio/Mod 回归，不将各版本和加载器列表做笛卡尔积。测试计划与已认证支持清单分开，进入测试不等于通过。

| 类型 | 目标或夹具 | 预期与证据 |
|---|---|---|
| 当前唯一正向验收 | Minecraft 1.21.1、NeoForge 21.1.268、JDK 21、9ab330c 审计起点，legacy 候选 | 运行上文基线验证、候选新增款、build、普通与 JEI GameTest、成品校验、实际读取和相关视觉验收；现存阻塞照实记录 |
| 边界模拟 | 修改目标声明、加载器线索、动态版本、冲突模块及共享路径的独立夹具 | 仅验证识别、限权与拒写；不能据此宣称实际支持 Fabric、Forge 或其他游戏版本 |
| 未来真实移植 | 每个获审移植提交单独增行，明确目标、契约、模块、工具链和任务 | 使用其真实构建产物及读取测试。无对等验证入口时列为缺口，先只读，不用 NeoForge 的成功替代 |

### 目标专项用例

| 编号 | 场景与预期 |
|---|---|
| M01 · T01/T02 | 同一 Studio 先后打开两个项目或工作树，包括同一仓库的不同提交。Studio 自身分支不变；切换时处理草稿；旧任务、缓存与保存确认不串项目，项目 A 文件不变。 |
| M02 · T02/T04 | 核对构建目标、声明范围、加载器与插件版本、Mod 占位符、资源契约及证据路径。改目录名或分支名不影响判断；元数据矛盾、仅范围无确切目标或未知加载器时拒写，打开不运行项目代码。 |
| M03 · T03/T04 | 固定相同 BAPP 契约，更换游戏或加载器声明。不能沿用原组合授权；模拟仅翻译可写的受信测试配置时，模型重导仍拒绝。缺本机 JDK 仅阻止构建，不阻塞已认证的纯资源操作。 |
| M04 · T05 | 当前 common + neoforge 只识别一个目标。模拟两模块共享名称与专用模型；一方不支持共享改动则拒绝该计划；受审且确实独立的专用写入不得修改另一模块。改变源集映射后旧令牌失效。 |
| M05 · T06 | 源与目标同 ID 异内容、缺透明层能力、未知扩展、转换路径缺失或源在预览后改变。只展示差异或阻止写入；可转换样例验证源零改动、目标无损、取消零写与再次导入无差异。真实跨目标导入留待双方均已适配。 |
| M06 · T07/T08 | 每个真实目标用对应构建与加载器验证标准样例，比较注册 ID、关联、语言、模型、材质及能力声明。任何目标失败不得提升该组合；共用规则变动复验所有消费者，检查其他已认证目标不回退。 |

### 后续 GitHub Actions 方案（需另审）

- 用受控的显式 include 列表列出真实目标。每行含 Studio 与 Mod 提交、游戏版本、加载器类型和版本、资源契约修订、模块、JDK、受信任务标识、产物选择及必需验证项。不得将项目元数据直接拼成 shell 命令，不能靠文件名通配误选其他模块的 JAR。
- Studio 通用单测先跑一次，各行在独立检出目录和目标隔离缓存中跑：原始 Mod 基线 → Studio 生成变更 → 对应目标构建 → 产物内容与真实消费验证 → 对照报告。构建任务来自已审目标；不假设所有移植均有同名 GameTest、JEI 或 Gradle 任务。缺少等价验证须记录而非静默跳过。
- 报告按目标归档规则摘要、输入和产物摘要、测试数、失败与阻塞、待人工视觉项。禁止上传私人语音、原始资源包或存档，不使用发布凭据。模拟保护测试与真实兼容结论分开。当前不创建 workflow、不改变正式发布流程。

## 系列复用边界回归（S01）

当前只在相关代码变更时追加检查，不把未来第二主题作为 BAPP 交付前置。以下为测试设计，未执行新玩法或第二主题测试。

- 通用逻辑用无 IP 的最小自制夹具，改变 ID、数量、排列和资源前缀，确认纯算法不依赖星野、学院名或指定贴图。独立测试 BAPP 适配器严格拒绝错误 modId 和越界路径；通用函数能处理参数不代表 Studio 可以打开其他 Mod 写入。
- 保留 BAPP 特例的正反例，包括星野系列 nap、冰冻小雪 snow、花名册分组与回退、特定模型修复与语音别名。新增普通款不能意外触发既有角色特例。验证基础注册、摆放收回、纸样扣费、强化救援、伙伴与服务台原有用例不退化。
- 若将来批准提取核心，先保存未拆分基线；用隔离旧世界对照注册表完整标识、方块实体与物品、玩家纸样和收藏、伙伴编号、赠送及待返还包裹。实际具备第二个 Mod 后才增加单独安装与同时安装测试，检查同短 ID、声音、网络消息、配置与账本互不串用。失败时保留原方案。
