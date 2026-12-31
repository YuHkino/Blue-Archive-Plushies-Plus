# Java 可读性与维护规范

人类维护者应能从名称、控制流和单位判断代码意图。上下文预算靠按需检索、模块边界和交接记录控制，不靠压缩源码。

- 使用四空格缩进，关键字和运算符留空格，每行聚焦一个动作。目标行宽 120 字符，工具自动折行。长资源标识、URL 和无法安全拆分的字面量允许例外。
- 新增及实质修改的条件和循环使用花括号。分支过多时先按业务阶段提前返回。保留空值保护、短路顺序、权限检查与副作用的先后关系，不预先计算全部条件。
- 使用局部变量解释复杂参数、索引或嵌套选择。优先显式导入类型。同名冲突、可选依赖隔离和独立编译测试片段可保留全限定名。不要为减少行数使用含义模糊的缩写。
- 有业务意义的时长、容量、距离、概率使用含单位的命名常量，保留原类型和溢出语义。简单下标、坐标和 0、1 等结构值无需机械抽取。注释解释非直观原因或边界，避免重复描述代码。
- 只涉及排版和导入的改动与行为相关修改分开审查。共享源码和两端接入代码遵循同一规则。修改公共代码时验证双端，有关存档或交接的修改另做恢复测试。
- 格式化只在开发工具中运行。不要在客户端启动、常规打包或 Studio 内容导入过程中隐式改写源码。

## 开发者检查

使用 JDK 21 和根目录 Gradle Wrapper。首次运行需要从 Maven Central 解析独立的格式工具，缓存齐备后可加 `--offline`。Windows PowerShell 使用

```powershell
.\gradlew.bat -PbappFormatOnly --project-cache-dir .local/format/cache spotlessCheck
```

Linux 与 CI 使用

```sh
sh gradlew -PbappFormatOnly --project-cache-dir .local/format/cache spotlessCheck
```

在干净的工作区将末尾任务换成 `spotlessApply` 可批量修改。先核对工作树，不要覆盖他人的未提交改动。格式任务使用独立构建文件，不能和模组打包任务放在同一次调用。范围见 [format.gradle](../gradle/format.gradle)，新增源码目录时一并登记。CI 只检查格式。Spotless 与 google-java-format 的 AOSP 模式负责排版，花括号、命名、布尔条件的业务含义和同名类型冲突仍需人工评审。

## 独立审查与追溯

先让源码提取测试适应换行，再单独提交机械排版，最后提交表达改写和验证。禁止把业务改写放进忽略列表。取得纯排版提交的完整 SHA 后才可另建 `.git-blame-ignore-revs`，每行一个完整 SHA。用 `git blame --ignore-revs-file .git-blame-ignore-revs -- <文件>` 按需跳过机械变更，保留原始历史。
