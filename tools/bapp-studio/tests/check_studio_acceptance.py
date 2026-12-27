"""Manual acceptance of the content workbench. Real windows are operated in a copy of Studio that has no Mod project around it.

python -B check_studio_acceptance.py CORE_CHECKOUT NEW_OUTPUT_FOLDER EXPECTED_SHA256

The output folder must be outside this repository. On macOS the session runs in a system sandbox that cannot read the
repository (except its Python packages), use the network, or start any program besides Python and FFmpeg.
Set QT_QPA_PLATFORM=cocoa to use the real screen and to save pictures. File pickers are answered by the script,
every other dialog is the real one. The core only judges the results afterwards.
"""
from concurrent.futures import ThreadPoolExecutor
import copy
import faulthandler
import getpass
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys

HERE = Path(__file__).resolve()
sys.path[:0] = [str(HERE.parents[1]), str(HERE.parent)]
REPO = HERE.parents[3]
BASE, VARIANT = "studio-nova", "studio-nova-glass"
LOCALES = ("zh_cn", "en_us", "ja_jp", "ko_kr")
CLUB = dict(zh_cn="验收社团", en_us="Acceptance club", ja_jp="検収クラブ", ko_kr="검수 동아리")
NOVA_CLUB = dict(zh_cn="新星社", en_us="Nova club", ja_jp="ノヴァ部", ko_kr="노바 동아리")
NAMES = {BASE: dict(zh_cn="诺瓦", en_us="Nova", ja_jp="ノヴァ", ko_kr="노바"),
         VARIANT: dict(zh_cn="玻璃诺瓦", en_us="Glass Nova", ja_jp="ガラスノヴァ", ko_kr="유리 노바")}
RULE, COST = dict(trigger="biomes", count=4), [dict(item="minecraft:diamond", count=1), dict(tag="minecraft:wool", count=3)]


# Session: runs inside the standalone copy.

def session(home, phase):
    from unittest.mock import patch
    from PySide6.QtCore import Qt, QTimer
    from PySide6.QtGui import QInputMethodEvent
    from PySide6.QtTest import QTest
    from PySide6.QtWidgets import QApplication, QDialog, QFileDialog, QLineEdit, QMessageBox, QPushButton

    events = []
    def audit(name, args):
        if name != "subprocess.Popen":
            return
        program, command = args[:2]
        # On Windows Popen reports executable=None and a quoted command line.
        if program is None and isinstance(command, str):
            line = command.lstrip()
            program = line[1:].partition('"')[0] if line.startswith('"') else line.partition(" ")[0]
        events.append(Path(str(program)).name.removesuffix(".exe"))
    sys.addaudithook(audit)
    QApplication.setAttribute(Qt.ApplicationAttribute.AA_DontUseNativeDialogs)
    app = QApplication([])
    from main import ROOT, Window
    import audio_tools as audio
    import content_store as store
    import content_voice as voice
    import extras
    assert ROOT == home / "app" and not (ROOT / "src").exists() and not (ROOT / ".git").exists()
    facts, answers, picture = {}, [], app.platformName() == "cocoa"
    work, content = home / "workspace", home / "workspace/content"

    def state():
        return store.digest(store.load(content))

    def shot(widget, name):
        if picture:
            for _ in range(8):
                app.processEvents()
            (home / "shots").mkdir(exist_ok=True)
            assert widget.grab().save(str(home / "shots" / (name + ".png")))

    def pick(*_, **__):
        return answers.pop(0)
    for name in ("getSaveFileName", "getOpenFileName", "getOpenFileNames", "getExistingDirectory"):
        patch.object(QFileDialog, name, pick).start()

    def press(widget, text):
        found = [b for b in widget.findChildren(QPushButton) if b.text() == text and b.isVisible()]
        assert len(found) == 1 and found[0].isEnabled(), (text, len(found))
        found[0].click()

    def write(field, text):
        """Replace a field's text the way an input method does."""
        field.selectAll()
        if text:
            event = QInputMethodEvent()
            event.setCommitString(text)
            QApplication.sendEvent(field, event)
        else:
            QTest.keyClick(field, Qt.Key.Key_Delete)
        value = field.text() if isinstance(field, QLineEdit) else field.toPlainText()
        assert value == text, (value, text)

    def drive(action, *steps):
        """Run an action that opens modal windows. Each step gets the window whose title starts with the given text."""
        steps, waited, broken = list(steps), [0], []

        def tick():
            top = QApplication.activePopupWidget() or QApplication.activeModalWidget()
            title, step = steps[0]
            # Message boxes have no title on macOS.
            if top is None or not (isinstance(top, QMessageBox) if step is yes else top.windowTitle().startswith(title)):
                waited[0] += 1
                if waited[0] > 1500:
                    errors = [f.error.text() for f in w.findChildren(QDialog) if getattr(f, "error", None)]
                    print("Waiting for", title, "but found", top and top.windowTitle(), errors, state(), flush=True)
                    faulthandler.dump_traceback()
                    os._exit(3)
                return QTimer.singleShot(10, tick)
            steps.pop(0)
            waited[0] = 0
            if steps:
                QTimer.singleShot(0, tick)
            try:
                step(top)
            except BaseException:
                import traceback
                traceback.print_exc()
                os._exit(4)  # A modal loop cannot be left cleanly after a failed step.
        QTimer.singleShot(0, tick)
        action()
        assert not steps, [s[0] for s in steps]

    def menu(text, *steps):
        def choose(popup):
            entry, = [a for a in popup.actions() if a.text() == text]
            assert entry.isEnabled(), text
            popup.close()
            entry.trigger()
        drive(lambda: extras.actions(w), ("", choose), *steps)

    def told(title):
        """Close the message window that Studio just showed and return its text."""
        from PySide6.QtWidgets import QPlainTextEdit
        found = [d for d in w.findChildren(QDialog) if d.isVisible() and d.windowTitle().startswith(title)]
        assert len(found) == 1, (title, [d.windowTitle() for d in w.findChildren(QDialog) if d.isVisible()])
        text = found[0].findChild(QPlainTextEdit).toPlainText()
        press(found[0], "关闭")
        app.processEvents()
        return text

    def yes(box):
        box.button(QMessageBox.StandardButton.Yes).click()

    REVIEW, CONFIRM = "验证并预览差异", "确认文件变更"

    def fill(change):
        def step(form):
            change(form)
            press(form, REVIEW)
            assert not form.isVisible() or not form.error.text(), form.error.text()
        return step

    def saved(title, change, name=None):
        def confirm(dialog):
            if name:
                shot(dialog, name)
            press(dialog, "确认保存")
        return (title, fill(change)), (CONFIRM, confirm)

    def refused(title, change, reason, *between):
        """The form must report the reason. Nothing may be written, and the draft can be discarded."""
        before = state()

        def step(form):
            change(form)
            press(form, REVIEW)
            assert form.error.text() and reason in form.error.text(), (reason, form.error.text())
            press(form, "放弃")
        return ((title, step), *between, ("BAPP Studio", yes)), lambda: (state() == before) or sys.exit("written")

    if phase == "recover":
        before = json.loads((home / "crash.json").read_text("utf8"))["before"]
        assert (work / ".studio/pending.json").exists()
        opened = []
        drive(lambda: opened.append(Window(work)), ("需要恢复", yes))
        w = opened[0]
        facts["crash_recovered"] = state() == before and w.editable and not (work / ".studio/pending.json").exists()
        w.close()
        (home / "facts-recover.json").write_text(json.dumps(facts), "utf8")
        return

    # 1. Studio starts without any project, opens the snapshot read only and creates a workspace.
    w = Window()
    assert w.project is None and not w.new_btn.isEnabled() and not w.more.isEnabled()
    assert not w.findChildren(QMessageBox) and "Ctrl+O" in w.health.text()
    answers.append(str(home / "snapshot"))
    w.open_folder()
    dolls = w.project.dolls
    facts["snapshot"] = dict(designs=len(dolls), students=sum(not d.parent for d in dolls.values()),
                             variants=sum(bool(d.parent) for d in dolls.values()), motions=len(w.project.motion_actions),
                             issues=len(w.project.issues), read_only=not (w.editable or w.edit_btn.isEnabled() or w.new_btn.isEnabled()))
    w.show()
    answers.append((str(work), ""))
    menu("创建可编辑工作区…")
    baseline = state()
    assert w.editable and baseline == w.project.sha256 and w.project.root == work

    # 2. Beena as delivered.
    w.jump("beena")

    def look_file(form):
        facts["beena"] = dict(student=form.base, mode=form.stored, fields=sum(r.section == "fields" for r in form.rows),
                              sections=sum(r.section == "sections" for r in form.rows), inherited=not any(r.own for r in form.rows))
        shot(form, "beena-file")
        press(form, "放弃")

    def look_cost(form):
        facts["beena"].update(rule=form.stored_rule, default_cost=form.cost_default.isChecked())
        press(form, "放弃")
    menu("学生档案…", ("学生档案", look_file))
    menu("获取方式与材料…", ("获取方式与材料", look_cost))

    # 3. One student's club in four languages, one variant's rule and materials.
    steps = []

    def keep(name):
        steps.append((name, state()))
        assert told("已保存")

    def club(texts):
        def change(form):
            index, = [i for i, r in enumerate(form.rows) if r.id == "club"]
            form.list.setCurrentRow(index)
            facts.setdefault("club_shared_by", len([k for k in form.users.get(form.rows[index].value, ()) if k != form.key]))
            assert not form.everyone.isChecked()
            for lang in LOCALES:
                write(form.texts[lang], texts[lang])
        return change
    w.jump("hina")
    menu("学生档案…", *saved("学生档案", club(CLUB), "confirm"))
    keep("club")

    def acquire(form):
        form.rule_default.setChecked(False)
        form.trigger.setCurrentIndex(form.trigger.findData(RULE["trigger"]))
        form.number.setValue(RULE["count"])
        form.cost_default.setChecked(False)
        for row, need in zip(form.cost.rows, COST):
            kind = "tag" if "tag" in need else "item"
            row[0].setCurrentIndex(row[0].findData(kind))
            write(row[1], need[kind])
            row[2].setValue(need["count"])
        shot(form, "acquire")
    w.jump("beena")
    menu("获取方式与材料…", *saved("获取方式与材料", acquire))
    keep("acquire")

    # 4. A new base design with its own file, then a variant with a translucent slot.
    def create(key, file, parent=None, glass=None):
        def change(form):
            answers.append((str(home / "input" / file), ""))
            press(form, "选择 JSON / ZIP")
            write(form.fields["id"], key)
            for lang in LOCALES:
                write(form.fields[lang], NAMES[key][lang])
            write(form.fields["color"], "336699")
            form.parent_box.setCurrentIndex(form.parent_box.findData(parent or ""))
            if not parent:
                form.effect.setCurrentIndex(form.effect.findData("minecraft:luck"))
                form.school.setCurrentIndex(form.school.findData("arius"))
            if glass:
                combo = form.materials.choices[glass]
                combo.setCurrentIndex(combo.findData("translucent"))
            shot(form, key)
        return change
    slot = json.loads((home / "input/slots.json").read_text("utf8"))[-1]
    drive(w.new_btn.click, *saved("新增角色", create(BASE, "studio_nova.json")))
    keep("base")
    w.jump(BASE)
    menu("学生档案…", *saved("学生档案", club(NOVA_CLUB)))
    keep("file")
    drive(w.new_btn.click, *saved("新增角色", create(VARIANT, "studio_glass.json", BASE, "#" + slot)))
    keep("variant")
    assert w.current.id == VARIANT and set(w.current.layers) == {"cutout", "translucent"}
    facts["after_authoring"] = dict(designs=len(w.project.dolls), students=sum(not d.parent for d in w.project.dolls.values()), issues=len(w.project.issues))
    QTest.qWait(1500)  # System notices about the saves arrive late.
    shot(w, "window")
    facts["own_saves_not_reported_as_external"] = "文件已变化" not in w.health.text()
    answers.append((str(home / "edited"), ""))
    menu("导出内容快照…")
    edited = state()
    assert edited in told("已导出")

    # 5. Cancel, invalid input and conflict never write.
    kept = {}

    def color(value):
        return lambda form: write(form.fields["color"], value)

    def back_out(form):
        color("010203")(form)
        press(form, REVIEW)
        assert form.isVisible() and not form.error.text()
        press(form, "放弃")
    w.jump("hina")
    drive(w.edit_btn.click, ("编辑角色", back_out), (CONFIRM, lambda d: press(d, "返回")), ("BAPP Studio", yes))
    kept["cancelled"] = state() == edited

    def reject(name, opener, title, change, reason, *between):
        steps, check = refused(title, change, reason, *between)
        opener(*steps)
        check()
        kept[name] = state() == edited
    student = lambda *s: menu("学生档案…", *s)
    access = lambda *s: menu("获取方式与材料…", *s)
    edit_it = lambda *s: drive(w.edit_btn.click, *s)
    make = lambda *s: drive(w.new_btn.click, *s)

    def custom(item):
        def change(form):
            form.rule_default.setChecked(False)
            form.trigger.setCurrentIndex(form.trigger.findData("offhand"))
            write(form.item, item)
        return change

    def material(name, kind="item"):
        def change(form):
            form.cost_default.setChecked(False)
            form.cost.rows[0][0].setCurrentIndex(form.cost.rows[0][0].findData(kind))
            write(form.cost.rows[0][1], name)
        return change

    def crowd(form):
        from content_profile import Row
        while not form.error.text():
            form.add_row(Row("fields", f"extra-{len(form.rows)}", texts=dict(CLUB), titles=dict(CLUB)))
        facts["row_limit"] = form.error.text()
        form.rows.append(Row("fields", "extra-last", texts=dict(CLUB), titles=dict(CLUB)))  # Past the button, the plan must refuse too.
    reject("missing translation", student, "学生档案", club(dict(CLUB, ja_jp="")), "ja_jp")
    reject("bad colour", edit_it, "编辑角色", color("12345"), "RRGGBB")
    reject("existing id", make, "新增角色",
           lambda form: (create(BASE, "studio_nova.json")(form), write(form.fields["id"], "hina")), "hina")
    w.jump("beena")
    reject("offhand air", access, "获取方式与材料", custom("minecraft:air"), "非空气")
    reject("offhand not an id", access, "获取方式与材料", custom("not an id"), "非空气")
    reject("plush as material", access, "获取方式与材料", material("blue_archive_plushies_plus:hina"), "不能消耗玩偶")

    def over(form):
        form.mode.setCurrentIndex(form.mode.findData("extend"))
        crowd(form)
    reject("inherited rows over limit", student, "学生档案", over, "")

    path = content / "catalog/colors.json"
    ours, theirs = path.read_bytes(), path.read_bytes().replace(b"}", b" }")
    w.jump("hina")

    def race(form):
        color("0a0b0c")(form)
        path.write_bytes(theirs)
        press(form, REVIEW)
        facts["conflict_message"] = form.error.text()
        press(form, "放弃")
    drive(w.edit_btn.click, ("编辑角色", race), (CONFIRM, lambda d: press(d, "确认保存")), ("BAPP Studio", yes))
    kept["conflict keeps the external edit"] = path.read_bytes() == theirs and "外部修改" in facts["conflict_message"]
    QTest.qWait(1500)
    facts["external_change_reported"] = "文件已变化" in w.health.text()
    path.write_bytes(ours)
    w.refresh()
    facts["nothing_written"] = kept

    # 6. Undo and redo in the window, then every save back to the baseline.
    def remove_variant(dialog):
        field = dialog.findChild(QLineEdit)
        save = next(b for b in dialog.findChildren(QPushButton) if b.text() == "确认删除并保存")
        field.setText(BASE)
        assert not save.isEnabled()
        field.setText(VARIANT)
        assert save.isEnabled()
        save.click()
    menu("撤销最近一次保存…", (CONFIRM, remove_variant))
    told("已保存")
    undone = state()
    menu("撤销最近一次保存…", ("撤销最近一次保存", yes))
    facts["undo_redo"] = undone == dict(steps)["file"] and state() == edited

    # 7. Private voices. Needs FFmpeg, everything above ran without any other program.
    facts["programs_before_voice"] = sorted(set(events))
    audio.extend_path()
    w.jump("hina")

    def record(form):
        answers.append(([str(home / "input/acceptance-tone.wav")], ""))
        press(form, "导入音频…")
        assert len(form.clips()) == 1 and not form.error.text(), form.error.text()
        shot(form, "voice")
    before_voice = state()
    menu("语音与鉴赏（本地）…", ("语音与鉴赏", fill(record)), ("使用权", yes), (CONFIRM, lambda d: press(d, "确认保存")))
    told("已保存")
    clip, = (work / "private/hina").glob("*.ogg")
    answers.append((str(home / "voice-export"), ""))
    menu("导出私有语音…")
    told("已导出")
    answers.append((str(home / "edited-with-voice"), ""))
    menu("导出内容快照…")
    told("已导出")
    facts["voice"] = dict(converted=clip.read_bytes()[:4] == b"OggS", content_unchanged=state() == before_voice == edited,
                          selection=json.loads((home / "voice-export/selection.json").read_text("utf8")))
    sound = clip.read_bytes()
    clip.unlink()
    answers.append((str(home / "voice-broken"), ""))
    menu("导出私有语音…")
    facts["voice_missing_message"] = told("操作未完成")
    facts["voice"]["missing_refused"] = not (home / "voice-broken").exists()
    clip.write_bytes(sound)
    facts["programs"] = sorted(set(events))

    # 8. Restoring every save in reverse order returns the exact baseline.
    space = w.project.workspace
    records = [r for r in space.records() if r["kind"] != "restore"]
    for item in records:
        space.restore(item).commit()
    w.refresh()
    answers.append((str(home / "restored"), ""))
    menu("导出内容快照…")
    told("已导出")
    facts["saves_undone"], facts["restored"] = len(records), state() == baseline

    # 9. Damaged or newer snapshots: visible, never editable or exportable.
    broken = {}
    for folder in sorted((home / "bad").iterdir()):
        w.open_project(folder)
        loaded = w.project.root == folder
        reasons = [str(i) for i in (w.project.reasons + w.project.problems)] if loaded else [told("未能载入项目")]
        for d in w.findChildren(QDialog):
            d.close()
        try:
            space = store.Workspace.create(home / "bad-workspaces" / folder.name, folder)
            try:
                space.export(home / "bad-exports" / folder.name)
                exported = True
            except ValueError:
                exported = False
            writable = space.writable
        except ValueError:
            writable = exported = False
        broken[folder.name] = dict(shown=loaded, reported=bool(reasons), writable=writable, exported=exported, reason=reasons[0][:160] if reasons else "")
    facts["damaged"] = broken
    w.close()
    (home / "facts.json").write_text(json.dumps(facts, ensure_ascii=False), "utf8")


def crash(home):
    """Stop the process in the middle of a save, as a power cut would."""
    import content_store as store
    from content_rules import LOCALES as LANGS
    space, real, count = store.Workspace(home / "workspace"), store.replace, [0]

    def replace(path, old, new):
        real(path, old, new)
        count[0] += space.content in Path(path).parents
        if count[0] == 2:
            os._exit(9)
    store.replace = replace
    work = space.draft()
    for lang in LANGS:
        work.edit(f"locales/{lang}.json", lambda d: d.update({"blue_archive_plushies_plus.doll.hina": "Crash"}))
    (home / "crash.json").write_text(json.dumps(dict(before=store.digest(space.files))), "utf8")
    space.plan(work).commit()


# Parent: prepares inputs, starts the session and lets the core judge.

def inputs(home, base):
    from content_fixture import png
    from content_json import decode, encode
    folder = home / "input"
    folder.mkdir()
    model = decode(base["designs/shiroko/model.json"])
    slots = [s for s in model["textures"] if s != "particle"]
    used = {f["texture"][1:] for e in model["elements"] for f in e["faces"].values()}
    slots = [s for s in slots if s in used]
    elements = copy.deepcopy(model["elements"])
    if len(slots) < 2:  # The translucent test needs a slot of its own.
        slots.append("glass")
        for face in elements[-1]["faces"].values():
            face["texture"] = "#glass"
    for name, shade in (("studio_nova", 60), ("studio_glass", 160)):
        (folder / f"{name}.json").write_bytes(encode(dict(textures={s: f"item/{name}_{s}" for s in slots}, elements=elements)))
        for number, slot in enumerate(slots):
            (folder / f"{name}_{slot}.png").write_bytes(png(shade, 120, number * 40))
    (folder / "slots.json").write_text(json.dumps(slots), "utf8")


def damaged(base):
    from content_json import decode, edit, encode
    NS = "blue_archive_plushies_plus"
    table = lambda name, fn: base | {name: edit(base[name], fn)}
    line = decode(base["profiles/hina.json"])["fields"][0]
    return {
        "missing-translation": table("locales/ko_kr.json", lambda d: d.pop(NS + ".doll.hina")),
        "unknown-module": table("content.json", lambda d: d["requires"].update(voices=1)),
        "newer-major": table("content.json", lambda d: d.update(major=2)),
        "unknown-variant": table("catalog/buffs.json", lambda d: d["hoshino"]["variants"].append("nobody")),
        "missing-texture": {k: v for k, v in base.items() if k != "textures/beena.png"},
        "inherited-rows": base | {"profiles/beena.json": encode(dict(version=1, mode="extend", fields=[dict(line, id=f"r{n}") for n in range(10)]))},
        "rule-parameter": table("catalog/variant_unlocks.json", lambda d: d["rules"].update(beena=dict(trigger="biomes", count=33))),
        "extra-parameter": table("catalog/variant_unlocks.json", lambda d: d["rules"].update(beena=dict(trigger="paper", count=1))),
        "motion-binding": table("motions/sakurono_haruka.json", lambda d: d["models"].update(haruka="0" * 64)),
    }


def main(core, home, expected):
    core, home = Path(core).resolve(), Path(home).resolve()
    assert not home.is_relative_to(REPO), "Choose an output folder outside the repository"
    from content_json import decode, encode
    from content_store import digest, load, write_new
    home.mkdir(parents=True)
    env = dict(os.environ, PYTHONDONTWRITEBYTECODE="1")

    def judge(*args):
        return subprocess.run([sys.executable, "-B", "scripts/content.py", *map(str, args)], cwd=core, env=env, capture_output=True, text=True, encoding="utf8")

    def must(result):
        assert result.returncode == 0, (result.stdout + result.stderr)[-3000:]
        return result.stdout
    git = lambda *a: subprocess.run(["git", "-C", str(core), *a], capture_output=True, text=True, check=True).stdout
    clean = git("status", "--porcelain")
    must(judge("export", home / "snapshot", "--locked"))
    base = load(home / "snapshot")
    assert digest(base) == expected, digest(base)
    inputs(home, base)
    for name, files in damaged(base).items():
        write_new(home / "bad" / name, files)
    ffmpeg = shutil.which("ffmpeg") or "/opt/homebrew/bin/ffmpeg"
    subprocess.run([ffmpeg, "-v", "error", "-f", "lavfi", "-i", "sine=frequency=440:duration=1.5", str(home / "input/acceptance-tone.wav")], check=True)

    # Studio itself: its own Python files plus the two helper modules it ships with. No Mod, no Git, no Gradle.
    studio = home / "app/tools/bapp-studio"
    (studio / "tests").mkdir(parents=True)
    shutil.copytree(HERE.parents[1] / "assets", studio / "assets")
    (home / "app/scripts").mkdir()
    for file in sorted(HERE.parents[1].glob("*.py")):
        shutil.copyfile(file, studio / file.name)
    for name in (HERE.name, "content_fixture.py"):
        shutil.copyfile(HERE.parent / name, studio / "tests" / name)
    for name in ("plush_model_repairs.py", "voice_pack.py"):
        shutil.copyfile(REPO / "scripts" / name, home / "app/scripts" / name)
    # Identifies the tested code even while it is not committed.
    sources = digest({f.relative_to(home / "app").as_posix(): f.read_bytes() for d in (studio, home / "app/scripts") for f in d.glob("*.py")})
    command, sandbox = [sys.executable, "-B", str(studio / "tests" / HERE.name)], sys.platform == "darwin"
    if sandbox:
        python = str(Path(sys.executable).resolve())
        profile = f"""(version 1)(allow default)
            (deny file-read-data (subpath "{REPO}"))(allow file-read-data (subpath "{Path(sys.prefix).resolve()}"))
            (deny file-write* (subpath "{REPO}"))(deny network-outbound (remote ip))
            (deny process-exec)(allow process-exec (literal "{python}") (literal "{sys.executable}") (regex #"/(ffmpeg|ffplay)$"))"""
        command = ["sandbox-exec", "-p", profile, *command]
    # Studio finds FFmpeg by itself. PATH holds no Git, Java or Gradle either.
    path = str(Path(ffmpeg).resolve().parent) if os.name == "nt" else "/nonexistent"
    quiet = {k: v for k, v in env.items() if k not in ("JAVA_HOME", "PYTHONPATH")} | {"PATH": path, "QT_QPA_PLATFORM": os.environ.get("QT_QPA_PLATFORM", "offscreen")}
    command[0] = shutil.which(command[0]) or command[0]

    def studio_run(phase, code=0):
        result = subprocess.run([*command, "--session", phase, str(home)], cwd=home / "app", env=quiet, capture_output=True, text=True, encoding="utf8", timeout=600)
        if result.returncode != code:
            lines = [x for x in (result.stdout + result.stderr).splitlines() if not x.startswith("This plugin does not support")]
            sys.exit("\n".join([f"{phase}: exit {result.returncode}", *lines[-60:]]))
    studio_run("edit")
    studio_run("crash", 9)
    studio_run("recover")
    facts = json.loads((home / "facts.json").read_text("utf8")) | json.loads((home / "facts-recover.json").read_text("utf8"))

    # The core judges every output. Comparisons below use its view or raw bytes, not Studio's validation.
    after = load(home / "edited")
    with ThreadPoolExecutor(6) as pool:
        jobs = {name: pool.submit(judge, *args) for name, args in dict(
            check=("check", home / "edited"), locked=("check", home / "edited", "--locked"), render=("render", home / "edited", "--out", home / "rendered"),
            new=("inspect", home / "edited"), old=("inspect", home / "snapshot"), restored=("check", home / "restored", "--locked"),
            voice=("check", home / "edited", "--voice-selection", home / "voice-export/selection.json")).items()}
        bad = {name: pool.submit(judge, "check", home / "bad" / name) for name in facts["damaged"]}
        jobs, bad = {k: v.result() for k, v in jobs.items()}, {k: v.result() for k, v in bad.items()}
    for name in ("check", "render", "restored", "voice"):
        must(jobs[name])
    old, new = (json.loads(must(jobs[k]))["designs"] for k in ("old", "new"))
    text = {lang: [decode(files[f"locales/{lang}.json"]) for files in (base, after)] for lang in LOCALES}
    changed = sorted(n for n in base if after.get(n) != base[n])
    added = sorted(set(after) - set(base))
    wanted = {"catalog/" + n + ".json" for n in ("buffs", "colors", "lifecycle", "materials", "plushies", "schools", "sewing", "variant_unlocks")}
    wanted |= {f"locales/{lang}.json" for lang in LOCALES} | {"profiles/hina.json"}
    own = lambda n: n.startswith((f"designs/{BASE}/", f"designs/{VARIANT}/", "textures/")) or n == f"profiles/{BASE}.json"
    view = lambda row, *drop: {k: v for k, v in row.items() if k not in drop}
    hina, beena = (decode(files["profiles/hina.json"])["fields"] for files in (base, after))
    club = beena[0]["value"]
    results = {
        "only expected files changed": set(changed) == wanted and all(map(own, added)) and not set(base) - set(after),
        "models, textures and motions untouched": all(after[n] == base[n] for n in base if n.startswith(("designs/", "textures/", "motions/", "catalog/motions"))),
        "other designs unchanged in the core's view": all(old[k] == new[k] for k in old if k not in ("hina", "beena")),
        "hina differs only in its file": view(old["hina"], "profile") == view(new["hina"], "profile"),
        "beena still shares hina's file": new["beena"]["profile"] == new["hina"]["profile"] and old["beena"]["profile"] == old["hina"]["profile"],
        "only hina's club row changed": hina[1:] == beena[1:] and hina[0]["value"] != club,
        "club text in four languages": all(text[lang][1][club] == CLUB[lang] for lang in LOCALES),
        "no existing wording changed": all(text[lang][1].get(k) == v for lang in LOCALES for k, v in text[lang][0].items()),
        "beena rule and materials": decode(after["catalog/variant_unlocks.json"])["rules"]["beena"] == RULE
                                    and decode(after["catalog/sewing.json"])["overrides"]["beena"] == COST,
        "new designs": sorted(set(new) - set(old)) == [BASE, VARIANT] and new[VARIANT]["student"] == BASE == new[BASE]["student"]
                       and new[VARIANT]["profile"] == new[BASE]["profile"],
        "names in four languages": all(text[lang][1][f"blue_archive_plushies_plus.doll.{k}"] == v[lang] for k, v in NAMES.items() for lang in LOCALES),
        "new ids wait for the core's history review": jobs["locked"].returncode != 0,
        "restored snapshot is byte identical": load(home / "restored") == base == load(home / "snapshot"),
        "voices never enter the content export": load(home / "edited-with-voice") == after,
        "damaged snapshots refused by Studio and core": all(not v["writable"] and not v["exported"] and v["reported"] and bad[k].returncode for k, v in facts["damaged"].items()),
        "nothing written on cancel, bad input or conflict": all(facts["nothing_written"].values()),
        "interrupted save recovered": facts["crash_recovered"], "undo and redo": facts["undo_redo"], "all saves undone": facts["restored"],
        "missing recording refused": facts["voice"]["missing_refused"], "voice converted, content unchanged": facts["voice"]["converted"] and facts["voice"]["content_unchanged"],
        "status bar tells own saves from external changes": facts["own_saves_not_reported_as_external"] and facts["external_change_reported"],
        "no program besides FFmpeg": facts["programs_before_voice"] == [] and set(facts["programs"]) <= {"ffmpeg", "ffprobe", "ffplay"},
        "baseline facts": facts["snapshot"] == dict(designs=34, students=26, variants=8, motions=2, issues=0, read_only=True)
                          and facts["beena"] == dict(student="hina", mode=facts["beena"]["mode"], fields=7, sections=2, inherited=True, rule=dict(trigger="paper"), default_cost=True),
    }
    private = [str(home), str(Path.home()), home.as_posix(), Path.home().as_posix(), ".ogg", "selection.json", "private", "acceptance-tone"]
    # A single account initial (e.g. A) is also ordinary text in translated dialogue.
    username = getpass.getuser()
    if len(username) >= 3:
        private.append(username)
    else:
        private.extend([f"/{username}/", f"\\{username}\\", f'"{username}"'])
    joined = lambda files: b"\n".join(data for n, data in files.items() if n.endswith(".json"))
    # Short account names can occur in ordinary wording, so only an increase over the delivered snapshot is a leak.
    leaked = [p for p in private for folder in ("edited", "restored", "edited-with-voice")
              if joined(load(home / folder)).count(p.encode()) > joined(base).count(p.encode())]
    notes = (home / "workspace/private/sources.json").read_text("utf8")
    results["no private data in exports or paths in notes"] = not leaked and str(home) not in notes
    assert git("status", "--porcelain") == clean, "the core checkout changed"
    from version import VERSION
    report = dict(core=git("rev-parse", "HEAD").strip(), studio=VERSION, studio_sources=sources, platform=quiet["QT_QPA_PLATFORM"],
                  isolation="sandbox: repository unreadable, no network, only Python and FFmpeg may start" if sandbox else "separate folder",
                  baseline=digest(base), edited=digest(after), restored=digest(load(home / "restored")),
                  changed=changed, added=added, results=results, facts=facts)
    (home / "report.json").write_bytes(encode(report) + b"\n")
    failed = [k for k, ok in results.items() if not ok]
    print(json.dumps(dict(checks=len(results), failed=failed, edited=report["edited"]), ensure_ascii=False, indent=1))
    return 1 if failed else 0


if __name__ == "__main__":
    if sys.argv[1] == "--session":
        target = Path(sys.argv[3])
        crash(target) if sys.argv[2] == "crash" else session(target, sys.argv[2])
    else:
        sys.exit(main(*sys.argv[1:]))
