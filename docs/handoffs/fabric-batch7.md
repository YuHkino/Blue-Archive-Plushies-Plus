# Fabric 第七批 · 语音与音乐联动

第六批提交 `f86ae6648f0e7dc680045221894b305e59d8583e` 已推送 develop。树 `9dbb9ac35ef5d4439eef2a552af2c8f2fc079547` 干净导出，Fabric 36、NeoForge 各 141、动作及轮盘 11、双端普通包验证通过。main 仍为 c75e461。以下为 dev.5，顺序为播放、字幕、鉴赏、可选音乐联动、构建验证。

## 7.1 语音运行时

37/37。沿用 StudentCatalog、FeedbackPolicy、VoiceSchedule，StudentResources 移入 1.21.1 共享客户端目录。交互提示只向操作者发送角色与场景。闲聊、遇敌、进食在本地检测，无语音池时不查询附近生物。救援优先并保留无声动画。

## 7.2 四语字幕

38/38。按语音事件匹配字幕，HUD 跟随当前语言，缺字幕不拼造。设置存于 Fabric 的 bapp-tablet.properties。验证双层清单继承、四语和旧池无字幕行为。

## 7.3 平板语音鉴赏

39/39。图鉴按已收集款式展示，类别切换、上一条、试听与停止、下一条、字幕滚动。切换款式或页面、退出、重载时停止试听，试听不产生服务端动作。验证旧包回退、去重和空清单。

## 7.4 可选音乐联动

ExternalMusic、ImpMusic 和 NetMusicSource 移到 1.21.1 公共目录，各加载器只提供模组存在性判断。保留原版优先级、距离上限和缓存。Fabric 在 build/music-gametest/mods 放置 NetMusic 1.5.2、Iam Music Player Renewed 3.24.4 alpha1 及依赖，以 -PbappMusicFixtures runGametest 强制检查两者同时加载，41/41 通过。只设置服务端设备状态，覆盖播放器、扩音器、音箱、距离、停止、晚加入、同步标签和唱片条件隔离。日志有第三方 boombox_controller 掉落表和配方、未安装女仆时的背包配方解析错误。未验证实际音频和第三方配方。

## 7.5 构建与回归

- Fabric 普通环境 41/41，日志确认两个外部模组均未加载。双模组环境 41/41，日志确认两者均已加载。额外依赖为 Architectury 13.0.12、Cloth Config 15.0.166、Forge Config API Port 21.1.6、Otyacraft Engine Renewed 3.7.3 beta1。第三方 JAR 不进构建产物。
- NeoForge 普通包构建及 verify_current 通过，无 JEI 与有 JEI 均 141/141。资源脚本 15/15。普通 Fabric 包检查了四语各 805 键、档案、进度、动作文件、客户端类及测试代码与录音排除。
- [打包命令](../../fabric/README.md)使用同一份私有输入。普通包、内置版、独立 ZIP 位于本地 test-builds/1.2.0-beta.2-dev.5/fabric07/。623 段唯一录音均有四语字幕，覆盖 33/34 款，rio 缺录音。核对了内置版保留普通包所有文件、ZIP 与内置资源逐文件一致、鉴赏与互动池同步。没有上传素材。
- 待验收：在新世界分别试无声、资源包、内置版，切换语言和资源，核对长短按、救援、闲聊、遇敌、进食以及试听停止。双客户端验证仅交互者听到提示、同一声源动作同步、切换维度和断线恢复。未启动客户端，未验证实际听感、画面、第三方真实播放或单独安装其中一个音乐模组。
