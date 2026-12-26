import json
import os
from pathlib import Path
import shutil
import tempfile
import unittest
from unittest.mock import patch

import test_browser as browser
from main import Window, ROOT, QApplication, EFFECTS
from project import load, ASSETS, LANGS, NS
import storage
import author
import editor

EFFECTS = {"minecraft:"+e for e in EFFECTS}


class AuthorTest(unittest.TestCase):
    fixture = browser.BrowserTest.fixture

    @classmethod
    def setUpClass(cls):
        cls.app = QApplication.instance() or QApplication([])

    def setUp(self):
        self.root = self.fixture()
        self.p = load(self.root)
        self.d = next(x for x in self.p.ordered() if not x.parent)
        self.row = author.draft(self.p,self.d)
        self.before = storage.snapshot(self.root)

    def plan(self,*rows):
        return author.prepare(self.root,self.before,rows or [self.row],EFFECTS)

    def make_schema_one(self):
        base = self.root / "src/main/resources"
        (base / "bapp/format.json").write_text('{"resource_schema":1}\n', encoding="utf8")
        (base / "bapp/effects.json").write_text(json.dumps(sorted(EFFECTS))+'\n', encoding="utf8")
        (base / "bapp/schools.json").write_text('{}\n', encoding="utf8")
        (base / "bapp/speakers.json").write_text('{}\n', encoding="utf8")
        (base / "data/blue_archive_plushies_plus").mkdir(parents=True, exist_ok=True)
        (base / "data/blue_archive_plushies_plus/sewing.json").write_text(
            '{"version":1,"default":[{"tag":"minecraft:wool","count":2},'
            '{"item":"minecraft:string","count":4}],"overrides":{}}\n', encoding="utf8")
        self.p = load(self.root)
        self.before = storage.snapshot(self.root)

    def test_schema_one_write_preserves_new_manifests(self):
        self.make_schema_one()
        self.row = author.draft(self.p, self.d)
        self.row.update(en_us="Schema 1", color="123456")
        plan = self.plan()
        self.assertNotIn("src/main/resources/bapp/format.json", plan.delta)
        self.assertNotIn("src/main/resources/data/blue_archive_plushies_plus/sewing.json", plan.delta)
        plan.commit()
        self.assertEqual(load(self.root).schema, 1)

    def test_change_undo(self):
        self.row.update(zh_cn="修改测试",color="012345")
        plan = self.plan()
        self.assertEqual(len(plan.delta),2)
        self.assertIn("修改测试",plan.diff())
        self.assertEqual(self.before,storage.snapshot(self.root))
        backup = plan.commit()
        self.assertEqual(load(self.root).dolls[self.d.id].color,"012345")
        storage.restore(self.root,backup).commit()
        self.assertEqual(self.before,storage.snapshot(self.root))

    def test_conflict_rollback(self):
        self.row.update(en_us="Modified",color="fedabc")
        plan = self.plan()
        original = storage.atomic
        calls = []
        def fail(*args):
            calls.append(args)
            if len(calls)==2:
                raise OSError("simulated failure")
            original(*args)
        with patch.object(storage,"atomic",fail):
            with self.assertRaisesRegex(RuntimeError,"simulated"):
                plan.commit()
        self.assertEqual(len(calls),3)
        self.assertEqual(self.before,storage.snapshot(self.root))
        path = self.p.resources/"bapp/colors.json"
        path.write_bytes(path.read_bytes()+b" ")
        with self.assertRaisesRegex(ValueError,"External"):
            plan.commit()

    def test_interrupted_recovery_and_unknown_fields(self):
        file = self.p.resources/"bapp/buffs.json"
        buffs = json.loads(file.read_bytes())
        buffs[self.d.id]["custom"] = {"nested":[1,2,3]}
        file.write_text(json.dumps(buffs),"utf8")
        self.before = storage.snapshot(self.root)
        self.row.update(effect=next(e for e in EFFECTS if e!=self.d.effect),en_us="Example")
        plan = self.plan()
        backup = plan.commit()
        self.assertEqual(json.loads(file.read_bytes())[self.d.id]["custom"],{"nested":[1,2,3]})
        (backup/"pending").touch()
        file.write_bytes(self.before[file.relative_to(self.root).as_posix()])
        recovery = storage.restore(self.root,backup)
        self.assertNotIn(file.relative_to(self.root).as_posix(),recovery.delta)
        recovery.commit()
        self.assertEqual(storage.snapshot(self.root),self.before)

    def model(self):
        src = self.root/"sample.json"
        png = next(iter(self.d.textures.values()))
        shutil.copyfile(png,src.with_suffix(".png"))
        element = {"from":[0,0,0],"to":[10,10,10],
                   "faces":{"north":{"texture":"#0","uv":[0,0,16,16]},
                            "south":{"texture":"#1","uv":[0,0,16,16]}}}
        src.write_text(json.dumps(dict(textures={"0":"sample","1":"sample"},elements=[element])),"utf8")
        return dict(self.row,new=True,id="studio_test",source="sample",file=str(src),slots="#1",
                    parent=self.d.id,zh_cn="测试",en_us="Sample")

    def test_import_and_restore(self):
        row = self.model()
        plan = self.plan(row)
        self.assertEqual(plan.delta,self.plan(row).delta)
        backup = plan.commit()
        result = load(self.root).dolls[row["id"]]
        self.assertEqual(result.parent,self.d.id)
        self.assertEqual(set(result.layers),{"cutout","translucent"})
        self.assertFalse(result.issues)
        self.assertEqual(result.faces,2)
        storage.restore(self.root,backup).commit()
        self.assertEqual(self.before,storage.snapshot(self.root))

    def test_custom_name_and_transform(self):
        self.row.update(full_names={"en_us":"Custom plush"},transforms={"head":{"translation":[1,2,3]}})
        self.plan().commit()
        labels = author.obj(self.p.resources,f"{ASSETS}/lang/en_us.json")
        self.assertEqual(labels[f"block.{NS}.{self.d.id}"],"Custom plush")
        item = author.obj(self.p.resources,f"{ASSETS}/models/item/{self.d.id}.json")
        self.assertEqual(item["display"]["head"]["translation"],[1,2,3])

    def test_invalid(self):
        row = self.model()
        for change in [{"id":self.d.id},{"id":"../x"},{"color":"oops"},{"slots":"#7"},{"ja_jp":" "}]:
            with self.assertRaises(ValueError):
                self.plan(dict(row,**change))
        (self.root/"sample.png").unlink()
        with self.assertRaisesRegex(ValueError,"Missing PNG"):
            self.plan(row)
        self.assertEqual(self.before,storage.snapshot(self.root))

    def test_editor_and_batch(self):
        w = Window(self.root)
        self.addCleanup(w.close)
        from audio_tools import Voice
        voice = Voice(w)
        self.assertEqual(voice.event.count(),4)
        self.assertTrue(voice.actor.currentData())
        self.assertFalse(editor.Editor(w,"new").fields["id"].isReadOnly())
        self.assertFalse(w.new_btn.isEnabled())
        w.baseline = self.before
        form = editor.Editor(w,"edit")
        self.assertTrue(form.fields["id"].isReadOnly())
        form.fields["zh_cn"].setText("新名字")
        def commit(window,plan,image):
            self.assertFalse(image.isNull())
            plan.commit()
            window.refresh()
            return True
        from PySide6.QtGui import QImage
        image = QImage(220,220,QImage.Format.Format_RGBA8888)
        with patch.object(editor,"thumbnail",return_value=image), patch.object(editor,"confirm",commit):
            form.review()
        self.assertEqual(w.current.names["zh_cn"],"新名字",form.error.text())
        grid = editor.Batch(w)
        for i in range(2):
            grid.grid.item(i,5).setText("abcefe")
        self.assertEqual(len(grid.rows()),2)
        duplicate = editor.Editor(w,"copy")
        duplicate.fields["id"].setText("studio_copy")
        plan = author.prepare(self.root,storage.snapshot(self.root),grid.rows()+duplicate.rows(),EFFECTS)
        plan.commit()
        self.assertIn("studio_copy",load(self.root).dolls)

    @unittest.skipIf(os.name == "nt", "Uses a POSIX shell script")
    def test_audio_binary_lookup_and_launch(self):
        import audio_tools as audio
        tools = self.root/"tools-bin"
        tools.mkdir()
        fake = tools/"ffmpeg"
        fake.write_text("#!/bin/sh\necho studio-fake-ffmpeg >&2\nexit 3\n","utf8")
        source = self.root/"voice.wav"
        source.touch()
        with patch.dict(os.environ,PATH=str(tools)):
            fake.chmod(0o644)
            with self.assertRaisesRegex(ValueError,"PATH: ffmpeg$"):
                audio.binary("ffmpeg")
            fake.chmod(0o755)
            self.assertEqual(audio.binary("ffmpeg"),str(fake))
            with self.assertRaisesRegex(ValueError,"studio-fake-ffmpeg"):
                audio.convert(source,self.root/"voice.ogg")

    @unittest.skipUnless(shutil.which("ffmpeg"), "FFmpeg not installed")
    def test_voice_artifacts(self):
        import wave
        import zipfile
        import audio_tools as audio
        seed = self.root/(audio.voice_pack.jar_prefix+"test.jar")
        with zipfile.ZipFile(seed,"w") as jar:
            jar.writestr("bapp/plushies.json",json.dumps({"sample":"a","sample-alt":"b"}))
        source = self.root/"silent.wav"
        with wave.open(str(source),"wb") as wav:
            wav.setparams((2,2,44100,0,"NONE",""))
            wav.writeframes(bytes(44100*4))
        out = audio.package(self.root,seed,{"sample":{k:[source] for k in audio.EVENTS}})
        for file in (next(out.rglob("*.zip")),next(out.rglob("*-local-ja.jar"))):
            with zipfile.ZipFile(file) as z:
                self.assertEqual(z.read(ASSETS+"/voices/sample.json"),z.read(ASSETS+"/voices/sample-alt.json"))
                self.assertEqual(len(json.loads(z.read(ASSETS+"/sounds.json"))),4)
        self.assertEqual(storage.snapshot(self.root),self.before)
