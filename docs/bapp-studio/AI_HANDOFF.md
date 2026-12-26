# BAPP Studio · AI 开发者交接 / Contributor handoff

首次接手先读本文，再查[当前状态](DEVELOPMENT_STATUS.md)、[接口差异](RESOURCE_CHANGELOG.md)和[近期路线](IMPLEMENTATION_PLAN.md)。本文负责导航和复现，不替代开发权限、实时 Git 状态或测试报告。中文接手提示词在文末。

**Safety first:** Treat Mod 0.4.0-beta.1 and unverified newer layouts as read-only. Do not authorize edits, restore backups or export over them. This is a maintainer restriction, **not** a guarantee that the current UI blocks them. The Studio beta and Mod beta are separate products.

## 1. Identify the checkout

Studio is a bilingual Python/PySide6 maintenance app inside the Mod repository. Game resources are the source of truth; do not build a second character database. The Mod does not need Studio to build. The default GitHub branch is not the Studio branch.

If a checkout already exists, inspect it first. For a new machine only, use a full clone in a new directory on D: following the [English](../../tools/bapp-studio/README.en.md) or [Chinese](../../tools/bapp-studio/README.md) guide. Do not clone over existing work. A source ZIP has no history. The EXE, launch shortcuts for local test projects, private assets, caches, local workspace notes and test logs are **not** prerequisites shipped by Git.

From the verified Studio root, run these read-only checks in PowerShell:

~~~powershell
git worktree list
git rev-parse --show-toplevel HEAD
git status -sb -uall
git diff --stat
git diff --cached --stat
git log -5 --oneline --decorate
git ls-remote --heads origin refs/heads/feature/bapp-studio refs/heads/develop refs/heads/main
git rev-parse origin/develop
git show origin/develop:AGENTS.md
git show origin/develop:docs/RESOURCE_CONTRACT.md
git show origin/develop:docs/RESOURCE_CHANGELOG.md
~~~

Read root AGENTS.md if present and [Studio rules](../../tools/bapp-studio/AGENTS.md). Compare the remote SHA with the **local** tracking ref; ls-remote does not update it. In a fork, verify the upstream repository before using origin. If offline, missing objects or stale refs prevent verification, report that and request an approved fetch if needed. Do not pull, merge or switch another worktree. A new clone need not have a local develop branch. Use a verified SHA for comparisons and record it.

## 2. Distinguish the baselines

| Reference | What it proves |
|---|---|
| 211a0a6 | Studio implementation snapshot; version in [version.py](../../tools/bapp-studio/version.py). Its in-tree Mod is still dev.21. |
| 2894d1e | Separate Mod dev.26.3 target with prior **limited** round-trip tests. See [test evidence](TEST_PLAN.md). |
| 076e032 | Mod 0.4.0-beta.1 reviewed statically. Its own GameTests do not certify Studio output. |
| 7a9f626 | Compatibility review and priorities, not a runtime fix. |

Recheck newer commits before relying on this snapshot. Use `git diff 2894d1e 076e032 -- src/main/resources scripts models` to reproduce the historical comparison, then compare 076e032 to the verified current Mod commit. Do not use Studio's bundled resources as a substitute for a newer target.

## 3. Trace changes through the code

Paths below are relative to [tools/bapp-studio](../../tools/bapp-studio/). Start with the smallest relevant tests, not a rewrite.

| Concern | Entry points | First regression checks |
|---|---|---|
| Project identity and format | project.py: identify, load, load_manifests; main.py: project opening and UI state | tests/test_browser.py |
| Session permissions | access.py: identity, eligible, grant, require; main.py | tests/test_access.py |
| Editing and generation | editor.py, author.py, material_editor.py; trusted scripts/plush_model_repairs.py at repo root | tests/test_author.py, tests/test_character_options.py |
| Safe writes and recovery | storage.py: snapshot, validate, Plan.commit, restore; removal.py, journal.py, history_ui.py | tests/test_history.py, tests/test_access.py |
| 3D and actions | model_geometry.py, motion.py, viewport.py | tests/test_motion.py, tests/test_viewport.py, tests/check_viewport_gl.py |
| Audio, utilities and translation | audio_tools.py, extras.py, i18n.py | check both UI languages; distinguish missing FFmpeg from a pass |

Treat selected projects as data, never load their Python into Studio. Preserve unknown fields, order, stable IDs and unaffected bytes. Plan → validate → diff → explicit confirmation → recheck identity and snapshots → recoverable write → verify. A restore is another write and keeps a pre-restore backup. An authorized session does not prove format compatibility.

## 4. First task after approval: protect newer layouts

Both target generations report resource_schema 1. Check how project.py grants dev26-writable and how every writer handles a changed project. The newer contract includes bapp/lifecycle.json, buffs.student, profiles and voice_library. Never reconstruct history from the visible roster. Registration, variant, student and speaker are different identities. Never edit scripts/compat/roles.json, dev21.json, world data or the Mod team's shared specifications.

1. Reproduce with disposable fixtures under the Studio root, not a maintainer's actual checkout. Do not aim a legacy round-trip writer at the newer project.
2. Verify supported old input still works. Prove unsupported, missing or inconsistent data blocks edits, deletion, restore and destructive export, even after authorization or a file change during confirmation. Compare resource hashes before and after rejection.
3. Report observed behavior separately from inferred risks. Only implement the approved scope. Do not unlock writes by checking a version string, weakening validators or bypassing Git checks.

## 5. Run and hand back

Use the README setup for Windows x64 Python 3.13 and pinned requirements. Keep temporary paths, pip/Gradle caches and test copies under this D-drive checkout; do not change global settings. After setup, from the root in a dedicated PowerShell session:

~~~powershell
New-Item -ItemType Directory -Force .dev-cache/temp
$env:TEMP = "$PWD\.dev-cache\temp"
$env:TMP = $env:TEMP
$env:TMPDIR = $env:TEMP
.\.venv\Scripts\python.exe -B -m unittest discover -s tools/bapp-studio/tests -v
.\.venv\Scripts\python.exe -B scripts/test_materials.py
~~~

Windows GL checks are separate from headless tests. tests/check_dev26_roundtrip.py **writes** to an isolated Git clone under .dev-cache; read it before use. External writes require a separate D-drive clone with its own .git directory, an eligible branch and a session grant. Do not bypass these checks. For resource changes, follow the target commit's docs/development.md in a trusted isolated copy, including artifact validation and GameTests with and without JEI. Never ship private audio. Client visuals require separate user acceptance.

Before handoff: inspect status and staged diff, run git diff --check, and check git ls-files for any new source/test files: the branch ignores new tools paths by default. Never force-add a directory. Update [status](DEVELOPMENT_STATUS.md) and affected docs. Report both SHAs, scope, changed paths, tests passed/failed/skipped/not run, remaining risks, and the next approval needed. No push, publication, merging or deletion without explicit authorization.

## 可复制给接手 AI 的提示词

~~~text
请接手 BAPP Studio，先只读审查。确认仓库与 feature/bapp-studio 工作树，按 docs/bapp-studio/AI_HANDOFF.md 核实规则、状态、上游接口和测试证据。不要假定有原开发者的路径、缓存或聊天记录。区分 Studio 自带本体、最近联测目标和最新本体。优先追踪同为 schema 1 的新版项目是否可能被误授权，覆盖保存、删除、恢复、导出及确认期间外改。先报告双方提交号、已证实问题与推测、最小修复和隔离测试方案。未经确认不要修改本体、历史锁、存档或其他工作树，不合并、推送或发布。
~~~
