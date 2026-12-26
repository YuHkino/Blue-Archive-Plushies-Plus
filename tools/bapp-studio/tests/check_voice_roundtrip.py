"""Manual cross-check of private voices against a trusted core checkout. Uses generated tones, never recordings.

python -B check_voice_roundtrip.py <core checkout> <new output folder>
Needs FFmpeg. The core only reads the folders written here.
"""
import json
import os
from pathlib import Path
import subprocess
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
from content_fixture import ogg

import main as studio  # noqa: F401  Adds the repository scripts used by audio_tools.
import audio_tools as audio
import content_voice as voice
from content_json import encode
from content_rules import LOCALES
from content_store import Workspace, digest, load

JUDGE = """
import json, sys
from pathlib import Path
sys.path.insert(0, 'scripts')
import voice_pack, voice_library
content = Path(sys.argv[1]); result = {}
table = lambda n: json.loads((content / 'catalog' / (n + '.json')).read_text('utf8'))
tables = table('plushies'), table('speakers'), table('buffs')
for case in sorted(Path(sys.argv[2]).iterdir()):
    try:
        voice_pack.prepare(case / 'selection.json', *tables, check_only=True)
        files = voice_pack.prepare(case / 'selection.json', *tables)[0]
        pools = {n.split('/')[-1][:-5]: json.loads(d) for n, d in files.items() if '/voices/' in n}
        result[case.name] = [True, pools]
    except Exception as exc:
        result[case.name] = [False, type(exc).__name__ + ': ' + str(exc)[:160]]
print(json.dumps(result))
"""


def main(core, out):
    core, out = Path(core).resolve(), Path(out).resolve()
    audio.extend_path()
    out.mkdir(parents=True)
    env = dict(os.environ, PYTHONDONTWRITEBYTECODE="1")

    def run(*args):
        return subprocess.run([sys.executable, "-B", *map(str, args)], cwd=core, env=env, capture_output=True, text=True, timeout=60)

    exported = run("scripts/content.py", "export", out / "baseline", "--locked")
    assert not exported.returncode, exported.stderr
    space = Workspace.create(out / "workspace", out / "baseline")
    work = space.draft()
    voice.set_speaker(work, "koyuki-ice", "koyuki_ice")
    space.plan(work).commit()
    content, public = space.files, digest(space.files)

    # Real conversions through Studio, one tone per recording.
    clips = {}
    for index, name in enumerate(("greeting", "up", "down", "snack", "own")):
        source = out / f"{name}.wav"
        subprocess.run([audio.binary("ffmpeg"), "-v", "error", "-f", "lavfi", "-i", f"sine=frequency={300 + 90 * index}:duration={1 + index / 2}",
                        "-ar", "44100", "-ac", "2", str(source)], check=True, timeout=60)
        clips[name] = audio.recording(source, out / "tmp")
    vault = voice.Vault(space)
    draft = vault.draft()
    captions = {lang: "Studio 😀 " + lang for lang in LOCALES}
    sounds = {name: voice.add(draft, content, actor, event, name, clips[name]) for name, actor, event in (
        ("greeting", "hina", "chat"), ("up", "hina", "hold"), ("down", "hina", "release"), ("snack", "hina", "chat"), ("own", "koyuki_ice", "rescue"))}
    line = lambda key, category, **more: voice.Line(key, category, sounds[key], dict(captions), **more)
    voice.save_gallery(draft, content, "hina", "replace", [line("greeting", "chat", triggers=["idle", "encounter"]), line("up", "hold"), line("snack", "eat")], True)
    rows = voice.gallery(content, draft.files, "beena")
    voice.save_gallery(draft, content, "beena", "extend", rows[1:] + [line("down", "release")], False)
    voice.save_gallery(draft, content, "koyuki-ice", "replace", [line("own", "eat_moving")], True)
    plan = vault.plan(draft)
    assert not plan.errors, list(map(str, plan.errors))
    plan.commit()
    good = vault.files

    book = lambda change: lambda f: f.update({voice.LIBRARY: _edit(f[voice.LIBRARY], change)})
    pick = lambda change: lambda f: f.update({voice.SELECTION: _edit(f[voice.SELECTION], change)})
    first = lambda d: d["hina"]["entries"][0]

    def many(count):
        def change(files):
            names = [f"m{i}" for i in range(count)]
            files.update({f"hina/{n}.ogg": ogg(1) for n in names})
            pick(lambda d: d["hina"]["chat"].extend(f"hina/{n}.ogg" for n in names))(files)
            book(lambda d: d["beena"]["entries"].extend(dict(id=n, category="chat", sound=f"voice/hina/{n}", captions=captions) for n in names))(files)
        return change

    cases = dict(
        untouched=lambda f: None,
        no_library=lambda f: f.pop(voice.LIBRARY),
        empty_selection=lambda f: (f.update({voice.SELECTION: b"{}"}), f.pop(voice.LIBRARY)),
        nested_path=lambda f: (f.update({"takes/hina/deep.ogg": ogg()}), pick(lambda d: d["hina"]["chat"].append("takes/hina/deep.ogg"))(f)),
        missing_recording=lambda f: f.pop("hina/up.ogg"),
        stereo=lambda f: f.update({"hina/up.ogg": ogg(channels=2)}),
        wrong_rate=lambda f: f.update({"hina/up.ogg": ogg(rate=48000)}),
        too_short=lambda f: f.update({"hina/up.ogg": ogg(.3)}),
        too_long=lambda f: f.update({"hina/up.ogg": ogg(12)}),
        just_fits=lambda f: f.update({"hina/up.ogg": ogg(11.99)}),
        automatic_group=pick(lambda d: d["hina"].update(idle=["hina/up.ogg"])),
        empty_group=pick(lambda d: d["hina"].update(rescue=[])),
        empty_speaker=pick(lambda d: d.update(shiroko={})),
        unknown_speaker=lambda f: (f.update({"nobody/a.ogg": ogg()}), pick(lambda d: d.update(nobody=dict(chat=["nobody/a.ogg"])))(f)),
        dashed_speaker=lambda f: (f.update({"koyuki-ice/a.ogg": ogg()}), pick(lambda d: d.update({"koyuki-ice": dict(chat=["koyuki-ice/a.ogg"])}))(f)),
        dashed_name=lambda f: (f.update({"hina/a-b.ogg": ogg()}), pick(lambda d: d["hina"]["chat"].append("hina/a-b.ogg"))(f)),
        listed_twice=pick(lambda d: d["hina"]["hold"].append("hina/greeting.ogg")),
        wrong_folder=pick(lambda d: d["koyuki_ice"]["rescue"].append("hina/up.ogg")),
        parent_path=pick(lambda d: d["hina"]["chat"].append("hina/../hina/up.ogg")),
        unknown_design=book(lambda d: d.update(nobody=dict(version=1, entries=[]))),
        unknown_fields=book(lambda d: (d["hina"].update(future=1), first(d).update(future=[1]))),
        bool_version=book(lambda d: d["hina"].update(version=True)),
        unknown_mode=book(lambda d: d["hina"].update(mode="merge")),
        text_sync=book(lambda d: d["hina"].update(syncPools="true")),
        missing_caption=book(lambda d: first(d)["captions"].pop("ko_kr")),
        blank_caption=book(lambda d: first(d)["captions"].update(ko_kr=" ")),
        caption_240=book(lambda d: first(d)["captions"].update(ko_kr="😀" * 120)),
        caption_241=book(lambda d: first(d)["captions"].update(ko_kr="😀" * 120 + "a")),
        repeated_trigger=book(lambda d: first(d).update(triggers=["idle", "idle"])),
        direct_trigger=book(lambda d: first(d).update(triggers=["hold"])),
        same_as_category=book(lambda d: d["hina"]["entries"][2].update(triggers=["eat"])),
        custom_category=book(lambda d: first(d).update(category="some.key", triggers=[])),
        bad_title=book(lambda d: first(d).update(title="Bad Title")),
        unknown_sound=book(lambda d: first(d).update(sound="voice/hina/none")),
        same_sound=book(lambda d: first(d).update(sound=sounds["up"])),
        remove_unknown=book(lambda d: d["beena"]["entries"].append(dict(id="none", remove=True))),
        text_remove=book(lambda d: first(d).update(remove="yes")),
        repeated_line=book(lambda d: d["hina"]["entries"].append(dict(first(d)))),
        thirty_after_inheritance=many(27),
        over_thirty=many(28),
        cleared_gallery=book(lambda d: d["hina"].update(entries=[])),
    )
    mine = {}
    for name, change in cases.items():
        files = dict(good)
        change(files)
        for path, data in files.items():
            if path != voice.NOTES:
                target = out / "cases" / name / path
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_bytes(data)
        bad = [str(i) for i in voice.examine(content, files) if i.level == "error"]
        mine[name] = [not bad, bad[0][:160] if bad else {k: voice.pools(content, files, k) for k in _designs(content)}]
    judged = run("-c", JUDGE, space.content, out / "cases")
    assert not judged.returncode, judged.stderr
    theirs = json.loads(judged.stdout.splitlines()[-1])  # The packer also prints silent designs.
    wrong = []
    for name, (ok, detail) in mine.items():
        core_ok, core_detail = theirs[name]
        if ok != core_ok or ok and {k: v for k, v in detail.items() if v} != {k: v for k, v in core_detail.items() if v}:
            wrong.append(dict(case=name, studio=[ok, detail if not ok else "accepted"], core=[core_ok, core_detail if not core_ok else "accepted"]))

    selection = vault.export(out / "private-export")
    cli = run("scripts/content.py", "check", space.content, "--voice-selection", selection)
    space.export(out / "public")
    leaked = [p.name for p in (out / "public").rglob("*") if p.suffix not in ("", ".json", ".png") or "voice" in p.name]
    report = dict(public_sha256=public, public_unchanged=digest(load(out / "public")) == public, leaked=leaked,
                  core_cli=cli.returncode == 0, durations={k: round(voice.seconds(v), 2) for k, v in clips.items()},
                  pools={k: voice.pools(content, good, k) for k in ("hina", "beena", "koyuki", "koyuki-ice")},
                  cases={k: "accepted" if v[0] else v[1] for k, v in mine.items()}, disagreements=wrong)
    (out / "report.json").write_bytes(encode(report))
    print(json.dumps({k: v for k, v in report.items() if k != "cases"}, ensure_ascii=False, indent=1))
    print(len(cases), "cases", cli.stderr[-300:])
    assert report["public_unchanged"] and report["core_cli"] and not leaked and not wrong


def _designs(content):
    return json.loads(content["catalog/plushies.json"])


def _edit(data, change):
    value = json.loads(data)
    change(value)
    return encode(value)


if __name__ == "__main__":
    main(*sys.argv[1:])
