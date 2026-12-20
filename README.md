# Blue Archive Plushies Plus

A fan-made Minecraft 1.21.1 mod for NeoForge. Squeeze, wear and display 34 Blue Archive plush designs including variants. Placed plushies dance together near playing jukeboxes and repeated note blocks. Includes Simplified Chinese, English, Japanese and Korean.

## 0.2.0-alpha 试玩

物品栏和快捷栏的娃娃图标使用正面光照，世界内渲染仍受环境光影响。

放置时采用原始模型尺寸，相比 0.1.0 边长增大 25%。手持和头戴沿用资源包中各角色的显示设置。

Java 21，开发及测试使用 NeoForge 21.1.268。将 build/libs 中的模组 JAR 放进对应实例的 mods 文件夹。多人游戏时服务端和客户端均需安装，模型已内置。

- 在创造模式 Blue Archive Plushies Plus 页获取全部 34 款娃娃（含变体和独立版星野）。也可使用 `/give @s blue_archive_plushies_plus:hoshino`，可用 ID 见 [角色清单](src/main/resources/bapp/plushies.json)。
- 对空长按使用键，松开回弹。上下按压、左弯和右弯按 50%、25%、25% 随机选择。动作由各客户端独立抽取。
- 右击完整支撑面或干燥下半砖的顶面，按玩家朝向分 16 档摆放。双手留空，潜行右击收回。生存模式破坏也可掉落。
- 拖进头盔槽即可佩戴，无护甲加成。手持和头戴不会随音乐跳舞。
- 在娃娃 16 格内播放唱片。每 0.6 秒回弹一次，五拍转一圈。这个节奏沿用预览，暂不分析各首唱片的音频。弹出唱片或自然播放完毕后，娃娃会平滑归位。
- 连续触发音符盒三次起舞。以第一处音符盒为中心，16 格内的音符合并为一组。间隔少于 2 游戏刻按和弦处理，超过 24 刻视为停奏。按第二、三次间隔定拍，过快时每两拍或四拍弹一次。范围重叠时优先跟随先开始的唱片。
- 同一音源使用服务器共享时钟。摆放时间不影响节拍，旋转以各自摆放朝向为基准，想要始终面朝同一方向可朝同一方向摆放。
- 语音、图腾、增益、陪伴、合成和收藏进度尚未开放。缝纫机和收藏册仅保留美术资源。

## Development

Use JDK 21 and the checked-in Gradle wrapper. The first run needs network access. On Windows run

```powershell
.\gradlew.bat build runGameTestServer
Get-ChildItem build/libs/*.jar | ForEach-Object { python scripts/verify.py $_.FullName }
```

On Linux or macOS use `./gradlew build runGameTestServer` and `python3 scripts/verify.py build/libs/*.jar`. The Python 3.9+ check inspects the packaged assets. GameTests cover server behavior and motion math. Camera angles, shading and clipping need a separate visual check.

- Keep animation math in `common` free of Minecraft imports. Keep registration, use events, save data and rendering in `neoforge`. Only 1.21.1 NeoForge is implemented.
- Stable character IDs live in `src/main/resources/bapp/plushies.json`. Preserve these across releases and reuse them for future optional voice packs. Never rename a registry ID without a world migration.
- To extend the original pack import, add a mapping and all four short name translations, then run `python scripts/import_plush.py pack.zip classic-hoshino.zip`. Pass both ZIPs after the JAR to scripts/verify.py for the optional geometry and display comparison. Normal builds use checked-in assets and require no original ZIP.
- Music listens for server game events and sends transient clock changes through block entity updates. Keep new music sources in the platform layer and feed their timing into the shared Dance sampler. No audio assets or microphone access are needed.
- See [asset credits](CREDITS.md) before sharing.

