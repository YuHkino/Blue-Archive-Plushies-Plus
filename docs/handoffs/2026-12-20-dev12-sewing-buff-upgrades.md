# 2026-12-20 · dev.12 缝纫机与自选增益交接

供 DeepSeek 和后续维护者接手。目标环境为 Minecraft 1.21.1、NeoForge 21.1.268、Java 21，版本 `0.3.0-alpha.1-dev.12`。

## 工作区边界

本地分支 `feat/held-buffs-on-main`，接手时 HEAD 为 `19cae24`。本轮未暂存、提交或推送。工作树已有 dev.10、dev.11 的增益、材质分层、光影兼容和用户模型改动，不能把相对 HEAD 的整份 diff 归给本轮。请优先查看当前工作树及未跟踪文件，尤其是新 Java 类、模型 JSON、纹理、配方和测试。两个开发者同时改动时先比较文件，保留对方新增的内容。

[操作与完整配方](../buff-upgrades.md) 已替换讨论稿。用户确定双手主手优先、增益槽与图腾充能独立、使用最新缝纫机模型、只跑自动测试。以下成本及变体解锁条件为本轮试玩设定，可根据实测调整。

## 玩法和实现入口

Java 路径相对于 `neoforge/src/main/java/dev/bapp/`，资源路径相对于 `src/main/resources/`。下文的物品、数据键均用 `blue_archive_plushies_plus` 命名空间。

- `Bapp.java` 注册 sewing_station、blank_pattern、菜单和创造物品。工作台缝纫机配方为 I.. / I.R / PPP，I 铁锭、R 红石粉、P 任意木板。空白纸样为纸加线。相关资源在 `data/blue_archive_plushies_plus/{recipe,advancement/recipes/misc,loot_table/blocks}`。
- `SewingStation.java` 负责四向放置及交互。无方块实体。每位使用者有独立的临时工作槽，关闭时退回，背包满可能掉落。不要将它当共享库存或自动化容器。
- `SewingMenu.java` 服务端校验使用距离、玩家状态、光标、槽位、纸样和材料。先清点背包及快捷栏再扣料，不取副手。创造免材料。按钮沿用原版菜单协议，0 充能，1 关闭增益，1000+i 学习，2000+i 制作，3000+i 安装。款式顺序取自 `bapp/plushies.json`，增益取自 `bapp/buffs.json` 按首次出现去重的列表。客户端和服务端需保持版本和顺序一致。索引仅用于菜单，不写入存档。
- `client/ClientSetup.java` 注册 `client/SewingScreen.java`。槽空时每页 18 款，槽中有娃娃时展示 2 行共 14 个效果及单独充能按钮。扩充效果前先补分页并同步更新 `scripts/verify.py`。简中、英语、日语、韩语均已更新。
- `Patterns.java` 将个人解锁写入玩家持久数据 `Player.PERSISTED_NBT_TAG` 下的 `blue_archive_plushies_plus:patterns`，用 `claimed` 标记免费名额，`doll/<id>` 标记款式。首款普通纸样免费，其余每款 1 张空白纸样。制作统一为羊毛 ×2、线 ×4。27 款普通加 7 款变体。由 `PlushEntity.startPress` 在基础款跳舞时调用发现逻辑，沿用 buffs.json 的 variants 关系，一次学会该角色所有变体，不占免费名额。尚未接入收藏册、战利品或交易。
- `HeldBuffs.java` 负责角色推荐、选择白名单及效果维护。每只首次安装用紫水晶碎片 ×1、线 ×2，此后免费切换和关闭。只取启用中的主手效果，否则回退副手，头戴无效。服务端用 NeoForge 的 `blue_archive_plushies_plus:held` EffectCure 标记来源，换手清理本模组持有的效果。同级或更强的外部效果接管时放弃标记。当前全部 I 级，剩余不超过 250 刻时刷新至 300 刻。
- 图腾充能沿用 `Rescue`，缝纫机和双手潜行对空使用共用原逻辑。一次消耗 1 个不死图腾，最多一层。复活保留娃娃及增益选择。只有充能的娃娃也能守护。

## 存档兼容

`PlushItem.java` 初始化物品的 `minecraft:custom_data`。其中 `blue_archive_plushies_plus:ability` 为字符串，取值 `locked` 表示新娃娃未付费，`off` 表示已解锁主动关闭，其余为允许的效果注册 ID，例如 `minecraft:speed`。保持独立布尔键 `blue_archive_plushies_plus:charged`。不要整块替换 custom_data，也不要删除 off。

`mixin/PlushMigrationMixin.java` 通过 `bapp.mixins.json` 在 ItemStack.parse 返回时检查原始 NBT。仅旧娃娃缺少 ability 时免费写入原推荐，已关闭的不会再次激活。第三方容器若绕过 parse 直接解码 CODEC，尚未确认能否继承旧效果。修改注册 ID 前应一起检查纸样和存档迁移。

## 模型来源

用户保存的 `models/sewing_station.json` 提供几何和显示参数，配套 `models/sewing_station.bbmodel` 提供内嵌贴图。两份源文件均保留。用 `python -B scripts/import_station.py` 生成运行时 `models/block/sewing_station.json` 和 `textures/block/sewing_station_noise.png`。当前 44 部件、235 面、256×256 镂空贴图。旧 `preview/export_models.py` 可能写回旧版模型，运行后须核对并重新导入最新版。

## 复验与交付

在根目录使用 Java 21 和已缓存的 Gradle 依赖，本机 GRADLE_USER_HOME 为项目下的 .gradle-home。以下命令只运行自动测试。

```powershell
.\gradlew.bat --offline build runGameTestServer --console plain
python -B scripts/test_materials.py
$jar = (Get-ChildItem build/libs/*dev.12.jar).FullName
python -B scripts/verify.py $jar (Get-ChildItem '*Blue Archive*.zip').FullName (Get-ChildItem '*BA Takanashi*zip').FullName
```

- 构建成功，17/17 项必需 GameTest 通过。见本机 `.local/dev12-build.log`。重点入口为 `test/SewingTests.java` 和 `test/PlushTests.java`，覆盖配方、扣料、纸样、变体、双手优先、独立升级和标准旧存档迁移。材质测试 3/3 通过。
- 本机用 `python -B scripts/voice_pack.py $jar voices/selection.json` 打包。产物在 `test-builds/0.3.0-alpha.1-dev.12/`。两个 JAR 均已对照原始资源校验，含语音版与独立资源包各有 665 段 OGG，三份压缩文件完整性检查通过。仅供本地试玩，无需将私人音频或测试包提交到仓库。
- 未启动客户端，未更改 PCL。由用户实测模型朝向、不同 GUI 比例和四种语言下的文字、换手夜视、满背包关闭界面、多人同机操作、跨维度与重启后的状态保留。后续交接建议单独记录版本、改动范围、存档影响、测试结果和未验项目。
