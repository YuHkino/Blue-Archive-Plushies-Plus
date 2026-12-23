# dev.26.3 干净源码与 Studio 联调记录

## 范围与基线

本次按用户授权检查干净源码构建和 Studio 资源往返。用户反馈当前游戏实测基本通过，尚未发现新问题，潜在问题没有穷尽。这是用户验收反馈，本轮没有启动游戏客户端复测。

本体为 `develop` 的 `2894d1e0dc3773c54e29c2cea688d7ecf053b58c`，版本 `0.3.0-alpha.1-dev.26.3`。检查时本地 `origin/develop` 与 HEAD 一致，本轮未重新抓取远端。Studio 只读基线为 `feature/bapp-studio` 的 `7496e45cf00bfd9fa0d58fc0d0afdd3e18215708`，工具版本 `0.1.0-beta.2`。

使用 `git archive HEAD` 生成本体源码副本。Studio 工具及其随附可信脚本另从 Studio 提交归档，所有写测试在本体忽略目录 `.local/validation/dev263-clean-source/` 内完成。没有新建 Git 分支或工作树，没有修改 Studio 原工作树、PCL、游戏实例或玩家存档。保留 Studio 原有物品标签未提交修改，收尾核对其内容摘要未变。本轮没有提交、推送、发布或清理旧文件。

## 干净源码检查

归档副本 `project/` 在构建前没有 `.local`、录音目录、Studio 工具或旧 build 输出。Java 使用现有 JDK 21.0.11，Gradle Wrapper 使用现有 9.2.1 及仓库依赖缓存。没有重新安装 Gradle，没有启动客户端。

| 检查 | 结果 |
|---|---|
| 归档源码 `build` | 通过，默认成品包含两套获分发许可的真实动作 |
| 无 JEI GameTest | 62/62 通过，使用新测试世界 |
| 含 JEI GameTest | 62/62 通过，加载 JEI 19.76.1.484，使用另一新测试世界 |
| `verify_current.py` | 通过，包含 JAR 完整性、四语、真实动作及模型绑定检查 |
| `unittest discover` | 共 41 项，39 项通过，2 项按条件跳过，无失败 |
| 真实动作采样 | 1125 次通过 |
| Java/Python 共享动作样例 | 31 例通过 |

跳过的是 `test_all_local_without_archives` 与 `test_mixed_sources`，原因均为归档中没有可选原始双 ZIP。这两项验证从原包重导入的路径，不是普通构建或成品动作加载的前提。该轮资源测试为 9 项通过、2 项跳过。合成音频端到端打包测试实际通过，没有使用私人录音填补夹具，也没有把跳过改为成功。此前开发环境资源测试 11/11 的结果与本次无原包环境分别保留。

这证明当前已跟踪源码能独立于本地动作覆盖、原始 bbmodel、录音和 Studio 构建。本次复用了依赖缓存，没有验证空缓存新机器首次联网安装，也不是从 GitHub 重新克隆后的测试。Gradle 的 `--offline` 不代表所有游戏开发工具绝不发起网络请求，日志仍有资产索引处理和 NeoForge 版本查询。

保留了既有 Java/Gradle 弃用警告、WMI/PDH 访问警告和版本查询回环连接权限警告。新测试目录首次缺少 `server.properties` 的初始化日志，以及故意输入非法缝制配置触发的回退日志，均没有导致本轮测试失败。

复查命令在归档副本中执行，JEI 两个测试依赖从现有缓存副本复制，没有下载新测试依赖。

```powershell
./gradlew.bat --offline --no-daemon build runGameTestServer
./gradlew.bat --offline --no-daemon -PtestWithJei runGameTestServer
python -B scripts/verify_current.py
python -B -m unittest discover -s scripts -p 'test_*.py' -v
```

## Studio 实际支持范围

Studio beta.2 的 `project.load` 能读取本版 34 款角色、四语、颜色、增益和成品模型，没有加载诊断。当前没有动作目录读取适配器、动作编辑器、动作导入导出入口或动态播放预览。工具的静态几何投影不能验证动作播放。

本轮没有绕过产品写入限制。非 Git 测试副本在真实 `Window` 中仍为只读。资源变更使用工具已有 `author.prepare`、`storage.Plan.commit` 和 `storage.restore` 事务接口，在一次性测试项目验证，不声称已完成应用界面的保存授权流程。

### 现有资源编辑往返

五项专门联调检查均通过。这里只表示检查取得预期结果，其中两项专门确认现存校验缺口。

1. 加载当前资源，确认只读窗口不自动开放写入。
2. 在副本修改遥香、莉音的四语短名、主题色及物品 head 显示偏移，生成差异、保存、重新加载，再从自动备份恢复。
3. 给动作目录和两套轨道添加嵌套未知字段，重复受支持的角色编辑，验证动作文件逐字节保留。
4. 将动作时长改为负数，核对 Studio 与本体校验差异。
5. 仅为遥香已绑定方块模型增加末尾换行，核对模型绑定失效的识别差异。

正常编辑只改变 7 个预期文件，其他 229 个受快照保护的文件逐字节不变。两套轨道、动作目录顺序、四语动作标签、方块模型与绑定指纹保留，备份恢复后的资源快照与原始值完全一致。未知扩展字段测试也完整恢复。

将真实事务保存的资源复制到另一个干净本体副本 `studio-export/project/` 后，`build`、无 JEI GameTest 62/62 和 `verify_current.py` 全部通过。这里的导出是测试程序复制现有资源编辑器的真实输出，工具没有独立动作导出功能。该临时产物含测试名称、颜色和显示偏移，不作为用户测试包或发布包。

### 已确认的缺口

| 优先级 | 证据与影响 | 建议 |
|---|---|---|
| P1 | Studio 的 `storage.validate` 和 `author.prepare` 接受负数动作时长，本体 `validate_motions` 拒绝 | 工具保存及导出前接入经审核的动作校验，保持 Java/Python 共用正反例一致 |
| P1 | Studio 接受已改变的绑定方块模型，本体拒绝旧指纹 | 编辑动作目标模型或材质拆分时提示绑定失效并阻止错误交付，复核部件后才能重导，不自动刷新指纹掩盖错绑 |
| P2 | 无动作导入、编辑和导出入口 | 按现行接口增加适配器，保留稳定 ID、目标、目录顺序、未知字段和四语动作标签 |
| P2 | 静态投影不能播放动作，完整动作往返尚无路径 | 后续实现后再验证导入、修改、重导、构建与游戏播放，视觉方案先交用户预览 |

这些是工具适配缺口，不推断当前默认游戏包一定存在对应运行故障。本轮没有改写 Studio 代码或自动修复其模型。

### 随附脚本的兼容边界

最初的探索副本只复制工具和模型修复脚本，其他脚本沿用新本体，Studio 25 项测试中 2 项因旧工具调用已移除的 `voice_pack.speaker` 失败。随后改用 Studio 同一提交归档出的完整可信脚本，复核随附工具本身。

因此不能直接以本体新版 `scripts/voice_pack.py` 替换 beta.2 随附脚本并声称兼容。需要同步适配工具调用和说话人逐事件继承。这个混装失败不等于完整 Studio beta.2 安装包存在同样故障。

### Windows 保存流程的间歇失败

完整随附脚本下的 Studio 离屏回归共 25 项，24 项通过，`test_ui_confirmation_and_history` 一次在替换临时项目的韩语 JSON 时发生 `WinError 5`。随后单独复跑 1 次通过，再在同一新进程中连续执行 5 次，4 次通过、1 次在中文 JSON 替换时再次出现同样错误。两次异常的事务报告均为 `Rollback conflicts: []`，没有报告回滚冲突。

这是已经复现的间歇性保存失败，不能将整轮回归写为 25/25，也不能将单次重跑通过写成修复。具体文件占用者或权限来源尚未定位，暂列 P2。后续 Studio 保存流程应增加针对 Windows 原子替换、文件监听并发和失败回滚的回归。当前证据不足以认定是文件监听或某个外部程序导致。本轮未改保存实现，未禁用文件监听，也未调整系统权限。

## 证据位置与后续

本地证据统一位于忽略的 `.local/validation/dev263-clean-source/`。

| 位置 | 用途 |
|---|---|
| `source.tar` | 本体提交归档 |
| `project/build/gametest/logs/latest.log` | 干净源码无 JEI 62/62 |
| `project/build/gametest-jei/logs/latest.log` | 干净源码含 JEI 62/62 |
| `script-regression.log` | 41 项脚本检查与两项跳过原因 |
| `studio-code-complete.tar` | Studio 工具及其同提交 scripts 归档 |
| `studio-install/` | 完整工具与当前本体资源的隔离联调目录 |
| `studio-tests-complete.log` | 完整随附脚本下的 Studio 离屏回归 |
| `studio-ui-save-retry.log`、`studio-ui-save-repeat.log` | 单次复跑及连续 5 次复跑，包括再次复现的保存失败 |
| `verify_studio_roundtrip.py` | 本轮五项联调探针，禁止指向真实工作树写测 |
| `studio-roundtrip.log`、`studio-roundtrip-results.json` | 资源保留、恢复及两个校验缺口证据 |
| `studio-export-build.log`、`studio-export-verify.log` | 事务输出重构建及成品校验 |

建议后续优先在 Studio 自己的授权工作树适配动作校验与模型绑定保护，再做动作编辑功能，同时排查 Windows 间歇性保存失败。当前保持本体已验收版本和现行资源接口，不启动新玩法或重构。本轮仅修改本记录、当前状态及资源接口的验证状态说明，不修改运行时代码。隔离验证目录逻辑文件总量约 234 MiB，保留本地证据，没有自动清理。

仍未覆盖真实多人延迟、全部 GPU/光影组合、生产世界降级、空缓存新机器，以及 Studio 完整动作编辑与客户端播放。不要据此宣布零缺陷或全面兼容。
