import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest


class ReleaseNotesTest(unittest.TestCase):
    def git(self, *args):
        subprocess.run(["git", *args], cwd=self.root, check=True, stdout=subprocess.DEVNULL)

    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.client = self.root / "BingoReloadedCompanion/mc1.21.11"
        self.libs = self.client / "build/libs"
        self.libs.mkdir(parents=True)
        self.jar = "bingoreloadedcompanion-1.6-mc1.21.11.jar"
        (self.libs / self.jar).write_bytes(b"client")
        self.git("init", "-q")
        self.git("config", "user.name", "Test")
        self.git("config", "user.email", "test@example.org")
        self.git("config", "commit.gpgsign", "false")
        self.git("commit", "--allow-empty", "-m", "upstream")
        self.git("tag", "v1.5.0")
        props = self.client / "gradle.properties"
        props.write_text("  mod_version = 1.5\n")
        self.git("add", str(props))
        self.git("commit", "-m", "old client")
        self.git("tag", "v1.5")
        self.git("tag", "v1.5.1")  # Numeric tag with a mismatched client version.
        self.git("commit", "--allow-empty", "-m", "new feature")

    def notes(self):
        env = dict(os.environ, VERSION_TAG="v1.6", GITHUB_SERVER_URL="https://example.org",
                   GITHUB_REPOSITORY="example/client", GITHUB_WORKSPACE=str(self.root),
                   GITHUB_REF="refs/tags/v1.6", GITHUB_SHA="abc", LOADER_VERSION="1",
                   GITHUB_RUN_ID="1", GITHUB_STEP_SUMMARY=str(self.root / "summary"))
        subprocess.run([sys.executable, Path(__file__).with_name("companion_notes.py").resolve()],
                       cwd=self.client, env=env, check=True)
        return (self.client / "build/release.md").read_text()

    def test_only_previous_client_release_is_used(self):
        notes = self.notes()
        self.assertIn("/compare/v1.5...v1.6", notes)
        self.assertIn("- new feature", notes)
        self.assertNotIn("old client", notes)
