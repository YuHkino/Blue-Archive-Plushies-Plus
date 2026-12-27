"""Frozen core boundary, artifact validation and refusal paths (no external tools)."""
import hashlib
import json
from pathlib import Path
import sys
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parent))
from test_content_author import Base
import studio_build as build


class BuildTests(Base):
    def test_paths(self):
        for name in ("../oops", "ab/c", "Name", "", "con", "com1"):
            with self.assertRaises(ValueError):
                build.job_paths(self.space.root, self.home, self.home, name)
        for folder in (self.space.root, self.space.content, self.space.root / "private"):
            with self.assertRaises(ValueError):
                build.job_paths(self.space.root, folder, self.home, "safe")

    def test_collision(self):
        with self.assertRaisesRegex(ValueError, "already exists"):
            build.run(self.space, self.home, Path(sys.executable), self.home, self.home, "",
                      "source", "plain", print)

    def test_wrong_core(self):
        import io
        import zipfile
        raw = io.BytesIO()
        with zipfile.ZipFile(raw, "w") as archive:
            archive.writestr("scripts/content.py", "wrong")
        (self.home / ".git").mkdir()
        with patch("studio_build.shutil.which", return_value="git"), patch("studio_build.subprocess.run") as cmd:
            cmd.return_value.returncode = 0
            cmd.return_value.stdout = raw.getvalue()
            with self.assertRaisesRegex(ValueError, "Unverified core"):
                build.trusted_core(self.home, self.home, {})
        self.assertFalse((self.home / "core").exists())

    def test_corruption_and_mismatch(self):
        out = self.home / "artifact"
        out.mkdir()
        jar = out / "seed.jar"
        jar.write_bytes(b"seed")
        hashes = {jar.name: hashlib.sha256(jar.read_bytes()).hexdigest()}
        manifest = out / "manifest.json"
        manifest.write_text(json.dumps(dict(version=1, target=build.TARGET, contentSha256="content",
                            checks=["verify_current", "resource-parity"], voices=None, localOnly=True,
                            artifacts=hashes)), "utf8")
        hashes[manifest.name] = hashlib.sha256(manifest.read_bytes()).hexdigest()
        (out / "SHA256SUMS.txt").write_text("".join(f"{v}  {k}\n" for k, v in hashes.items()), "utf8")
        build.verify(out, "content", "plain")
        with self.assertRaises(ValueError):
            build.verify(out, "wrong", "plain")
        with self.assertRaises(ValueError):
            build.verify(out, "content", "voices")
        jar.write_bytes(b"damaged")
        with self.assertRaisesRegex(ValueError, "SHA-256"):
            build.verify(out, "content", "plain")
