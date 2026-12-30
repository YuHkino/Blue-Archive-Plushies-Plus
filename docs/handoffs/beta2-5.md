# 1.2.0-beta.2.5 双端语音字幕 / Voice captions

在未提交的 Beta.2.4 工作区上开发，基线 develop `fb79bf5`，原工作区已备份。未改资源格式、存档或网络协议。

## 角色字幕 / Voice captions

两端进入夏莱平板 → 设置 → 角色字幕，默认开启。NeoForge 使用客户端配置 `voiceCaptions`，Fabric 延续 `bapp-tablet.properties` 的 `captions`。与原版环境音字幕开关独立。普通版仍可不带录音运行。

[VoiceCaptions](../../common/minecraft-1.21.1/src/main/java/dev/bapp/client/VoiceCaptions.java) 跟踪本地实际播放实例，按款式继承与声音路径匹配四语译文，居中绘制半透明深色背景。语言、宽度或台词变化时重新换行。无匹配时不显示。NeoForge 使用 RenderGuiEvent.Post，Fabric 使用 HudRenderCallback。以 Minecraft 音频引擎的活跃状态为准，不读取音频时长或做逐字同步。平板试听在页面内显示，不叠加 HUD。

Enable Voice captions in the tablet settings. The HUD follows the playing voice and current language. Missing audio or translations produce no overlay. Tablet previews keep their own transcript.

## 客户端表现复查 / Client differences

本轮针对语音、平板设置、伙伴定位及粒子做静态复查，以下差异仅记录。

| 项目 / Area | NeoForge | Fabric |
| --- | --- | --- |
| 语音 / Voices | 独立语音总开关、音量 / Master switch and volume | 音量调至零静音 / Mute via volume |
| 定位 / Locator | 持续 HUD 信息卡、世界和槽位提示，可配置 / Persistent HUD with configurable cues | 即时消息、世界与槽位描边 / Status message and outlines |
| 音乐粒子 / Music particles | 原生配置可调密度 / Adjustable density | 固定标准密度 / Standard density |

优先考虑将定位信息卡提到公共层。音乐粒子两端已有数量和距离限制，可按实测需要决定是否再增加配置。

## 验证 / Verification

- 双端普通版构建通过。无 JEI 和 JEI 19.76.1.484 各测一轮，每轮 NeoForge 141/141，Fabric 62/62。脚本 86/86，普通版完整性和四语检查通过。
- [无窗口字幕测试](../../scripts/test_voice_captions.py) 使用模拟音频与 HUD 运行公共处理代码，覆盖超过 5 秒、提前结束、切换实例、字幕开关、语言、隐藏界面、缺词和布局缓存。
- 两个本地内置语音包各 623 段录音，33 款有语音，莉音静音。解析变体继承后逐项核对两端 760 个播放池引用，均有四语字幕。星野示例语音已在两端资源中核对。
- 未启动客户端。实机请比较星野短句和长句、切换游戏语言、F1、静音、平板试听、资源重载及退出世界。观察定位和其他模组的 HUD 是否遮挡字幕。
- Client playback and HUD placement still need in-game testing. Local test bundles are not for distribution.
