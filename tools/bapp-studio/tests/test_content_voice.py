"""Private recordings, pools, gallery and captions. Synthetic containers and tones only."""
import json
import math
from pathlib import Path
import shutil
import struct
import sys
import unittest
from unittest.mock import patch
import wave

sys.path.insert(0, str(Path(__file__).resolve().parent))
from content_fixture import ogg
from test_content_author import Base

import audio_tools as audio
import content_voice as voice
import content_voice_ui as ui
import editor
from content_json import decode, edit
from content_rules import LOCALES, errors
from content_store import digest, load, sha
from main import Window

audio.extend_path()
FFMPEG = shutil.which("ffmpeg")
WORDS = {lang: "line " + lang for lang in LOCALES}


class VoiceBase(Base):
    def setUp(self):
        super().setUp()
        self.vault = voice.Vault(self.space)
        self.public = digest(self.space.files)

    def tearDown(self):
        # Whatever a test does to voices, the public content stays the same and clean.
        self.assertEqual(digest(load(self.space.content)), self.public)

    def add(self, draft, actor="bob", event="chat", name="hello", length=1.0, **more):
        return voice.add(draft, self.space.files, actor, event, name, ogg(length, tag=name.encode()), **more)

    def line(self, key, sound, **values):
        return voice.Line(key, sound=sound, captions=dict(WORDS), **values)

    def commit(self, draft):
        plan = self.vault.plan(draft)
        self.assertEqual([str(i) for i in plan.errors], [])
        plan.commit()
        return plan

    def filled(self):
        draft = self.vault.draft()
        sounds = [self.add(draft, name=n, event=e) for n, e in (("hello", "chat"), ("up", "hold"), ("snack", "chat"))]
        rows = [self.line("hello", sounds[0]), self.line("up", sounds[1], category="hold"), self.line("snack", sounds[2], category="eat")]
        voice.save_gallery(draft, self.space.files, "bob", "replace", rows, True)
        self.commit(draft)
        return sounds


class VoiceTests(VoiceBase):
    def test_effective_coverage_and_missing_captions(self):
        from voice_overview import coverage
        draft = self.vault.draft()
        self.add(draft, event="release")
        self.commit(draft)
        rows = {key: (counts, missing) for key, counts, _, missing in coverage(self.space.files, self.vault.files)}
        self.assertEqual(rows["bob"], rows["carol"])
        self.assertEqual(rows["bob"][0][2], 1)
        self.assertEqual(rows["bob"][1], 1)
        self.assertFalse(any(rows["alice"][0]))

    def test_format_limits(self):
        self.assertAlmostEqual(voice.seconds(ogg(2)), 2)
        for bad in (ogg(.3), ogg(12), ogg(channels=2), ogg(rate=48000), b"RIFF" + bytes(80), b"", ogg()[:40]):
            with self.assertRaises(ValueError):
                voice.seconds(bad)

    def test_recordings_move_replace_and_leave(self):
        draft = self.vault.draft()
        key = self.add(draft, source="takes/01.wav")
        self.assertEqual(key, "voice/bob/hello")
        with self.assertRaises(ValueError):
            self.add(draft)
        with self.assertRaises(ValueError):
            self.add(draft, actor="nobody")
        voice.move(draft, key, "rescue")
        self.assertEqual(draft.json("selection.json"), dict(bob=dict(rescue=["bob/hello.ogg"])))
        self.commit(draft)
        draft = self.vault.draft()
        voice.swap(draft, key, ogg(3))
        self.assertNotIn("recheck", voice.notes(draft.files, key))  # No captions depend on it yet.
        voice.remove(draft, key)
        self.assertEqual(draft.files, {})
        self.commit(draft)
        self.assertEqual(self.vault.read(), {})

    def test_used_recordings_are_kept_and_flagged(self):
        key = self.filled()[0]
        draft = self.vault.draft()
        with self.assertRaisesRegex(ValueError, "bob"):
            voice.remove(draft, key)
        voice.swap(draft, key, ogg(4), "take 2")
        self.assertEqual(voice.notes(draft.files, key), dict(recheck=True, source="take 2"))

    def test_pool_order_and_generated_pools(self):
        content = self.space.files
        self.assertEqual(voice.order(content, "carol"), ["carol", "bob"])
        self.assertEqual(voice.order(content, "alice-ii"), ["alice-ii", "alice"])
        hello, up, snack = self.filled()
        # carol follows bob's recordings per event, not bob's generated pools.
        draft = self.vault.draft()
        own = self.add(draft, actor="carol", event="hold", name="own")
        self.commit(draft)
        files = self.vault.files
        self.assertEqual(voice.pools(content, files, "carol"), dict(chat=[hello, snack], hold=[own]))
        self.assertEqual(voice.pools(content, files, "bob"), dict(chat=[hello], hold=[up], eat=[snack]))
        self.assertEqual(voice.pools(content, files, "alice"), {})
        self.assertEqual(list(voice.lines(content, files, "carol")), ["hello", "up", "snack"])

    def test_silent_automatic_scenes_warn(self):
        self.filled()
        draft = self.vault.draft()
        voice.save_gallery(draft, self.space.files, "bob", "replace", voice.gallery(self.space.files, draft.files, "bob"), False)
        plan = self.vault.plan(draft)
        self.assertEqual([i.level for i in plan.issues], ["warning"])
        self.assertIn("snack", str(plan.issues[0]))

    def test_gallery_inheritance_and_lossless_rows(self):
        hello, up, snack = self.filled()
        content = self.space.files
        draft = self.vault.draft()
        draft.edit(voice.LIBRARY, lambda d: (d["bob"].update(future=1), d["bob"]["entries"][0].update(extra=[1])))
        extra, late = self.add(draft, name="extra"), self.add(draft, name="late")
        self.commit(draft)
        before = self.vault.files
        for key in ("bob", "carol", "alice", "alice-ii"):
            draft = self.vault.draft()
            voice.save_gallery(draft, content, key, voice.mode(content, before, key), voice.gallery(content, before, key), voice.synced(before, key))
            self.assertEqual(draft.files, before, key)
        rows = voice.gallery(content, before, "carol")
        self.assertTrue(all(not r.own for r in rows))
        rows[1].captions["ko_kr"] = "changed"
        rows = rows[:2] + [self.line("extra", extra), self.line("late", late)]
        voice.save_gallery(draft, content, "carol", "extend", rows)
        stored = draft.json(voice.LIBRARY)["carol"]["entries"]
        self.assertEqual([(r["id"], r.get("remove", False)) for r in stored],
                         [("snack", True), ("up", False), ("extra", False), ("late", False)])
        rows = voice.gallery(content, draft.files, "carol")
        rows[2:] = rows[:1:-1]
        voice.save_gallery(draft, content, "carol", "extend", rows)
        self.assertEqual(list(voice.lines(content, draft.files, "carol")), ["hello", "up", "late", "extra"])
        with self.assertRaisesRegex(ValueError, "order"):
            voice.save_gallery(draft, content, "carol", "extend", rows[::-1])
        self.commit(draft)
        draft = self.vault.draft()
        voice.save_gallery(draft, content, "carol", "inherit", [])
        self.assertEqual(draft.files, before)
        self.assertEqual(draft.json(voice.LIBRARY)["bob"]["entries"][0]["extra"], [1])

    def test_refused_galleries(self):
        self.filled()
        cases = {
            "Missing caption": lambda r: r["captions"].pop("ja_jp"),
            "Caption too long": lambda r: r["captions"].update(zh_cn="😀" * 121),
            "Missing recording": lambda r: r.update(sound="voice/bob/none"),
            "category or title": lambda r: r.update(category="Bad Key"),
            "automatic scenes": lambda r: r.update(triggers=["chat"]),
            "appears twice": lambda r: r.update(sound="voice/bob/up"),
        }
        for reason, change in cases.items():
            draft = self.vault.draft()
            draft.edit(voice.LIBRARY, lambda d: change(d["bob"]["entries"][0]))
            with self.subTest(reason):
                self.assertRegex("\n".join(map(str, self.vault.plan(draft).errors)), reason)
        draft = self.vault.draft()
        keys = [self.add(draft, name=f"n{i}") for i in range(28)]
        voice.save_gallery(draft, self.space.files, "carol", "extend", voice.gallery(self.space.files, draft.files, "carol")
                           + [self.line(f"n{i}", k) for i, k in enumerate(keys)])
        self.assertRegex(str(self.vault.plan(draft).errors[0]), "after inheritance")
        fits = {lang: "😀" * 120 for lang in LOCALES}
        draft = self.vault.draft()
        draft.edit(voice.LIBRARY, lambda d: d["bob"]["entries"][0].update(captions=fits))
        self.assertEqual(self.vault.plan(draft).errors, [])

    def test_conflict_undo_recover_and_purge(self):
        self.filled()
        before = self.vault.files
        draft = self.vault.draft()
        self.add(draft, name="late")
        plan = self.vault.plan(draft)
        other = self.vault.folder / "bob/hello.ogg"
        other.write_bytes(ogg(5))
        with self.assertRaisesRegex(ValueError, "External"):
            plan.commit()
        other.write_bytes(before["bob/hello.ogg"])
        plan.commit()
        self.vault.restore(next(self.vault.records())).commit()
        self.assertEqual(self.vault.read(), before)
        # A save interrupted after its journal was written.
        draft = self.vault.draft()
        self.add(draft, name="late")
        with patch.object(voice.Vault, "_apply", side_effect=KeyboardInterrupt), self.assertRaises(KeyboardInterrupt):
            self.vault.plan(draft).commit()
        again = voice.Vault(self.space)
        self.assertTrue(again.interrupted and not again.writable)
        again.recover()
        self.assertEqual(again.read(), before)
        self.assertTrue(list(again.records()))
        again.purge()
        self.assertEqual((list(again.records()), again.read(), (again.state / "objects").exists()), ([], before, False))

    def test_privacy(self):
        self.filled()
        (self.vault.folder / "original take.wav").write_bytes(b"raw")
        target = self.home / "public"
        self.space.export(target)
        self.assertEqual(digest(load(target)), self.public)
        voices = {sha(v) for n, v in self.vault.files.items() if n.endswith(".ogg")}
        for folder in (target, self.space.content, self.space.state):
            names = [p for p in folder.rglob("*") if p.is_file()]
            self.assertFalse([p for p in names if "voice" in p.name or p.suffix in (".ogg", ".wav") or sha(p.read_bytes()) in voices])
        out = self.home / "voices"
        self.vault.export(out)
        self.assertEqual(sorted(p.relative_to(out).as_posix() for p in out.rglob("*") if p.is_file()),
                         ["bob/hello.ogg", "bob/snack.ogg", "bob/up.ogg", "selection.json", "selection.library.json"])
        self.assertEqual((self.vault.folder / "original take.wav").read_bytes(), b"raw")
        repo = self.home / "repo"
        (repo / ".git").mkdir(parents=True)
        for bad in (repo / "voices", target / "voices", self.space.root / "voices"):
            with self.assertRaises(ValueError):
                self.vault.export(bad)
        self.vault.export(repo / ".local/voices")
        (self.space.root / ".gitignore").write_text("/.studio/\n")
        self.assertRegex(voice.Vault(self.space).reasons[0], "private")

    def test_import_existing_selection(self):
        self.filled()
        out = self.home / "voices"
        path = self.vault.export(out)
        fresh = self.vault.draft()
        fresh.files = {}
        self.assertEqual(voice.bring(fresh, self.space.files, path), 3)
        self.assertEqual({n: v for n, v in self.vault.files.items() if n.endswith(".ogg")}, {n: v for n, v in fresh.files.items() if n.endswith(".ogg")})
        self.assertEqual(fresh.json(voice.LIBRARY), decode(self.vault.files[voice.LIBRARY]))
        same = self.vault.draft()
        self.assertEqual(voice.bring(same, self.space.files, path), 0)
        self.assertEqual(same.files, self.vault.files)
        (out / "bob/hello.ogg").write_bytes(ogg(6))
        with self.assertRaisesRegex(ValueError, "Different"):
            voice.bring(self.vault.draft(), self.space.files, path)
        (out / "selection.json").write_text(json.dumps(dict(bob=dict(chat=["../bob/hello.ogg"]))))
        with self.assertRaisesRegex(ValueError, "path"):
            voice.bring(self.vault.draft(), self.space.files, path)

    def test_deleted_design_leaves_no_gallery(self):
        self.filled()
        content = dict(self.space.files)
        content["catalog/plushies.json"] = edit(content["catalog/plushies.json"], lambda d: d.pop("bob"))
        self.assertTrue(errors(voice.examine(content, self.vault.files)))
        draft = self.vault.draft()
        self.assertEqual(voice.drop_orphans(draft, content), ["bob"])
        self.assertNotIn(voice.LIBRARY, draft.files)

    def test_speaker_is_public_and_separate(self):
        draft = self.space.draft()
        voice.set_speaker(draft, "alice-ii", "alice_ii")
        plan = self.space.plan(draft)
        self.assertEqual((set(plan.delta), plan.issues), ({"catalog/speakers.json"}, []))
        self.assertIn("alice_ii", voice.actors(plan.after))
        self.assertEqual(voice.order(plan.after, "alice-ii"), ["alice-ii", "alice_ii", "alice"])
        with self.assertRaises(ValueError):
            voice.set_speaker(draft, "bob", "Bad-Name")


class DialogTests(VoiceBase):
    def setUp(self):
        super().setUp()
        self.w = Window(self.space.root)
        self.w.timer.stop()
        self.w.message = lambda *a: None
        self.addCleanup(self.w.close)

    def form(self, key="bob"):
        form = ui.VoiceForm(self.w, key)
        self.addCleanup(form.close_player)
        self.addCleanup(setattr, form, "dirty", False)
        return form

    def accept(self, form):
        plans = []
        with patch.object(editor, "confirm", lambda w, plan, image=None: plans.append(plan) or bool(plan.commit())):
            form.review()
        self.assertEqual((form.error.text(), len(plans)), ("", 1))
        return plans[0]

    def import_files(self, form, *paths, allow=True):
        with patch.object(ui.QFileDialog, "getOpenFileNames", return_value=(list(map(str, paths)), "")), \
                patch.object(ui, "ask", return_value=allow):
            form.attempt(form.import_audio)

    def sample(self, name, **values):
        path = self.home / name
        path.write_bytes(ogg(**values))
        return path

    def test_import_caption_and_save(self):
        form = self.form()
        self.assertFalse(form.dirty)
        self.import_files(form, self.sample("Good Morning!.ogg"), allow=False)
        self.assertEqual(form.table.rowCount(), 0)
        self.import_files(form, self.sample("Good Morning!.ogg"), self.sample("good-morning.ogg", length=2), self.sample("long.ogg", length=13))
        self.assertEqual([c.key for c in form.clips()], ["voice/bob/good_morning", "voice/bob/good_morning_2"])
        self.assertIn("long.ogg", form.error.text())
        self.assertEqual(form.table.item(0, 4).text(), "Good Morning!.ogg")
        form.table.cellWidget(1, 1).setCurrentIndex(1)
        form.turn(1)
        form.mode.setCurrentIndex(form.mode.findData("replace"))
        form.add_lines(form.unlisted())
        form.review()
        self.assertIn("Missing caption", form.error.text())
        for index in (0, 1):
            form.list.setCurrentRow(index)
            for lang in LOCALES:
                form.captions[lang].setPlainText(WORDS[lang])
        form.triggers["idle"].setChecked(True)
        form.sync.setChecked(True)
        self.assertIn("1", form.playing.text())
        form.turn(0)
        form.turn(1)
        self.accept(form)
        files = voice.Vault(self.space).files
        self.assertEqual(voice.pools(self.space.files, files, "bob"),
                         dict(chat=["voice/bob/good_morning"], hold=["voice/bob/good_morning_2"], idle=["voice/bob/good_morning_2"]))
        order, plays, count = ui.summary(self.space, "carol", self.w.bi)
        self.assertEqual((order, count), ("carol → bob", 2))

    def test_unchanged_dialog_and_variant_modes(self):
        self.filled()
        for key in ("bob", "carol", "alice"):
            form = self.form(key)
            form.turn(1)
            form.review()
            self.assertIn("No changes", form.error.text())
        form = self.form("carol")
        form.turn(1)
        self.assertFalse(form.pane.isEnabled())
        form.mode.setCurrentIndex(form.mode.findData("extend"))
        form.list.setCurrentRow(0)
        form.captions["en_us"].setPlainText("Other")
        self.accept(form)
        stored = decode(voice.Vault(self.space).files[voice.LIBRARY])["carol"]
        self.assertEqual([r["id"] for r in stored["entries"]], ["hello"])

    def test_replaced_audio_asks_for_a_recheck(self):
        self.filled()
        form = self.form()
        form.table.selectRow(0)
        with patch.object(ui.QFileDialog, "getOpenFileName", return_value=(str(self.sample("new.ogg", length=3)), "")), patch.object(ui, "ask", return_value=True):
            form.attempt(form.replace_audio)
        form.turn(1)
        self.assertFalse(form.recheck.isHidden() or form.recheck.isChecked())
        form.recheck.setChecked(True)
        self.accept(form)
        self.assertEqual(voice.notes(voice.Vault(self.space).files, "voice/bob/hello"), dict(source="new.ogg"))
        form = self.form()
        form.attempt(form.remove_clip)
        self.assertIn("bob", form.error.text())

    def test_undo_purge_and_speaker_dialog(self):
        self.filled()
        with patch.object(ui, "ask", return_value=True):
            ui.undo(self.w)
            self.assertEqual(voice.Vault(self.space).files, {})
            ui.purge(self.w)
        form = ui.SpeakerForm(self.w, "alice-ii")
        form.actor.setCurrentText("alice_ii")
        self.accept(form)
        self.assertEqual(decode(load(self.space.content)["catalog/speakers.json"])["alice-ii"], "alice_ii")
        self.public = digest(load(self.space.content))  # The one public change in this file.


@unittest.skipUnless(FFMPEG, "FFmpeg not installed")
class ConversionTests(VoiceBase):
    def tone(self, name, length, rate=44100, channels=2):
        path = self.home / name
        with wave.open(str(path), "wb") as out:
            out.setnchannels(channels)
            out.setsampwidth(2)
            out.setframerate(rate)
            out.writeframes(b"".join(struct.pack("<h", int(9000 * math.sin(i * 440 * 2 * math.pi / rate))) * channels
                                     for i in range(int(length * rate))))
        return path

    def test_convert_every_input_format(self):
        import subprocess
        source = self.tone("tone.wav", 1.5)
        files = [source]
        for suffix in ("mp3", "flac", "m4a", "ogg"):
            file = self.home / f"tone 日本.{suffix}"
            codec = ["-c:a", "libvorbis"] if suffix == "ogg" else []
            subprocess.run([FFMPEG, "-v", "error", "-i", str(source), *codec, str(file)], check=True, timeout=30)
            files.append(file)
        for file in files:
            with self.subTest(file.suffix):
                data = audio.recording(file, self.home / "tmp")
                self.assertAlmostEqual(voice.seconds(data), 1.5, delta=.1)
                self.assertNotIn(b"tone", data)  # No source name or tags survive.
                loud = subprocess.run([FFMPEG, "-v", "error", "-i", "pipe:0", "-f", "s16le", "-"], input=data, capture_output=True, check=True, timeout=30).stdout
                self.assertGreater(max(abs(v) for v in struct.unpack(f"<{len(loud) // 2}h", loud)), 4000)
        ready = self.home / "ready.ogg"
        ready.write_bytes(data)
        self.assertEqual(audio.recording(ready, self.home / "tmp"), data)  # Conforming files are not encoded again.
        self.assertEqual(list((self.home / "tmp").iterdir()), [])

    def test_refused_inputs(self):
        for file in (self.tone("short.wav", .2), self.tone("long.wav", 13)):
            with self.assertRaises(ValueError):
                audio.recording(file, self.home / "tmp")
        fake = self.home / "fake.wav"
        fake.write_bytes(b"not audio")
        with self.assertRaises(ValueError):
            audio.recording(fake, self.home / "tmp")


if __name__ == "__main__":
    unittest.main()
