# dev.15 交接 · 交互、定姿胸针与客户端设置

版本 `0.3.0-alpha.1-dev.15`，Minecraft 1.21.1 / NeoForge 21.1.268 / Java 21。分支 `feat/dev15-interactions` 从 `main` 的 `cd5b94c` 创建。保留上一轮重写的双语 README 结构，未推送或合并。本轮修改和新增资源位于工作树，接手时一起检查未跟踪文件。

## 已确认的行为

- 用户最终选择只用定姿胸针。铁粒和青金石各 1 个无序合成，可重复使用。右击已放置的娃娃，取服务器处理点击时的世界朝向，5 刻平滑恢复正常比例。音乐不再带动该娃娃旋转、上下弹或发出音乐粒子。空手长按和潜行收回仍生效，再用胸针解除并直接跟回共享时钟。缝纫机没有定姿按钮。
- 服务器按游戏刻采样，网络延迟和客户端插帧会带来小角度偏差。主观视角若禁用舞蹈或旋转，锁定仍取服务器的音乐角度。当前保留音乐判定，锁定中若音源仍在播放，空手按压仍可学会相关变体。
- 配置中的 musicRotation 是个人显示偏好，仅关闭旋转时仍有回弹。musicDance 关闭本机的整段音乐舞蹈。两者都不修改物品状态。
- 每款普通纸样从第一款起消耗空白纸样 ×1。原有已学会款式保留，旧 claimed 字段不再使用。缝制仍消耗羊毛 ×2、线 ×4。变体沿用互动解锁。
- 未复现新娃娃生存模式首次安装免扣料。仍需紫水晶碎片 ×1 和线 ×2。材料只看背包与快捷栏，支持分散堆叠。工作槽放入未升级的娃娃后，材料图标显示现有数量与需求，红色缺料，绿色足够。选效果后点击解锁并安装。创造模式、已开启过的槽、旧版迁移已赠送的槽不再收费。充能与增益不互相消耗。

## 代码导航

以下 Java 文件在 `neoforge/src/main/java/dev/bapp/`。

- `mixin/PlushHandMixin.java` 和 `PlushItem.squeezing` 针对原版 ItemInHandRenderer.itemUsed 重置装备高度。只在同一只手正在用娃娃时取消重置。换物、放置保留原版行为。混入仅在客户端加载。
- `SewingStation` 增加 lowered，复用 PlushBlock 对干燥下半砖的判断。上下移模型和碰撞框均为半格。旧机器首次打开或底部方块更新后纠正位置。需要稳定支撑面，拆除支撑时掉落。scripts/import_station.py 从原有 JSON 和 bbmodel 导出 4 向 × 2 高度，普通物品显示保持原样。
- `PosePin`、`PlushEntity`、`client/PlushRenderer` 与 common 中的 Dance.pinned 处理定姿。物品 custom_data 中 blue_archive_plushies_plus:pinned_yaw 为浮点角度，缺键表示未锁定。方块依旧保存完整娃娃，更新包只传姿态和时钟等必要数据。按压使用独立 Press 曲线。
- `RescueBurst` 把复活时多次发送普通粒子改为一次发送实体 ID 和主题色给追踪者及本人。客户端 `AccentParticle` 控制自绘音符与星芒、全亮显示、渐隐和复活星环。音乐按全视野预算轮流采样，仅在待发射时收集候选。游戏粒子设为最少时两者关闭。scripts/dev15_art.py 生成定姿胸针、粒子及对应资源定义。
- `client/Feedback` 与 ClientSetup 注册 NeoForge 原生配置页。各项和默认值见 README。原有 voiceVolume 和 musicParticles 键继续使用。收藏册搜索匹配当前语言或 ID，学院按钮左右点击循环切换。星标写入当前客户端配置，跨世界共享，独立于玩家收集记录。HandbookRoster.academy 为基础款建立学院映射，变体继承。新增角色时请核对映射，默认归其他。
- SewingMenu、Patterns、HandbookItem.Progress 删除首次免费逻辑，压缩标志数组和收藏册消息。缝纫机、JEI、收藏册与四语言文案同步。增益等级和白名单不变。
- 新增物品、粒子类型和消息，客户端与服务端都应更新到同一 dev.15。不要把此版本客户端直接连接 dev.14 服务端。未增加语音字幕，当前本地音频没有可核对的四语逐句文本。

## 自动测试与边界

本轮只做自动测试，未开客户端或修改 PCL。使用本地 JDK 21 与项目缓存，JEI 隔离目录的准备见 [dev.13](2026-12-20-dev13-jei.md)。

```powershell
$env:GRADLE_USER_HOME = "$PWD/.gradle-home"
.\gradlew.bat --offline build runGameTestServer
.\gradlew.bat --offline build runGameTestServer -PtestWithJei
Get-ChildItem build/game*/logs/latest.log | Select-String 'All 25 required tests passed'
python -B scripts/test_materials.py
python -B scripts/verify.py (Get-ChildItem build/libs/*dev.15.jar).FullName
```

两轮各 25/25，通过 JEI 34/14/1 注册探针。新增覆盖双手各连续 32 次使用、机器支撑高度切换与支撑拆除、胸针合成/定姿/手压/同步/重载/收回/解除、缺料及拆分扣料、首款纸样和搜索星标。材质 3/3。两个 JAR 对照原资源包校验通过。额外用本机 .local/CheckDance15.java 对成品包做 1,048,576 次姿态数值检查，未测 GPU 帧率。系统性能计数器和 NeoForge 版本检查有环境权限告警，GameTest 均正常完成。

测试目录为 test-builds/0.3.0-alpha.1-dev.15/。含语音版仍为 665 段，Rio 缺录音。请重点实测副手连点时的真实手部表现、半砖上机器点击、定姿角度、光影下粒子观感、JEI 和配置页、收藏册搜索与星标重启保持。尚未做真实多人延迟、不同光影或大量娃娃的 GPU 压力测试。
