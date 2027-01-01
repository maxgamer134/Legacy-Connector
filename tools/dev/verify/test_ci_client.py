"""python -m unittest test_ci_client (in tools/dev/verify): the client pilot's verdict and pins, without a download, Gradle or a game."""
import contextlib
import io
import json
import os
import re
import shlex
import socket
import sys
import tempfile
import unittest
from unittest import mock
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import ci_client  # noqa: E402
import client  # noqa: E402
import closed_web  # noqa: E402

TEXT = "mods: 1.7.10 Foo\ncmd /time set day\nexpect ^a$ :: 'a'\nshot x\nexpect ^b$ :: 'b'\n"
SC = client.parse_scenario("s", TEXT)
SEEN = "=== scenario s\n--- steps of s\n  expect line 3 -> a\n  expect line 5 -> b\n"


def bad(code=0, output=SEEN, results="s                      PASS\n", log="x", crashes=(), sc=SC):
    out = ci_client.judge("s", sc, code, output, results, log)[0]
    return out + ci_client.client_problems(code, [out], list(crashes))


class Judge(unittest.TestCase):
    def test_a_pass(self):
        self.assertEqual([], bad())

    def test_never_a_pass(self):
        for case in (dict(code=None), dict(code=1), dict(results=""), dict(results="s   SKIP missing: Foo\n"), dict(results="s   FAIL step\n"), dict(results="s2  PASS\n"),
                     dict(output=""), dict(output="--- steps of s\n  expect line 3 -> a\n"), dict(output=SEEN.replace("of s", "of other")), dict(log=""), dict(crashes=["boom"]),
                     dict(sc=client.parse_scenario("s", "mods: 1.7.10 Foo\nshot x\n"))):
            self.assertTrue(bad(**case), case)


    def test_the_last_run_of_a_scenario_counts(self):
        again = "--- steps of a\n  expect line 3 -> x\n--- steps of s\n  expect line 3 -> a\n--- steps of s\n  expect line 5 -> b\n"
        self.assertEqual(["expect line 3 got no matching answer"], bad(output=again))


class Plan(unittest.TestCase):
    def test_names_and_groups(self):
        self.assertEqual((ci_client.group("default"), []), ci_client.chosen(""))
        self.assertEqual((["thermal1201", "lootr1165-lid"], []), ci_client.chosen("thermal1201, lootr1165-lid\nthermal1201"))
        self.assertEqual((ci_client.known(), []), ci_client.chosen("all"))
        self.assertIn("thermal1201", ci_client.chosen("1.20.1")[0])
        self.assertNotIn("lootr1165-lid", ci_client.chosen("1.20.1")[0])
        for word in ("nosuch", "../thermal1201", "thermal1201;id", "$(id)", "default.txt", "-x", "1.99.1"):
            names, left = ci_client.chosen(word + " thermal1201")
            self.assertEqual((["thermal1201"], 1), (names, len(left)), word)
            self.assertIn("unknown scenario", left[0])
        with mock.patch.object(ci_client, "problems", lambda name, sc: [name + ": no expect line"] if name == "thermal1201" else []):
            self.assertEqual((["lootr1165-lid"], ["thermal1201: no expect line"]), ci_client.chosen("thermal1201 lootr1165-lid"))

    def test_one_client_holds_one_set_of_jars_and_one_world_type(self):
        for word in ci_client.GROUPS + ("1.20.1", "1.19.2", "1.18.2", "1.16.5", "1.12.2", "1.7.10"):
            self.assertLessEqual(len(ci_client.jobs(ci_client.chosen(word)[0])), ci_client.MAX_JOBS, word)
        plan = ci_client.jobs(ci_client.known())
        self.assertEqual(ci_client.known(), sorted(n for names in plan for n in names))
        for names in plan:
            self.assertLessEqual(len(names), ci_client.PER_CLIENT)
            self.assertEqual(1, len({(ci_client.load(n).world, str(ci_client.manifest(n)["jars"])) for n in names}), names)
            self.assertEqual([names], client.plan_units(names))   # client.py makes the same group of it

    def test_a_job_plays_a_few_clients_of_one_kind(self):
        plan = ci_client.jobs(ci_client.known())
        packed = ci_client.pack(plan)
        self.assertEqual(sorted(plan), sorted(names for job in packed for names in job))
        for job in packed:
            self.assertLessEqual(len(job), ci_client.PER_JOB)
            flat = [n for names in job for n in names]
            self.assertEqual(job, ci_client.jobs(flat))              # the job makes the same clients of its names
            self.assertEqual([job], ci_client.pack(ci_client.jobs(flat)))
            if len(job) > 1:
                self.assertEqual(1, len({ci_client.job_kind(names) for names in job}), job)
                self.assertFalse([n for n in flat if ci_client.load(n).original or ci_client.load(n).server is not None])
        with mock.patch.object(ci_client, "job_kind", lambda names: None if names[0] == "alone" else "a"):
            for count, sizes in ((1, [1]), (3, [3]), (4, [2, 2]), (7, [2, 2, 3])):
                self.assertEqual(sizes, [len(job) for job in ci_client.pack([[str(i)] for i in range(count)])])
            self.assertEqual([[["alone"]], [["b"], ["c"]]], ci_client.pack([["b"], ["alone"], ["c"]]))
        self.assertEqual([{"first": "a", "name": "a and 2 more", "scenarios": "a b c"}, {"first": "d", "name": "d", "scenarios": "d"}],
                         ci_client.matrix([[["a", "b"], ["c"]], [["d"]]])["include"])

    def play(self, plan, *answers, times=(0,) * 9):
        """(exit code, result.json, the time limits given) of run_all over clients that answer like this."""
        limits, left, clock = [], list(answers), iter(times)

        def one(names, scs, limit):
            limits.append(limit)
            answer = left.pop(0)
            if isinstance(answer, BaseException):
                raise answer
            return answer[0], [{"scenario": n, "status": "FAIL" if answer[1] else "PASS", "problems": answer[1], "expects": []} for n in names]
        with tempfile.TemporaryDirectory() as d, contextlib.redirect_stdout(io.StringIO()), mock.patch.dict(os.environ, GITHUB_STEP_SUMMARY=""), \
                mock.patch.multiple(ci_client, ROOT=d, OUT=os.path.join(d, "out")):
            code = ci_client.run_all(plan, dict.fromkeys(n for names in plan for n in names), one, lambda: next(clock))
            with open(os.path.join(d, "out", "result.json"), encoding="utf-8") as f:
                return code, json.load(f), limits

    def test_clients_follow_each_other_and_every_scenario_has_a_result(self):
        good, plan = ([], []), [["a", "b"], ["c"], ["d"]]
        code, result, limits = self.play(plan, good, good, good)
        self.assertEqual((0, "PASS", ["a", "b", "c", "d"], [ci_client.RUN_TIMEOUT] * 3), (code, result["status"], [r["scenario"] for r in result["scenarios"]], limits))
        for answers in ((([], ["x"]), good, good), (good, SystemExit("no jar"), good), (good, good, (["crash report"], []))):
            code, result, limits = self.play(plan, *answers)
            self.assertEqual((1, "FAIL", 3, 4), (code, result["status"], len(limits), len(result["scenarios"])))
        self.assertEqual(["d: crash report"], result["client"])

    def test_a_client_there_was_no_time_for_is_a_failure(self):
        good = ([], [])
        code, result, limits = self.play([["a"], ["b"], ["c"]], good, good, times=(0, 0, 3700, ci_client.JOB_TIMEOUT))
        self.assertEqual((1, [3600, 500]), (code, limits))
        self.assertEqual(["PASS", "PASS", "FAIL"], [r["status"] for r in result["scenarios"]])
        self.assertIn("not played", result["scenarios"][2]["problems"][0])

    def test_only_pictures_are_published(self):
        with tempfile.TemporaryDirectory() as d:
            for name, data in (("a b.png", b"\x89PNG\r\n\x1a\nx"), ("jar.png", b"PK\3\4"), ("latest.log", b"\x89PNG\r\n\x1a\n")):
                with open(os.path.join(d, name), "wb") as f:
                    f.write(data)
            self.assertEqual(1, ci_client.publish_shots("s", d, os.path.join(d, "out")))
            self.assertEqual(["s-a_b.png"], os.listdir(os.path.join(d, "out")))


class Heap(unittest.TestCase):
    def test_a_dump_becomes_text_and_is_deleted(self):
        sc = client.parse_scenario("a", "heap: x.Server x.Level\nexpect ^HELD 1$ :: gcClassHistogram")
        self.assertEqual(["x.Server", "x.Level"], sc.heap)
        with tempfile.TemporaryDirectory() as folder, tempfile.TemporaryDirectory() as dest:
            self.assertIsNone(ci_client.heap_paths("a", sc, folder, dest))
            dump = os.path.join(folder, client.HEAP_DUMP)
            with open(dump, "wb") as f:
                f.write(b"secret")
            with mock.patch.object(ci_client.subprocess, "run", return_value=mock.Mock(stdout=b"5 objects\nmore", returncode=0)) as ran:
                self.assertIn("5 objects", ci_client.heap_paths("a", sc, folder, dest))
            self.assertEqual(["x.Server", "x.Level"], ran.call_args[0][0][-2:])
            self.assertFalse(os.path.exists(dump))
            with open(os.path.join(dest, "heap-a.txt"), encoding="utf-8") as f:
                self.assertEqual("5 objects\nmore", f.read())

    def test_only_a_failed_count_is_dumped_and_only_for_ci(self):
        sc = client.parse_scenario("a", "heap: x.Server\nexpect ^1$ :: gcClassHistogram\nexpect ^1$ :: other")
        cl = mock.Mock()
        cl.send.return_value = "dumped"
        with tempfile.TemporaryDirectory() as folder, contextlib.redirect_stderr(io.StringIO()):
            with mock.patch.dict(os.environ, VERIFY_HEAP_DUMP=""):
                client.dump_heap(cl, sc, sc.steps[0], folder)
            with mock.patch.dict(os.environ, VERIFY_HEAP_DUMP="1"):
                client.dump_heap(cl, sc, sc.steps[1], folder)
                cl.send.assert_not_called()
                client.dump_heap(cl, sc, sc.steps[0], folder)
        cl.send.assert_called_once()

    def test_a_heap_header_takes_class_names_only(self):
        with self.assertRaises(client.ScenarioError):
            client.parse_scenario("a", "heap: x.Server; rm\ncmd /x")


class Pins(unittest.TestCase):
    def test_every_pinned_scenario_can_run_and_be_judged(self):
        self.assertIn("thermal1201", ci_client.known())
        for name in ci_client.known():
            with open(os.path.join(ci_client.SCENARIOS, name + ".txt"), encoding="utf-8") as f:
                self.assertEqual([], ci_client.problems(name, client.parse_scenario(name, f.read())))

    def test_an_expect_that_takes_a_failed_probe_is_refused(self):
        js = """(function(){var r="BOX";try{r+=" ok="+go();}catch(x){r+=" err "+x;}return r;})()"""
        steps = client.parse_scenario("s", "mods: 1.7.10 Foo\nexpect BOX .* :: %s\nexpect ^BOX ok=true :: %s\nexpect ^A :: 'A'\n" % (js, js)).steps
        self.assertEqual([True, False, False], [ci_client.takes_an_error(s) for s in steps])

    def test_client_py_takes_the_pinned_file_of_every_line(self):
        search = client.SEARCH
        try:
            for name in ci_client.known():
                with tempfile.TemporaryDirectory() as d, contextlib.redirect_stdout(io.StringIO()):
                    entries = ci_client.manifest(name)["jars"]
                    for e in entries:
                        os.makedirs(os.path.join(d, e["line"][0]), exist_ok=True)
                        with zipfile.ZipFile(os.path.join(d, e["line"][0], e["file"]), "w") as z:
                            z.writestr("fabric.mod.json" if e["line"][0].startswith("fabric-") else "a", "{}")
                    client.SEARCH = [d]
                    picked = [(ver, os.path.basename(path)) for ver, path in client.resolve(ci_client.load(name))[0]]
                want = {tuple(e["line"]): (e["line"][0], e["file"]) for e in entries}
                self.assertEqual([want[m] for m in ci_client.load(name).mods], picked, name)
        finally:
            client.SEARCH = search

    def test_a_property_reaches_the_game_and_keeps_the_client_alone(self):
        sc = client.parse_scenario("s", "mods: . a\nprop: legacyconnector.fabric1201=true\nwait 1\n")
        self.assertEqual("prop", client.solo_reason(sc))
        self.assertEqual("-Xss2m -Dlegacyconnector.fabric1201=true", client.with_props({"JAVA_TOOL_OPTIONS": "-Xss2m"}, sc.props)["JAVA_TOOL_OPTIONS"])
        for bad in ("java.home=x", "legacyconnector.a", "legacyconnector.a=b c", "legacyconnector.a=$(x)", "legacyconnector.a=../x"):
            with self.assertRaises(client.ScenarioError):
                client.parse_scenario("s", "prop: " + bad + "\nwait 1\n")

    def test_a_mod_may_be_left_one_host_of_the_web(self):
        sc = client.parse_scenario("s", "mods: . a\nweb: raw.example.org\nwait 1\n")
        self.assertEqual("raw.example.org", sc.web)
        self.assertIsNone(client.solo_reason(sc))  # shares a client with others of the same header (plan_units, jobs)
        for bad in ("", "*", "a b.c", "x|y.z", "*.example.org"):
            with self.assertRaises(client.ScenarioError):
                client.parse_scenario("s", "web: " + bad + "\nwait 1\n")

    def test_a_mod_that_asks_its_author_is_not_started_with_an_open_web(self):
        for head in ("", "prop: legacyconnector.a=b\n"):
            with self.assertRaises(client.ScenarioError):
                client.parse_scenario("s", "mods: 1.7.10 FiskHeroes-1.7.10-2.4.0\n" + head + "wait 1\n")
        self.assertEqual("none", client.parse_scenario("s", "mods: 1.7.10 FiskHeroes-1.7.10-2.4.0\nweb: none\nwait 1\n").web)

    def test_the_closed_web_refuses_and_writes_down(self):
        with tempfile.TemporaryDirectory() as d:
            gate = closed_web.ClosedWeb("raw.example.org", d, resolve=lambda h: (h, [], ["192.0.2.7"]))
            try:
                with socket.create_connection(("127.0.0.1", gate.port), 5) as c:
                    c.sendall(b"CONNECT shop.example.com:443 HTTP/1.1\r\nHost: shop.example.com\r\n\r\n")
                    self.assertIn(b" 403 ", c.recv(200))
                with open(gate.list) as f:
                    self.assertEqual("CONNECT shop.example.com:443\n", f.read())
                with open(gate.names) as f:
                    self.assertIn("192.0.2.7 raw.example.org\n", f.read())
                opts = shlex.split(client.with_props({}, gate.props())["JAVA_TOOL_OPTIONS"])
                self.assertIn("-Dhttp.nonProxyHosts=localhost|127.*|raw.example.org", opts)
                self.assertIn("-Dhttps.proxyPort=%d" % gate.port, opts)
                self.assertIn("-Djdk.net.hosts.file=" + gate.names.replace("\\", "/"), opts)
            finally:
                gate.close()

    def test_mods_of_the_oldest_versions_get_their_name_tables(self):
        self.assertEqual({"VERIFY_EXTRA": "-Pmappings125"}, ci_client.name_tables(ci_client.manifest("rp125-covers")))
        self.assertEqual({}, ci_client.name_tables(ci_client.manifest("redpower147-frame-chest")))

    def test_unknown_names_are_refused(self):
        for name in ("nosuch", "../thermal1201", "thermal1201;id", "$(id)", ""):
            err, sys.stderr = sys.stderr, open(os.devnull, "w")
            try:
                self.assertEqual(2, ci_client.main(["x", name]))
            finally:
                sys.stderr.close()
                sys.stderr = err

    def test_the_workflow_uploads_text_and_pictures_only_and_pastes_no_input(self):
        with open(os.path.join(ci_client.ROOT, ".github", "workflows", "client-scenario.yml"), encoding="utf-8") as f:
            text = f.read()
        self.assertEqual(["result.json", "report.md", "log.txt", "heap-*.txt", "shots/*.png"], re.findall(r"^ +(?:path: )?build/ci-client/(\S+)$", text, re.M))
        self.assertRegex(text, r"shots/\*\.png\n.*\n +retention-days: 3\n")
        # the one cache: the original servers as installed, saved before any mod jar is downloaded into the job
        self.assertEqual(["/restore@v4", "/save@v4"], re.findall(r"actions/cache(\S*)", text))
        self.assertEqual(["test-mods-ci/original-server"] * 2, re.findall(r"(?m)^ +path: (test-mods\S*)$", text))
        self.assertLess(text.index("actions/cache/save"), text.index("name: Make the original worlds"))
        self.assertNotRegex(text, r"(?m)^\s*(?:schedule|push|pull_request\w*):")
        # the one free text goes through the environment; the yes/no inputs only choose the machine and the steps, never part of a command
        uses = [line.strip() for line in text.splitlines() if "${{" in line and "inputs." in line]
        free = [u for u in uses if not re.match(r"(if|runs-on): \$\{\{ !?inputs\.(macos|screenshots)\b", u)]
        self.assertEqual(1, len(free), free)
        self.assertRegex(free[0], r"^[A-Z_]+: \$\{\{ inputs\.scenarios \}\}$")
        for run in re.findall(r"(?m)^ +run: (?:\|\n((?: {10}.*\n)+)|(.*))", text):
            self.assertNotIn("${{", "".join(run))


if __name__ == "__main__":
    unittest.main()
