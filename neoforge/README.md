# NeoForge 1.21.1

本目录存放 NeoForge 专用的 [Java 源码](src/main/java/dev/bapp/)和[加载器资源](src/main/resources/)。构建脚本位于[仓库根目录](../build.gradle)。根工程同时读取 [通用逻辑](../common/src/main/java/)、[1.21.1 共享实现](../common/minecraft-1.21.1/src/main/java/)和[公共资源](../src/main/resources/)。Fabric 的独立构建见 [Fabric 指南](../fabric/README.md)。

## 本地构建

使用 JDK 21，在仓库根目录执行。Windows 可将 `./gradlew` 换成 `.\gradlew.bat`。

```sh
./gradlew build
./gradlew runGameTestServer
```

普通 JAR 位于 `build/libs/`，不包含角色录音。发布前请按[构建和验证指南](../docs/development.md)使用隔离测试目录检查成品。

## JEI

玩家无需安装 JEI。构建时的 `jei_version` 只选择编译接口。若已安装 JEI，BAPP 会检查展示配方所需的接口，缺少时跳过自己的 JEI 联动。缝纫、解锁、强化和充能仍可使用。JEI 自身以及其他模组要求的前置仍需满足。

使用匹配的 JEI 测试时，在独立的 `build/schema3/gametest-jei/mods/` 下放入 JEI 及该版本需要的前置，再执行 `./gradlew -PtestWithJei runGameTestServer`。版本矩阵见[兼容性说明](../docs/COMPATIBILITY.md)。

仅在对应加载器的新建测试世界验收。两端 JAR 不可混装，伙伴存档格式不互通。
