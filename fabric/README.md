# Fabric 1.21.1 实验版

基于 develop 的 c75e461（1.0.0-rc.1）。独立 Gradle 工程，根构建继续产出 NeoForge 版。开发环境使用 JDK 21、Gradle 9.2.1、Fabric Loom 1.14.10、Loader 0.18.4 和 Fabric API 0.116.19+1.21.1。

**只用新建测试世界。** 两端使用相同 Fabric 实验版及 Fabric API。不要与 NeoForge 版混装，不要用这个 JAR 打开原版模组的世界。启动检查会拒绝带有 NeoForge 伙伴台账或交接日志的世界，但不能识别所有旧档。没有跨加载器迁移或回退功能。

## 从仓库根目录构建

```sh
./gradlew -p fabric build
./gradlew -p fabric runGametest
```

Windows 使用 gradlew.bat。成品位于 fabric/build/libs/。单独执行 build 不会运行 GameTest。测试世界位于 fabric/run/。原有 scripts/loader-probe/fabric 仍是单款探针。

## 试用

1. 创造物品栏的 BAPP 分组包含缝纫台、空白纸样和当前 34 款娃娃。生存模式沿用原有缝纫台配方和纸加线的空白纸样配方。
2. 打开缝纫台，悬停查看提示。灰色款点击消耗一张纸样学习，绿色款点击缝制一只，默认消耗两块羊毛和四根线。紫色款需按提示互动解锁。创造模式直接缝制。服务端读取 sewing.json，界面仅显示默认材料。
3. 右键顶面放置，空主手右键按压，潜行空主手右键收回。支持下半砖、手持揉捏、头戴、唱片机和音符盒节拍。按压使用固定时长，冰层使用简化透明渲染。

## 验证边界

- 复用 common、RoleLifecycle、SewingCosts、SewingStation、四语文本和模型资源。Fabric 使用独立的方块实体、玩家附件、菜单同步及游戏事件接入。
- Fabric GameTest 覆盖目录、放置与收回、组件序列化、半砖与掉落、配方、缝制扣料、按压和解锁条件、节拍以及旧档标记拒绝。部分条件直接调用规则方法，未模拟整个游戏过程。NBT 往返不等于实际跨重启验证。
- 尚未移植伙伴登记和台账、夏莱平板、羁绊、强化救援、赠礼和找回、完整动作与语音系统、JEI 集成。没有第三方容器兼容保证。
- 尚需在真实客户端检查模型、手持、头戴、透明材质、菜单及四语排版，并在双人专服验证同步、断线重连和重启。未宣称与 NeoForge 功能对等或可公开发行。
