# Forge 1.21.1 · 1.2.0-beta.3-dev.7

仅用于开发验证，使用正式命名空间。禁止装入已有玩家世界、与另一个 BAPP 包混装或作为可玩版分发。当前版本独立于现有两个 2.10 完整目标。1.20.1 计划在 beta.4 独立验证。

## 环境与命令

使用 JDK 21、Gradle 8.14.3、ForgeGradle 6.0.54、Forge 52.1.22、官方 1.21.1 映射。[Gradle 8.14.3 二进制分发](https://services.gradle.org/distributions/gradle-8.14.3-bin.zip)的 [SHA-256](https://services.gradle.org/distributions/gradle-8.14.3-bin.zip.sha256) 为 `bd71102213493060956ec229d946beee57158dbd89d0e62b91bca0fa2c5f3531`。将该版本的 bin 放入当前终端 PATH，确认 `gradle --version`。根项目 Wrapper 服务于现有双端，Forge 工程从仓库根目录用独立 Gradle 启动。首次准备依赖需要联网。

```powershell
$env:GRADLE_USER_HOME = Join-Path $PWD '.local/forge-gradle'
gradle -p forge --no-daemon build
gradle -p forge --no-daemon -PforgeGameTests runGameTestServer
```

在 Linux 上先设置 `export GRADLE_USER_HOME="$PWD/.local/forge-gradle"`，后两条命令相同。分别运行构建与测试，勿把两者合在一次调用。`build` 执行 `verifySkeleton`，检查 `forge/build/libs/` 的 JAR、四语、模型贴图、共享类及排除项。启用测试属性时单独合并测试类、正式类及资源的输出目录，关闭 JAR 任务并跳过客户端资源下载。测试批次使用模组 ID，实际日志必须含本轮五十四项成功标志。服务端测试限定当前命名空间，使用工程自己的 `forge/build/gametest`，不访问启动器和已有世界。核对输出中实际运行及通过的测试数量，不能只看 Gradle 退出状态。

## 动作与定姿

- 主手拿舞步场记板，右击已摆放的娃娃打开动作轮盘。也可副手持单件娃娃、主手持场记板对空使用，预设摆放后的动作。选择单次动作立即播放，潜行右击已摆放的娃娃可重播。角色可用动作由[公共目录](../src/main/resources/bapp/motions.json)决定。
- 手持定姿胸针右击已摆放的娃娃可固定当前朝向，再次使用解除。收回原件保留定姿和动作选择。重启不会重播单次动作。
- 在娃娃附近播放原版唱片，或连续触发音符盒。默认舞蹈跟随节拍，停播后回弹。自绘音符、星星及救援粒子遵循平板设置。展示框仍遵守伙伴身份限制。
- [验证记录](../docs/handoffs/forge-beta3-dev6.md)列出实机检查项。独立服务端测试不会渲染画面。

## 夏莱平板

用空白纸样和书合成一台平板，或从创意栏获取。主手或副手持平板，对空使用。赠送、收录和解绑时把平板放在主手、娃娃放在副手。

- 名册共用三端公共页面，提供学校、收藏、纸样状态、变体条件、材料与滚动档案。数据包重载后重新打开平板获取新价格。
- 伙伴页可收藏、查询、定位、收录、清除个人档案和确认解绑。清档保留物品身份，解绑另需确认且受充能、增益等限制。定位只读，附近查找限同维度已加载区域。
- 邮箱和赠送页使用下方同一交接系统。等待服务端回执后再操作。超时或更换手持物后重新打开平板。
- 本地偏好写入 `config/bapp-tablet.properties`。档案试听依赖已加载的声音事件，开发包不含录音。设置页中的舞蹈、旋转、侧弯、距离和粒子选项已接入。自动语音与字幕复用公共调度及字幕层，录音缺失时不播放。

## 伙伴与交接

1. 使用新建的 Forge 测试世界。副手拿伙伴，用 `/bapp profile` 检查档案。创造模式复制出的同号物品不能作为第二个有效伙伴使用。
2. 副手拿伙伴并备好礼盒。输入 `/bapp gift <在线玩家名> [颜色] [留言]`，例如 `/bapp gift Alex red Hello`。留言最多 80 字符。在 600 游戏刻内输入 `/bapp confirm`。服务端再次核对副手和收件人。
3. 用 `/bapp mail` 检查邮件。收件人用 `/bapp claim <UUID>` 签收或 `/bapp return <UUID>` 退回。寄件人可在签收前用 `/bapp recall <UUID>` 撤回。用 `/bapp history` 查看历史。
4. 遇到签收异常先停服备份整个世界，再检查玩家物品与台账。管理员可用 `/bapp storage audit` 和 `/bapp inspect <UUID>` 核对。不要手工删票据或单独恢复玩家文件。

## 缝纫与纸样

用纸和线合成空白纸样。电子缝纫机沿用公共合成配方。主手空时右击机器，选择款式。生存模式先学习纸样，再按配方制作 1–16 件。默认每件消耗 2 块羊毛和 4 根线。创造模式可直接制作。伙伴模式每次只制作一件，也可以从副手收录。把伙伴放进工作槽可管理增益和充能。

- 原有 8 款变体中，Beena 走纸样路线，其余 7 款由各自条件解锁。以[规则源](../src/main/resources/bapp/variant_unlocks.json)为准。支持定姿条件与原版音乐触发。第三方音乐沿用公共接口，尚无对应 Forge 1.21.1 实包验证。
- [服务端菜单](src/main/java/dev/bapp/SewingMenu.java)读取数据包中的 `blue_archive_plushies_plus:sewing.json`。成功重载会关闭旧菜单，失败保留上一份可用价格。Forge 菜单快照含目录签名，编码上限 32,600 字节。
- 共享 SewingStation、SewingGrid、SewingPanel、SewingCosts、SewingWire、VariantRules 和 VariantEvent。Forge 单独处理注册、事件、物品能力、玩家持久数据与菜单通信。Forge 直接编译公共 DirectoryPage。

## 普通娃娃验证范围

- [注册入口](src/main/java/dev/bapp/Bapp.java)按公共目录注册 34 款方块及物品。创意栏按生命周期展示。JEI 和音乐接口均为可选项。
- [构建文件](build.gradle)复用公共 core、StudentCatalog、RoleLifecycle、CompanionIdentity 和原模型、贴图、语言。物品模型构建时改用对应方块父模型，保留物品视角变换，源资源不变。
- 手持对空长按使用键揉捏。点击完整支撑面或干燥下半砖顶面摆放。主手空时长按已摆放的娃娃，松开回弹。主手空、潜行使用收回原件，副手可持物。头盔槽支持佩戴。
- [方块实体](src/main/java/dev/bapp/PlushEntity.java)保存单件物品及组件。伙伴摆放与收回需核验身份和位置。错配数据不能领取，保留原数据供排查。按压起止时间仅用于同步表现，持有者和按压状态不存盘。按住时每 3 tick 请求续按，9 tick 无续按自动释放。每秒采样已加载伙伴的陪伴距离。
- [GameTest](src/gametest/java/dev/bapp/ForgeSmokeTests.java)验证实际服务端及共享规则。客户端使用自定义物品渲染与顶点形变。第一、第三人称手持和展示框角度待实测。不要跨加载器互换世界。
- [目标规范](../docs/BUILD_TARGETS.md)仍限制 Forge 为 `buildable=false`，现有 CI 和 `scripts/build.py --all` 只构建 NeoForge、Fabric。参见[骨架基线](../docs/handoffs/beta3-dev1.md)、[普通娃娃](../docs/handoffs/forge-beta3-dev2.md)、[缝纫与解锁](../docs/handoffs/forge-beta3-dev3.md)、[伙伴与交接](../docs/handoffs/forge-beta3-dev4.md)、[夏莱平板](../docs/handoffs/forge-beta3-dev5.md)、[渲染与动作](../docs/handoffs/forge-beta3-dev6.md)与[本轮记录](../docs/handoffs/forge-beta3-dev7.md)。

## 语音和可选依赖

- 编译默认从 Maven 获取 JEI common API 19.76.1.484，可用 `-PjeiApiJar=绝对路径` 指向已核验的本地 API。运行普通版无需 JEI。客户端和服务端使用同一开发版，平板通道已升至 2。
- 带 JEI 的专服测试在原测试命令中追加 `-PforgeJeiTestJar=绝对路径`。19.76.1.484 还需要 `-PforgeJeiConfigJar=绝对路径` 指向 Forge mezz_config 0.7.1。两者只复制到工程隔离测试目录。每个参数含路径时请整体加引号。
- 本地语音测试需要 Python 3.11+ 和自备私有清单。先完成普通构建，再从仓库根目录执行 `python -B scripts/voice_pack.py forge/build/libs/bapp-forge-1.21.1-development-1.2.0-beta.3-dev.7.jar voices/listened32.json forge-local-01`。更换批次名以保留已有结果。使用生成的含语音 JAR，或使用普通 JAR 并在客户端启用独立 ZIP。测试产物仅供本地验证。
