"""Motion import, binding review, targets and local origin notes."""
import copy
import json
from pathlib import Path
import sys
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parent))
from content_fixture import bbmodel, compact
from test_content_author import Base

import content_author as author
import content_editor
import content_motion as motions
import content_motion_ui as ui
import content_sources as sources
import content_voice as voice
import content_voice_ui
import editor
from content_json import decode, edit
from content_rules import LOCALES
from content_store import digest, load
from main import Window

TITLES = {lang: "Dance " + lang for lang in LOCALES}


class MotionBase(Base):
    def setUp(self):
        super().setUp()
        self.wave = decode(self.before["motions/wave.json"])

    def write(self, name, value):
        file = self.home / name
        file.write_bytes(value if isinstance(value, bytes) else compact(value))
        return file

    def variation(self, change=lambda d: None, name="nod.json"):
        value = copy.deepcopy(self.wave)
        value["action"]["id"] = "nod"
        change(value)
        return self.write(name, value)

    def whole(self, targets=("*",)):
        return self.variation(lambda d: (d["action"].update(targets=list(targets)), d["action"]["clip"].update(parts=[]), d.pop("models")))

    def put(self, draft, file, name="nod", replace=False):
        return motions.put(draft, motions.read(file, draft.files), name, replace)

    def project(self, change=lambda d: None):
        value = bbmodel(decode(self.before["designs/bob/model.json"]), self.wave["action"], "bob")
        for keys in value["animations"][0]["animators"].values():
            if not keys["keyframes"]:
                keys["keyframes"].append(dict(channel="rotation", time=0, interpolation="linear", data_points=[dict(x=0, y=0, z=0)]))
        change(value)
        return self.write("Bob Nod.bbmodel", value)


class MotionTests(MotionBase):
    def test_import_keeps_bytes_and_order(self):
        file = self.variation(lambda d: d.update(future=dict(keep=1)))
        draft = self.space.draft()
        self.assertEqual(self.put(draft, file), [])  # The exporter bound it to exactly this model.
        self.assertEqual(draft.files["motions/nod.json"], file.read_bytes())
        self.assertTrue(self.space.plan(draft).errors)  # Four titles are still missing.
        motions.set_titles(draft, "nod", TITLES)
        plan = self.valid(self.space.plan(draft))
        self.assertEqual(set(plan.delta), {"catalog/motions.json", "motions/nod.json", *(f"locales/{lang}.json" for lang in LOCALES)})
        motions.move(draft, "nod", -1)
        motions.set_capacity(draft, 12)
        self.assertEqual(draft.json("catalog/motions.json"), dict(version=1, capacity=12, files=["nod", "wave"]))
        self.valid(self.space.plan(draft))
        motions.move(draft, "nod", 1)
        motions.set_capacity(draft, 8)
        motions.remove(draft, "nod")
        self.assertEqual(draft.files, self.before)

    def test_import_under_another_id_changes_only_the_id(self):
        draft = self.space.draft()
        self.put(draft, self.write("wave.json", self.before["motions/wave.json"]), "wave-2")
        self.assertEqual(draft.files["motions/wave-2.json"], self.before["motions/wave.json"].replace(b'"id":"wave"', b'"id":"wave-2"'))
        for name in ("wave", "default", "Bad Id"):
            with self.assertRaises(ValueError):
                self.put(draft, self.variation(), name)

    def test_refused_files(self):
        changes = {
            "version": lambda d: d.update(version=2), "motion file": lambda d: d["action"]["clip"].update(parts={}),
            "field": lambda d: d.pop("action"), "duration": lambda d: d["action"]["clip"].update(seconds=121),
            "range": lambda d: d["action"]["clip"]["parts"][0].update(end=3), "design": lambda d: d["action"].update(targets=["nobody"]),
            "targets": lambda d: d["action"].update(targets=["*"]), "cutout": lambda d: d["action"].update(targets=["alice-ii"]),
            "keyframe": lambda d: d["action"]["clip"]["root"]["rotation"][1].update(time=9)}
        for reason, change in changes.items():
            draft = self.space.draft()
            with self.subTest(reason), self.assertRaisesRegex(ValueError, reason):
                self.put(draft, self.variation(change))
        with self.assertRaises(ValueError):
            motions.read(self.write("x.json", b'{"version":1,"version":1}'), self.before)
        with self.assertRaisesRegex(ValueError, "256"):
            motions.read(self.write("x.json", b'{"version":1,"a":"' + b"x" * 262144 + b'"}'), self.before)

    def test_mismatch_waits_for_a_person(self):
        draft = self.space.draft()
        file = self.variation(lambda d: d["models"].update(bob="0" * 64))
        self.assertEqual(self.put(draft, file), ["bob"])
        self.assertEqual(motions.broken(draft.files), [("nod", "bob")])
        self.assertEqual(draft.json("motions/nod.json")["models"]["bob"], "0" * 64)
        motions.rebind(draft, "nod", "bob")
        motions.set_titles(draft, "nod", TITLES)
        self.valid(self.space.plan(draft))

    def test_targets(self):
        draft = self.space.draft()
        self.assertEqual(motions.set_targets(draft, "wave", ["alice", "bob"]), ["alice"])
        self.assertEqual(draft.json("motions/wave.json")["action"]["targets"], ["bob", "alice"])
        motions.rebind(draft, "wave", "alice")
        self.valid(self.space.plan(draft))
        self.assertEqual(motions.set_targets(draft, "wave", ["bob"]), [])
        self.assertEqual(draft.files, self.before)
        for bad in ([], ["*"], ["alice-ii"], ["nobody"], ["*", "bob"]):
            with self.assertRaises(ValueError):
                motions.set_targets(self.space.draft(), "wave", bad)
        self.assertEqual(self.put(draft, self.whole()), [])
        self.assertEqual(motions.set_targets(draft, "nod", ["alice-ii", "carol"]), [])
        self.assertEqual(motions.set_targets(draft, "nod", ["*"]), [])

    def test_blockbench_project(self):
        incoming = motions.read(self.project(), self.before)
        self.assertEqual((incoming.name, incoming.converted), ("bob_nod", True))
        row = decode(incoming.data)["action"]
        self.assertEqual((row["targets"], row["playback"]), (["bob"], "ONCE"))
        self.assertEqual(row["clip"]["parts"], [dict(first=0, end=1, track=self.wave["action"]["clip"]["parts"][0]["track"])])
        draft = self.space.draft()
        self.assertEqual(motions.put(draft, incoming, "nod"), ["bob"])  # Converted files are always looked at.
        motions.set_titles(draft, "nod", TITLES)
        self.valid(self.space.plan(draft))

    def test_blockbench_limits(self):
        animator = lambda d, uid: d["animations"][0]["animators"][uid]["keyframes"]
        cases = {
            "single-play": lambda d: d["animations"][0].update(loop="loop"),
            "one animation": lambda d: d["animations"].append({}),
            "root group": lambda d: d["groups"][0].update(name="nobody"),
            "count": lambda d: d["outliner"][0]["children"].pop(),
            "Geometry": lambda d: d["elements"][1]["to"].__setitem__(0, 40),
            "bind rotation": lambda d: d["groups"][1].update(rotation=[0, 5, 0]),
            "linear": lambda d: animator(d, "p0")[0].update(interpolation="catmullrom"),
            "resting": lambda d: animator(d, "root").clear(),
            "Invalid|convert": lambda d: animator(d, "p0")[0]["data_points"][0].update(x="math.sin(1)"),
            "field": lambda d: d.pop("outliner"),
        }
        for reason, change in cases.items():
            with self.subTest(reason), self.assertRaisesRegex(ValueError, reason):
                motions.read(self.project(change), self.before)

    def test_compare_and_isolate(self):
        old = motions.elements(self.before, "bob")
        new = copy.deepcopy(old)
        new[1]["to"][0] += 1
        row = self.wave["action"]
        self.assertEqual(motions.compare(old, new, row), [True])
        self.assertEqual(motions.compare(old, new[::-1], row), [False])
        self.assertIsNone(motions.compare(None, new, row))
        with author.preview(self.space.draft(), "bob", self.home / "p") as doll:
            single, short = motions.isolate(doll, dict(row, clip=dict(row["clip"], parts=[dict(row["clip"]["parts"][0], first=1, end=2)])), 0)
            self.assertEqual((single.layers["cutout"], doll.elements), ([old[1]], 2))
            self.assertEqual((short["clip"]["parts"][0]["first"], short["clip"]["parts"][0]["end"]), (0, 1))


class WindowTests(MotionBase):
    def setUp(self):
        super().setUp()
        self.w = Window(self.space.root)
        self.w.timer.stop()
        self.messages = []
        self.w.message = lambda *a: self.messages.append(a)
        self.addCleanup(self.w.close)

    def files(self):
        return self.w.project.workspace.files

    def accept(self, form):
        with patch.object(editor, "confirm", lambda w, plan, image=None: bool(plan.commit()) and (w.refresh() or True)):
            form.review()
        self.assertEqual(form.error.text(), "")

    def answer(self, act):
        """Replace the modal review by a script working on the real dialog."""
        seen = []

        def run(dialog):
            seen.append((dialog.name, dialog.target, dialog.report.text(), dialog.confirm_btn.isEnabled()))
            act(dialog)
            return dialog.result()
        return seen, patch.object(ui.BindingReview, "exec", run)

    @staticmethod
    def agree(dialog):
        dialog.agreed.setChecked(True)
        dialog.confirm()

    def pick(self, file):
        return patch.object(ui.QFileDialog, "getOpenFileName", return_value=(str(file), ""))

    def test_import_review_and_origin(self):
        form = ui.MotionForm(self.w)
        self.assertFalse(form.dirty)
        self.assertFalse(form.review_btn.isEnabled())
        seen, reviewing = self.answer(lambda d: d.reject())
        with self.pick(self.project()), patch.object(ui.QInputDialog, "getText", return_value=("nod", True)):
            with reviewing:
                form.attempt(form.import_motion)
            self.assertIn("not reviewed", form.error.text() + "not reviewed" * ("未复核" in form.error.text()))
            self.assertEqual(motions.names(form.draft.files), ["wave"])
            seen, reviewing = self.answer(self.agree)
            with reviewing:
                form.attempt(form.import_motion)
        self.assertEqual([s[:2] + s[3:] for s in seen], [("nod", "bob", False)])
        self.assertEqual(form.name, "nod")
        form.review()
        self.assertIn("title", form.error.text())
        for lang in LOCALES:
            form.fields[lang].setText(TITLES[lang])
        form.store_titles()
        self.accept(form)
        self.assertEqual(motions.titles(self.files(), "nod"), TITLES)
        self.assertGreaterEqual(self.w.motion_select.count(), 1)
        item = sources.read(voice.Vault(self.space))["motion/nod"]
        self.assertEqual(item["file"], "Bob Nod.bbmodel")
        self.assertNotIn(str(self.home), json.dumps(item))
        self.assertFalse([n for n in load(self.space.content) if "source" in n])
        self.assertEqual(self.messages, [])
        with patch.object(content_voice_ui, "ask", return_value=True), self.assertRaises(ValueError):
            content_voice_ui.undo(self.w)  # Origin notes are not voice saves.

    def test_model_replacement_reviews_the_motion_in_one_save(self):
        rows = [self.existing("bob", file=self.model(), source="doll")]
        with patch.object(content_editor, "ask", return_value=True):
            seen, reviewing = self.answer(lambda d: d.reject())
            with reviewing, self.assertRaisesRegex(ValueError, "wave"):
                content_editor.prepare(self.w, rows)
            seen, reviewing = self.answer(self.agree)
            with reviewing:
                plan = content_editor.prepare(self.w, rows)
        self.assertTrue(seen[0][2])
        plan.commit()
        self.assertEqual(motions.broken(load(self.space.content)), [])
        self.assertEqual(sources.read(voice.Vault(self.space))["design/bob"]["file"], "doll.json")

    def test_unusable_binding_offers_other_ways_out(self):
        draft = self.space.draft()
        draft.edit("designs/bob/model.json", lambda d: d["elements"].clear() or d["elements"].append(motions.elements(self.before, "bob")[0]))
        draft.edit("motions/wave.json", lambda d: d["action"]["clip"]["parts"][0].update(end=2))
        dialog = ui.BindingReview(self.w, draft, "wave", "bob", self.before)
        dialog.agreed.setChecked(True)
        dialog.confirm()
        self.assertTrue(dialog.error.text())
        self.assertFalse(dialog.agreed.isEnabled())
        with patch.object(ui, "ask", return_value=True):
            dialog.detach()
        self.assertEqual(motions.names(draft.files), [])
        dialog.player.close_preview()

    def test_review_accepts_a_new_file(self):
        draft = self.space.draft()
        draft.edit("motions/wave.json", lambda d: d["models"].update(bob="0" * 64))
        dialog = ui.BindingReview(self.w, draft, "wave", "bob")
        with self.pick(self.variation(lambda d: d["action"]["clip"].update(seconds=2))):
            dialog.replace()
        self.assertEqual(dialog.error.text(), "")
        self.agree(dialog)
        self.assertEqual((motions.broken(draft.files), motions.action(draft.files, "wave")["clip"]["seconds"]), ([], 2))
        self.assertEqual(motions.titles(draft.files, "wave"), motions.titles(self.before, "wave"))

    def test_manager_edits(self):
        self.put_whole()
        form = ui.MotionForm(self.w, "nod")
        self.assertEqual((form.name, form.target.count()), ("nod", 4))
        form.shift(-1)
        self.assertEqual(motions.names(form.draft.files), ["nod", "wave"])
        with patch.object(ui.TargetDialog, "exec", return_value=1), patch.object(ui.TargetDialog, "value", return_value=["alice"]):
            form.attempt(form.edit_targets)
        self.assertEqual(motions.action(form.draft.files, "nod")["targets"], ["alice"])
        form.capacity.setValue(6)
        self.accept(form)
        self.assertEqual(decode(self.files()["catalog/motions.json"]), dict(version=1, capacity=6, files=["nod", "wave"]))
        form = ui.MotionForm(self.w, "wave")
        with patch.object(ui, "ask", return_value=True):
            form.attempt(form.remove_motion)
        self.accept(form)
        self.assertEqual(motions.names(self.files()), ["nod"])
        form = ui.MotionForm(self.w)
        form.review()
        self.assertIn("No changes", form.error.text())

    def put_whole(self):
        draft = self.space.draft()
        self.put(draft, self.whole())
        motions.set_titles(draft, "nod", TITLES)
        self.space.plan(draft).commit()
        self.w.refresh()

    def test_playback(self):
        form = ui.MotionForm(self.w, "wave")
        player = form.player
        self.assertEqual(player.part.count(), 2)
        player.part.setCurrentIndex(1)
        self.assertEqual(len(player.shown[0].layers["cutout"]), 1)
        player.slider.setValue(500)
        self.assertAlmostEqual(player.time, .75)
        player.toggle()
        self.assertTrue(player.timer.isActive())
        player.last -= 5
        player.advance()
        self.assertFalse(player.timer.isActive())
        self.assertEqual(player.time, 1.5)
        form.reject()
        self.assertIsNone(player.context)
        self.assertEqual(list((self.space.state / "preview").iterdir()), [])

    def test_origin_notes_stay_local(self):
        public = digest(load(self.space.content))
        form = ui.SourcesForm(self.w)
        form.table.item(0, 4).setText("Someone, CC BY")
        self.accept(form)
        self.assertEqual(sources.read(voice.Vault(self.space)), {"design/" + list(self.w.project.dolls)[0]: dict(note="Someone, CC BY")})
        self.assertEqual(digest(load(self.space.content)), public)
        form = ui.SourcesForm(self.w)
        form.table.item(0, 4).setText("")
        self.accept(form)
        self.assertEqual(voice.Vault(self.space).files, {})

    def test_inspector_lists_state(self):
        self.assertEqual([r[1:] for r in ui.summary(self.w.project, "bob", lambda zh, en: en)], [("wave", "Available")])
        self.assertEqual(ui.summary(self.w.project, "alice", lambda zh, en: en), [])
        self.w.project.files = dict(self.files(), **{"motions/wave.json": edit(self.files()["motions/wave.json"], lambda d: d["models"].clear())})
        self.assertIn("fingerprint", ui.summary(self.w.project, "bob", lambda zh, en: en)[0][2])


if __name__ == "__main__":
    unittest.main()
