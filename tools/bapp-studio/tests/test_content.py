"""Independent content protocol: lossless edits, validation, workspaces and crash recovery."""
import copy
import json
from pathlib import Path
import random
import sys
import tempfile
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parent))
from content_fixture import png, snapshot

import content_store
from content_json import decode, edit, encode, rewrite, same
from content_rules import FILE, LOCALES, NS, compatibility, effective, errors, history, validate
from content_store import CONTENT, Workspace, digest, load, write_new

CACHE = Path(__file__).resolve().parents[3] / ".dev-cache/studio-tests"


def change(files, name, fn):
    return files | {name: edit(files[name], fn)}


class JsonTests(unittest.TestCase):
    def test_random_edits_reach_the_exact_value(self):
        rng = random.Random(20261226)

        def value(level=0):
            kind = rng.randrange(8 if level < 3 else 5)
            if kind < 5:
                return [None, True, 1, 1.0, 'é"\\,}]'][kind]
            if kind < 7:
                return {rng.choice("abcdefg"): value(level + 1) for _ in range(rng.randrange(5))}
            return [value(level + 1) for _ in range(rng.randrange(5))]

        def mutate(node):
            if isinstance(node, dict):
                result = {k: mutate(v) for k, v in node.items() if rng.random() > .2}
                if rng.random() < .4:
                    result[rng.choice("hijk")] = value(1)
                if rng.random() < .1:
                    rows = list(result.items())
                    rng.shuffle(rows)
                    result = dict(rows)
                return result
            if isinstance(node, list):
                return [mutate(v) for v in node if rng.random() > .2] + ([value(2)] if rng.random() < .3 else [])
            return value(2) if rng.random() < .3 else node

        styles = [dict(indent=2), dict(indent=4), dict(indent="\t"), dict(separators=(",", ":")), {}]
        for _ in range(20000):
            old = value()
            text = json.dumps(old, ensure_ascii=False, **rng.choice(styles)) + rng.choice(["", "\n"])
            if rng.random() < .2:
                text = text.replace("\n", "\r\n")
            data = rng.choice([b"", b"", b"\xef\xbb\xbf"]) + text.encode()
            new = mutate(copy.deepcopy(old))
            result = rewrite(data, new)
            self.assertTrue(same(decode(result), new))
            self.assertEqual(result.startswith(b"\xef\xbb\xbf"), data.startswith(b"\xef\xbb\xbf"))
            if same(old, new):
                self.assertIs(result, data)

    def test_hand_formatting_and_number_literals_survive(self):
        data = b'{\r\n  "a": {"x": 1.50, "y": 1E2},\r\n  "b":  [1,2] ,\r\n  "c": "\\u4e2d"\r\n}'
        self.assertEqual(edit(data, lambda d: d["a"].update(z=1)), data.replace(b"1E2}", b'1E2, "z": 1}'))
        self.assertEqual(edit(data, lambda d: d.pop("b")), data.replace(b'"b":  [1,2] ,\r\n  ', b""))
        self.assertEqual(edit(data, lambda d: d.update(d=dict(k=1))),
                         data.replace(b"\r\n}", b',\r\n  "d": {\r\n    "k": 1\r\n  }\r\n}'))

    def test_rejects_ambiguous_documents(self):
        for data in (b'{"a":1,"a":2}', b"[NaN]", b"[1e999]", b"\xff", b"", b"[" * 65 + b"]" * 65, b"[" * 100000):
            with self.subTest(data=data[:12]), self.assertRaises(ValueError):
                decode(data)


class RuleTests(unittest.TestCase):
    def setUp(self):
        self.files = snapshot()

    def bad(self, files, path, previous=None):
        found = errors(validate(files, previous))
        self.assertTrue(any(i.path.startswith(path) for i in found), [str(i) for i in found])

    def test_valid_snapshot_and_inheritance(self):
        self.assertEqual(validate(self.files, history(self.files)), [])
        view = effective(self.files)
        self.assertEqual(view["carol"]["student"], "bob")
        self.assertEqual(view["carol"]["profile"], view["bob"]["profile"])
        self.assertEqual(view["alice-ii"]["profile"], view["alice"]["profile"])
        plain = change(self.files, "catalog/variant_unlocks.json", lambda d: d.update(rules={}))
        view = effective(plain)
        self.assertEqual([view[k]["unlock"]["trigger"] for k in ("alice", "alice-ii", "carol")], ["paper", "dance", "paper"])

    def test_compatibility_depends_on_protocol_only(self):
        edits = dict(newer_minor=(lambda d: d.update(minor=7, future={"x": 1}), True),
                     major=(lambda d: d.update(major=2), False), boolean=(lambda d: d.update(major=True), False),
                     missing=(lambda d: d["requires"].pop("sewing"), False),
                     unknown=(lambda d: d["requires"].update(voices=1), False),
                     version=(lambda d: d["requires"].update(profiles=2), False),
                     protocol=(lambda d: d.update(protocol="other"), False))
        for name, (fn, ok) in edits.items():
            with self.subTest(name):
                self.assertEqual(not compatibility(change(self.files, "content.json", fn)), ok)

    def test_counterexamples(self):
        rule = lambda **row: lambda d: d["rules"].update({"alice-ii": row})
        cost = lambda *rows: lambda d: d["overrides"].update(bob=list(rows))
        wool = dict(tag="minecraft:wool", count=1)
        cases = [
            ("catalog/variant_unlocks.json", rule(trigger="biomes", count=33)),
            ("catalog/variant_unlocks.json", rule(trigger="biomes", count=True)),
            ("catalog/variant_unlocks.json", rule(trigger="snow", count=1)),
            ("catalog/variant_unlocks.json", rule(trigger="offhand", item="minecraft:air")),
            ("catalog/variant_unlocks.json", rule(trigger="moon")),
            ("catalog/variant_unlocks.json", lambda d: d["rules"].update(alice=dict(trigger="paper"))),
            ("catalog/sewing.json", cost(wool)),
            ("catalog/sewing.json", cost(wool, dict(item="minecraft:air", count=1))),
            ("catalog/sewing.json", cost(wool, dict(item=NS + ":alice", count=1))),
            ("catalog/sewing.json", cost(wool, dict(tag=NS + ":plushies", count=1))),
            ("catalog/sewing.json", cost(wool, dict(item="minecraft:string", count=65))),
            ("catalog/buffs.json", lambda d: d["carol"].update(student="alice-ii")),
            ("catalog/buffs.json", lambda d: d["alice"]["variants"].append("bob")),
            ("catalog/colors.json", lambda d: d.pop("bob")),
            ("catalog/lifecycle.json", lambda d: d["roles"].pop("bob")),
            ("catalog/lifecycle.json", lambda d: d.update(version=2)),
            ("locales/ko_kr.json", lambda d: d.pop(NS + ".doll.bob")),
            ("locales/ko_kr.json", lambda d: d.update({NS + ".gui.title": "x"})),
            ("locales/ja_jp.json", lambda d: d.update({FILE + "club.bob": " "})),
            ("profiles/bob.json", lambda d: d["fields"][0].update(value="other.key")),
            ("profiles/bob.json", lambda d: d["fields"][0].update(id="cv")),
            ("motions/wave.json", lambda d: d["models"].update(bob="0" * 64)),
            ("motions/wave.json", lambda d: d["action"]["clip"]["parts"][0].update(end=3)),
        ]
        for path, fn in cases:
            with self.subTest(path=path, line=fn.__code__.co_firstlineno):
                self.bad(change(self.files, path, fn), path)
        for name in ("textures/bob.png", "designs/bob/model.json", "designs/alice-ii/translucent.json"):
            with self.subTest(missing=name):
                self.bad({k: v for k, v in self.files.items() if k != name}, "designs/")

    def test_inherited_profile_limits(self):
        row = decode(self.files["profiles/bob.json"])["fields"][0]
        extend = lambda rows: self.files | {"profiles/carol.json": encode(dict(version=1, mode="extend", fields=rows))}
        self.assertEqual(errors(validate(extend([dict(id="age", remove=True)]))), [])
        for rows in ([dict(id="gone", remove=True)], [dict(row, id=f"extra{n}") for n in range(15)], [row, row]):
            self.bad(extend(rows), "profiles/carol.json")

    def test_history_protects_ids_and_visuals(self):
        known = history(self.files)
        texture = self.files | {"textures/bob.png": png(1, 2, 3)}
        self.bad(texture, "catalog/lifecycle.json", known)
        bumped = change(texture, "catalog/lifecycle.json", lambda d: d["roles"]["bob"].update(revision=2))
        self.assertEqual(errors(validate(bumped, known)), [])
        self.bad(self.files | {"textures/glass.png": png(9, 9, 9)}, "catalog/lifecycle.json", known)
        self.bad(self.files, "catalog/lifecycle.json", known | dict(dave=dict(state="active", revision=1)))

    def test_unreferenced_files_only_warn(self):
        issues = validate(self.files | {"catalog/future.json": b"{}\n"})
        self.assertEqual([(i.path, i.level) for i in issues], [("catalog/future.json", "warning")])

    def test_png_bounds_crc_and_decode(self):
        import struct
        import zlib
        image = png(1, 2, 3)
        invalid = bytearray(image)
        invalid[42] ^= 1
        end = 41 + int.from_bytes(image[33:37], "big")
        invalid[end:end+4] = struct.pack(">I", zlib.crc32(invalid[37:end]))
        for data in (image[:8], image[:-12], image[:16] + struct.pack(">II", 8192, 8192) + image[24:],
                     image[:42] + b"bad" + image[45:], bytes(invalid)):
            with self.subTest(length=len(data)):
                self.bad(self.files | {"textures/bob.png": data}, "textures/bob.png")

    def test_mismatched_unlock_v2_is_read_only(self):
        files = change(self.files, "content.json", lambda v: v["requires"].update(variant_unlocks=2))
        self.assertTrue(compatibility(files))


class WorkspaceTests(unittest.TestCase):
    def setUp(self):
        CACHE.mkdir(parents=True, exist_ok=True)
        temp = tempfile.TemporaryDirectory(dir=CACHE, prefix="内容 content ")
        self.addCleanup(temp.cleanup)
        self.home = Path(temp.name)
        self.source = self.home / "source"
        write_new(self.source, snapshot())
        self.before = load(self.source)
        self.ws = Workspace.create(self.home / "work", self.source)

    def recolor(self, color="112233", ws=None):
        ws = ws or self.ws
        draft = ws.draft()
        draft.edit("catalog/colors.json", lambda d: d.update(bob=color))
        return ws.plan(draft)

    def test_import_and_export_are_byte_identical(self):
        self.assertTrue(self.ws.writable)
        self.assertEqual(self.ws.meta["baseline"], digest(self.before))
        self.assertEqual(self.ws.export(self.home / "out"), digest(self.before))
        self.assertEqual(load(self.home / "out"), self.before)
        self.assertEqual(load(self.source), self.before)
        self.assertNotIn(str(self.home), (self.ws.root / "studio-workspace.json").read_text("utf8"))
        for target in (self.home / "out", self.ws.root / "nested"):
            with self.assertRaises(ValueError):
                self.ws.export(target)

    def test_save_changes_only_the_planned_file(self):
        plan = self.recolor()
        self.assertEqual(list(plan.delta), ["catalog/colors.json"])
        self.assertIn("112233", plan.diff())
        self.assertEqual(load(self.ws.content), self.before)
        plan.commit()
        after = load(self.ws.content)
        self.assertEqual({k for k in after if after[k] != self.before[k]}, {"catalog/colors.json"})
        self.assertEqual(Workspace(self.ws.root).files, after)

    def test_history_restores_and_detects_conflicts(self):
        self.recolor("112233").commit()
        self.recolor("445566").commit()
        last, first = self.ws.records()
        with self.assertRaisesRegex(ValueError, "Restore conflict"):
            self.ws.restore(first)
        self.ws.restore(last).commit()
        self.ws.restore(first).commit()
        self.assertEqual(self.ws.files, self.before)

    def test_added_and_removed_files(self):
        draft = self.ws.draft()
        draft.put("profiles/carol.json", dict(version=1, mode="extend", fields=[]))
        self.ws.plan(draft).commit()
        self.assertTrue((self.ws.content / "profiles/carol.json").exists())
        self.ws.restore(next(self.ws.records())).commit()
        self.assertEqual(self.ws.files, self.before)

    def test_invalid_or_stale_plans_never_write(self):
        draft = self.ws.draft()
        draft.edit("locales/ko_kr.json", lambda d: d.pop(NS + ".doll.bob"))
        with self.assertRaisesRegex(ValueError, "Missing translation"):
            self.ws.plan(draft).commit()
        plan = self.recolor()
        path = self.ws.content / "catalog/colors.json"
        path.write_bytes(path.read_bytes().replace(b"aabbcc", b"ddeeff", 1))
        outside = load(self.ws.content)
        with self.assertRaisesRegex(ValueError, "External changes"):
            plan.commit()
        with self.assertRaisesRegex(ValueError, "External changes"):
            self.ws.export(self.home / "out")
        self.assertEqual(load(self.ws.content), outside)

    def test_unknown_semantics_are_read_only_but_preserved(self):
        files = change(self.before, "content.json", lambda d: d["requires"].update(voices=1)) | {"voices/bob.json": b'{"x":1.0}\n'}
        write_new(self.home / "future", files)
        ws = Workspace.create(self.home / "future work", self.home / "future")
        self.assertFalse(ws.writable)
        self.assertEqual(ws.files, files)
        for action in (ws.draft, lambda: ws.export(self.home / "x")):
            with self.assertRaisesRegex(ValueError, "Read only"):
                action()

    def test_invalid_baseline_is_read_only(self):
        write_new(self.home / "broken", change(self.before, "catalog/colors.json", lambda d: d.pop("bob")))
        self.assertFalse(Workspace.create(self.home / "broken work", self.home / "broken").writable)

    def test_unknown_fields_survive_edits(self):
        files = change(self.before, "profiles/bob.json", lambda d: d.update(extra=dict(future=1.0)))
        files = change(files, "content.json", lambda d: d.update(minor=3, notes=["x"]))
        write_new(self.home / "minor", files)
        ws = Workspace.create(self.home / "minor work", self.home / "minor")
        draft = ws.draft()
        draft.edit("profiles/bob.json", lambda d: d["fields"].reverse())
        draft.edit("catalog/buffs.json", lambda d: d["bob"].update(effect="minecraft:speed"))
        ws.plan(draft).commit()
        self.assertEqual(decode(ws.files["profiles/bob.json"])["extra"], dict(future=1.0))
        self.assertEqual(ws.files["catalog/buffs.json"],
                         files["catalog/buffs.json"].replace(b'"bob": {"effect": "minecraft:luck"', b'"bob": {"effect": "minecraft:speed"'))
        self.assertEqual(ws.files["content.json"], files["content.json"])

    def two_files(self):
        draft = self.ws.draft()
        draft.edit("catalog/colors.json", lambda d: d.update(bob="112233"))
        draft.edit("catalog/schools.json", lambda d: d.update(bob="abydos"))
        return self.ws.plan(draft)

    def test_backup_preserves_unknown_file_delivery_refuses_it(self):
        draft = self.ws.draft()
        draft.put("catalog/future.json", b'{"optional":true}')
        self.ws.plan(draft).commit()
        with self.assertRaisesRegex(ValueError, "Cannot deliver"):
            self.ws.export(self.home / "delivery")
        self.assertFalse((self.home / "delivery").exists())
        backup = self.home / "backup"
        self.ws.backup(backup)
        copy = Workspace(backup)
        self.assertEqual(copy.files, self.ws.files)
        self.assertEqual(copy.meta, self.ws.meta)
        self.assertFalse((backup / "private").exists())

    def test_windows_retry_rechecks_bytes_and_stops_on_conflict(self):
        path = self.home / "example.json"
        path.write_bytes(b"old")
        busy = PermissionError("sharing violation")
        busy.winerror = 32
        real = content_store.os.replace
        with patch.object(content_store, "_WINDOWS", True), patch("content_store.time.sleep"):
            with patch("content_store.os.replace", side_effect=[busy, busy, None]) as move:
                content_store.replace(path, b"old", b"new")
                self.assertEqual(move.call_count, 3)
            def conflict(*args):
                path.write_bytes(b"external")
                raise busy
            with patch("content_store.os.replace", side_effect=conflict), self.assertRaisesRegex(ValueError, "File changed"):
                content_store.replace(path, b"old", b"ours")
            self.assertEqual(path.read_bytes(), b"external")
            with patch("content_store.os.replace", side_effect=busy) as move, self.assertRaises(PermissionError):
                content_store.replace(path, b"external", b"ours")
            self.assertEqual(move.call_count, 5)
        self.assertIs(content_store.os.replace, real)

    def test_select_history_lock_and_archive(self):
        self.recolor().commit()
        first = next(self.ws.records())
        self.ws.manage_record(first, "lock")
        with self.assertRaisesRegex(ValueError, "Locked"):
            self.ws.manage_record(first, "archive")
        self.ws.manage_record(first, "unlock")
        self.ws.restore(first).commit()
        self.ws.manage_record(first, "archive")
        self.assertEqual(len(list(self.ws.records())), 1)
        self.assertEqual(self.ws.files, self.before)
        self.assertTrue((self.ws.state / "archived" / (first["id"]+".json")).is_file())

    def test_failed_save_rolls_back(self):
        plan, real = self.two_files(), content_store.replace

        def fail(path, old, new):
            if path.name == "schools.json" and b"abydos" in (new or b""):
                raise OSError("disk full")
            real(path, old, new)
        with patch("content_store.replace", fail), self.assertRaisesRegex(RuntimeError, "Rolled back"):
            plan.commit()
        self.assertEqual(load(self.ws.content), self.before)
        self.assertFalse(Workspace(self.ws.root).interrupted)
        self.assertEqual(list(self.ws.records()), [])

    def crash(self):
        """Stop as if the process died after the first file, leaving a stray temporary file."""
        class Killed(BaseException):
            pass
        plan, real = self.two_files(), content_store.replace

        def die(path, old, new):
            if path.name == "schools.json":
                pending = decode((self.ws.state / "pending.json").read_bytes())
                self.stage = self.ws.state / pending["stage"]
                self.stage.write_bytes(b"partial")
                raise Killed
            real(path, old, new)
        with patch("content_store.replace", die), self.assertRaises(Killed):
            plan.commit()
        return Workspace(self.ws.root)

    def test_recovers_after_a_crash(self):
        ws = self.crash()
        other = ws.state / ".studio-stray"
        other.write_bytes(b"not ours")
        self.assertTrue(ws.interrupted)
        self.assertFalse(ws.writable)
        ws.recover()
        self.assertFalse(self.stage.exists())
        self.assertEqual(other.read_bytes(), b"not ours")
        self.assertEqual(ws.files, self.before)
        self.assertTrue(ws.writable)
        self.recolor(ws=ws).commit()

    def test_recovery_never_overwrites_external_edits(self):
        ws = self.crash()
        path = ws.content / "catalog/colors.json"
        path.write_bytes(b"{}")
        with self.assertRaisesRegex(ValueError, "changed externally"):
            ws.recover()
        self.assertEqual(path.read_bytes(), b"{}")
        self.assertTrue(Workspace(ws.root).interrupted)

    def test_concurrent_save_is_refused(self):
        with content_store.exclusive(self.ws.state / "lock"), self.assertRaisesRegex(ValueError, "Another save"):
            self.recolor().commit()
        self.assertEqual(load(self.ws.content), self.before)

    def test_folder_limits_and_links(self):
        for name in ("run.py", "UPPER.json", "a/b/c/d/e/f.json", ".DS_Store", "voice.ogg"):
            folder = self.home / "extra"
            write_new(folder, self.before)
            (folder / name).parent.mkdir(parents=True, exist_ok=True)
            (folder / name).write_bytes(b"{}")
            with self.subTest(name), self.assertRaises(ValueError):
                load(folder)
            content_store.replace(folder / name, b"{}", None)
            folder.rename(self.home / ("used " + name.replace("/", "_")))
        try:
            (self.source / "catalog/link.json").symlink_to(self.source / "content.json")
        except OSError:
            self.skipTest("symlinks unavailable")
        with self.assertRaisesRegex(ValueError, "Links"):
            load(self.source)
        with self.assertRaises(ValueError):
            Workspace.create(self.source / "inside", self.source)
        self.assertEqual(CONTENT, self.ws.content.name)


if __name__ == "__main__":
    unittest.main()
