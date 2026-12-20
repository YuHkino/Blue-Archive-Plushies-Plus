# 本地工作区低风险清理交接 · 2026-12-20

**状态：已完成，仅限本地。** 本次整理针对根目录日志与过期的语言副本，不改模组源码、构建配置、测试、产物或远端分支。

## 给下一位开发者 / GPT 的摘要

- 工作区：`D:\MC mod`
- 清理前分支：`feat/held-buffs-on-main`，基点提交 `4b57fa2`（已包含手持增益与独立测试版本号两个提交，工作树干净）
- 受 Git 管理的改动：**仅新增本说明文件**。它由紧随 `4b57fa2` 的 `docs(handoff)` 提交保存。
- 本地忽略的改动：
  1. 根目录全部 **20 个 `.log`** 从根目录移入 `.local/archive/2026-12-20/logs/`，**没有删除**。
  2. `locales/` 的四份语言副本由 61 键更新为规范语言文件的 100 键；旧内容移到 `.local/archive/2026-12-20/locales-original/`。
  3. [棉花娃娃Mod设计与待定事项.md](../../棉花娃娃Mod设计与待定事项.md) 末尾追加本次清理指针（该文件仍被忽略，不在 Git 中）。
- 归档清单位于 `.local/archive/2026-12-20/SHA256SUMS.txt`，含 24 条 SHA-256（20 个日志原件 + 4 个语言旧件）。归档属于本地忽略目录，不会随 Git 推送到远端。

## 具体变动 / Changed files

### 1. 根目录日志：移动，不删除

原位置：工作区根目录；现位置：`.local/archive/2026-12-20/logs/`。文件名与内容均保持原样。清理后根目录 `.log` 数量为 0。

| 文件 | 原字节数 |
|---|---:|
| audio-test.log | 0 |
| compile.log | 1202 |
| compile2.log | 957 |
| final.log | 9999 |
| game1.log | 10965 |
| game2.log | 1567 |
| game3.log | 1004 |
| game4.log | 13990 |
| getlines.log | 35 |
| gradle-init.log | 4431 |
| gui.log | 10290 |
| held-buffs-build.log | 14496 |
| held-buffs-mainline-build.log | 15176 |
| phase.log | 10497 |
| setup2.log | 3378 |
| setup3.log | 2509 |
| size.log | 10581 |
| stage3.log | 10812 |
| versioned-build.log | 21024 |
| vw.log | 267 |

合计 143,180 字节。其中 `held-buffs-build.log`、`held-buffs-mainline-build.log`、`versioned-build.log` 是这两轮开发留下的构建日志。

### 2. 语言副本：先留档，再刷新

- `.local/archive/2026-12-20/locales-original/{en_us,ja_jp,ko_kr,zh_cn}.json` 保存了被替换前的四份旧副本（每份 61 键）。
- `locales/{en_us,ja_jp,ko_kr,zh_cn}.json` 现为 `src/main/resources/assets/blue_archive_plushies_plus/lang/` 对应文件的逐字节副本（每份 100 键）。规范语言源文件、`locales/check.py` 均未改动。
- 运行 `python locales/check.py` 的结果：`4 languages, 100 keys, 0 captions`。四份副本与各自规范文件的 SHA-256 全部一致。

### 3. 本地设计稿

在 [棉花娃娃Mod设计与待定事项.md](../../棉花娃娃Mod设计与待定事项.md) 末尾追加“2026-12-20 本地清理”一节，指向本说明。该文件仍不在 Git 中；本次没有改变任何设计决定。

## 如何回退

在 `D:\MC mod` 中执行即可恢复清理前的本地文件：

```powershell
$archive = 'D:\MC mod\.local\archive\2026-12-20'
Move-Item -Path (Join-Path $archive 'logs\*') -Destination 'D:\MC mod'
Copy-Item -Path (Join-Path $archive 'locales-original\*.json') -Destination 'D:\MC mod\locales' -Force
```

归档的 24 个原件可用 `.local/archive/2026-12-20/SHA256SUMS.txt` 逐个核对。确认不需要回退后，该本地归档可以再行删除；本次没有删除它。

## 刻意未动的文件与原因

- 根目录的 3 个资源包 ZIP：`scripts/import_plush.py` 默认通过根目录通配符定位其中两个 ZIP，README 也说明可通过参数把这些原始包交给导入/校验脚本；移动或删除会破坏既有用法，故原样保留。
- `.gradle-home/`、`.gradle/`、`build/`、`run/`：构建缓存、Gradle 缓存、当前测试包与运行目录，仍有使用价值，未清理。
- `dist/`：发布基线产物，含基础 JAR、旧版语音 JAR 与语音包；未覆盖、未移动、未删除。
- `voices/`、`preview/`、`models/`、`后续项目/`：本地素材、许可待核录音、预览与合作项目，涉及授权或人工决定，未动。
- 所有受版本管理的模组源码、语言源文件、`scripts/`、构建脚本、测试及构建出的测试 JAR：未改动。本次未重新运行构建，也未推送远端。

## 本次清理前后的核对结果

- 清理前：`git status --porcelain` 为空，分支在 `4b57fa2`，根目录 20 个日志，语言副本 61 键。
- 清理后：根目录日志 0 个；归档 20 个日志与 4 个语言旧件；清单 24 条校验 0 不一致；语言副本与规范文件一致；`locales/check.py` 通过。

---

# Local workspace cleanup handoff — 2026-12-20

**Status: complete, local only.** This pass addressed root-level log clutter and stale locale copies. It did not change mod source, build configuration, tests, release artifacts, or any remote branch.

## For the next developer / GPT

- Workspace: `D:\MC mod`.
- Branch before cleanup: `feat/held-buffs-on-main` at `4b57fa2` (already contains the held-buffs feature and the standalone test version; worktree clean).
- **Only new tracked file in this cleanup: this handoff note.** It is recorded by the `docs(handoff)` commit directly on top of `4b57fa2`.
- Ignored local changes:
  1. All **20 root `.log` files** were moved, not deleted, to `.local/archive/2026-12-20/logs/`.
  2. The four `locales/*.json` copies were refreshed from 61-key drafts to byte-identical copies of the canonical 100-key language files; their old contents are in `.local/archive/2026-12-20/locales-original/`.
  3. A short pointer was appended to the local, still-ignored design note [棉花娃娃Mod设计与待定事项.md](../../棉花娃娃Mod设计与待定事项.md).
- `.local/archive/2026-12-20/SHA256SUMS.txt` records 24 SHA-256 hashes (20 log originals, 4 locale originals). The archive is ignored and local-only; it is not part of Git history.

## Changed paths

- Root `*.log` → `.local/archive/2026-12-20/logs/*.log` (same names and bytes; the table above lists all 20 names and original byte sizes).
- `locales/en_us.json`, `locales/ja_jp.json`, `locales/ko_kr.json`, `locales/zh_cn.json` → refreshed from `src/main/resources/assets/blue_archive_plushies_plus/lang/`. `locales/check.py` is unchanged and passes with `4 languages, 100 keys, 0 captions`.
- `docs/handoffs/2026-12-20-workspace-cleanup.md` → added (this file, tracked).
- `棉花娃娃Mod设计与待定事项.md` → cleanup pointer appended (ignored local file).

## Rollback and intentionally untouched files

The PowerShell rollback snippet in the Chinese section above moves the logs back and restores the old locale copies. The SHA-256 manifest can verify all 24 originals.

The three resource-pack ZIPs stay in the root because `scripts/import_plush.py` finds two of them by default with root-level globs and the README documents passing them to verification/import scripts. Gradle/build/run caches, `dist/`, `voices/`, `preview/`, `models/`, and `后续项目/` were left untouched. No mod code, canonical language source, tests, build scripts, dist artifacts, or git remotes were changed, and no rebuild was performed for this cleanup.
