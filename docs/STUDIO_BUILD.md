# Studio 对接本体构建接口 v1

适用于 1.2.0-beta.2.7。内容协议仍为 [BAPP Content 1.x](STUDIO_CONTENT.md)。本体负责转换、编译和校验。Studio 可在未安装 Minecraft 的电脑上编辑，实际打包须由有可信本体、Python 和 JDK 的机器执行。

## 发现和选择

在可信本体根目录运行 `python -B scripts/build.py --targets`，读取标准输出的单个 JSON 对象。检查 interfaceVersion 等于 1，从 targets 中仅展示 buildable 为 true 的键。显示 minecraft、java、status、loaderVersion、storageSchema 和 artifact，忽略未知扩展字段。不要解析 Gradle、硬编码发行文件名、根据 scope 猜测支持状态或把样例作为完整 Fabric。

modVersion 是共同版本号。Fabric 的运行时版本还包含 suffix。旧的 `scripts/local_bundle.py --targets` 仍返回简单的目标到范围映射，未指定目标的旧打包命令仍只构建 NeoForge。

## 一次编辑，多目标校验

```text
python -B scripts/content.py export .local/original
python -B scripts/content.py check .local/edited
python -B scripts/content.py inspect .local/edited
python -B scripts/content.py review .local/edited --out .local/review
python -B scripts/content.py check .local/edited --locked
python -B scripts/build.py --all --source .local/edited --label studio-check-01
```

1. original 是基准。Studio 另存完整 edited 目录，保留未知字段和未修改资源。只读往返时对比 inspect 的 contentSha256。目录只允许协议声明的 JSON 和 PNG。录音、备份、脚本及链接放在内容目录外。
2. 核对四语、学生资料、变体事件、缝纫材料和模型引用。增删 ID、修改视觉或生命周期时，由本体维护者审核 review 输出与 scripts/compat/roles.json 的差异，并按[生命周期规则](STUDIO_LIFECYCLE.md)处理。不得自动覆盖历史锁。已发布 ID 不能靠删文件回收。锁不匹配时停在预览，打包应失败。
3. 每次选一个新标签。工具调用请用参数数组传递路径，捕获退出码与日志。退出码非零时显示诊断并停止，勿回退到旧包。单端将 --all 换为 --target 和发现的目标 ID。详细依赖与测试模式见[构建说明](BUILD_TARGETS.md)。
4. 读取 test-builds/<modVersion>/<label>/build-report.json，检查 interfaceVersion、modVersion、label、targets 的目标集合。每个目标的 contentSha256 必须等于同一快照的 inspect 值。摘要基于路径和原始字节，CRLF 与 LF 不同，勿对源文件自动格式化。目标 JAR 因平台实现不同不应比较跨端哈希。
5. 在目标子目录读取 manifest.json，按 artifacts 中的文件名与 SHA-256 逐项验证。gameTests 为空表示没有运行，plain 和 jei 为已通过的用例数。localOnly 不能作为发布许可。语音由受信任本地操作员额外传 --voices，普通构建无需语音库。

构建不会写回核心资源。要让远端构建新增角色，本体维护者须先将审核通过的内容转换结果、相关历史锁和署名纳入可信本体提交，走代码复核后再执行构建。远端默认读取本体提交，不读取 Studio 分支，不执行外部快照中的构建脚本。当前没有 Studio 自动推送或自动发布功能。

## 工具开发侧验收

- 未编辑导出再导入，摘要不变。修改一项已有学生四语资料，两端应同时更新。
- 新增角色后先验证未审核历史被拒绝，审核通过后验证双端 ID、模型、贴图和四语。隐藏与下架按生命周期执行，检查旧 ID 安全。
- 缺失翻译、非法事件或材料、错误版本、未知构建目标、重复标签、错误语音清单均须报告失败。传入同一内容快照分别检查单端与双端构建。
- 更换本体修订时重新查询目标。同一接口版本下只需更新目标显示，内容语义变动另行协商。
