# 1.2.0-beta.2.4 双端公共平板 / Shared SCHALE tablet

基线为 develop `fb79bf5`。五批实现和自动测试已完成，尚未提交。客户端实机与真人联机待验收。原有工作区备份已校验。

## 五批实现 / Implementation

1. 公共基础。NeoForge 平板的坐标系、缩放、裁切、键鼠输入与状态切换迁至 [common](../../common/minecraft-1.21.1/src/main/java/dev/bapp/client/TabletScreen.java)。公共类不导入加载器或 JEI API。
2. 主页。两端共用六个入口、贴纸、开启动画、精选伙伴、收藏统计、邮件数。Fabric 只提供当前玩家可见的摘要。
3. 图鉴。统一学校、星标、款式联动、旋转预览、缝纫成本、解锁提示、滚动资料和语音试听。按款式收藏开放试听，继续使用已有四语资源与缺音频回退。
4. 伙伴与邮件。共用搜索排序、记忆、赠送、签收、退回、定位入口。Fabric 服务端新增个人档案星标和注销挑战；保留一次性令牌。寄送确认中先按 Esc 取消，Tab 在收件人与留言之间切换。
5. 设置。共用分页和键盘可操作的按钮。加载器仍负责读写各自配置。NeoForge 保留原配置页入口；Fabric 保留字幕选项。详见[接入边界与后续 Forge 准备](../ARCHITECTURE.md#双端夏莱平板)。

Both builds compile the same tablet screens, roster, requests and view model. Loader-specific code handles networking, settings, registry lookups and gameplay actions. No Forge port or cross-loader save conversion is included.

## 保留差异 / Remaining differences

| 项目 / Area | NeoForge | Fabric |
| --- | --- | --- |
| 分页 / Partner and mail batch size | 64 / 128 | 32 / 32 |
| 包装色 / Ribbon colors | 4 | 16 |
| 履历 / History | 原有服务台及伙伴履历 / Native desk and profiles | 本人最近 8 条签收记录及寄出筛选，回忆末页显示累计数据 / Last eight personal receipts, sent filter and totals |
| 登记 / Registration | 沿用原有可收录条件 / Native eligibility | 副手普通娃娃 / Standard offhand plush |
| 设置 / Settings | NeoForge 配置及扩展入口 / Native config | `bapp-tablet.properties`，含字幕 / Includes captions |

Fabric 在原请求枚举末尾增加 `STAR` 和 `PREPARE`，注销须提交同一会话下的有效挑战。原存档无星标时按未选中处理，旧信件缺日期则留空。客户端与服务器请使用同一加载器及同版本，不要混用旧测试包。Fabric 的个人星标与图鉴收藏彼此独立。

Use matching client and server builds. Fabric adds two request operations and requires a one-use retirement challenge. Missing favorite flags default to false. Undated historical letters stay undated.

## 自动验证 / Automated checks

- Java 21，离线构建双端普通版。无 JEI 与 JEI 19.76.1.484 各跑一次，NeoForge 每组 141/141，Fabric 每组 62/62。新增 Fabric 测试覆盖学校筛选、伙伴摘要与星标、重复令牌、缺失挑战、副手变化和成功注销后重放。
- Python 84 项通过，包含共享层依赖与重复页面检查、焦点、Esc、Tab、滚动档案等。NeoForge `verify_current.py` 通过。
- 两端普通 JAR 无重复条目和 OGG，公共页面类齐全，六图标、面板、学校、学生档案与语言文件共 39 项分别与源码逐字节一致。检查了四语设置键和相关文档本地链接。
- Both regular builds passed automated checks. No client was launched. Visual quality, actual playback, hot reload in game and live multiplayer remain unverified.

## 实机清单 / Client checklist

每个加载器独立建测试世界，使用配套服务器。Use separate test worlds and matching servers.

- [ ] 对照双端主页，切换窗口大小、GUI 缩放与四语，检查图标、浮层与点击位置。Compare home icons, tooltips and hitboxes across GUI scales, window sizes and languages.
- [ ] 学校、已收藏、缺失、变体、星标组合筛选，拖动模型，切换款式，滚动长档案。Combine filters, rotate previews, change outfits and scroll long profiles.
- [ ] 分别用普通版与配套本地语音资源测试解锁、静音、切歌和退出停止。Check silent fallback, playback, switching and stopping with and without optional local audio.
- [ ] 登记、星标、重进、搜索、跨页、定位。测试第 32/33、64/65 条；用专用测试物品取消注销、换副手再确认。Check registration, favorites after relog, search, page boundaries, location and interrupted retirement with disposable items.
- [ ] 两人互寄，测试 Tab、Esc、撤回、退回、满背包、重连及快速重复点击，核对物品仅签收一次。Test sending, cancellation, recall, rejection, full inventory, reconnect and duplicate clicks with two players.
- [ ] 配置更改后重启检查持久化。资源重载后核对图鉴、档案与试听。Restart to check settings and reload resources to verify the roster, profiles and preview audio.
