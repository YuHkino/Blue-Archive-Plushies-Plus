# BAPP Studio 上游重新审计：dev.26.3

审计日期：2026-12-22
远端分支：`origin/develop`，提交：`2894d1e0dc3773c54e29c2cea688d7ecf053b58c`
Studio 当前分支：`feature/bapp-studio`，提交：`7496e45cf00bfd9fa0d58fc0d0afdd3e18215708`
旧 Studio 基线：`9ab330c`，Mod 版本：`0.3.0-alpha.1-dev.21`
新 Mod 版本：`0.3.0-alpha.1-dev.26.3`

## 审计结论

`develop` 已从 dev.21 的角色资源维护项目扩展为包含动作轮盘、伙伴历史、分页、可配置缝纫成本和严格资源验证的 dev.26.3 项目。Studio beta.2 仍能读取和维护旧的角色核心资源，但不能宣称已经兼容 dev.26.3。

当前安全结论是：

- 可以把 Studio beta.2 用于旧格式、已识别的角色核心资源浏览和受限编辑。
- 打开 dev.26.3 项目时，必须识别 `bapp/format.json` 并显示“资源接口较新，Studio 尚未完成适配”。
- 在新接口适配完成前，不应开放写入。至少应保留只读浏览、诊断和差异查看能力。
- 未知的动作、缝纫成本、学院、说话人和本地来源配置不得被静默忽略或重建。

远端 `develop` 的真实提交已通过 `git ls-remote` 核对为 `2894d1e`。普通 `git fetch` 曾因共享 worktree 管理目录拒绝写入 `FETCH_HEAD`，因此本次以远端提交号和只读对象审计为依据，没有切换或写入 `D:\MC mod`。

## 主要变化

从 Studio 旧基线 `9ab330c` 到 `develop` 共发现 111 个文件变化，约 9326 行新增内容。与 Studio 直接相关的变化如下。

| Mod 接口 | dev.26.3 状态 | Studio 当前状态 | 风险 |
|---|---|---|---|
| `bapp/format.json` | `resource_schema: 1` | 未读取 | 可能把新项目误判为旧格式 |
| `bapp/effects.json` | 独立效果池，顺序有意义 | 仍从旧角色数据推断效果 | 效果池顺序或合法性判断错误 |
| `bapp/schools.json` | 基础款学院映射，变体继承 | 仍在代码中按 ID 写死 | 新角色可能被错误归类 |
| `bapp/speakers.json` | 逐款说话人映射和逐事件回退 | 仍依赖旧脚本映射 | 语音预览和打包结果可能不一致 |
| `models/plush_sources.json` | 支持散装模型来源和安全预检 | 未读取 | 重新导入可能继续依赖旧双 ZIP |
| `data/<namespace>/sewing.json` | 默认及按款式覆盖缝纫材料 | Studio 没有完整读写适配 | 不能提供真实的角色配方编辑 |
| `bapp/motions.json` 与动作文件 | 动作轮盘 version 1 | 未读取、未编辑、未导出 | 必须保留未知动作资源和字段 |
| `scripts/resource_rules.py` | 共享结构验证入口 | Studio 未调用 | CLI 与 Studio 诊断可能不一致 |
| `scripts/compat/dev21.json` | 已发布 ID 和效果顺序保护 | Studio 有独立旧保护逻辑 | 两套保护清单可能分叉 |

## 角色核心资源复核

以下部分仍然适合作为 Studio 的第一阶段核心：

- `bapp/plushies.json` 仍是角色 ID 到来源字符串的注册目录。
- `bapp/colors.json`、`bapp/buffs.json`、`bapp/materials.json` 仍然是角色颜色、推荐强化、变体和特殊材质的核心来源。
- 四语角色名称、模型、纹理、方块状态和物品标签仍需要一起校验。
- 角色注册仍以目录键为主要数据驱动来源，普通新增角色不需要新增 Java 注册代码。
- 已发布 34 个 ID 仍受保护，不应通过 Studio 删除或改名。

需要调整的地方是，`effects.json` 现在是独立的合法效果池。Studio 不能继续仅根据 `buffs.json` 中出现过的效果推断完整效果列表。

## 新接口影响分析

### 资源版本

`format.json` 已经把资源格式版本机制从规划变成实际接口。Studio 需要在项目识别阶段读取并记录：Mod 版本、Minecraft 版本、加载器、`resource_schema` 和动作资源版本。缺少清单时可以按旧布局进行有限兼容，但新版本号未知或结构冲突时应进入只读模式。

### 本地模型来源

Mod 现在支持 `models/plush_sources.json`，模型和纹理路径必须限制在 `models/sources/` 内，并且导入器有预检、路径越界、同名冲突和旧成品不一致检查。Studio 当前的导入流程不能假设所有来源都来自两个 ZIP，也不能在保存时覆盖这个来源文件。

### 缝纫材料

`sewing.json` 已经是 Mod 实际读取的角色材料接口。Studio 可以先提供只读展示和验证。开放写入前还必须复用或对齐以下规则：两项材料、item/tag 二选一、数量范围、已注册角色、标签包含娃娃时拒绝、重叠标签统一分配、服务端重载及 JEI 同步。

### 动作轮盘

动作资源是独立的动作格式，虽然与 `resource_schema: 1` 同时存在，不能把动作字段混入普通角色 schema。Studio 首轮应只显示动作资源状态和不支持提示，保存角色时保持动作文件及未知字段原样不动。后续适配必须保留目录顺序、动作 ID、模型指纹、未知扩展字段和四语动作名称。

### 共享验证

Mod 已提供 `scripts/resource_rules.py`、`scripts/test_resources.py`、`scripts/test_motion.py` 和共享正反例。Studio 后续应优先复用纯解析验证规则，保留 CLI 入口，避免在 GUI 和脚本中产生两套互相漂移的判断。物品注册表、标签实际成员和 Java 运行时行为仍需通过 Mod 构建及 GameTest 验证。

## 当前支持矩阵

| 功能 | dev.21 旧基线 | dev.26.3 当前 develop |
|---|---:|---:|
| 项目识别与角色浏览 | 支持 | 只读可行，写入待适配 |
| 基础角色属性 | 支持 | 需加入新格式识别后再开放 |
| 模型与贴图导入 | beta.2 支持受限流程 | 本地来源接口未适配 |
| 四语名称和颜色 | 支持 | 规则基本延续 |
| 推荐强化与变体 | 支持 | 效果池已拆分，需适配 |
| 特殊材质 | 支持现有层 | 新接口未发现直接破坏，仍需回归 |
| 语音 | 支持旧四池流程 | 说话人表未适配 |
| 缝纫材料 | 只读或旧默认 | `sewing.json` 未适配 |
| 动作轮盘 | 不存在 | 未适配，必须保留 |
| 删除和历史恢复 | beta.2 支持未发布款 | 保护清单和资源依赖需重新验证 |
| Mod 联合测试 | dev.21 证据 | dev.26.3 有 62/62 GameTest，但 Studio 往返尚未验证 |

## 推荐实施顺序

1. 先实现项目格式识别和安全只读模式，确认 `resource_schema`、动作目录和新配置文件不会被忽略。
2. 将 `resource_rules.py` 的纯解析规则接入 Studio，保留现有 CLI，并为 dev.26.3 建立隔离样例。
3. 适配 `schools.json`、`effects.json`、`speakers.json` 和 `sewing.json` 的读取与差异预览。
4. 适配 `plush_sources.json` 的预检和导入来源显示，确认重复导入和未知字段保留。
5. 单独设计动作资源的只读浏览和后续编辑能力，不把动作格式塞入角色核心表单。
6. 完成 dev.26.3 隔离副本的新增、修改、保存、重开、验证和 Mod 构建闭环后，再开放写入。

在上述工作完成前，Studio beta.2 的旧版本写入能力不得被描述为 dev.26.3 兼容能力。

## 未解决事项

- `develop` 的资源接口文档声明部分修改已获批准，但 Studio 侧尚未完成往返测试。
- Studio 分支仍有一个未提交的 `tags/item/plushies.json` 排版改动，尚未判断归属，不能清理。
- 真实客户端视觉验收、多人环境、旧世界降级和 Studio 对动作资源的完整往返仍未完成。
- 本次没有更新 Mod 本体，也没有把 `develop` 合并进 Studio 分支。
