# Blue Archive Plushies Plus

A fan-made Minecraft 1.21.1 mod for NeoForge. Collect, squeeze, place and wear Hoshino, Shiroko and Hina. Includes Simplified Chinese, English, Japanese and Korean.

## 0.1.2-alpha 试玩

物品栏和快捷栏的娃娃图标使用正面光照，世界内渲染仍受环境光影响。

放置时采用原始模型尺寸，相比 0.1.0 边长增大 25%。手持和头戴沿用资源包中各角色的显示设置。

Java 21，开发及测试使用 NeoForge 21.1.268。将 build/libs 中的模组 JAR 放进对应实例的 mods 文件夹。多人游戏时服务端和客户端均需安装，模型已内置。

- 在创造模式 Blue Archive Plushies Plus 页获取星野、白子和日奈。也可使用 `/give @s blue_archive_plushies_plus:hoshino`，另两个 ID 为 `shiroko` 和 `hina`。
- 对空长按使用键，松开回弹。上下按压、左弯和右弯按 50%、25%、25% 随机选择。动作由各客户端独立抽取。
- 右击完整支撑面或干燥下半砖的顶面，按玩家朝向分 16 档摆放。双手留空，潜行右击收回。生存模式破坏也可掉落。
- 拖进头盔槽即可佩戴，无护甲加成。放置和头戴时保持静止。
- 当前仅供基础交互试玩。音乐联动、语音、图腾、增益、陪伴、合成和收藏进度尚未开放。缝纫机和收藏册仅保留美术资源。

## Development

Use JDK 21 and the checked-in Gradle wrapper. The first run needs network access. On Windows run

```powershell
.\gradlew.bat build runGameTestServer
Get-ChildItem build/libs/*.jar | ForEach-Object { python scripts/verify.py $_.FullName }
```

On Linux or macOS use `./gradlew build runGameTestServer` and `python3 scripts/verify.py build/libs/*.jar`. The Python 3.9+ check inspects the packaged assets. GameTests cover server behavior and motion math. Camera angles, shading and clipping need a separate visual check.

- Keep animation math in `common` free of Minecraft imports. Keep registration, use events, save data and rendering in `neoforge`. Only 1.21.1 NeoForge is implemented.
- Stable character IDs live in `src/main/resources/bapp/plushies.json`. Preserve these across releases and reuse them for future optional voice packs. Never rename a registry ID without a world migration.
- To extend the original pack import, add a mapping and all four short name translations, then run `python scripts/import_plush.py path/to/pack.zip`. This regenerates catalogue models and textures. Normal builds use checked-in assets and require no original ZIP.
- See [asset credits](CREDITS.md) before sharing.

