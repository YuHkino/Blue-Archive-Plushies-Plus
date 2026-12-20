# dev.14 交接 · 娃娃收藏册

2026-12-20 · 0.3.0-alpha.1-dev.14 · Minecraft 1.21.1 · NeoForge 21.1.268 · Java 21

延续 [dev.12 缝纫机](2026-12-20-dev12-sewing-buff-upgrades.md) 和 [dev.13 JEI](2026-12-20-dev13-jei.md)。本地分支 feat/held-buffs-on-main，HEAD 19cae24。已有多轮未提交修改，未执行暂存、提交或推送。交接请同时检查未跟踪的源码和资源，保留其他开发者的版本。

## 使用及设计决定

- 书 ×1 和空白纸样 ×1 无序合成。拿到书触发配方解锁。物品 ID 为 `blue_archive_plushies_plus:plush_handbook`。手持对空右击，副手也支持。创造页和原版配方系统已接入，无新增 JEI 自定义分类。
- 花名册每页 12 张卡，支持全部、已收集、未收集、变体。标题栏同时显示收藏和纸样总数。滚轮、左右方向键或箭头翻页，拖动大图旋转，右击复位，问号或缝纫机图标打开攻略。
- 34 款均能提前查看。普通款提示根据免费名额及纸样状态变化。变体提示对应基础款和音乐互动条件，右下角可跳转同一角色的其他款式。效果图标为角色推荐，实际增益由每只娃娃独立选择。
- 完成缝制或娃娃进入玩家物品栏后永久登记。收到赠品不会学会纸样，学习纸样也不会自动视为收藏。创造模式实际取得的娃娃也登记，旁观者不记。新旧玩家都可以补录背包里的娃娃，不追溯已失去的物品，不扫描箱子和已放置方块。书可借用，进度始终取当前读者。
- 本轮未增加陪伴计时、奖励、交易或掉落，也未修改模型源文件、角色数据、Buff、图腾或 JEI 依赖。配方和登记规则为本轮试玩选择。

## 文件及数据边界

Java 路径相对 `neoforge/src/main/java/dev/bapp/`。资源相对 `src/main/resources/`。

| 文件 | 作用 |
| --- | --- |
| Bapp.java、HandbookItem.java | 注册物品和服务端发往读者的 handbook 快照。两份稳定 ID 列表及首款免费标记。每次开启刷新，快照期间不实时更新 |
| Patterns.java、PlushItem.java、SewingMenu.java | 玩家 PERSISTED_NBT_TAG 下原有 blue_archive_plushies_plus:patterns 增加 collected/<id>。原 doll/<id> 和 claimed 保持不变。物品栏 tick 和制作成功时登记 |
| HandbookRoster.java | 筛选、分页与同角色跳转，使用原 PLUSHIES 和 HeldBuffs.variants()，无客户端依赖 |
| client/ClientSetup.java、client/HandbookScreen.java | 客户端开启、绘制、交互。详情用原物品渲染，模型颜色来自 Bapp.COLORS，消耗来自 SewingRecipes.Kind.SEW |
| data/blue_archive_plushies_plus | recipe/plush_handbook.json 与 advancement/recipes/misc/plush_handbook.json |
| assets/blue_archive_plushies_plus | 四语言 album.* 与物品名，models/item/blank_pattern.json，textures/item/blank_pattern.png 和 textures/gui/handbook.png |
| scripts/handbook_art.py | 用 Pillow 重建原创 32×32 折角纸样及 372×230 花名册底图。生成文件已入工作树，Gradle 不需要 Pillow。变更底图坐标时同步屏幕点击范围 |
| test/HandbookTests.java、test/SewingTests.java、scripts/verify.py | 合成、登记、旧数据、快照传输、筛选和成品校验 |

原 `models/plush_handbook.bbmodel` 与运行时 models/item/plush_handbook.json 及 textures/item/plush_handbook.png 对应。脚本已核对 23 个部件、106 个面、UV、显示变换和内嵌 PNG。不要用早期预览导出覆盖用户源文件。以后新增娃娃需稳定 ID、四语名称、配色、推荐效果与变体关系。当前右下区域按最多两个关联按钮设计，超过时应补分页。联机双方同步升级到 dev.14，旧客户端没有 handbook 消息处理器。

## 复验

使用上轮相同的两个隔离目录。带 JEI 的目录需有 JEI 19.76.1.484 和 Mezz Config 0.7.5，准备方式见上轮报告。确认日志中有测试完成行。

```powershell
$env:GRADLE_USER_HOME = "$PWD/.gradle-home"
.\gradlew.bat --offline build runGameTestServer
.\gradlew.bat --offline runGameTestServer -PtestWithJei
Get-ChildItem build/game*/logs/latest.log | Select-String 'All 22 required tests passed'
python -B scripts/test_materials.py
python -B scripts/verify.py (Get-ChildItem build/libs/*dev.14.jar).FullName
```

无 JEI 及带 JEI 各 22/22 通过，注册探针 34/14/1。材质测试 3/3，基础和含语音 JAR 均已对照两份原资源包校验。NeoForge 在线版本检查线程有回环连接告警，测试正常结束。本地日志为 .local/dev14.log 和 .local/dev14jei.log。

试玩目录 test-builds/0.3.0-alpha.1-dev.14/，仅安装一个 JAR。含语音版沿用 665 段，Rio 缺音频。未运行客户端、改动 PCL 或现有存档。请实测不同 GUI 比例下的中文及外语换行、模型旋转中心、冰冻小雪的半透明层、点击区域和多人读同一本书的表现。
