# 1.1 音乐兼容专项

基线为 develop c75e461（1.0.0-rc.1），按用户要求提前开展，保留 1.0 候选版的发布状态和验收边界。beta.1、beta.2、beta.3 为开发批次，合并测试版本为 1.1.0-beta.3，仅进入 develop，不打标签或发布。

目标为 MC 1.21.1、NeoForge 21.1.268、Java 21。只使用服务端播放状态和位置。未获取音频、链接、歌词，不依赖客户端播放成功或实际 BPM。不改解锁模块、存档和网络格式。

beta.1 已接入通用 MusicSources 与服务端入口。原版唱片、有效音符盒优先，外部音源按距离，等距时较早开始者优先。按维度隔离，8 tick 采样，12 tick 固定舞步，16 格球形上限。沿用既有摆件同步和停止余动。

beta.2 通过 IMP 公共 IamMusicPlayerAPI 和 MusicRingerAccess 接入。3.24.4 的按世界重载可能解引用不存在的 ring，改为在有需求的世界每次采样调用无参接口后按 ServerLevel 身份过滤。

beta.3 编译通过。NetMusic 按需检查娃娃所在区块及周围八区块内现有方块实体，按采样周期去重。播放器读取 isPlay 与剩余时间，大喇叭读取广播状态与半径。没有注册全世界扫描或附加计时器。

首次双装发现空音箱的 setPlaying(true) 会被 canPlay 拒绝。改为只在测试中让真实设备从 NBT 读取 Playing 标记，加入真实 ring 并在同一 tick 内关闭。双装 141 项通过，含 NetMusic 大喇叭。新增摆件时钟、延迟加入、同步标签和停止余动检查后，双装、单装 NetMusic、单装 IMP 和不装音乐模组四组均通过 141 项。单装 IMP 仅验证音箱启停及距离，摆件同步标签测试使用 NetMusic 播放器。

额外抽查使用 Java 21 和构建后的 JAR。随机种子 1103，从 1 个设备递增至 160 个，每轮 800 次查询，与逐点求最近有效音源对照，128000 次一致。160 个设备和每轮 256 次查询，预热 10000 轮再测 10000 轮，索引重建及查询合计中位数约 0.25 ms，P95 约 0.76 ms。仅为并行构建期间的独立算法抽测，未计入维度、设备读取、区块检查或渲染。

## 可复现的隔离测试

以下均为 Modrinth 上 MC 1.21.1 的 NeoForge 文件。各模组和前置按原项目说明另行安装，BAPP 不包含其代码、音频或播放器。只使用与测试环境匹配的发行包。

| 组 | 文件与版本 ID |
| --- | --- |
| net | [Net Music 1.5.2](https://modrinth.com/mod/net-music/version/ePPjVRpW) |
| imp | [Iam Music Player Renewed 3.24.4-1.21.1-alpha1](https://modrinth.com/project/1XSEiZPP/version/jmzbC5Gd)、Architectury 13.0.12 (`xGfBrBzj`)、Cloth Config 15.0.166 (`hKRoaPL6`)、Otyacraft Engine Renewed 3.7.3-1.21.1-beta1 (`9gxrgcqf`) |
| both | 以上两组全部文件 |

使用 Java 21，按[构建说明](../development.md)准备离线缓存。在新的 `.local/music-test` 目录建立 `isolate.gradle`，内容如下。

```groovy
gradle.beforeProject { p ->
    def mode = p.providers.gradleProperty('musicRun').get()
    assert mode in ['net', 'imp', 'both']
    p.layout.buildDirectory.set(p.layout.projectDirectory.dir('.local/music-test/' + mode))
}
```

各组文件分别放到 `.local/music-test/<组名>/schema3/gametest/mods/`，在项目根目录运行以下 PowerShell 命令。不要使用玩家实例作为测试目录。

```powershell
foreach ($mode in 'net','imp','both') {
    .\gradlew.bat --offline --project-cache-dir .local/music-test/cache --init-script .local/music-test/isolate.gradle "-PmusicRun=$mode" runGameTestServer
    if ($LASTEXITCODE -ne 0) { throw "GameTest failed for $mode" }
}
```

核对控制台 `BAPP music fixture` 的 netmusic 和 iammusicplayer 布尔值与分组一致，并检查每组的 `schema3/gametest/logs/latest.log`。不装音乐模组及带 JEI 的环境另用 `python -B scripts/quality_gate.py`。没有音乐模组时设备测试只会验证无音源回退，不能替代上述三组。

## 识别边界与后续验收

- 仅认服务端报告的状态。IMP 按 API 的空间位置计算，耳机、移动设备以及客户端单独播放需要实机复核。NetMusic 播放器以服务端倒计时和播放标记为准，可能包含歌曲结束缓冲。大喇叭取配置范围与 16 格中的较小值。没有专门适配车万女仆背包。
- 可选接口在启动时绑定。绑定失败只跳过该项，运行异常时只暂停对应维度该适配器，约 1200 游戏刻后按需重试。不会新增持久化字段、网络包或 Studio 条件。
- 双装日志出现 IMP 的 `boombox_controller` 掉落表与配方缺少同名物品，以及 NetMusic 的 `tlm/music_player_backpack` 缺少车万女仆配方序列化器。未改写第三方数据。以上项目不在本次通过的设备范围内。
- 进入 1.1 RC 前仍需使用有权播放的测试内容，在客户端和两人服务器确认真实播放、暂停、自然结束、切歌、晚加入、跨维度、音源重叠与卸载，复核音乐解锁和指定唱片解锁。对比无音乐模组与双装时密集摆件的服务器耗时和帧率。

## 本地结果

1.1.0-beta.3 普通版质量门禁通过。Python 81 项，未装音乐模组时无 JEI、含 JEI 各 141 项，加上三组音乐模组环境共五组。JAR 检查、角色目录 before / after / restart / next 四阶段通过。测试仅操作隔离世界，未播放歌曲或启动客户端，尚未通过 1.1 RC 实机验收。

普通版 2943713 字节，无内嵌 JAR 或 OGG。SHA-256 为 `f28cc229331a6ab062653ca569f058b078aa151399feed376eb4ea262c7ff9c1`。

从 `702d268` 对应的暂存内容导出干净源码，离线构建与 `verify_current.py` 通过。该次 JAR 的 SHA-256 为 `a382f5187af245f7e6cfe0682fe91b163f0080e643438614f0f91f524e19a0da`。与上轮本地结果逐项比较，文件清单相同，107 个文本文件只有 CRLF 与 LF 差异，所有类文件一致。以上摘要仅对应各自测试包。
