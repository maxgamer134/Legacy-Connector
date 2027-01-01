"""`tools/dev/verify.sh --list` at the shell entry point: a known suite whose jars are absent is reported (status `missing`, exit 0), a suite
that does not exist is an error (`unknown suite`, exit 2). Synthetic suite files and an empty jar root: nothing is downloaded, built or started."""
import os
import pathlib
import shutil
import subprocess
import tempfile
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[3]
FRAGMENT = "lc-synthetic-absent-jar"


def bash():
    # on Windows a plain "bash" may be WSL's
    if os.name == "nt":
        git = shutil.which("git")
        for up in pathlib.Path(git).resolve().parents if git else ():
            if (up / "bin" / "bash.exe").exists():
                return str(up / "bin" / "bash.exe")
    return shutil.which("bash")


@unittest.skipUnless(bash() and shutil.which("git"), "no bash")
class VerifyListTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.temp = pathlib.Path(temp.name)
        (self.temp / "suites").mkdir()
        (self.temp / "suites" / "known.txt").write_text("1.7.10 %s\n" % FRAGMENT, encoding="utf-8")

    def listing(self, *suites):
        env = {k: v for k, v in os.environ.items() if k not in ("SEARCH_EXTRA", "VERIFY_JAR_DIRS", "VERIFY_FAKE")}
        empty = (self.temp / "no-jars").as_posix()
        env.update(VERIFY_SUITES_DIR=(self.temp / "suites").as_posix(), JAR_ROOT=self.temp.as_posix(), ATM9_MODS=empty, ATM10_MODS=empty)
        if os.name != "nt":
            env.setdefault("PYTHON", "python3")
        return subprocess.run([bash(), "tools/dev/verify.sh", "--list", *suites], cwd=ROOT, env=env, capture_output=True, text=True,
                              encoding="utf-8", errors="replace", timeout=120)

    def rows(self, output):
        return [line.split()[:4] for line in output.splitlines() if FRAGMENT in line]

    def test_known_suite_with_missing_jars_is_listed_and_succeeds(self):
        run = self.listing("known")
        self.assertEqual(0, run.returncode, run.stderr)
        self.assertEqual([["known", "missing", "1.7.10", FRAGMENT]], self.rows(run.stdout), run.stdout + run.stderr)
        self.assertNotIn("unknown suite", run.stdout + run.stderr)

    def test_unknown_suite_is_an_error_and_lists_nothing(self):
        run = self.listing("nosuch")
        self.assertEqual(2, run.returncode, run.stderr)
        self.assertIn("unknown suite nosuch", run.stderr)
        self.assertEqual("", run.stdout.strip())

    def test_unknown_suite_fails_the_run_but_known_ones_are_still_listed(self):
        run = self.listing("known", "nosuch")
        self.assertEqual(2, run.returncode, run.stderr)
        self.assertIn("unknown suite nosuch", run.stderr)
        self.assertEqual([["known", "missing", "1.7.10", FRAGMENT]], self.rows(run.stdout), run.stdout + run.stderr)


if __name__ == "__main__":
    unittest.main()
