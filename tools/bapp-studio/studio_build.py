"""Offline Beta.5 adapter. Only the reviewed tree can supply executable code."""
import hashlib
import io
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import zipfile

from content_store import check, check_location, digest
from content_voice import Vault, outside_git

REV = "68348d544ad9c3d4b625b723df363284b2d794c0"
TREE = "1854ef00fa38a348af1412a729f41d27600d47a3e5f4ee855c85c082008979b7"
TARGET = "neoforge-1.21.1"
HIDDEN = getattr(subprocess, "CREATE_NO_WINDOW", 0)


def trusted_core(repo, job, env):
    """Ignore HEAD, working files, hooks in build scripts and all untracked assets."""
    git = shutil.which("git")
    check(git and (repo / ".git").exists(), "选择可信 Git 仓库并安装 Git / Trusted Git checkout and Git required")
    result = subprocess.run([git, "--no-replace-objects", "-C", str(repo), "archive", "--format=zip", REV],
                            cwd=job, capture_output=True, creationflags=HIDDEN, env=env, timeout=90)
    check(result.returncode == 0, "本地仓库缺少冻结提交 / Missing local Beta.5 commit: " + REV)
    with zipfile.ZipFile(io.BytesIO(result.stdout)) as z:
        files = {k: z.read(k) for k in z.namelist() if not k.endswith("/")}
    check(digest(files) == TREE, "本体校验不符，拒绝执行 / Unverified core; execution refused")
    core = job / "core"
    for name, data in files.items():
        path = core / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
    return core


def verify(folder, expected, mode):
    manifest = folder / "manifest.json"
    doc = json.loads(manifest.read_bytes())
    check(doc["version"] == 1 and doc["localOnly"] is True and doc["target"] == TARGET
          and doc["contentSha256"] == expected and doc["voices"] == ("ja" if mode == "voices" else None)
          and {"verify_current", "resource-parity"} <= set(doc["checks"]), "构建清单不符 / Manifest mismatch")
    artifacts = dict(doc["artifacts"])
    names = {p.name for p in folder.iterdir() if p.is_file() and not p.is_symlink()}
    check(names == set(artifacts) | {"manifest.json", "SHA256SUMS.txt"}
          and len(artifacts) == (3 if mode == "voices" else 1), "产物不完整 / Unexpected artifacts")
    sums = dict()
    for line in (folder / "SHA256SUMS.txt").read_text("utf8").splitlines():
        sha, name = line.split("  ", 1)
        sums[name] = sha
    artifacts[manifest.name] = hashlib.sha256(manifest.read_bytes()).hexdigest()
    check(artifacts == sums and all(hashlib.sha256((folder / k).read_bytes()).hexdigest() == h
                                   for k, h in sums.items()), "校验和错误 / SHA-256 mismatch")
    return doc


def job_paths(root, output, cache, label):
    check(re.fullmatch("[a-z0-9_-]{1,48}", label) and not re.fullmatch("con|prn|aux|nul|com[1-9]|lpt[1-9]", label),
          "使用 1–48 位小写字母、数字、短横线或下划线 / Invalid edition label")
    for folder in (output.resolve(), cache.resolve()):
        check(folder.is_absolute() and not folder.is_relative_to(root), "请放在工作区外 / Choose outside workspace")
        outside_git(folder / "job")
        check_location(folder / "job")
        check(not any((p / "studio-workspace.json").exists() for p in [folder, *folder.parents]),
              "不能写入其他工作区 / Cannot write into a workspace")
    return output / label


def run(space, repo, python, output, cache, java, label, mode, log, key=None):
    """Snapshot first; every build repeats both checks. Publish once, only after verification."""
    check(mode in ("check", "check_voice", "dependencies", "plain", "voices", "pack"), "Invalid mode")
    private = mode in ("voices", "pack", "check_voice")
    target = job_paths(space.root, output, cache, label)
    build = mode not in ("check", "check_voice", "dependencies")
    check(not build or not os.path.lexists(target), "版本目录已存在 / Edition already exists")
    check(python.is_absolute() and python.is_file() and re.fullmatch(r"python(?:3(?:\.\d+)?)?(?:\.exe)?", python.name, re.I),
          "请选择外部 Python 解释器 / Select an external Python interpreter")
    check(not python.resolve().is_relative_to(space.root), "解释器不能来自工作区 / No interpreter from workspace")
    if java:
        check(not Path(java).resolve().is_relative_to(space.root), "JDK 不能来自工作区 / No JDK from workspace")
    check(not repo.resolve().is_relative_to(space.root), "仓库不能来自工作区 / No repository from workspace")
    if build:
        check(not cache.resolve().is_relative_to(target) and not target.is_relative_to(cache.resolve()),
              "输出版本和 Gradle 缓存不可重叠 / Separate the edition and Gradle cache")
    output.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=output, prefix=".job-") as tmp:
        job = Path(tmp)
        env = {k: v for k, v in os.environ.items()
               if not k.startswith(("PYTHON", "GIT_", "BAPP_", "_PYI", "JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "GRADLE_OPTS"))}
        env.update(TEMP=tmp, TMP=tmp, TMPDIR=tmp, PYTHONUTF8="1", PYTHONDONTWRITEBYTECODE="1",
                   GRADLE_USER_HOME=str(cache), GIT_NO_LAZY_FETCH="1", GIT_TERMINAL_PROMPT="0")
        if java:
            env.update(JAVA_HOME=java, PATH=str(Path(java) / "bin") + os.pathsep + env["PATH"])
        source = job / "snapshot"
        fingerprint = space.export(source)
        log("Content SHA-256  " + fingerprint)
        core = trusted_core(repo, job, env)

        def cli(script, *args, stream=False):
            log("› " + script + "  " + str(args[0]))
            cmd = [str(python), "-B", "-s", "-u", "scripts/" + script + ".py", *map(str, args)]
            with subprocess.Popen(cmd, cwd=core, env=env, creationflags=HIDDEN, stdout=subprocess.PIPE,
                                  stderr=subprocess.STDOUT, text=True, encoding="utf8", errors="replace") as proc:
                lines = []
                for line in proc.stdout:
                    if stream:
                        log(line.rstrip())
                    else:
                        lines.append(line)
                text = "".join(lines)
                if proc.wait():
                    log(text[-3500:])
                    raise ValueError(script + " · " + str(proc.returncode))
                return text

        scopes = json.loads(cli("local_bundle", "--targets"))
        log("  ·  ".join(f"{k}: {v}" for k, v in scopes.items()))
        check(scopes.get(TARGET) == "full", "不支持此目标 / Target unsupported")
        if mode == "dependencies":
            return json.loads(cli("role_editor", "dependencies", source, key))
        args = []
        if private:
            vault = Vault(space)
            check(vault.writable, "私有语音只读 / Read-only voices")
            selection = vault.export(job / "audio")
            args = ["--voice-selection", selection]
        log(cli("content", "check", source, *args).strip())
        log("✓ 内容有效 / Content valid")
        try:
            cli("content", "check", source, "--locked", *args)
        except ValueError as exc:
            raise ValueError("历史锁检查失败，需本体复核 / History check failed; core review required") from exc
        log("✓ 历史锁通过 / History verified")
        if not build:
            return None
        # ZIP-only still builds a verified voice-free seed inside the temporary job.
        voice_args = ["--voices", selection] if mode == "voices" else []
        cli("local_bundle", label, "--source", source, *voice_args, stream=True)
        folder, = (core / "test-builds").glob("*/" + label)
        doc = verify(folder, fingerprint, mode)
        if mode == "pack":
            edition = "zip_" + label
            cli("voice_pack", folder / next(iter(doc["artifacts"])), selection, edition, "--pack-only", stream=True)
            folder = folder.parent / edition
            pack, = folder.glob("*-voices-ja.zip")
            with zipfile.ZipFile(pack) as z:
                check(z.testzip() is None and "VOICE_NOTICE.md" in z.namelist(), "Invalid voice ZIP")
            log("ZIP SHA-256  " + hashlib.sha256(pack.read_bytes()).hexdigest())
        check(space.read() == space.files and (not private or vault.read() == vault.files),
              "构建期间资源已更改 / Inputs changed during build")
        check(not os.path.lexists(target), "目标已存在 / Output exists")
        folder.rename(target)
        return target
