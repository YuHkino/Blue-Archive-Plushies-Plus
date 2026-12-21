# BAPP Studio · 0.1.0-beta.1

[简体中文](README.md) | **English**

BAPP Studio is a Windows desktop tool for maintainers of Blue Archive Plushies Plus. This local beta lets you edit characters, import models and textures, and review changes before writing them to a BAPP project. You do not need to start Minecraft to edit resources.

## Start Studio and switch to English

1. In the Studio worktree, run `.local/bapp-studio/0.1.0-beta.1/BAPP-Studio/BAPP-Studio.exe`. Keep the adjacent `_internal` folder in place. If you have a source checkout without the local package, follow [Run from source](#run-from-source).
2. The first launch uses Simplified Chinese. Open the **简体中文** menu at the top right and select **English**. To change the theme, open **Tools → Dark theme** or **Light theme**.
3. Check the project path and branch in the status bar before editing. Back up important files and avoid editing the same resources in other applications.

Studio stores preferences in `.local/bapp-studio/preferences.ini` in its own worktree, outside the Mod resources. The interface language determines which character names appear first, not which translations you can search or edit.

### Why is the project read-only?

Studio opens its own BAPP project by default. Use the folder button or **Ctrl+O** to browse another trusted local project, or pass its root directory as the first command-line argument. Opening a project does not run its scripts.

This beta enables editing only in Studio’s own worktree on `feature/bapp-studio`, after the project passes the layout and resource checks. Other projects and checkouts without a recognized Git branch are read-only. The supported layout is Minecraft 1.21.1 with NeoForge 21.1.268. If loading fails, Studio reports the reason and keeps the last successfully loaded snapshot. Check the status bar before continuing.

## Browse and inspect assets

- Press **Ctrl+F** to search by ID, model source, or short name in Chinese, English, Japanese, or Korean. Expand a base character to see its variants. Use the links in the properties panel to jump between related characters.
- Select **Angle**, **Front**, **Side**, or **Back**. Scroll to zoom, drag to pan, and double-click to reset. Select a texture slot to inspect the original PNG. A checkerboard indicates transparency. The **Files** tab lets you copy full paths.
- Press **F5** to reload after an external change. File notifications are a reminder, not a replacement for reloading. **Check assets** reloads from disk and checks the catalogue, translations, tags, model and texture references, and PNG decoding. It does not verify game registration, the built JAR, or in-game appearance.

The preview uses static orthographic projections of the actual geometry and textures. Face ordering is approximate. Occlusion, translucent layers, back faces, and lighting may differ in Minecraft. It does not simulate `display` transforms, Iris shaders, or animation. Element counts include all generated layers. The slot count excludes `particle`.

## Edit a character

Select a character and click **Edit** at the bottom right. Existing registry IDs cannot be renamed.

- Edit the four short names and the six-digit RGB color, for example `72cdd0`. Studio updates automatically generated item names and preserves custom ones.
- Choose a recommended **Buff** for a base character. A variant inherits its base character’s buff. To change the relationship, select another base under **Inherits from**.
- Enter translucent texture slots as a space-separated list, for example `#2 #3`. Leave the field blank for cutout rendering. At least one face must remain in the cutout layer.
- Choose **Full names and display transforms…** to override full item names or edit existing display contexts. Enter three space-separated XYZ values for rotation, translation, or scale, then select **Apply to draft**. These edits do not update the original resource pack. Check the result in Minecraft.

## Add, duplicate, or batch-edit characters

Click **+ New**, then **Browse JSON / ZIP**. Use only assets you have permission to use.

| Input | What to provide |
| --- | --- |
| Minecraft model JSON | Export a model with an `elements` array. Place PNGs beside the JSON or under the relative texture paths it references. Raw `.bbmodel` projects and arbitrary parent models are not supported. |
| Original main resource pack ZIP | In **Source**, enter the part after `assets/minecraft/models/item/totem_of_undying/`, without `.json`. For example, `totem_of_undying/sample.json` becomes `sample`. |
| Standalone classic pack ZIP | Prefix the path under `assets/minecraft/models/item/` with `classic/` and omit `.json`. For example, `sample.json` becomes `classic/sample`. |

Enter a unique ID using lowercase letters, digits, underscores, or hyphens. Check **Source**, supply all four names, and set the color, buff, and material slots. Leave **Inherits from** set to **Base character** for an independent character, or select a base to create a variant.

**Tools → Duplicate character** creates a new ID using the selected character’s model and shared textures. It does not overwrite the source textures. **Tools → Batch editor** lets you edit names and colors in a table. Choose **Append JSON models** to add multiple model files, then complete the new rows before reviewing.

**Keep the original JSON and PNG files.** The legacy two-ZIP importer cannot reconstruct loose-file imports. Do not run a full legacy reimport over a project containing them.

## Review, save, and recover

1. Choose **Validate and review**. Studio generates changes in a temporary copy. Inspect the target path, file list, and differences. Long JSON is expanded for readability; binary changes show hashes. A single-character review also includes a projection.
2. Choose **Back** to revise the draft. **Ctrl+Z** undoes typing in a text field. No project resources change until you confirm.
3. Check **Files to delete**. Removing translucent slots can remove a layer file. Restoring a backup from before an import can delete files created by that import. Choose **Confirm save** or **Confirm deletions and save** only if the changes are correct.
4. Press **F5** and verify the saved character. If Studio reports a conflict, preserve your draft details and compare the external changes before reloading. Do not force an overwrite.

To undo a saved change, choose **Tools → Restore backup** and select the timestamped folder under `.local/bapp-studio/backups/`. Review the reverse changes and confirm. Each backup includes the original affected files and `plan.json`. Restoring also creates a backup.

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
.\.venv\Scripts\python.exe -B -m PyInstaller --windowed --onedir --name BAPP-Studio --paths scripts --distpath .local/bapp-studio/0.1.0-beta.1 --workpath .dev-cache/freeze --specpath .dev-cache tools/bapp-studio/main.py
~~~

This local folder package is not an installer. It includes Python, Qt, and two reviewed script modules, but not the Mod assets, project checkout, FFmpeg, or JDK. Rebuild the package after changing the bundled scripts.
