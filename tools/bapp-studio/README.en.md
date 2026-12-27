# BAPP Studio · 0.1.0-beta.5-preview.2

**Mod Beta.6 preview.** This checkout and Studio Preview 2 support unlocks v1–v3. The older beta.4.1 EXE supports v1/v2 only. The branch contains source, not local binaries.

Dropdowns open beside the field. Button menus can open upward near the screen edge. Scroll long lists or press Esc to dismiss without selecting.

[Developer and AI handoff](../../docs/bapp-studio/AI_HANDOFF.md) · Windows x64 local test build, not a public release.

**Windows quick start:** Extract the entire portable ZIP to a writable directory. Keep `_internal` next to `BAPP-Studio.exe`. Launch the EXE and press Ctrl+O to open the folder containing `content.json`. Select English from the top-right language menu. No Python, Git or Java is needed for content. For conversion and playback, supply FFmpeg and ffplay on PATH before starting Studio.

[简体中文](README.md) | **English**

BAPP Studio is a Windows desktop tool for maintainers of Blue Archive Plushies Plus. This local beta lets you edit characters, import models and textures, and review changes before writing them to a BAPP project. You do not need to start Minecraft to edit resources.

## Choose how to work

| Mode | Use it for | Needs |
|---|---|---|
| **Content workspace (recommended)** | Characters, student files, unlock rules, materials, motions and local voices of BAPP Content 1.0 | One content snapshot. No Mod project, Git, Java or Gradle |
| Older Mod project | Maintaining dev.26.3 and earlier projects | A standalone Git clone on a dedicated branch, see [Why is the project read-only?](#why-is-the-project-read-only) |

> Legacy writes are restricted to recognized 0.3.0-alpha.1 development layouts up to dev.26.3. Lifecycle, profile, gallery or newer unlock manifests block legacy writes and recovery. Use independent snapshots for modern Mods.

## Content workspace

Use [Run from source](#run-from-source). This revision supports Content 1.0 with unlock modules v1–v3. Unknown modules stay read-only.

### Mod Beta.6 source preview · Validate before building

Open **Tools → Build center and checks…** in an editable workspace. Normal content editing still needs no external Python, Git or Java. Integration targets **BAPP 0.4.0-beta.6 / Minecraft 1.21.1 NeoForge** only. Fabric is a one-design probe; Forge is blocked. Content versions are not world storage versions.

1. Choose a trusted local Git checkout containing frozen commit b5f20e6 (the Studio repository can work) and an external Python 3.13 interpreter. Git must be on PATH. Review any suggested paths. Studio checks the archive digest and uses an isolated copy, not working files or scripts from the content folder. Missing revision? Check your local history. Studio does not fetch.
2. Use an output outside workspaces and repositories, e.g. D:\BAPP-Builds. Building additionally requires JDK 21 and a trusted warm offline Gradle 9.2.1 / NeoForge cache. Select the GRADLE_USER_HOME root, not its caches child. Ask the core maintainer to prepare it first. Paths are local preferences; global settings are unchanged.
3. Select **Validate public content**. Local checks, actual conversion and history approval are separate. New IDs, revised looks and state changes may be editable but not eligible for packaging until reviewed. Never bypass the lock. To check audio, select **Validate with private voices** and confirm local usage rights.
4. Choose **Plain JAR**, **Voice ZIP only**, or **Plain JAR + voiced JAR + ZIP**. Supply a fresh edition (1–48 lowercase letters, digits, underscores or hyphens). Click **Run task**. It uses saved files. Avoid editing, moving files or quitting during a job. Follow the log, then **Open artifacts**. **Past builds** lists local output without reverifying checksums.
5. Plain and combined editions include manifest.json and SHA256SUMS.txt. The combined edition adds a voiced JAR and a voice ZIP. ZIP-only builds a verified temporary seed but delivers only the ZIP. Install the plain JAR plus ZIP or the voiced JAR alone, never both JARs. Audio outputs and interrupted .job- directories are private. Do not commit or share them. Studio never installs into a game instance.

### Dependencies, unlocks and audio

- **Tools → Design dependencies…** → verify paths and run. Inspect the history lock, deletion blockers, variants, profiles, speakers, textures and motions. Private audio is not scanned. Design edit and removal diffs also show current dependencies.
- Save a new variant or independent design before editing it. Select **Tools → Unlock and materials…**. Clear **Use default unlock**, choose **Custom event**, then choose an action. Base students always use a blank pattern.
- For a rainy night at sea choose **Vehicle · Ride → any boat or raft**. Add Time (Night), Weather (In rain), Biome tag (minecraft:is_ocean). Match All. Remove a filter with ×. Up to five unique filters are allowed. Any still requires the action. With zero filters only the action matters.
- Review the four hints and optional JSON. IDs are examples, not a registry check. Review changes before saving. The first event upgrades both declarations to v3. Use **Show legacy rules** for v1 and v2 press. Returning to the default deletes only this override, without downgrading. Back up before editing. Rebuild and use matching client and server artifacts.
- **Voice coverage and checks…** counts effective playback after inheritance and gallery sync. Search or filter by silence, missing direct events or missing captions. Double-click to edit. Uncaptioned clips are distinct playable sounds without a complete four-language gallery entry. Invalid manifests show errors first. Conversion and playback still require FFmpeg and ffplay.

### Get started

1. Ask the Mod maintainer for a content snapshot, a folder that contains `content.json`. Maintainers create one in the Mod project with `python scripts/content.py export NEW_FOLDER`.
2. Start Studio and press Ctrl+O (⌘O on macOS) to choose that folder, or pass its path as the first argument. Snapshots always open read-only.
3. Choose **Read-only → Create editable workspace…** and pick a folder that does not exist yet, outside any Mod project. Studio copies the content and leaves the snapshot unchanged.
4. Open the workspace folder directly from then on.

### Edit

Use the buttons at the bottom right or the **Tools** menu. They act on the character selected on the left.

| Task | Where | Notes |
|---|---|---|
| Add a base design | **+ New** | Choose a JSON with elements or a ZIP, then enter four names, colour, buff and school |
| Add a variant | **+ New**, then choose the student under **Inherits from** | **Independent design** keeps its own buff but still shares the student file |
| Change the look | **Edit** | Replace the model, material slots or display transforms. Studio asks before raising the revision number |
| Duplicate or edit many | **Duplicate character**, **Batch editor** | The batch window edits names and colours, or adds several models |
| Student file | **Student file…** | Four languages side by side. Shared wording changes only for this student unless you tick the box |
| Unlock and materials | **Unlock and materials…**, **Default sewing materials…** | Seven basic rules plus advanced press. Always two materials |
| Motions | **Motions…** | Import a motion JSON or Blockbench project, set titles, designs and order. There is no keyframe editor |
| Remove a character | **Remove or archive character…** | Ids from the baseline are archived and cannot be reopened. Ids you added are deleted, which can be undone |
| Voices | **Voices and gallery (local)…** | Recordings, captions and playback. Needs FFmpeg |
| Asset licences | **Material origins (local)…** | Author and licence notes, stored locally only |

### Save and recover

- **Validate and review** checks all content and lists the file differences. Nothing is written before you confirm.
- Replacing a model invalidates its part motions. Play them and confirm each part before saving. If you back out, neither the model nor the motion is saved.
- Studio refuses to save when another program changed the files. Discard the draft, press F5 and edit again.
- **Undo last save…** reverses the most recent change; repeat to redo. **Content history and restore…** lets you select earlier saves, inspect files, review the inverse diff, and confirm. Conflicts stop restoration. Restoring creates a new record; removing designs requires the exact IDs.
- Locking protects against archiving, not restoring. Archive moves the record to `.studio/archived`, without removing shared objects or reclaiming disk space. To recover it, close Studio and move the file back to `.studio/history` only if there is no same-name file. Voice history is separate.
- Hide temporarily. Once saved, retirement cannot be undone to active or hidden, and archived IDs cannot be reopened. Crash recovery rolls back incomplete transactions only. Never overwrite approved history from an old snapshot.
- After an interrupted save, Studio offers to return to the previous content when you open the workspace.
- A workspace is an ordinary folder. Copy it as a backup before major changes.

### Hand over to the Mod

1. **Back up content (keep unknown files)…** creates a new workspace with public data and baseline metadata, excluding private files and history. For a full private backup, close Studio and copy the whole workspace. Never distribute that copy.
   **Export content snapshot…** is for delivery. Resolve all errors and warnings first, including unexpected files. Studio checks PNG decoding, checksums, maximum side 4096 and maximum 8,388,608 pixels. Choose a new folder and send its SHA-256 along with it.
2. The maintainer runs `python scripts/content.py check FOLDER`. New ids, changed looks and archived characters also need the maintainer's history review before `--locked` checks and packaging pass. Studio never changes the history lock.

Exports hold public content only. Recordings, captions and origin notes stay in the workspace's `private/` folder. Use **Export private voices…** to package voices on your own computer, and do not distribute them.

### When it says read-only

Open **Tools** (or **Read-only**) **→ Content compatibility…** for the reason. A newer major version or unknown required module, content that already had errors when imported, or a workspace inside a Mod project all open read-only. You can still browse them.

## Get an editable checkout

The branch ships source, not the local EXE. GitHub ZIP downloads lack Git history and allow only read-only legacy access. Independent content workspaces remain editable. For a fresh checkout, open PowerShell in a parent directory with free space on D: and clone into a new folder. Do not overwrite an existing worktree.

~~~powershell
git clone --branch feature/bapp-studio https://github.com/YuHkino/Blue-Archive-Plushies-Plus.git BAPP-Studio
Set-Location BAPP-Studio
git branch --track main origin/main
git branch --track develop origin/develop
~~~

The last two commands create local history references for deletion checks without switching branches. Do not repeat them in an existing checkout. Follow [Run from source](#run-from-source), then double-click [BAPP-Studio.bat](BAPP-Studio.bat).

## Start Studio and switch to English

Instructions about Git, the legacy history and deletion tools, and JARs apply only to older Mod projects, not independent workspaces.

1. In the Studio worktree, run `.local/bapp-studio/0.1.0-beta.5-preview.2/BAPP-Studio/BAPP-Studio.exe`. Keep the adjacent `_internal` folder in place. If you have a source checkout without the local package, follow [Run from source](#run-from-source).
2. The first launch uses Simplified Chinese. Open the **简体中文** menu at the top right and select **English**. To change the theme, open **Tools → Dark theme** or **Light theme**.
3. Check the project path and branch in the status bar before editing. Back up important files and avoid editing the same resources in other applications.

Studio stores preferences in `.local/bapp-studio/preferences.ini` relative to the EXE folder or source root, outside the Mod resources. The interface language determines which character names appear first, not which translations you can search or edit.

### Why is the project read-only?

Studio opens its own BAPP project by default. Use the folder button or **Ctrl+O** to browse another trusted local project, or pass its root directory as the first command-line argument. Opening a project does not run its scripts.

Studio's own `feature/bapp-studio` checkout is editable after validation. External projects open read-only. A standalone Git test clone with a dedicated branch (on drive D on Windows, anywhere on macOS) can be enabled through **Read-only → Authorize isolated editing…**. Check the path, HEAD, version and backup location, type the folder name and select the consent checkbox. Grants last for this session and expire on project, branch, HEAD or external resource changes. `main`, `master`, `develop`, shared worktrees, unknown schemas and invalid resources remain protected. The supported target is Minecraft 1.21.1 with NeoForge 21.1.268. A failed load keeps the last successful snapshot. Schema 1 voice editing remains unavailable pending speaker fallback adaptation. Sewing recipes display the actual manifest as read-only data.

## Browse and inspect assets

- Press **Ctrl+F** to search by ID, model source, or short name in Chinese, English, Japanese, or Korean. Expand a base character to see its variants. Use the links in the properties panel to jump between related characters.
- **3D model** uses an OpenGL depth buffer. Left-drag to orbit, right-drag or middle-drag to pan, scroll to zoom, and double-click to reset. Shift + left-drag also pans. Orbit speed follows viewport size. Studio does not import personal Blockbench keybindings. Framing stays fixed to the rest model, keeping animated translation visible. Zoom out or pan if an action moves outside the view.
- Choose an action below the viewport and click **Play action**. The default is **No action**. The dev.26.3 project includes `sakurono_haruka` for Haruka and `sakurono_rio` for Rio. Root tracks and fingerprint-verified part tracks are supported. ONCE returns to the rest model when finished, while MUSIC_LOOP repeats. **Stop action** pauses. Playing again starts from the beginning. Changing character, action, or view stops playback. Switching interface language preserves the camera, action, and playback time.
- Invalid actions appear as disabled entries. Hover for the reason. Studio never rewrites a mismatched model fingerprint. Part actions require a single cutout model, following the current Mod contract.
- **Angle**, **Front**, **Side**, and **Back** are camera presets in the unified 3D view. They preserve zoom, pan and playback time. Rendering covers the full rectangular content area, including high-DPI displays, so panning can use its edges. Thumbnails and review images use the same depth-tested renderer. Select a texture slot to inspect its original PNG. A checkerboard indicates transparency. The **Files** tab lets you copy full paths.
- Press **F5** to reload after an external change. File notifications are a reminder, not a replacement for reloading. **Check assets** reloads from disk and checks the catalogue, translations, tags, model and texture references, and PNG decoding. It does not verify game registration, the built JAR, or in-game appearance.

The 3D view uses per-pixel depth testing, cutout transparency, nearest-neighbor textures and double-sided thin geometry. Translucent faces use sorted alpha blending. Intersecting translucent faces, coplanar surfaces, and lighting can still differ from Minecraft. It does not simulate `display` transforms, Iris shaders, or the built-in game dance. If OpenGL is unavailable, Studio shows an error. Original textures, editing, validation and safe saving remain available, while review images may be absent. The old software projection renderer has been removed. Element counts include all generated layers. The slot count excludes `particle`.

The earlier `.local/bapp-studio/preview-fix/BAPP-Studio/` build is retained for rollback. See the opening note for the current package and acceptance limits.

Graphics regression tests need the Windows graphics driver. Run them separately from the offscreen unit suite. Optional `--project PATH` selects an isolated project and `--evidence DIR` saves local screenshots.

~~~powershell
$env:QT_QPA_PLATFORM = "windows"
.\.venv\Scripts\python.exe -B tools/bapp-studio/tests/check_viewport_gl.py -v
~~~

## Edit a character

Select a character and click **Edit** at the bottom right. Existing registry IDs cannot be renamed.

- Edit the four short names and the six-digit RGB color, for example `72cdd0`. Studio updates automatically generated item names and preserves custom ones.
- Choose a recommended **Buff** for a base character. A variant inherits its base character’s buff. To change the relationship, select another base under **Inherits from**.
- In **Texture slots and materials**, inspect each PNG thumbnail and reference, then choose **Cutout** or **Translucent** for slots used by model faces. Keep at least one cutout face. Hover for the full path or error details.
- Choose **Full names and display transforms…** to override full item names or edit existing display contexts. Enter three space-separated XYZ values for rotation, translation, or scale, then select **Apply to draft**. These edits do not update the original resource pack. Check the result in Minecraft.

## Add, duplicate, or batch-edit characters

Click **+ New**, then **Browse JSON / ZIP**. Use only assets you have permission to use.

| Input | What to provide |
| --- | --- |
| Minecraft model JSON | Export a model with an `elements` array. Place PNGs beside the JSON or under the relative texture paths it references. Raw `.bbmodel` projects and arbitrary parent models are not supported. |
| Original main resource pack ZIP | In **Source**, enter the part after `assets/minecraft/models/item/totem_of_undying/`, without `.json`. For example, `totem_of_undying/sample.json` becomes `sample`. |
| Standalone classic pack ZIP | Prefix the path under `assets/minecraft/models/item/` with `classic/` and omit `.json`. For example, `sample.json` becomes `classic/sample`. |

Enter a unique ID using lowercase letters, digits, underscores, or hyphens. Check **Source**, supply all four names, and set the color, buff, and material slots. Leave **Inherits from** set to **Base character** for an independent character, or select a base to create a variant.

Choose **Read model texture slots** after selecting a JSON/ZIP or changing its source path. Studio reads the input again before preparing the save. Missing textures still block saving. Unused slots are view-only. Cutout handles solid fabric and transparent holes. Translucent handles partial transparency such as glass. These choices reuse the existing layer generator without editing PNGs or overwriting shared textures. Removing translucent assignments may delete a layer file, so review the diff and deletion list. Batch editing retains the existing `slots` text column.

Complete schema 1 projects that pass validation also offer **School** for base characters, with Abydos, Gehenna, Millennium, Arius and Other. Variants inherit the base school. Unassigned bases use Other. Legacy projects disable this field and retain their Mod-side school rules. Custom schools require changes to the Mod reader, roster filters and translations and remain unimplemented.

These school and slot-table changes are unreleased. The new local package is in `.local/bapp-studio/character-options/BAPP-Studio/`. Keep its adjacent `_internal` folder. The source launcher uses the current code. Older EXEs need rebuilding. The four character languages remain unchanged. Manual texture relinking, replacing an existing ID's model, persistent source imports and live Display Transform preview remain unimplemented.

**Tools → Duplicate character** creates a new ID using the selected character’s model and shared textures. It does not overwrite the source textures. **Tools → Batch editor** lets you edit names and colors in a table. Choose **Append JSON models** to add multiple model files, then complete the new rows before reviewing.

**Keep the original JSON and PNG files.** The legacy two-ZIP importer cannot reconstruct loose-file imports. Do not run a full legacy reimport over a project containing them.

## Review, save, and recover

1. Choose **Validate and review**. Studio generates changes in a temporary copy. Inspect the target path, file list, and differences. Long JSON is expanded for readability; binary changes show hashes. A single-character review also includes a projection.
2. Choose **Back** to revise the draft. **Ctrl+Z** undoes typing in a text field. No project resources change until you confirm.
3. Check **Files to delete**. Removing translucent slots can remove a layer file. Restoring a backup from before an import can delete files created by that import. Choose **Confirm save** or **Confirm deletions and save** only if the changes are correct.
4. Press **F5** and verify the saved character. If Studio reports a conflict, preserve your draft details and compare the external changes before reloading. Do not force an overwrite.

## Delete an unpublished character

1. Discard an unsaved draft. For a saved character, right-click the list entry and select **Delete character…**. You can also use **Tools** or the edit dialog. Save or discard pending edits first.
2. Only remove IDs that have **never shipped and are not needed by existing worlds**. Git must be on your PATH. Studio checks catalogue history on local main, develop, tags, and remote-tracking refs. It blocks known IDs and refuses deletion if it cannot verify the history. The current 34 designs are protected. No network check is made. Local history cannot account for every private build or saved world.
3. A base with variants cannot be deleted. Review its variants first and reassign them separately if appropriate. Removing a variant detaches it from its base. Detected references in project voice manifests, other resources or source code block deletion. The scan cannot detect every dynamic reference. Studio does not edit Java, worlds, or local recordings.
4. Review the configuration, translations, item tag, models and textures. Studio removes only design-specific PNGs recorded as newly created, with matching content and no detected remaining references. Shared textures, textures with sidecar metadata, and files of uncertain origin stay in place. Type the exact registry ID and choose **Confirm deletions and save**. The backup is locked by default. Restoring a backup that removes IDs also requires verification and exact ID confirmation.
5. Press **F5**, run **Check assets**, and rebuild and test. To undo deletion, select the **Delete** record and choose **Restore operation…**. Locking prevents cleanup, not restoration.

## History and restore

Open **Tools → History and restore**. Records are sorted newest first and show the action, characters, file count, size, and status. Select a row to see the original diff or choose **Open folder**. Studio reads beta.1 folders as **Legacy** without rewriting them. Legacy records have originals and hashes only; preview their reverse diff before confirming.

- **Restore operation…** reverses the files affected by one save. It is not a whole-project snapshot. Studio blocks a full restore if those files have changed since. Review the reverse diff and confirm. Studio backs up the current files first and links the new **Restore** record to its source. Restore that new record to undo the restoration. Canceling or making no changes creates no backup.
- **Restore names and colors…** is available for eligible beta.2 changes that did not alter the catalogue. Choose one ID to reverse only the short names, full item names, and color changed in that operation. Later edits to other characters remain intact. If the selected fields changed again, Studio stops. This does not restore models, variants, or buffs.
- **Clean selected** permanently removes the selected backups, not project resources. Use Ctrl or Shift to select multiple rows. **Keep newest** defaults to 100. **Select older** selects only normal records beyond that cutoff. Studio warns at 1 GiB and never deletes automatically. Unlock protected records explicitly before cleanup. Pending, invalid, and rolled-back records cannot be cleaned here. Removing import history may prevent future verification of texture ownership.

Backups live in `.local/bapp-studio/backups/` and include the original affected files and `plan.json`.

Studio replaces files individually and attempts to roll back a failed save. The entire operation is not a single atomic filesystem transaction. If Studio exits unexpectedly, reopen the default project and review any pending recovery prompt. If a backup is damaged, another tool changed the files, or recovery fails, stop editing and compare the backup, manifest, current files, and Git history.

## Build a local voice pack

Use only recordings authorized for local testing. Install `ffmpeg` and `ffplay` on your `PATH`; neither is bundled with Studio.

1. Select a character and open **Tools → Voice studio · local**. Check the speaker and the variants listed alongside it.
2. Use **Add** to put at least one clip in each of the four pools for every included speaker: `chat`, `hold`, `release`, and `rescue`. Use **Play**, **Stop**, and **Remove** to review the selection.
3. Choose **Build ZIP + local JAR**, select a voice-free base JAR, and confirm your permission to process the recordings. Studio converts clips to mono 24 kHz Ogg Vorbis. Each clip must be longer than 0.3 seconds and shorter than 12 seconds.
4. The new folder under `.local/bapp-studio/voice/` contains converted audio and `selection.json`. Its `test-builds` subdirectory contains a copy of the base JAR, a standalone resource pack ZIP, and a combined local test JAR. Use **Load pools** to reopen the saved selection. Unbuilt selections last only for the current session.

Studio does not append voice entries to the release `sounds.json`. Do not commit or publicly distribute recordings, original resource packs, or local test artifacts. See [Credits and rights](../../CREDITS.md).

## Build and test the Mod

**Tools → Git status** shows local changes. **Tools → Sewing recipes** displays the current shared Java rules. Per-character recipe editing is not supported.

Use **Build Mod** or **Build and run GameTest** only in the trusted Studio worktree. These actions run Gradle and require JDK 21 and network access for the first build. The Gradle cache is under `.dev-cache`. Keep the log window open until the task finishes. These commands do not install JEI, launch the Minecraft client, or publish artifacts.

**Known test limitations:** Adding a third Hoshino variant fails the current `handbookNavigation` test because its `family` assertion expects exactly two variants. `JeiProbe` expects 34 designs. Both are test assumptions, not editor limits. Before release, verify the target version in Minecraft and with JEI. See the [test record](../../docs/bapp-studio/TEST_PLAN.md).

## Run from source

For development, read the [Studio guidelines](AGENTS.md) and [current status](../../docs/bapp-studio/DEVELOPMENT_STATUS.md). Run the following PowerShell commands from the Studio worktree root on drive D. Use 64-bit Python 3.13 (tested with 3.13.12). The environment variables apply only to this session and its child processes.

For a new environment:

~~~powershell
New-Item -ItemType Directory -Force .dev-cache/temp
$env:TEMP = "$PWD\.dev-cache\temp"
$env:TMP = $env:TEMP
$env:PIP_CACHE_DIR = "$PWD\.dev-cache\pip"
python -B -m venv .venv
.\.venv\Scripts\python.exe -B -m pip install -r tools/bapp-studio/requirements.txt
~~~

If you use `uv` instead of `venv` and `pip`, set `UV_CACHE_DIR` to a directory under the same `.dev-cache` folder.

Once the environment is ready, double-click [BAPP-Studio.bat](BAPP-Studio.bat). To see startup errors, run Studio in the foreground:

~~~powershell
.\.venv\Scripts\python.exe -B tools/bapp-studio/main.py
~~~

### Run from source on macOS

macOS runs from source only; there is no packaged build. From the worktree root, use Python 3.12 or 3.13. PySide6 6.9.3 does not support 3.14.

~~~bash
python3.12 -m venv .venv
.venv/bin/python -m pip install -r tools/bapp-studio/requirements.txt
.venv/bin/python -B tools/bapp-studio/main.py
.venv/bin/python -B -m unittest discover -s tools/bapp-studio/tests -v
QT_QPA_PLATFORM=cocoa .venv/bin/python -B tools/bapp-studio/tests/check_viewport_gl.py -v
~~~

- Voice tools need ffmpeg and ffplay. ffmpeg must include the libvorbis encoder. Homebrew's plain `ffmpeg` lacks it, so install `ffmpeg-full`. Studio looks in the Homebrew folders by itself.
- Mod builds look in JAVA_HOME, ~/Library/Java/JavaVirtualMachines and /Library/Java/JavaVirtualMachines, and accept only a JDK whose release file says 21.

### Run automated tests

The Studio tests use temporary project copies under the ignored `.dev-cache/studio-tests` directory. They run Qt offscreen without a separate Qt test framework or Minecraft client.

~~~powershell
.\.venv\Scripts\python.exe -B -m unittest discover -s tools/bapp-studio/tests -v
.\.venv\Scripts\python.exe -B scripts/test_materials.py
~~~

### Build the Windows folder package

Use the isolated environment above. Choose a fresh output directory if the example destination already exists. Never overwrite a package that is in use.

~~~powershell
$env:PYINSTALLER_CONFIG_DIR = "$PWD\.dev-cache\pyinstaller"
.\.venv\Scripts\python.exe -B -m pip install PyInstaller==6.22.3
.\.venv\Scripts\python.exe -B -m PyInstaller --windowed --onedir --name BAPP-Studio --paths "$PWD/scripts" --add-data "$PWD/tools/bapp-studio/assets:assets" --distpath .local/bapp-studio/0.1.0-beta.5-preview.2 --workpath .dev-cache/preview2/freeze-0.1.0-beta.5-preview.2 --specpath .dev-cache/preview2/spec "$PWD/tools/bapp-studio/main.py"
~~~

This local folder package is not an installer. It includes Python, Qt, and two reviewed script modules, but not the Mod assets, project checkout, FFmpeg, or JDK. Rebuild the package after changing the bundled scripts.
