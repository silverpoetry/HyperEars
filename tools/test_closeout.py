import contextlib
import io
from pathlib import Path
import subprocess
import tempfile
import unittest
import zipfile

import closeout


class CloseoutTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.enterContext(contextlib.redirect_stdout(io.StringIO()))
        self.root = Path(tmp.name).resolve() / "project"
        self.archive = self.root.parent / "private"
        self.archive.mkdir()
        self.root.mkdir()
        self.run = "2026-12-29-example"
        self.batch = self.root / ".analysis" / "runs" / self.run
        self.scratch = self.batch / "scratch" / "temporary.txt"
        self.cold = self.batch / "cold" / "sample.bin"
        self.active = self.batch / "active" / "current.bin"
        for path in (self.scratch, self.cold, self.active):
            path.parent.mkdir(parents=True)
            path.write_bytes(b"sample")
        (self.root / ".gitignore").write_text(".analysis/\n")
        self.git("init", "-q")
        self.git("add", ".gitignore")
        self.git("-c", "user.name=Test", "-c", "user.email=t@example.org",
                 "-c", "commit.gpgsign=false", "commit", "-qm", "test")

    def git(self, *args):
        subprocess.run(["git", *args], cwd=self.root, check=True)

    def test_preview_restore_repeat_and_changed_input(self):
        closeout.finish(self.root, self.run, self.archive)
        self.assertTrue(self.scratch.exists())
        self.assertFalse(list(self.archive.iterdir()))
        for _ in range(2):
            closeout.finish(self.root, self.run, self.archive, apply=True)
        self.assertTrue(self.active.exists())
        self.assertFalse(self.cold.exists())
        self.assertFalse(self.scratch.exists())
        backup, = self.archive.rglob("*.zip")
        restored = self.archive / "restored"
        closeout.verify(backup, restored)
        self.assertEqual((restored / self.cold.relative_to(self.root)).read_bytes(), b"sample")
        with self.assertRaises(FileExistsError):
            closeout.verify(backup, restored)
        self.cold.write_bytes(b"modified")
        with self.assertRaises(ValueError):
            closeout.finish(self.root, self.run, self.archive, apply=True)
        self.assertTrue(self.cold.exists())

    def test_failed_or_unavailable_backup_keeps_both_inputs(self):
        for root in (None, self.archive / "missing", self.root):
            with self.assertRaises(ValueError):
                closeout.finish(self.root, self.run, root, apply=True)
        corrupt = self.archive / "2026-12-29/example.zip"
        corrupt.parent.mkdir()
        corrupt.write_bytes(b"incomplete")
        with self.assertRaises(zipfile.BadZipFile):
            closeout.finish(self.root, self.run, self.archive, apply=True)
        self.assertTrue(self.cold.exists())
        self.assertTrue(self.scratch.exists())

    def test_rejects_sensitive_files_nested_repos_and_tracked_inputs(self):
        for name in ("upload.jks", ".git", "local.properties", ".env"):
            path = self.scratch.with_name(name)
            path.touch()
            with self.assertRaises(ValueError):
                closeout.finish(self.root, self.run, self.archive, apply=True)
            path.unlink()
        self.git("add", "-f", str(self.cold.relative_to(self.root)))
        with self.assertRaises(ValueError):
            closeout.finish(self.root, self.run, self.archive, apply=True)
        self.assertTrue(self.cold.exists())

    def test_rejects_paths_outside_the_run(self):
        for name in ("../", "2026-12-29-../foo", "2026-12-29-foo/.."):
            with self.assertRaises(ValueError):
                closeout.finish(self.root, name, self.archive, apply=True)
        for name in ("../file", ".analysis/../file", ".analysis/file:payload"):
            with self.assertRaises(ValueError):
                closeout.checked(self.root, name)
        self.scratch.with_name("link").hardlink_to(self.active)
        with self.assertRaises(ValueError):
            closeout.finish(self.root, self.run, self.archive, apply=True)


if __name__ == "__main__":
    unittest.main()
