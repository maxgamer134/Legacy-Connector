import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import owed_checks as owed

NOTE = """# worker x

## Server checks owed

Free words are ignored.

```checks
check: gone
suite: dep164e
expect: blocks_lost == 0
allow: blocks_ok
control: blocks_fell > 0

check: loads-a
jar: 1.12.2 mods/a-1.0.jar
expect: mods_failed == 0
reject-log: NoSuchMethodError

check: loads-b
jar: 1.7.10 mods/b-1.0.jar
expect-log: b is ready

check: other-a
jar: 1.12.2 mods/a-2.0.jar
expect-log: ready

check: counts
jar: 1.12.2 mods/c.jar
expect: blocks_ok >= 5

check: broken
jar: mods/d.jar
expect: lots of blocks
```

## Client checks owed

- not a server check
"""


class OwedChecksTest(unittest.TestCase):
    def parse(self, text):
        with tempfile.TemporaryDirectory() as d:
            path = os.path.join(d, "worker-x.md")
            with open(path, "w", encoding="utf-8") as f:
                f.write(text)
            return owed.parse_note(path)

    def test_parse_and_refuse(self):
        checks, problems = self.parse(NOTE)
        self.assertEqual([c["check"] for c in checks], ["gone", "loads-a", "loads-b", "other-a", "counts"])
        self.assertEqual([(p[0], p[1]) for p in problems], [("worker-x.md/broken", "NOT RUN")])

    def test_free_text_is_listed_and_none_is_not(self):
        self.assertEqual(self.parse("## Server checks owed\n\n- run the thing\n")[1][0][1], "MANUAL")
        self.assertEqual(self.parse("## Server checks owed\n\nNone.\n"), ([], []))

    def test_plan_shares_only_what_stays_valid(self):
        checks, _ = self.parse(NOTE)
        runs = owed.plan(checks)
        # a and b share a game; another build of a and a count expectation each need their own
        self.assertEqual([[c["check"] for c in r["checks"]] for r in runs], [["gone"], ["loads-a", "loads-b"], ["other-a"], ["counts"]])
        self.assertIn("1.7.10 b-1.0.jar", owed.suite_text(runs[1]))

    def test_search_folders_are_not_shared_between_repo_suites(self):
        checks, _ = self.parse("## Server checks owed\n\n```checks\ncheck: a\nsuite: one\nsearch: extra\n\ncheck: b\nsuite: two\n\n"
                               "check: c\nsuite: three\n```\n")
        self.assertEqual([[r["name"] for r in members] for _, members in owed.calls(owed.plan(checks))], [["one"], ["two", "three"]])

    def test_order_puts_checks_first_and_keeps_neighbouring_suites_together(self):
        checks, _ = self.parse("## Server checks owed\n\n```checks\ncheck: a\nsuite: one\n\ncheck: b\nsuite: two\norder: 1\n\n"
                               "check: c\ncommand: echo\norder: 2\n\ncheck: d\nsuite: three\n```\n")
        got = owed.stages(owed.plan(checks), [c for c in checks if "command" in c])
        self.assertEqual([(k, [r["name"] for r in u] if k == "suites" else u["check"]) for k, u in got],
                         [("suites", ["two"]), ("command", "c"), ("suites", ["one", "three"])])

    def test_evaluate(self):
        checks, _ = self.parse(NOTE)
        gone, a = checks[0], checks[1]
        m = {"blocks_lost": 0, "blocks_fell": 70}
        self.assertEqual(owed.evaluate(gone, m, "", ["blocks_ok: baseline 98, measured 21"]), ("PASS", ""))
        self.assertEqual(owed.evaluate(gone, m, "", ["out_of_memory: baseline 0, measured 1"])[0], "FAIL")
        self.assertEqual(owed.evaluate(gone, dict(m, blocks_fell=0), "", [])[0], "INVALID")
        self.assertEqual(owed.evaluate(gone, {"blocks_fell": 70}, "", [])[0], "FAIL")  # a metric that was not measured never passes
        self.assertEqual(owed.evaluate(a, {"mods_failed": 0}, "java.lang.NoSuchMethodError: x", [])[0], "FAIL")
        self.assertEqual(owed.evaluate(a, {"mods_failed": 0}, "fine", [])[0], "PASS")

    def test_the_reports_remark_on_absent_mods_is_no_error(self):
        check = {"reject-log": ["(VerifyError|NoClassDefFoundError)"]}
        remark = "  note: 1 method(s) use mods that are not installed; they throw NoClassDefFoundError if called\n"
        self.assertEqual("PASS", owed.evaluate(check, {}, "ready\n" + remark, [])[0])
        self.assertEqual("FAIL", owed.evaluate(check, {}, remark + "java.lang.NoClassDefFoundError: a/B\n", [])[0])
        self.assertEqual("FAIL", owed.evaluate(check, {}, "  note: a.B threw NoClassDefFoundError\n", [])[0])
        self.assertEqual("FAIL", owed.evaluate({"reject-log": ["use mods that are not installed"]}, {}, remark, [])[0])

    def test_the_remarks_are_the_loaders_own_texts(self):
        folder = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "loader", "src", "main", "java", "org", "kylebeep",
                              "legacyconnector", "loader", "transform")
        for name, before, words in (
                ("LegacyJarTransformer.java", "1", " method(s) use mods that are not installed; they throw NoClassDefFoundError if called"),
                ("LegacyJarTransformer.java", "2", " client class probe(s) (catch NoClassDefFoundError) now see the class as absent on this dedicated server"),
                ("Forge1201Transformer.java", "Mixin a.B calls a mixin class of another mod that is not installed (Mixin 0.8.7 of NeoForge fails on that, "
                 "Forge's 0.8.5 did not): 3", " call(s) throw NoClassDefFoundError when run")):
            with open(os.path.join(folder, name), encoding="utf-8") as f:
                self.assertIn('"' + words + '"', f.read())
            self.assertNotRegex(owed.without_remarks("  note: " + before + words + "\n"), "No[A-Z]")

    def test_failed_mods_of_a_run_with_in_place_mods_only(self):
        check = {"expect": ["mods_failed == 0"]}
        self.assertEqual(owed.evaluate(check, {"mods_loaded_1201": 6, "mods_failed_1201": 0}, "", []), ("PASS", ""))
        status, detail = owed.evaluate(check, {"mods_loaded_1201": 5, "mods_failed_1201": 1}, "", [])
        self.assertEqual((status, "mods_failed_1201 == 0 (measured 1)" in detail), ("FAIL", True))
        self.assertEqual(owed.evaluate(check, {"mods_loaded_1201": 0, "mods_failed_1201": 0}, "", [])[0], "FAIL")  # nothing loaded, nothing shown
        self.assertEqual(owed.evaluate(check, {"mods_failed": 1, "mods_loaded_1201": 6, "mods_failed_1201": 0}, "", [])[0], "FAIL")

    def test_a_failed_mod_fails_a_jar_check_that_expects_only_a_log_line(self):
        run = {"name": "owed-1", "repo": False, "checks": []}
        problems = owed.run_problems(run, {"reached_selftest": 1, "server_done": 1, "mods_failed": 1}, {}, ".")
        self.assertTrue(problems and problems[0].startswith("mods_failed"))

    def test_only_a_failure_in_a_shared_game_runs_again(self):
        def row(status, run):
            return {"check": {"check": "x"}, "run": run, "status": status, "detail": ""}
        shared = {"name": "owed-1", "repo": False, "checks": [1, 2]}
        failed = row("FAIL", shared)
        rows = [failed, row("PASS", shared), row("FAIL", {"name": "owed-2", "repo": False, "checks": [1]}),
                row("FAIL", {"name": "suite", "repo": True, "checks": [1, 2]}), row("FAIL", None)]  # None: a command check
        self.assertEqual(owed.shared_failures(rows), [failed])


if __name__ == "__main__":
    unittest.main()
