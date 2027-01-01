# Forge 1.21.1 · 1.2.0-beta.3-dev.7

基线 38fc9d800a65916e05096d7f8952a37dfd6ccf4e 已推送并核对 develop。干净树 746d89a8 构建通过，两轮专服 48/48，重启核验托管、身份。dev.7 为开发检查点，未发布。

第一批。接入本地语音池、公共 FeedbackPolicy 和 VoiceSchedule。无录音无轮询搜敌，重载及更换玩家停止播放并重建冷却。

第二批。复用 VoiceCaptions、StudentResources 和平板试听。Forge 52.1.22 使用 AddGuiOverlayLayersEvent 的 POST_SLEEP_STACK 层，字幕跟随当前语言与音频实例，试听沿用档案文本。

第三批。交互者单向接收有界角色与场景消息。手持轻触、长按、松开、摆放按压与救援接入。进食、遭遇和闲置在本地判定。保留 Forge 原有羁绊、解锁与救援结算时机。

第四批。共用 ExternalMusic、ImpMusic、NetMusicSource、MusicSources，启动时按 ModList 选择可选接口。原版优先，仅检测到相应模组才按 8 刻间隔更新已加载娃娃。未找到两项目对应的 Forge 1.21.1 发行件，不加载其他平台 JAR，不承诺实装联机兼容。

第五批。JEI 通过 compileOnly API 与 @JeiPlugin 发现，使用公共能力探测。接入缝制、增益和充能配方与预览，登录及数据包重载下发只读价格。平板通道版本 2，客户端与服务端须同版。

第五批验证进度。Forge JEI 19.76.1.484 补齐其自身依赖 mezz_config 0.7.1 后通过 54 项服务端测试。普通包继续排除可选依赖和录音。

## 自动验证和剩余验收

- JDK 21、Gradle 8.14.3、Forge 52.1.22。使用本地已核验的 JEI common API，离线 build、verifySkeleton、Spotless 和 16 项 Python 资源测试通过。普通包 214 份 JSON、34 款模型、2 套动作，不含 JEI 实现与录音。未改动 common、NeoForge、Fabric 源码，未重跑两端完整客户端。
- 不装 JEI、装 19.21.0.247、装 19.76.1.484 与 mezz_config 0.7.1，三组均为 54/54。无 JEI 和新版组还核验了跨进程身份及托管。专服检查加载状态、菜单价格和服务条件，客户端配方展示与转移仍待实机验证。
- 两份本地语音产物比对通过。623 个声音事件逐个对应 Ogg 文件及中英日韩字幕，覆盖 8 类场景。变体删除标记不算录音。莉音缺录音，按静音处理。资源检查不代表逐条听审。详见[构建方法](../../forge/README.md)。
- [Net Music](https://modrinth.com/mod/net-music/versions?g=1.21.1) 和 [IamMusicPlayer Renewed](https://modrinth.com/project/1XSEiZPP/versions?g=1.21.1) 未找到此目标发行件。用临时模拟音源检查原版无音乐时接入、同一区块缓存及撤回回退。未验证真实模组接口绑定、多人同步和停播时序。

实机请新建测试世界。先验证普通包无录音时静音、原版唱片与无 JEI 开机，再换含语音版测试按压、长按松开、进食、遭遇、闲置、救援、字幕开关、四语切换、试听互斥和资源重载。双人检查只有交互者接收提示。装 JEI 后检查缝制、增益、充能、锁定纸样与重载后的材料价。
