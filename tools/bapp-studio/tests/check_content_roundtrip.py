"""Manual cross-check against a read-only checkout of the Mod. Not part of unittest discovery.

python -B tools/bapp-studio/tests/check_content_roundtrip.py MOD_CHECKOUT NEW_OUTPUT_FOLDER [EXPECTED_SHA256]

Only the Mod's own scripts/content.py and preview_motion.py are executed, in child processes. The checkout is never written.
"""
import json
from pathlib import Path
import subprocess
import sys
from concurrent.futures import ThreadPoolExecutor

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

import content_acquire as acquire
import content_author as author
import content_motion as motions
import content_profile as profile
from content_fixture import bbmodel, png
from content_json import decode, edit, encode
from content_rules import FILE, LOCALES, NS, effective, errors, history, unbumped, validate
from content_store import Workspace, digest, load, write_new


def main(mod, out, expected=None):
    mod, out = Path(mod).resolve(), Path(out).resolve()
    out.mkdir(parents=True)

    def core(action, folder, *args):
        return subprocess.run([sys.executable, "-B", "scripts/content.py", action, str(folder), *map(str, args)],
                              cwd=mod, capture_output=True, text=True, encoding="utf8")

    def must(result):
        assert result.returncode == 0, result.stderr[-2000:]
        return result.stdout

    git = lambda *a: subprocess.run(["git", "-C", str(mod), *a], capture_output=True, text=True, check=True).stdout
    status, report = git("status", "--porcelain"), dict(core=git("rev-parse", "HEAD").strip())
    must(core("export", out / "export"))
    base = load(out / "export")
    report["baseline"] = digest(base)
    assert expected in (None, digest(base)), digest(base)

    # 1. Unmodified: import, export, core check with the history lock.
    ws = Workspace.create(out / "workspace", out / "export")
    assert ws.writable and not ws.issues, list(map(str, ws.issues))
    assert ws.export(out / "unchanged") == digest(base) and load(out / "unchanged") == base
    must(core("check", out / "unchanged", "--locked"))
    view = json.loads(must(core("inspect", out / "unchanged", "--locked")))
    assert view["designs"] == effective(base) and view["contentSha256"] == digest(base)
    lock = decode((mod / "scripts/compat/roles.json").read_bytes())
    mine = {k: {f: v.get(f) for f in ("state", "revision", "visual")} for k, v in history(base).items()}
    assert mine == lock
    report.update(designs=len(mine), students=len({v["student"] for v in view["designs"].values()}),
                  variants=sum(k != v["student"] for k, v in view["designs"].items()))

    # 2. One student's file in four languages, one unlock rule, one cost and one colour.
    draft, club = ws.draft(), FILE + "club.hina"
    draft.edit("profiles/hina.json", lambda d: d["fields"][0].update(value=club))
    for locale in LOCALES:
        draft.edit(f"locales/{locale}.json", lambda d: d.update({club: "Studio " + locale}))
    draft.edit("catalog/variant_unlocks.json", lambda d: d["rules"].update(beena=dict(trigger="biomes", count=4)))
    draft.edit("catalog/sewing.json", lambda d: d["overrides"].update(
        beena=[dict(item="minecraft:diamond", count=1), dict(tag="minecraft:wool", count=3)]))
    draft.edit("catalog/colors.json", lambda d: d.update(hina="123456"))
    plan = ws.plan(draft)
    touched = set(plan.delta)
    plan.commit()
    ws.export(out / "edited")
    must(core("check", out / "edited", "--locked"))
    must(core("render", out / "edited", "--out", out / "rendered"))
    after = load(out / "edited")
    assert {k for k in after if after[k] != base.get(k)} == touched and len(touched) == 8
    designs = json.loads(must(core("inspect", out / "edited")))["designs"]
    assert designs == effective(after) and designs["beena"]["profile"] == designs["hina"]["profile"]
    report["edited"] = dict(sha256=digest(after), changed=sorted(touched), untouched=len(after) - len(touched))
    ws.restore(next(ws.records())).commit()
    assert ws.export(out / "restored") == digest(base)

    # 2b. Authoring through Studio's own functions, judged by the core. New ids must fail the lock.
    source = out / "import"
    source.mkdir()
    model = decode(base["designs/shiroko/model.json"])
    slots = [s for s in model["textures"] if s != "particle"]
    (source / "studio.json").write_bytes(encode(dict(textures={s: f"item/s{s}" for s in slots},
                                                     elements=model["elements"])))
    for number, slot in enumerate(slots):
        (source / f"s{slot}.png").write_bytes(png(60, 120, number))
    names = {lang: "Studio " + lang for lang in LOCALES}
    row = dict(new=True, source="studio", color="336699", parent="", kind="base", effect="minecraft:luck",
               school="arius", slots="", **names)
    file = str(source / "studio.json")

    def authored(name, *rows, gone=()):
        work = ws.draft()
        for item in rows:
            author.apply(work, item)
        for key in gone:
            author.remove(work, key, key in ws.history)
        stale = unbumped(work.files, ws.history)
        if stale:
            author.bump(work, stale, ws.history)
        plan = ws.plan(work)
        assert not plan.errors, (name, list(map(str, plan.errors)))
        write_new(out / name, plan.after)
        kept = [n for n in base if n.split("/")[0] in ("designs", "profiles", "textures", "motions")]
        return dict(name=name, plan=plan, stale=stale, touched=[n for n in kept if plan.after.get(n) != base[n]])

    def current(key, **changes):
        return dict(author.seed(ws.draft(), key), **changes)
    jobs = [authored("new", dict(row, id="studio-base", file=file),
                     dict(row, id="studio-variant", copy="koyuki-ice", slots="#2 #3", kind="variant", parent="studio-base"),
                     dict(row, id="studio-solo", copy="hina", kind="student", parent="hina")),
            authored("replaced", current("noa", file=file, source="studio")),
            authored("archived", gone=["beena"])]
    work = ws.draft()
    texts = {lang: "Studio " + lang for lang in LOCALES}
    filed = profile.rows(work.files, "hina")
    filed[0].texts = dict(texts)  # The club wording is shared by four students.
    profile.save(work, "hina", "replace", filed)
    extended = profile.rows(work.files, "koyuki-ice")
    extended[6].texts = dict(texts)
    profile.save(work, "koyuki-ice", "extend", extended[:-1])
    for key, rule in (("beena", dict(trigger="explosion", radius=32)), ("koyuki-ice", None),
                      ("ayane-ii", dict(trigger="offhand", item="minecraft:compass"))):
        acquire.set_rule(work, key, rule)
    acquire.set_cost(work, "hina", [dict(item="minecraft:diamond", count=1), dict(tag="minecraft:wool", count=64)])
    acquire.set_cost(work, None, [dict(tag="minecraft:wool", count=3), dict(item="minecraft:string", count=4)])
    plan = ws.plan(work)
    assert not plan.issues, list(map(str, plan.issues))
    write_new(out / "profiles", plan.after)
    same = [k for k in decode(base["catalog/plushies.json"]) if k not in ("hina", "beena", "koyuki-ice")]
    for lang in LOCALES:
        old, new = decode(base[f"locales/{lang}.json"]), decode(plan.after[f"locales/{lang}.json"])
        assert all(new.get(k) == v for k, v in old.items())  # Nothing removed or reworded, only split keys added.
    assert all(profile.rows(base, k) == profile.rows(plan.after, k) for k in same)
    must(core("check", out / "profiles", "--locked"))
    seen = json.loads(must(core("inspect", out / "profiles", "--locked")))["designs"]
    assert seen == effective(plan.after)
    assert seen["beena"]["profile"] == seen["hina"]["profile"] and len(seen["koyuki-ice"]["profile"]["sections"]) == 1
    assert seen["koyuki-ice"]["unlock"] == dict(trigger="dance") and not seen["koyuki-ice"]["explicitUnlock"]
    report["profiles_and_rules"] = dict(sha256=digest(plan.after), changed=sorted(plan.delta), core_locked=True)
    # 2c. Motions: Blockbench extraction against the core's own script, then edits judged by the core.
    projects = {}
    for name in motions.names(base):
        row = motions.action(base, name)
        target, = row["targets"]
        file = source / f"{name}.bbmodel"
        file.write_bytes(encode(bbmodel(decode(base[f"designs/{target}/model.json"]), row, target)))
        mine = motions.read(file, base)
        theirs = json.loads(must(subprocess.run(
            [sys.executable, "-B", "scripts/preview_motion.py", str(file), target, name], cwd=mod, capture_output=True, text=True, encoding="utf8")))
        assert decode(mine.data) == theirs == dict(decode(base[f"motions/{name}.json"])), name
        projects[name] = mine
    report["blockbench_extraction"] = sorted(projects)
    verdicts = {}

    def motion_case(name, change):
        work = ws.draft()
        change(work)
        write_new(out / "motions" / name, work.files)
        verdicts[name] = not errors(validate(work.files, None))
        return work.files

    def extra(work):
        assert motions.put(work, projects["sakurono_haruka"], "studio-nod") == ["haruka"]
        motions.set_titles(work, "studio-nod", texts)
        whole = dict(version=1, future=[1], action=dict(id="studio-all", targets=["*"], playback="MUSIC_LOOP", clip=dict(
            seconds=2, root=dict(pivot=dict(x=8, y=0, z=8), position=[], scale=[], rotation=[dict(time=0, value=dict(x=0, y=0, z=0)), dict(time=2, value=dict(x=0, y=360, z=0))]), parts=[])))
        file = source / "whole.json"
        file.write_bytes(encode(whole))
        assert motions.put(work, motions.read(file, work.files), "studio-all") == []
        motions.set_titles(work, "studio-all", texts)
        motions.move(work, "studio-all", -1)
        motions.set_capacity(work, 6)

    def remodel(work, bind):
        author.apply(work, dict(author.seed(work, "haruka"), file=file_of_haruka, source="haruka_studio"))
        author.bump(work, unbumped(work.files, ws.history), ws.history)
        assert motions.broken(work.files) == [("sakurono_haruka", "haruka")]
        if bind:
            motions.rebind(work, "sakurono_haruka", "haruka")

    haruka = decode(base["designs/haruka/model.json"])
    haruka_dir = source / "haruka"
    haruka_dir.mkdir()
    used = [s for s in haruka["textures"] if s != "particle"]
    haruka["elements"][0]["to"][1] += .25
    (haruka_dir / "doll.json").write_bytes(encode(dict(textures={s: f"item/h{s}" for s in used}, elements=haruka["elements"])))
    for number, slot in enumerate(used):
        (haruka_dir / f"h{slot}.png").write_bytes(png(20, 40, number))
    file_of_haruka = str(haruka_dir / "doll.json")
    added = motion_case("added", extra)
    assert {n for n in base if added.get(n) != base[n]} == {"catalog/motions.json", *(f"locales/{lang}.json" for lang in LOCALES)}
    motion_case("remodelled_and_reviewed", lambda work: remodel(work, True))
    motion_case("remodelled_unreviewed", lambda work: remodel(work, False))
    motion_case("removed", lambda work: motions.remove(work, "sakurono_rio"))
    motion_case("untitled", lambda work: motions.put(work, projects["sakurono_rio"], "studio-x"))
    motion_case("wildcard_parts", lambda work: work.edit("motions/sakurono_rio.json", lambda d: d["action"].update(targets=["*"])))
    motion_case("second_target", lambda work: (motions.set_targets(work, "sakurono_haruka", ["haruka", "rio"]), motions.rebind(work, "sakurono_haruka", "rio")))
    motion_case("second_target_unbound", lambda work: motions.set_targets(work, "sakurono_haruka", ["haruka", "rio"]))
    with ThreadPoolExecutor(6) as pool:
        judged = {name: pool.submit(core, "check", out / "motions" / name) for name in verdicts}
        locked_add = pool.submit(core, "check", out / "motions/added", "--locked")
        for name, result in judged.items():
            assert (result.result().returncode == 0) == verdicts[name], (name, verdicts[name], result.result().stderr[-300:])
        report["motions"] = dict(verdicts=verdicts, added_passes_lock=locked_add.result().returncode == 0)

    # The core accepts a snapshot that lost interface wording kept in the same key space (CI-06).
    lost = dict(base)
    for lang in LOCALES:
        lost[f"locales/{lang}.json"] = edit(base[f"locales/{lang}.json"], lambda d: d.pop(FILE + "play"))
    write_new(out / "lost", lost)
    report["core_accepts_lost_interface_text"] = core("check", out / "lost").returncode == 0
    assert jobs[0]["touched"] == [] and jobs[1]["stale"] == ["noa"]
    assert all("beena" in n for n in jobs[2]["touched"]), jobs[2]["touched"]
    with ThreadPoolExecutor(6) as pool:
        plain = [pool.submit(core, "inspect", out / j["name"]) for j in jobs]
        locked = [pool.submit(core, "check", out / j["name"], "--locked") for j in jobs]
        report["authoring"] = {}
        for job, view, lock_result in zip(jobs, plain, locked):
            designs = json.loads(must(view.result()))["designs"]
            assert designs == effective(job["plan"].after) and lock_result.result().returncode != 0
            report["authoring"][job["name"]] = dict(sha256=digest(job["plan"].after), designs=len(designs), core_check=True,
                                                    core_locked=False, revision_raised=job["stale"], touched=job["touched"])

    # 3. Same verdict on every case. Locked is what the packaging jobs require.
    def table(name, fn):
        return base | {name: edit(base[name], fn)}

    def variant(files, key, source, parent):
        files = dict(files)
        for part in ("model", "item", "state"):
            files[f"designs/{key}/{part}.json"] = files[f"designs/{source}/{part}.json"].replace(
                f":block/{source}".encode(), f":block/{key}".encode())
        def apply(name, fn):
            files[name] = edit(files[name], fn)
        apply("catalog/plushies.json", lambda d: d.update({key: d[source]}))
        apply("catalog/colors.json", lambda d: d.update({key: "abcdef"}))
        apply("catalog/lifecycle.json", lambda d: d["roles"].update({key: dict(state="active", revision=1)}))
        apply("catalog/buffs.json", (lambda d: d[parent].setdefault("variants", []).append(key)) if parent
              else (lambda d: d.update({key: dict(effect="minecraft:luck", amplifier=0)})))
        for locale in LOCALES:
            apply(f"locales/{locale}.json", lambda d: d.update({f"{NS}.doll.{key}": key, f"block.{NS}.{key}": key}))
        return files

    rule = lambda **row: table("catalog/variant_unlocks.json", lambda d: d["rules"].update(beena=row))
    cost = lambda *rows: table("catalog/sewing.json", lambda d: d["overrides"].update(hina=list(rows)))
    rows = lambda data: base | {"profiles/beena.json": encode(dict(version=1, mode="extend", fields=data))}
    wool, line = dict(tag="minecraft:wool", count=1), decode(base["profiles/hina.json"])["fields"][0]
    cases = {
        "new independent design": (variant(base, "studio-new", "shiroko", None), True),
        "new variant": (variant(base, "studio-variant", "shiroko", "shiroko"), True),
        "newer minor and unknown fields": (table("content.json", lambda d: d.update(minor=4, note=1)), True),
        "rules cleared": (table("catalog/variant_unlocks.json", lambda d: d.update(rules={})), True),
        "profile extends": (rows([dict(line, id="extra"), dict(id="hobby", remove=True)]), True),
        "unknown module": (table("content.json", lambda d: d["requires"].update(voices=1)), False),
        "major 2": (table("content.json", lambda d: d.update(major=2)), False),
        "missing translation": (table("locales/ko_kr.json", lambda d: d.pop(NS + ".doll.hina")), False),
        "foreign language key": (table("locales/ko_kr.json", lambda d: d.update({NS + ".motion.title": "x"})), False),
        "inherited rows over limit": (rows([dict(line, id=f"r{n}") for n in range(10)]), False),
        "remove missing row": (rows([dict(id="gone", remove=True)]), False),
        "biomes 33": (rule(trigger="biomes", count=33), False),
        "offhand air": (rule(trigger="offhand", item="minecraft:air"), False),
        "extra parameter": (rule(trigger="paper", count=1), False),
        "air ingredient": (cost(wool, dict(item="minecraft:air", count=1)), False),
        "plush ingredient": (cost(wool, dict(item=NS + ":hina", count=1)), False),
        "single ingredient": (cost(wool), False),
        "duplicate key": (base | {"catalog/colors.json": b'{"a":1,"a":2}'}, False),
        "model changed without revision": (base | {"designs/hina/model.json": base["designs/hina/model.json"] + b" "}, False),
        "motion binding stale": (table("motions/sakurono_haruka.json", lambda d: d["models"].update(
            {k: "0" * 64 for k in d["models"]})), False),
        "historic id removed": (table("catalog/lifecycle.json", lambda d: d["roles"].pop("hina")), False),
    }
    known = history(base)

    def judge(item):
        index, (name, (files, accept)) = item
        folder = out / "cases" / f"{index:02}"
        write_new(folder, files)
        return name, accept, not errors(validate(files, known)), core("check", folder).returncode == 0
    with ThreadPoolExecutor(6) as pool:
        verdicts = list(pool.map(judge, enumerate(cases.items())))
    report["cases"] = {name: dict(expected=a, studio=s, core=c) for name, a, s, c in verdicts}
    wrong = [v for v in verdicts if len(set(v[1:])) != 1]
    assert git("status", "--porcelain") == status, "the Mod checkout changed"
    report["disagreements"] = [v[0] for v in wrong]
    (out / "report.json").write_bytes(encode(report))
    print(json.dumps(report, ensure_ascii=False, indent=1))
    return 1 if wrong else 0


if __name__ == "__main__":
    sys.exit(main(*sys.argv[1:]))
