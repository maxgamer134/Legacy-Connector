"""check_tables.py, the lists it stands on, and the workflows that have to use them. No build, no network."""
import contextlib
import io
import pathlib
import re
import tempfile
import unittest
import zipfile

import check_tables

ROOT = pathlib.Path(__file__).resolve().parents[2]
WORKFLOWS = ROOT / ".github" / "workflows"


def downloads():
    rows = [l.split("\t") for l in (ROOT / "gradle/pinned-downloads.tsv").read_text(encoding="utf-8").splitlines() if l and not l.startswith("#")]
    return {r[1]: r[2] for r in rows if r[0] == "server"}, [r[1:] for r in rows if r[0] == "file"]


class CheckTables(unittest.TestCase):
    def run_on(self, leave_out=(), empty=(), log=None):
        with tempfile.TemporaryDirectory() as d:
            jar = pathlib.Path(d, "x.jar")
            with zipfile.ZipFile(jar, "w") as z:
                for t in check_tables.tables():
                    if t not in leave_out:
                        z.writestr(t, "" if t in empty else "a\tb\n")
            args = ["check_tables.py", str(jar)]
            if log is not None:
                pathlib.Path(d, "gradle.log").write_text(log, encoding="utf-8")
                args.append(str(pathlib.Path(d, "gradle.log")))
            err = io.StringIO()
            with contextlib.redirect_stderr(err), contextlib.redirect_stdout(io.StringIO()):
                return check_tables.main(args), err.getvalue()

    def test_complete(self):
        self.assertEqual(self.run_on(), (0, ""))

    def test_each_table_is_looked_for(self):
        for t in check_tables.tables():
            code, text = self.run_on([t])
            self.assertEqual(code, 1, t)
            self.assertIn(t + " is not in the jar", text)

    def test_every_missing_one_is_named_with_its_reason(self):
        a, b = "legacyconnector/mappings/1.4.5/neighbour.tsv", "legacyconnector/mappings/1.6.3/neighbour.tsv"
        log = ("> Task :loader:x\nWARNING: the Minecraft 1.4.5 name table is NOT in this build (1 file(s) the build needs could not be downloaded:\n"
               "  forge-1.4.5-src.zip (forge145): example.org: answer 404 (asked 4 times)\nRun the build again.)\n\n> Task :y\n")
        code, text = self.run_on([a], [b], log)
        self.assertEqual(code, 1)
        self.assertIn(a + " is not in the jar; 1 file(s)", text)
        self.assertIn("example.org: answer 404", text)
        self.assertIn(b + " is empty", text)

    def test_no_jar(self):
        with contextlib.redirect_stderr(io.StringIO()):
            self.assertEqual(check_tables.main(["check_tables.py", "no-such.jar"]), 2)


class Lists(unittest.TestCase):
    def test_the_older_versions(self):
        old = {t.split("/")[2] for t in check_tables.tables() if t.endswith(("/notch-to-147.tsv", "/neighbour.tsv"))}
        made = set(re.findall(r"\[version: '([\d.]+)'", (ROOT / "loader/build.gradle").read_text(encoding="utf-8"))) | {"1.2.5", "1.3.2"}
        self.assertEqual(old, made)
        self.assertEqual(len(old), 18)

    def test_downloads_are_pinned_and_asked_for(self):
        servers, files = downloads()
        build = (ROOT / "loader/build.gradle").read_text(encoding="utf-8") + (ROOT / "build.gradle").read_text(encoding="utf-8")
        self.assertEqual(len({f[0] for f in files}), len(files))
        for name, _, sha, where, path in files:
            self.assertRegex(sha, r"^[0-9a-f]{64}$")
            self.assertTrue(set(where.split(",")) <= set(servers), name)
            if name.startswith("mojang"):
                self.assertIn(path.split("/")[2], build, name)
            else:
                self.assertRegex(build, r"(pinned|pinned\.file)\('%s'" % name)
        asked = set(re.findall(r"pinned(?:\.file)?\('(\w+)'", build))
        self.assertEqual(asked - {f[0] for f in files}, set())

    def test_no_other_way_to_those_servers(self):
        servers, _ = downloads()
        for f in ("loader/build.gradle", "build.gradle"):
            text = (ROOT / f).read_text(encoding="utf-8")
            self.assertNotRegex(text, r"new URL\(", f)
            for name in ("forge", "ornithe", "babric", "glass"):
                self.assertNotIn(servers[name].rstrip("/"), text, f)


class Workflows(unittest.TestCase):
    def test_every_build_has_the_downloads_cache(self):
        for f in WORKFLOWS.glob("*.yml"):
            text = f.read_text(encoding="utf-8")
            self.assertEqual(text.count("gradle/actions/setup-gradle@"), text.count("uses: ./.github/actions/pinned-downloads"), f.name)

    def test_nothing_is_published_unchecked(self):
        for name, publishes in (("nightly.yml", "gh release delete nightly"), ("release.yml", 'gh release create "v'), ("publish.yml", "mc-publish@")):
            text = (WORKFLOWS / name).read_text(encoding="utf-8")
            self.assertLess(text.index("bundleJar"), text.index("check_tables.py"), name)
            self.assertLess(text.index("check_tables.py"), text.index(publishes), name)
            self.assertNotIn("allowMissingTables", text, name)


if __name__ == "__main__":
    unittest.main()
