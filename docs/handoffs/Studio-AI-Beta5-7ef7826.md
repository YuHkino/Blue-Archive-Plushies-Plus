请在你负责的 BAPP Studio 仓库或独立工作树开展「独立内容协议 v1 适配」。这是 Studio 端任务；不修改模组本体、历史锁、main、develop，也不切换或合并其他工作树。保留已有未提交改动，暂不提交、不推送、不发布，不启动游戏客户端。按批次完成并及时更新 Studio 自己的进度、验证证据和交接文档。

一、只读基线

本体仓库：https://github.com/YuHkino/Blue-Archive-Plushies-Plus
分支：develop；模组版本：0.4.0-beta.5-dev.1
本次固定提交：7ef782633bf7e9608af2c54aab85ca71b304d7e8
Git 树：bb37ac3d6b90a52ae75a93b3b564b5a84bcd1117
内容协议：bapp-content 1.0，不是 Mod 版本或资源 schema 号。

先核对 Studio 自己的 AGENTS.md、开发状态、工作树和差异。只读核对上述本体提交，不要使用 main、旧版本 076e032 或随时间变化的 develop 最新内容代替该 SHA。缺少提交时请求维护者提供该快照或只读访问，不自行推测字段。

按需读取该提交的 docs/STUDIO_CONTENT.md、docs/RESOURCE_CONTRACT.md、docs/RESOURCE_CHANGELOG.md、docs/STUDIO_BUILD_PLAN.md、docs/handoffs/beta5-content.md，以及 scripts/compat/content-v1.json、scripts/content.py、scripts/resource_rules.py、scripts/role_history.py、scripts/voice_library.py、scripts/voice_pack.py、scripts/test_content.py。历史联调只证明当时的项目，不代表本轮通过。

二、目标与边界

日常工作仅打开含 content.json 的独立角色目录，离线运行，不依赖 Minecraft、Java、Gradle、加载器或完整本体源码。Studio 只做内容生产；本体负责转换、校验、运行时和目标构建。修 Bug、换 MC 版本或加载器而资源协议语义未变时，不应要求 Studio 跟版。编辑兼容性按协议与必需模块判断，不能按 Mod 版本或目录硬编码。保留原有工程模式和安全保护，新模式不得绕过授权。

使用原始内容为唯一事实来源。未知可选字段、顺序、模型原字节、动作指纹和无关文件无损保留；未知必需能力、无法保真的内容仅允许只读。首次以原目录只读、草稿和新目录导出为主；写入遵循计划、验证、差异、用户确认、复核冲突、可恢复事务、写后验证。不得执行用户选中目录中的任何脚本。遇到本体能力缺失，记录具体字段、例子、预期和实际行为，交给本体 AI，不自行发明运行时语义。

三、按以下批次依次实现

1. 审计既有功能并实现独立内容工作区、协议识别、索引筛选、草稿和无损导出。保留现有中英界面及三维预览，优先复用已有工具，避免后台常驻或每次修改都重建整个工程。
2. 支持普通款/变体新增、复制及批量导入，模型和贴图、材质槽、显示变换、来源、学院、颜色、推荐增益、稳定 ID、生命周期和家族关系。既有 ID 不重用；模型改变提示 revision 和动作复核，不自动修改历史锁或指纹。
3. 支持 zh_cn、en_us、ja_jp、ko_kr 四语同步，名称、物品全名及完整学生档案。当前字段 club/job/year/age/birthday/height/hobby，段落 story/sensei。不要恢复 CV，不编造资料。共享翻译键做单人修改时拆分引用。变体默认共用本体资料，不展开复制；理解缺文件继承、extend、replace、remove、输入与合并后上限。
4. 可视化编辑 catalog/variant_unlocks.json：paper、dance、snow、minecart、explosion.radius、offhand.item、biomes.count；数值 1–32，参数依协议。区分显式与默认规则。编辑 catalog/sewing.json 的默认材料和单款覆盖，支持恢复默认、item/tag 两项各 1–64 个。未知物品、标签运行时解析由本体负责，不宣称离线已验证。
5. 单独的本地语音工作区：仅处理用户有权使用的本地文件；导入、试听、转换、分组、说话人、字幕及鉴赏、继承与事件池。支持 selection.json、selection.library.json；直接池 chat/hold/release/rescue，自动 idle/encounter/eat/eat_moving，显式处理 syncPools。单声道 24 kHz Vorbis，0.3 秒 < 时长 < 12 秒，四语字幕每项最多 240 UTF-16 单元，合并前后最多 30 条。严禁把录音、私有清单、缓存、凭据或本地路径混进公开内容目录、Git 或普通导出。
6. 保留动作预览、播放、校验、失效提示和素材来源管理。未获支持的动作语义只保留，不改写，不要求制作动画编辑器。
7. 在隔离副本做真实 Studio 往返。基线应读到 26 位学生、34 款、8 个变体和 2 套动作，数量不是限制。核对 beena 继承 hina、7 个字段与 2 段、显式 paper、默认缝纫。再改单人四语社团、变体条件和材料，新增普通款及变体，验证不误改其他资料、模型或动作。反例覆盖缺翻译、未知必需模块、非法引用、继承超限、参数错误、语音缺失、冲突、取消、恢复与隐私隔离。验证无本体工程也可编辑。
8. 只评估远端流程：一次编辑→内容提交→固定内容与核心 SHA→各目标独立转换、构建并汇总。NeoForge 1.21.1 为完整目标，Fabric 1.21.1 仅日奈样例，Forge 工具链受阻。不要把不同启动器当成构建目标，不创建远端服务或自动发布。

四、联调方法

以下仅由维护者在可信、隔离的上述本体提交副本执行，不能成为 Studio 日常依赖。目录均取新名字，公开内容和私有语音分开。

python -B scripts/content.py export <原始快照> --locked
python -B scripts/content.py check <Studio导出>
python -B scripts/content.py inspect <Studio导出>
python -B scripts/content.py render <Studio导出> --out <新资源目录>
python -B scripts/content.py review <Studio导出> --out <候选历史目录>
python -B scripts/content.py check <已审核快照> --locked
python -B scripts/content.py check <Studio导出> --voice-selection <私有目录/selection.json>

Git 归档干净源码导出的内容 SHA-256：
5df382f81657fb95e85782754013a4103bb4642273532321a7b272b989b60369
摘要含文件字节与换行；使用同一输入快照比对无编辑往返，不要用历史工作目录摘要强制覆盖数据。inspect 是只读派生视图，禁止反写。新 ID 未审核时普通检查可通过，--locked 应拒绝。不可绕开历史锁。

每批汇报实测、失败、未测、证据和下一步。最终提供 Studio 版本/提交、本体固定 SHA、输入与输出摘要、变更文件清单、功能矩阵、独立运行结论、真实往返结果和需本体补充的接口。没有 GUI 实测或跨端构建证据不得宣称完成对应验收。
