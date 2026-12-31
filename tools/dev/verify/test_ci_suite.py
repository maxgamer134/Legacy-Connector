"""python -m unittest test_ci_suite (in tools/dev/verify): the suites on GitHub's runners, without downloads, Gradle or a server."""
import io
import os
import re
import sys
import tempfile
import unittest
from unittest import mock

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import ci_suite  # noqa: E402
import suite_jars  # noqa: E402

GOOD = {"server_done": 1, "reached_selftest": 1, "crash_reports": 0, "mods_failed": 0, "blocks_ok": 100}
SAVED = "[x] All dimensions are saved\n"
FULL = {"jars": [], "missing": []}
PART = {"jars": [], "missing": [{"line": ["1.7.10", "Foo"], "file": "Foo-1.jar", "why": "not on Modrinth"}]}


def verdict(metrics=GOOD, doc=FULL, exits=("0",), baseline=None, checks=(), log=SAVED, **entry):
    return ci_suite.judge("s", doc, dict({"metrics": metrics}, **entry), list(exits), baseline or {}, list(checks), log)


class Judge(unittest.TestCase):
    def test_a_good_run(self):
        self.assertEqual("PASS", verdict()[0])
        self.assertEqual("PASS", verdict(baseline={"s": GOOD})[0])

    def test_never_a_pass(self):
        for bad in (dict(exits=["1"]), dict(exits=["139"]), dict(exits=[]), dict(log=""), dict(note="timed out after 5s"), dict(metrics=dict(GOOD, crash_reports=1)),
                    dict(metrics=dict(GOOD, server_done=0)), dict(metrics=dict(GOOD, reached_selftest=0)), dict(metrics=dict(GOOD, launcher_fatal=1)),
                    dict(metrics=dict(GOOD, out_of_memory=1)), dict(metrics={}), dict(metrics=dict(GOOD, mods_failed=1)), dict(metrics=dict(GOOD, launches=2))):
            self.assertEqual("FAIL", verdict(**bad)[0], bad)
            if "mods_failed" not in str(bad) or not bad["metrics"].get("mods_failed"):
                self.assertEqual("FAIL", verdict(doc=PART, **bad)[0], bad)
        # a baseline that holds a crash does not allow one here
        self.assertEqual("FAIL", verdict(metrics=dict(GOOD, crash_reports=1), baseline={"s": dict(GOOD, crash_reports=1)})[0])
        self.assertEqual("FAIL", ci_suite.judge("s", FULL, None, ["0"], {}, [], SAVED)[0])
        self.assertEqual("FAIL", ci_suite.judge("s", FULL, {"skipped": "Foo"}, [], {}, [], SAVED)[0])

    def test_a_missing_jar_is_named_and_nothing_is_compared(self):
        base = {"s": dict(GOOD, blocks_ok=500)}
        self.assertEqual("FAIL", verdict(baseline=base)[0])
        status, problems, notes, _ = verdict(doc=PART, baseline=base)
        self.assertEqual(("NOT COMPARED", []), (status, problems))
        self.assertIn("Foo-1.jar", notes[0])

    def test_owed_checks(self):
        check = {"note": "n.md", "check": "c", "suite": "s", "expect-log": ["terrain ready"]}
        self.assertEqual("FAIL", verdict(checks=[check])[0])
        self.assertEqual("PASS", verdict(checks=[check], log=SAVED + "terrain ready\n")[0])
        self.assertEqual("NOT RUN", verdict(doc=PART, checks=[check])[3][0][2])


class Headers(unittest.TestCase):
    def test_a_check_answered_with_other_jars_and_the_suites_own(self):
        with tempfile.TemporaryDirectory() as d:
            note = os.path.join(d, "worker-n.md")
            with open(note, "w") as f:
                f.write("## Server checks owed\n\n```checks\ncheck: far\ncommand: run it\nexpect-log: DONE\nreject-log: BAD\n```\n")
            text = "# answers: worker-n / far\n# answers: worker-n / old\n# expect: blocks_ok > 0\n1.7.10 Foo\n"
            rows = verdict(checks=ci_suite.owed("s", FULL, [note], text), log=SAVED + "[1Jan 10:00] [Server thread/INFO] [x/]: SERVERSCRIPT: a\nDONE\n[1Jan 10:00] [x/INFO] [y/]: BAD\n")[3]
        # BAD stands in a line the check's command would not have printed
        self.assertEqual({"far": "PASS", "old": "NOT RUN", "the suite's own": "PASS"}, {r[1]: r[2] for r in rows})

    def test_every_script_line_names_a_script(self):
        for s in suite_jars.known():
            ci_suite.script_run(ci_suite.read(os.path.join(suite_jars.SUITES, s + ".txt")))
        self.assertTrue(ci_suite.script_run("# script: lib+mod-sweep-1122 200 100\n")[0])
        for bad in ("nosuch 1 1", "../lib 1 1", "lib", "lib 1 1;id"):
            with self.assertRaises(ValueError):
                ci_suite.script_run("# script: " + bad + "\n")


class Published(unittest.TestCase):
    def test_trim_keeps_the_threads_of_a_hang_whole(self):
        frame = "    at java.base@21/java.util.concurrent.F%d.block(F.java:1)\n"
        log = ("[20:00:00] [LegacyConnector-start-watchdog/WARN] [LegacyConnector/Problems/]: the server has not started; the threads below hold it up:\n"
               "  Server thread [WAITING]\n" + "".join(frame % i for i in range(40)) + "    at some.mod.Listener.reload(Listener.java:7)\n"
               "  Worker-Main-1 [RUNNABLE]\n    at other.mod.Loop.run(Loop.java:3)\n"
               "[20:00:01] [main/ERROR] [somemod/]: failed\njava.lang.RuntimeException: x\n" + "".join(frame % i for i in range(100, 140)))
        text = ci_suite.trim(log)
        for part in ("Server thread [WAITING]", "some.mod.Listener.reload", "Worker-Main-1 [RUNNABLE]", "other.mod.Loop.run", "F111.block"):
            self.assertIn(part, text)
        self.assertNotIn("F112.block", text)   # an exception's trace stays short

    def test_the_log_keeps_the_layers_lines_and_no_text_of_a_mod(self):
        frames = "".join("\tat mod.A.b(A.java:%d)\n" % i for i in range(40))
        text = ci_suite.trim("[22Dec2026 20:00:00.000] [main/INFO] [somemod/]: my recipes\n{\"secret\": \"file content\"}\n"
                                    "[22Dec2026 20:00:00.000] [main/INFO] [LegacyConnector/]: BLOCK SELF TEST: 1 placed\n"
                                    "[22Dec2026 20:00:00.000] [main/ERROR] [somemod/]: broken " + "x" * 900 + "\njava.lang.Error: boom\n" + frames)
        named = ci_suite.trim("[20:00:00] [Server thread/INFO] [LegacyConnector/BlockTest/]: BLOCK SELF TEST: 3 placed, 1 with problems\n  mod:coil: activation threw\n"
                              "[20:00:00] [main/INFO] [somemod/]: SELF TEST\n  mod:private\n")
        self.assertIn("mod:coil: activation threw", named)
        self.assertNotIn("mod:private", named)
        slow = ci_suite.trim("[20:00:00] [Server thread/WARN] [LegacyConnector/Stall/]: A report was asked for.\n      50% a.B.c\n  by mod: x 40%\n")
        self.assertIn("50% a.B.c", slow)
        self.assertIn("by mod: x 40%", slow)
        self.assertNotIn("recipes", text)
        self.assertNotIn("secret", text)
        self.assertIn("BLOCK SELF TEST", text)
        self.assertEqual(ci_suite.FRAMES, text.count("\tat "))
        self.assertLessEqual(max(map(len, text.splitlines())), ci_suite.LINE_CHARS)

    def test_the_log_shows_what_a_check_complains_about(self):
        log = ("[22Dec2026 20:00:00.000] [main/INFO] [somemod/]: " + "x" * 900 + " java.lang.NoClassDefFoundError: a/B\n" + "\tat mod.A.b(A.java:1)\n" * 9 + "{\"secret\": 1}\n"
               "[22Dec2026 20:00:00.000] [main/INFO] [somemod/]: BAD\n{\"secret\": 1}\n")
        self.assertNotIn("NoClassDefFoundError", ci_suite.trim(log))
        text = ci_suite.complaints(log, [{"reject-log": ["(VerifyError|NoClassDefFoundError)", "BAD$"]}, {"reject-log": ["never"]}, {}])
        self.assertIn("NoClassDefFoundError", text)
        self.assertIn("BAD", text)
        self.assertEqual(ci_suite.AFTER, text.count("\tat "))
        self.assertNotIn("secret", text)
        self.assertNotIn("never", text)
        self.assertLessEqual(max(map(len, text.splitlines())), ci_suite.LINE_CHARS)
        self.assertEqual("", ci_suite.complaints(log, [{"reject-log": ["never"]}]))

    def test_script_logs_keep_kubejs_own_lines_without_json(self):
        with tempfile.TemporaryDirectory() as run:
            self.assertEqual("", ci_suite.script_logs(run))
            os.makedirs(os.path.join(run, "logs", "kubejs"))
            with open(os.path.join(run, "logs", "kubejs", "server.txt"), "w", encoding="utf-8") as f:
                f.write("[01:09:42] [INFO ] Scripts loaded\n[01:09:43] [WARN] Failed to parse recipe a:b: {\"type\": \"x\"}\n  {\"content\": 1}\n")
                f.write("[01:09:44] [INFO] many\n" * 500)
            text = ci_suite.script_logs(run)
            self.assertIn("kubejs server.txt:\n[01:09:42] [INFO ] Scripts loaded\n[01:09:43] [WARN] Failed to parse recipe a:b: \n", text)
            self.assertNotIn("type", text)
            self.assertNotIn("content", text)
            self.assertIn("lines cut", text)
            self.assertLess(len(text.splitlines()), 210)

    def test_trim_keeps_a_failing_mixin_plugin(self):
        log = ("[LegacyConnector] mixin config plugin callback a.b.Plugin.onLoad threw java.lang.NoClassDefFoundError: x; skipped\n"
               "java.lang.NoClassDefFoundError: x\n\tat a.b.Plugin.onLoad(Plugin.java:1)\nwhat a mod prints\n")
        text = ci_suite.trim(log)
        self.assertIn("Plugin.onLoad threw", text)
        self.assertIn("at a.b.Plugin.onLoad(", text)
        self.assertNotIn("what a mod prints", text)

    def test_the_whole_logs_are_compressed(self):
        with tempfile.TemporaryDirectory() as d:
            ci_suite.keep_whole(d, {"latest.log": "a\nb\n", "game-output.log": ""})
            self.assertEqual(["latest.log.gz"], os.listdir(os.path.join(d, "full")))
            with ci_suite.gzip.open(os.path.join(d, "full", "latest.log.gz"), "rb") as f:
                self.assertEqual(b"a\nb\n", f.read())

    def test_the_workflow_uploads_three_text_files_and_pastes_no_input(self):
        with open(os.path.join(ci_suite.ROOT, ".github", "workflows", "suites.yml"), encoding="utf-8") as f:
            text = f.read()
        self.assertEqual(3, len(re.findall(r"^ +build/ci/\$\{\{ matrix\.suite \}\}/(?:metrics\.json|report\.md|log\.txt)$", text, re.M)))
        self.assertNotIn("actions/cache", text)
        # the whole log only of a failed suite, only compressed, only for a few days
        whole = text[text.index("- name: Upload the whole log of a failed suite"):text.index("\n  left-out:\n")]
        self.assertIn("if: failure()", whole)
        self.assertIn("path: build/ci/${{ matrix.suite }}/full/*.gz\n", whole)
        self.assertLessEqual(int(re.search(r"retention-days: (\d+)", whole).group(1)), 7)
        self.assertNotRegex(text, r"(?m)^\s*(?:schedule|push|pull_request\w*):")
        for run in re.findall(r"(?m)^ +run: (?:\|\n((?: {10}.*\n)+)|(.*))", text):
            self.assertNotIn("${{", "".join(run))


class Manifests(unittest.TestCase):
    def test_they_match_the_suites(self):
        self.assertEqual([], [p for s in suite_jars.known() for p in suite_jars.problems(s)])

    def test_the_default_suites_are_complete(self):
        for s in suite_jars.default_suites():
            self.assertEqual([], suite_jars.manifest(s)["missing"], s)

    def test_only_known_names_pass(self):
        self.assertEqual((["mc189", "mc194"], []), suite_jars.chosen(" mc189, mc194\nmc189 "))
        self.assertEqual((suite_jars.default_suites(), []), suite_jars.chosen(""))
        self.assertTrue(all(s.startswith("owed-") for s in suite_jars.chosen("owed")[0]))
        for bad in ("nosuch", "../mc189", "mc189;id", "$(id)", "mc189\"}", "-x", "default.txt"):
            names, left = suite_jars.chosen("mc194 " + bad + " mc189")
            self.assertEqual((["mc194", "mc189"], 1), (names, len(left)), bad)
            self.assertIn("unknown suite", left[0])
            self.assertNotRegex(left[0], r"[$\n\"|%]|::")

    def test_a_suite_that_cannot_run_costs_the_others_nothing(self):
        with mock.patch.object(suite_jars, "problems", lambda s: ["mc189: the suite file changed"] if s == "mc189" else []):
            self.assertEqual((["mc194"], ["mc189: the suite file changed"]), suite_jars.chosen("mc189 mc194"))
        self.assertIn("no manifest", suite_jars.chosen("tc4")[1][0])
        out = io.StringIO()
        with mock.patch.dict(os.environ, SUITES="nosuch"), mock.patch("sys.stdout", out), mock.patch("sys.stderr", io.StringIO()):
            self.assertEqual(0, suite_jars.main(["x", "matrix"]))
        self.assertEqual(['matrix={"suite": []}', "count=0", "left_out=nosuch: unknown suite"], out.getvalue().splitlines())

    def test_the_workflows_run_the_rest_and_fail_for_what_is_left_out(self):
        for name, job in (("suites.yml", "suite"), ("client-scenario.yml", "client")):
            with open(os.path.join(ci_suite.ROOT, ".github", "workflows", name), encoding="utf-8") as f:
                text = f.read()
            self.assertIn("\n  %s:\n" % job, text)
            self.assertIn("    needs: plan\n    if: needs.plan.outputs.count != '0'\n", text)
            last = text[text.index("\n  left-out:\n"):]
            self.assertIn("    needs: [plan, %s]\n    if: always() && needs.plan.outputs.left_out != ''\n" % job, last)
            self.assertTrue(last.rstrip().endswith("exit 1"))

    def test_another_file_is_refused(self):
        with tempfile.TemporaryDirectory() as d, mock.patch.object(suite_jars, "request", lambda url, data=None: io.BytesIO(b"other bytes")):
            with self.assertRaises(ValueError):
                suite_jars.fetch("mc189", d)
            self.assertEqual([], [f for _, _, files in os.walk(d) for f in files])

    def test_the_sources_and_no_other(self):
        sha = "ab" * 32
        old = {"line": ["1.3.1", "Timber"], "file": "[1.3.1] Timber.zip", "project": "mcarchive", "version": sha, "sha512": "0" * 128, "size": 1,
               "url": "https://b2.mcarchive.net/file/mcarchive/" + sha + "/%5B1.3.1%5D%20Timber.zip"}
        new = dict(old, project="p", version="v", url=suite_jars.CDN + "p/versions/v/t.zip")
        self.assertEqual([], suite_jars.bad_entries("s", {"jars": [old]}))
        self.assertEqual([], suite_jars.bad_entries("s", {"jars": [new]}))
        third = dict(old, project="curseforge", version="3051450", file="A b-1.0.jar", url="https://mediafilez.forgecdn.net/files/3051/450/A%20b-1.0.jar")
        self.assertEqual([], suite_jars.bad_entries("s", {"jars": [dict(third, line=["1.12.2", "A b"])]}))
        self.assertEqual("https://mediafilez.forgecdn.net/files/2283/7/x.jar", suite_jars.curse_url("2283007", "x.jar"))
        for entry, url in ((third, third["url"].replace("3051/450", "3051/451")), (third, third["url"].replace("mediafilez", "example")), (third, third["url"] + "?x"),
                           (third, old["url"]), (dict(third, version="../1"), third["url"]), (old, old["url"].replace("https:", "http:")), (old, old["url"].replace("b2.mcarchive.net", "b2.mcarchive.net.example.org")),
                           (old, old["url"].replace("b2.mcarchive.net", "example.org")), (old, old["url"].replace(sha, "cd" * 32)), (old, old["url"] + "?x"),
                           (old, "https://b2.mcarchive.net/file/other/" + sha + "/%5B1.3.1%5D%20Timber.zip"), (new, old["url"]), (old, new["url"]),
                           (new, "https://www.dropbox.com/s/x/Timber.zip?dl=1")):
            self.assertEqual(1, len(suite_jars.bad_entries("s", {"jars": [dict(entry, url=url)]})), url)

    def test_a_file_of_curseforge_counts_only_with_the_same_bytes(self):
        with tempfile.TemporaryDirectory() as d:
            path = os.path.join(d, "renamed.jar")
            with open(path, "wb") as f:
                f.write(b"the mod")
            sha1 = suite_jars.digest(path, "sha1")
            files = {sha1: ("3051450", "mod-1.0.jar")}
            with mock.patch.object(suite_jars, "request", lambda url, data=None: io.BytesIO(b"the mod")):
                entry = suite_jars.cursed(path, sha1, files)
                self.assertEqual(("mod-1.0.jar", "3051450", 7), (entry["file"], entry["version"], entry["size"]))
                self.assertTrue(suite_jars.known_source(entry))
                self.assertIsNone(suite_jars.cursed(path, "0" * 40, files))
            with mock.patch.object(suite_jars, "request", lambda url, data=None: io.BytesIO(b"another")):
                self.assertIsNone(suite_jars.cursed(path, sha1, files))

    def test_every_number_of_curseforge_can_be_an_address(self):
        for sha1, (number, name) in suite_jars.curse_files().items():
            self.assertRegex(sha1, r"^[0-9a-f]{40}$")
            self.assertRegex(number, r"^[1-9][0-9]{3,9}$")
            self.assertRegex(name, suite_jars.FILE)

    def test_a_release_counts_only_from_a_listed_owner_with_the_same_bytes(self):
        with tempfile.TemporaryDirectory() as d:
            path = os.path.join(d, "renamed.jar")
            with open(path, "wb") as f:
                f.write(b"the mod")
            sha256 = suite_jars.digest(path, "sha256")
            files = {sha256: ("GTNewHorizons/A-Mod/1.0-GTNH", "a+mod-1.0.jar")}
            with mock.patch.object(suite_jars, "request", lambda url, data=None: io.BytesIO(b"the mod")):
                entry = suite_jars.released(path, files)
                self.assertEqual("https://github.com/GTNewHorizons/A-Mod/releases/download/1.0-GTNH/a%2Bmod-1.0.jar", entry["url"])
                self.assertTrue(suite_jars.known_source(entry))
                self.assertIsNone(suite_jars.released(path, {}))
                self.assertIsNone(suite_jars.released(path, {sha256: ("Somebody/A-Mod/1.0-GTNH", "a+mod-1.0.jar")}))
            for change in ({"url": entry["url"] + "?x"}, {"url": entry["url"].replace("github.com", "github.com.example.org")}, {"url": entry["url"].replace("1.0-GTNH", "1.1-GTNH")},
                           {"version": "Somebody/A-Mod/1.0-GTNH", "url": entry["url"].replace("GTNewHorizons", "Somebody")}, {"version": "GTNewHorizons/../1.0-GTNH"},
                           {"version": "GTNewHorizons/A-Mod"}, {"sha256": "0"}, {"project": "curseforge"}):
                self.assertFalse(suite_jars.known_source(dict(entry, **change)), change)
            with mock.patch.object(suite_jars, "request", lambda url, data=None: io.BytesIO(b"another")):
                self.assertIsNone(suite_jars.released(path, files))

    def test_every_release_in_the_table_can_be_an_address(self):
        for sha256, (where, name) in suite_jars.release_files().items():
            self.assertRegex(sha256, r"^[0-9a-f]{64}$")
            self.assertIsNotNone(suite_jars.release_url(where, name), where)
            self.assertRegex(name, suite_jars.FILE)

    def test_a_name_inside_a_longer_word_is_another_mod(self):
        self.assertTrue(suite_jars.other_mod("Botania", "aiotbotania-1.14.4-1.1.1.jar"))
        for fragment, file in (("Botania", "Botania+r1.9-341.jar"), ("SecurityCraft", "[1.12.2] SecurityCraft v1.10.jar"), ("[1.12.2] SecurityCraft", "[1.12.2] SecurityCraft v1.jar"),
                               ("Swords_Mod_2.4.4", "More_Swords_Mod_2.4.4_For_1.5.2.jar"), ("botania", "AIOT-Botania-botania-1.jar"), ("Foo", "bar.jar")):
            self.assertFalse(suite_jars.other_mod(fragment, file), file)
        entry = {"line": ["1.14.4", "Botania"], "file": "aiotbotania.jar", "project": "p", "url": suite_jars.CDN + "p/versions/v/f.jar", "sha512": "0" * 128, "size": 1}
        self.assertEqual(1, len(suite_jars.bad_entries("s", {"jars": [entry]})))

    def test_the_suite_copy_names_the_exact_files(self):
        doc = {"jars": [{"line": ["1.7.10", "Foo"], "file": "Foo-1.7.10-2.jar"}], "missing": [{"line": ["1.7.10", "Bar"]}]}
        self.assertEqual("# launches: 2\n1.7.10 Foo-1.7.10-2.jar\n", ci_suite.suite_copy("# launches: 2\n1.7.10 Foo\n1.7.10 Bar\n", doc))


class LedgerTop(unittest.TestCase):
    def test_the_report_names_what_was_swallowed(self):
        log = "[x] LEDGER TOP swallowed 3x n: often|odd\r\n[x] LEDGER TOP swallowed 3x n: often|odd\n"
        top = ci_suite.ledger_top(log)
        self.assertEqual(["swallowed 3x n: often|odd"], top)
        self.assertIn("- swallowed 3x n: often odd", ci_suite.report("s", "PASS", [], [], [], {}, top))


if __name__ == "__main__":
    unittest.main()
