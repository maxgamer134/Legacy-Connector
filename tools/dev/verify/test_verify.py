import contextlib
import glob
import io
import json
import os
import shutil
import subprocess
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import verify

LOG = """[13Nov2026 13:25:50.000] [main/INFO] [LegacyConnector/]: Legacy mods loaded in 5123 ms (2 failed)
[13Nov2026 13:25:51.000] [main/INFO] [LegacyConnector/Content/]: Legacy content: 3 mods, 120 items, 85 blocks, 12 entity types, 4 spawn eggs
  thaumcraft   100 items    80 blocks    10 entities
[13Nov2026 13:25:52.000] [Server thread/INFO] [x]: 1.12.2 item placement: 70 of 80 placed (3 only while sneaking: [], failing: []
[13Nov2026 13:25:53.000] [Server thread/INFO] [x]: BLOCK SELF TEST: 85 placed, 80 still there after 60 ticks, 10 activated, 3 with problems
  foo: bar
[13Nov2026 13:25:54.000] [Server thread/INFO] [x]: ENTITY SELF TEST: 9 alive, 1 removed, 1 failed, 2 not spawned of 12 types
[13Nov2026 13:25:54.200] [Server thread/INFO] [x]: IN-PLACE BLOCKS: 217 placed, 86 with a block entity, 3 did not stay, 4 with problems
[13Nov2026 13:25:54.300] [Server thread/INFO] [x]: IN-PLACE ENTITIES: 6 types, 5 still there after 20 ticks, 1 with problems
[13Nov2026 13:25:54.515] [Server thread/INFO] [x]: SILENT FAILURE CHECKS: 6 passed, 1 failed
[13Nov2026 13:25:55.000] [Server thread/INFO] [LegacyConnector/Mixins/]: Legacy Connector mixins: 140 injectors applied, 2 not applied (plus 5 optional coremod hook injectors not applied, by design) (server started)
java.lang.VerifyError: bad
"""


class ParseTest(unittest.TestCase):
    def test_parse(self):
        with tempfile.TemporaryDirectory() as d:
            open(os.path.join(d, "crash-1.txt"), "w").close()
            m = verify.parse_log(LOG, d)
        self.assertEqual(m["mods_failed"], 2)
        self.assertEqual((m["blocks_placed"], m["blocks_ok"], m["blocks_problems"]), (85, 80, 3))
        self.assertEqual((m["entities_alive"], m["entities_failed"], m["entities_not_spawned"]), (9, 1, 2))
        self.assertEqual((m["inplace_blocks_placed"], m["inplace_blocks_problems"]), (217, 4))
        self.assertEqual((m["inplace_entities_alive"], m["inplace_entities_problems"]), (5, 1))
        self.assertEqual(m["silent_failed"], 1)
        self.assertEqual((m["mixins_applied"], m["mixins_not_applied"]), (140, 2))
        self.assertEqual((m["placement_placed"], m["placement_total"]), (70, 80))
        self.assertEqual((m["content_items"], m["content_blocks"], m["content_entities"]), (120, 85, 12))
        self.assertEqual((m["crash_reports"], m["verify_errors"], m["reached_selftest"]), (1, 1, 1))

    def test_no_selftest(self):
        m = verify.parse_log("nothing here", None)
        self.assertEqual(m["reached_selftest"], 0)
        self.assertNotIn("blocks_ok", m)


class FailureTest(unittest.TestCase):
    """Lines copied from real runs: a suite without a baseline must say what failed."""
    DISABLED = ("[21:23:55] [modloading-worker-0/ERROR] [Legacy Connector/]: === 3 legacy mod(s) failed to load and are disabled: Cloud Storage (preInit), "
                "MineFactoryReloaded|CompatForestry (construction), RedLogic (preInit). 1 legacy mod(s) partly loaded (their content is in the game, loading "
                "stopped in the phase shown): MineFactoryReloaded|CompatVanilla (init). ===\n")
    CONTAINED = ("[22:10:10] [x/ERROR] [LegacyConnector/LoadGuard/]: Legacy 1.20.1 mod blueprint cannot run here (SoftLinkException in its handler)\n"
                 "[22:10:27] [x/INFO] [LegacyConnector/Forge1201/]: Legacy 1.20.1 mods: 15 loaded, 1 failed\n")
    STAND = "[x/ERROR] [LegacyConnector/Registry/]: Legacy Connector: minecraft:item entry mod:%s could not be created on 1.21.1, a plain stand-in keeps its id\n"

    def test_failed_mod_names(self):
        m = verify.parse_log(self.DISABLED, None)
        self.assertEqual(m["failed_mods"], ["Cloud Storage (preInit)", "MineFactoryReloaded|CompatForestry (construction)", "RedLogic (preInit)"])
        self.assertEqual(m["partly_loaded_mods"], ["MineFactoryReloaded|CompatVanilla (init)"])
        m = verify.parse_log(self.CONTAINED, None)
        self.assertEqual((m["mods_failed_1201"], m["contained_mods_1201"]), (1, ["blueprint"]))

    def test_stand_ins_counted_once_each(self):
        m = verify.parse_log(self.STAND % "a" + self.STAND % "b" + self.STAND % "a", None)
        self.assertEqual(m["stand_ins"], 2)
        self.assertEqual(verify.compare({"stand_ins": 1, "reached_selftest": 1}, dict(m, reached_selftest=1))[0], "FAIL")

    def test_out_of_memory_fails_with_and_without_a_baseline(self):
        m = verify.parse_log("BLOCK SELF TEST\njava.lang.OutOfMemoryError: Java heap space\n", None)
        self.assertEqual(m["out_of_memory"], 1)
        self.assertEqual(verify.compare(None, m)[0], "FAIL")
        self.assertEqual(verify.compare({"reached_selftest": 1}, m)[0], "FAIL")
        self.assertEqual(verify.parse_log("fine", None)["out_of_memory"], 0)

    def test_update_refuses_a_run_out_of_memory(self):
        import contextlib
        import io
        import json
        with tempfile.TemporaryDirectory() as d:
            base, results = os.path.join(d, "b.json"), os.path.join(d, "r.json")
            with open(base, "w") as f:
                json.dump({}, f)
            with open(results, "w") as f:
                json.dump([{"suite": "s", "metrics": {"reached_selftest": 1, "out_of_memory": 1}}], f)
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(verify.main(["verify.py", "report", base, results, "--update"]), 1)
            with open(base) as f:
                self.assertEqual(json.load(f), {})

    JARS = ("  jar [ok] 1.14.4 a -> C:/m/A mod-1.0.jar\n  jar [ok] 1.12.2 Baubles -> C:/m/Baubles.jar   NOTE: passed over: x.jar\n"
            "  jar [ok] 1.4.7 tf -> C:/m/forest-1.0.zip\n  jar [ok] lib geckolib -> C:/m/geckolib.jar\n  jar [ok] 1.12.2 e -> C:/m/Engine.jar\n")

    def test_a_jar_the_layer_never_names_fails(self):
        log = ("[x] Legacy Connector: translated forest-1.0-unwrapped.jar (3 classes)\n[x] Legacy Connector skipped Engine.jar: engine mod\n"
               "SILENT FAILURE CHECKS: 1 passed, 0 failed\n")
        report = "ActuallyBaubles.jar  [1.12.2]\n"
        m = verify.parse_log(log, None, jars_text=self.JARS, report_text=report)
        self.assertEqual(m["not_located_jars"], ["A mod-1.0.jar", "Baubles.jar"])
        for base in (None, {"jars_not_located": 2, "reached_selftest": 1}):
            status, regs = verify.compare(base, m)
            self.assertEqual(status, "FAIL")
            self.assertIn("A mod-1.0.jar", regs[0])
        found = verify.parse_log(log, None, jars_text=self.JARS, report_text="A mod-1.0.jar  [1.14.4]\nBaubles.jar  [1.12.2]\n")
        self.assertEqual(found["jars_not_located"], 0)

    def test_an_api_only_archive_is_a_note_and_a_mod_stays_lost(self):
        import zipfile
        with tempfile.TemporaryDirectory() as d:
            def jar(name, entries):
                path = os.path.join(d, name).replace("\\", "/")
                with zipfile.ZipFile(path, "w") as z:
                    for entry, data in entries.items():
                        z.writestr(entry, data)
                return path

            paths = [jar("api.zip", {"com/x/api/Thing.java": "interface Thing {}"}),
                     jar("annotated.jar", {"com/x/api/Mod.class": b"Lcpw/mods/fml/common/Mod;"}),
                     jar("info.jar", {"com/x/api/A.class": b"", "mcmod.info": '[{"modid": "x"}]'}),
                     jar("plain.jar", {"com/x/Thing.class": b""}),
                     jar("resources.jar", {"assets/a.png": b""})]
            jars = "".join("  jar [ok] 1.6.4 f -> %s\n" % p for p in paths)
            m = verify.parse_log("SILENT FAILURE CHECKS: 1 passed, 0 failed", None, jars_text=jars, report_text="")
            self.assertEqual(m["api_only_jars"], ["api.zip"])
            self.assertEqual(m["not_located_jars"], ["annotated.jar", "info.jar", "plain.jar", "resources.jar"])
            table = verify.format_table([{"suite": "s", "status": "PASS", "metrics": m, "regressions": []}])
            self.assertIn("no mod in it (API only), not named by the layer: api.zip", table)

    def test_two_launches(self):
        ok = {"server_done": 1, "reached_selftest": 1}
        report = "a.jar  [1.15.2]\n  mod a -> a  (A 1)\n  mod b -> b  (B 1)\n"
        log = "Loading 2 legacy mod(s): [a [1.12.2], b [1.12.2]]\n"
        same = verify.launch_metrics([(ok, log, report), (ok, log + "[x] Legacy Connector: translated a.jar (3 classes, 0 JDK fixes) in 1 ms\n"
                                                           "[x] Legacy Connector: a.jar is translated again: the mod set changed\n", report)])
        self.assertEqual(same["launch_problems"], [])
        self.assertEqual(same["launch_notes"], ["launch 2: translated again: a.jar (the mod set changed)"])
        self.assertEqual(verify.compare(None, same)[0], "NEW")
        # the second launch no longer finds a jar
        lost = dict(ok, jars_not_located=1, not_located_jars=["a.jar"])
        m = verify.launch_metrics([(ok, log, report), (lost, "Loading 1 legacy mod(s): [b [1.12.2]]\n", "  mod b -> b  (B 1)\n")])
        status, regs = verify.compare(None, m)
        self.assertEqual(status, "FAIL")
        self.assertIn("launch 2: never named: a.jar", regs)
        self.assertIn("launch 2: other mods than launch 1: missing [a], new []", regs)
        # the first launch loses everything
        dead = verify.parse_log("Legacy Connector: legacy mod discovery failed\n", None)
        self.assertEqual(dead["discovery_failed"], 1)
        m = verify.launch_metrics([(dict(ok, **{"discovery_failed": 1}), "", ""), (ok, log, report)])
        self.assertIn("launch 1: legacy mod discovery failed", verify.compare(None, m)[1])

    def test_no_mod_is_a_problem_unless_the_suite_wants_none(self):
        ok = {"server_done": 1, "reached_selftest": 1}
        self.assertEqual(["launch 1: no legacy mod at all"], verify.launch_metrics([(ok, "", ""), (ok, "", "")])["launch_problems"])
        self.assertEqual([], verify.launch_metrics([(ok, "", ""), (ok, "", "")], "  no mods on purpose\n")["launch_problems"])

    def test_a_jar_left_in_mods_is_a_launch_problem(self):
        with tempfile.TemporaryDirectory() as d:
            os.makedirs(os.path.join(d, "1.12.2"))
            open(os.path.join(d, "1.12.2", "a.jar"), "w").close()
            jars = "  jar [ok] 1.12.2 a.jar -> C:/m/a.jar\n  jar [ok] 1.15.2 b.jar -> C:/m/b.jar\n"
            ok = {"server_done": 1, "reached_selftest": 1}
            m = verify.launch_metrics([(ok, "Loading 1 legacy mod(s): [a [1.12.2]]", "")], jars, d, "root")
            self.assertEqual(m["launch_problems"], ["not sorted into mods/1.15.2/: b.jar"])
            # a build for a neighbour of a supported release goes into the folder of that release
            m = verify.launch_metrics([(ok, "Loading 1 legacy mod(s): [a [1.12.2]]", "")], "  jar [ok] 1.12.1 a.jar -> C:/m/a.jar\n", d, "root")
            self.assertEqual(m["launch_problems"], [])

    def test_new_names_the_failures(self):
        m = verify.parse_log(self.DISABLED + "Legacy mods loaded in 5 ms (4 failed)\nSILENT FAILURE CHECKS: 1 passed, 0 failed\n" + self.STAND % "a", None)
        status, regs = verify.compare(None, m)
        table = verify.format_table([{"suite": "s", "status": status, "metrics": m, "regressions": regs}])
        self.assertEqual(status, "NEW")
        for part in ("s NEW: 4 legacy mod(s) failed: Cloud Storage (preInit)", "RedLogic", "partly loaded: MineFactoryReloaded|CompatVanilla",
                     "1 entries replaced by stand-ins"):
            self.assertIn(part, table)

    def test_gone_blocks_are_split_and_only_the_unexplained_ones_compared(self):
        m = verify.parse_log("BLOCK SELF TEST GONE: 77 fell, 1 flowed away, 2 without support, 3 without a reason: [a]\nSILENT FAILURE CHECKS: 1 passed, 0 failed", None)
        self.assertEqual((m["blocks_fell"], m["blocks_flowed"], m["blocks_unsupported"], m["blocks_lost"]), (77, 1, 2, 3))
        base = {"blocks_lost": 0, "blocks_fell": 0, "reached_selftest": 1}
        status, regs = verify.compare(base, m)
        self.assertEqual((status, regs), ("FAIL", ["blocks_lost: baseline 0, measured 3"]))

    def test_no_suite_slack_once_the_baseline_was_recorded_shielded(self):
        base = {"entities_alive": 19, "reached_selftest": 1}
        low = {"entities_alive": 16, "reached_selftest": 1}
        self.assertEqual(verify.compare(base, low, suite="smoke-small1122")[0], "PASS")
        self.assertEqual(verify.compare(dict(base, entity_hits_blocked=0), low, suite="smoke-small1122")[0], "FAIL")


class CompareTest(unittest.TestCase):
    BASE = {"mods_failed": 0, "blocks_ok": 100, "blocks_problems": 1, "reached_selftest": 1}

    def test_unstable_metric_is_not_compared(self):
        base = {"village_blocks": 685, "blocks_ok": 100, "reached_selftest": 1}
        self.assertEqual(verify.compare(base, {"village_blocks": 163, "blocks_ok": 100, "reached_selftest": 1}, {"village_blocks"})[0], "PASS")
        # only the named metric: another drop in the same suite still fails
        self.assertEqual(verify.compare(base, {"village_blocks": 163, "blocks_ok": 90, "reached_selftest": 1}, {"village_blocks"})[0], "FAIL")
        self.assertEqual(verify.compare(base, {"village_blocks": 163, "blocks_ok": 100, "reached_selftest": 1})[0], "FAIL")

    def test_villages_per_village_are_recorded_and_the_totals_compared(self):
        line = "[x] VILLAGE TEST SUMMARY: %d villages, %d legacy pieces, %d blocks of mods in them, 0 overlapping, 0 away from a street, 9 vanilla buildings\n"
        base = dict(verify.parse_log(line % (14, 87, 36)), reached_selftest=1)
        self.assertEqual((base["village_count"], base["village_pieces_per_village"], base["village_blocks_per_village"]), (14, 6.21, 2.57))
        # the same villages with a lower ratio by itself is no regression (its spread is not known), fewer pieces in all is one
        self.assertEqual(verify.compare(base, dict(base, village_pieces_per_village=5.0, village_blocks_per_village=1.0)), ("PASS", []))
        status, regs = verify.compare(base, dict(verify.parse_log(line % (14, 60, 36)), reached_selftest=1))
        self.assertEqual((status, regs), ("FAIL", ["village_pieces: baseline 87, measured 60"]))
        # no village at all: no ratio, and the totals report it
        none = verify.parse_log(line % (0, 0, 0))
        self.assertNotIn("village_pieces_per_village", none)
        self.assertEqual(verify.compare(base, dict(none, reached_selftest=1))[0], "FAIL")

    def test_expected_failure_is_that_mod_with_that_cause(self):
        import tempfile
        line = ("[x/ERROR] [LegacyConnector/Forge1201/]: Legacy 1.20.1 mods whose load-phase handlers threw (contained; not a missing API, so the mod keeps loading "
                "and may be incomplete): {%s}\n[x/INFO] [LegacyConnector/Forge1201/]: Legacy 1.20.1 mods: 4 loaded, %d failed\n")
        crow = "crow=construction: RuntimeException: Attempted to load class net/minecraft/client/Foo for invalid dist DEDICATED_SERVER"
        base = {"mods_failed_1201": 0, "mods_loaded_1201": 4, "reached_selftest": 1}
        with tempfile.TemporaryDirectory() as d:
            with open(os.path.join(d, "s.txt"), "w", encoding="utf-8") as f:
                f.write("# expected-failure: crow /class net\\/minecraft\\/client\\// - no such class on a server\n1.13.2 x\n")

            def run(body, failed):
                m = verify.without_expected_failures(dict(verify.parse_log(line % (body, failed), None), reached_selftest=1), "s", d)
                return m, verify.compare(base, m)[0]

            m, status = run(crow, 1)
            self.assertEqual((status, m["mods_failed_1201"], list(m["expected_failures"])), ("PASS", 0, ["crow"]))
            m, status = run(crow + ", other=common setup: NullPointerException: a=b, c", 2)
            self.assertEqual((status, m["mods_failed_1201"]), ("FAIL", 1))
            self.assertIn("other", verify.failures_note(m))
            self.assertNotIn("crow", verify.failures_note(m))
            for body, failed in (("crow=construction: NoSuchMethodError: x", 1), ("other=construction: X: net/minecraft/client/Foo", 1)):
                m, status = run(body, failed)
                self.assertEqual((status, m["expected_failures_absent"]), ("FAIL", ["crow"]))

            # a Fabric mod the server cannot have (client only)
            m = verify.without_expected_failures({"mods_failed_fabric": 2, "failed_mods_fabric": {"crow": "class net/minecraft/client/Foo", "other": "x"}}, "s", d)
            self.assertEqual((m["mods_failed_fabric"], list(m["failed_mods_fabric"])), (1, ["other"]))
            # not failing at all passes and is named, so the line gets removed
            m = verify.without_expected_failures(dict(base), "s", d)
            self.assertEqual((verify.compare(base, m)[0], m["expected_failures_absent"]), ("PASS", ["crow"]))
            # a suite without such a line is left alone
            self.assertIs(verify.without_expected_failures(base, "none", d), base)

    def test_unstable_marker_needs_a_reason(self):
        import tempfile
        with tempfile.TemporaryDirectory() as d:
            with open(os.path.join(d, "s.txt"), "w", encoding="utf-8") as f:
                f.write("# unstable: village_blocks \u2014 the mod rolls Math.random() per call\n# unstable: blocks_ok\n1.12.2 x\n")
            self.assertEqual(verify.unstable_metrics("s", d), {"village_blocks"})
            self.assertEqual(verify.unstable_metrics("missing", d), set())

    def test_pass(self):
        self.assertEqual(verify.compare(self.BASE, {"mods_failed": 0, "blocks_ok": 98, "blocks_problems": 1, "reached_selftest": 1})[0], "PASS")

    def test_bad_up(self):
        st, regs = verify.compare(self.BASE, {"mods_failed": 1, "blocks_ok": 100, "blocks_problems": 1, "reached_selftest": 1})
        self.assertEqual(st, "FAIL")
        self.assertIn("mods_failed", regs[0])

    def test_good_down_more_than_two_percent(self):
        self.assertEqual(verify.compare(self.BASE, {"blocks_ok": 97, "reached_selftest": 1})[0], "FAIL")

    def test_entities_alive_is_noisy(self):
        base = {"entities_alive": 100, "reached_selftest": 1}
        self.assertEqual(verify.compare(base, {"entities_alive": 92, "reached_selftest": 1})[0], "PASS")
        self.assertEqual(verify.compare(base, {"entities_alive": 85, "reached_selftest": 1})[0], "FAIL")

    def test_entities_alive_one_entity_slack(self):
        # a small suite: one entity killed by a neighbour's explosion is placement luck, two is a regression
        base = {"entities_alive": 3, "reached_selftest": 1}
        self.assertEqual(verify.compare(base, {"entities_alive": 2, "reached_selftest": 1})[0], "PASS")
        self.assertEqual(verify.compare(base, {"entities_alive": 1, "reached_selftest": 1})[0], "FAIL")

    def test_suite_slack_smoke_small1122(self):
        base = {"entities_alive": 19, "reached_selftest": 1}
        for alive, want in ((19, "PASS"), (18, "PASS"), (16, "PASS"), (15, "FAIL")):
            self.assertEqual(verify.compare(base, {"entities_alive": alive, "reached_selftest": 1}, (), "smoke-small1122")[0], want, alive)
        # other suites keep the global slack
        self.assertEqual(verify.compare(base, {"entities_alive": 16, "reached_selftest": 1}, (), "other")[0], "FAIL")

    def test_entities_alive_floor(self):
        # a measured floor replaces the relative tolerance: anything at or above it passes, below it fails
        base = {"entities_alive": 38, "entities_alive_min": 31, "reached_selftest": 1}
        self.assertEqual(verify.compare(base, {"entities_alive": 32, "reached_selftest": 1})[0], "PASS")
        self.assertEqual(verify.compare(base, {"entities_alive": 31, "reached_selftest": 1})[0], "PASS")
        st, regs = verify.compare(base, {"entities_alive": 30, "reached_selftest": 1})
        self.assertEqual(st, "FAIL")
        self.assertIn("floor 31", regs[0])

    def test_ledger_summary_parsed(self):
        m = verify.parse_log("[x] LEDGER SUMMARY: swallowed=2/40 stub_hit=12/3381 miss_name=300/9000 gen_dropped=1/17 shader=0/0; self-test probes 3\n")
        self.assertEqual((m["ledger_swallowed"], m["ledger_stub_hit"], m["ledger_miss_name"], m["ledger_gen_dropped"], m["selftest_probes"]), (2, 12, 300, 1, 3))

    def test_never_posted_from_the_degraded_file(self):
        log = "[21Dec2026 12:38:00.000] [main/INFO] [x]: start\n[x] LEDGER SUMMARY: event_never_posted=91/127 swallowed=0/0; self-test probes 0\n"
        deg = ("Degraded behaviour (written 2026-12-21T12:40:22): 9 distinct event(s) in 3 place(s)\n"
               "  Baubles\n    legacy event with subscribers that the layer never posted: 4 distinct, 4 time(s)\n"
               "      1.7.10-fml a.B x1: subscribed\n"
               "    swallowed failure: 2 distinct, 3 time(s)\n"
               "  quark\n    legacy event with subscribers that the layer never posted: 23 distinct, 24 time(s)\n")
        m = verify.parse_log(log, None, deg)
        self.assertEqual((m["ledger_event_never_posted_pairs"], m["ledger_event_never_posted"]), (27, 91))
        # a file left from an earlier run in the folder is not read
        self.assertNotIn("ledger_event_never_posted_pairs", verify.parse_log(log, None, deg.replace("12:40:22", "12:30:00")))
        # without a file only the summary's count is measured, as before
        self.assertNotIn("ledger_event_never_posted_pairs", verify.parse_log(log))
        # a run whose final file lists none is 0
        self.assertEqual(verify.parse_log(log, None, "Degraded behaviour (written 2026-12-21T12:40:22): 0 distinct event(s)\n")["ledger_event_never_posted_pairs"], 0)
        # --update stores the pairs and drops the summary count
        self.assertEqual(verify.baseline_entry(m), {k: v for k, v in m.items() if k != "ledger_event_never_posted"})

    def test_old_baseline_compares_the_summary_count(self):
        run = {"ledger_event_never_posted": 97, "ledger_event_never_posted_pairs": 81, "reached_selftest": 1}
        # an old baseline (summary count only) still compares the summary count, and ignores the pairs
        st, regs = verify.compare({"ledger_event_never_posted": 85, "reached_selftest": 1}, run)
        self.assertEqual(st, "FAIL")
        self.assertIn("ledger_event_never_posted: baseline 85, measured 97", regs)
        self.assertEqual(verify.compare({"ledger_event_never_posted": 97, "reached_selftest": 1}, run)[0], "PASS")
        # a new baseline (pairs only) compares the pairs, not the summary count
        self.assertEqual(verify.compare({"ledger_event_never_posted_pairs": 81, "reached_selftest": 1}, run)[0], "PASS")
        st, regs = verify.compare({"ledger_event_never_posted_pairs": 70, "reached_selftest": 1}, run)
        self.assertEqual(st, "FAIL")
        self.assertIn("ledger_event_never_posted_pairs", regs[0])

    def test_ledger_keys_compared_with_slack(self):
        base = {"ledger_swallowed": 2, "ledger_stub_hit": 100, "ledger_miss_name": 10, "reached_selftest": 1}
        self.assertEqual(verify.compare(base, {"ledger_swallowed": 4, "ledger_stub_hit": 105, "ledger_miss_name": 500, "reached_selftest": 1})[0], "PASS")
        st, regs = verify.compare(base, {"ledger_swallowed": 5, "ledger_stub_hit": 100, "reached_selftest": 1})
        self.assertEqual(st, "FAIL")
        self.assertIn("ledger_swallowed", regs[0])
        # a run without the summary line (an older build) is not compared
        self.assertEqual(verify.compare(base, {"reached_selftest": 1})[0], "PASS")

    def test_empty_dimensions_are_counted_over_both_lanes(self):
        m = verify.parse_log("[x]: DIMENSION SELF TEST: 1 of 3 mod dimensions generated, 1 void by the mod's own generator [a:void], 1 EMPTY [a:b (no level)]\n"
                             "[x]: 1.12.2 DIMENSION SELF TEST: 2 of 2 mod dimensions generated\n")
        self.assertEqual((m["dimensions_ok"], m["dimensions_total"], m["dimensions_empty"]), (3, 5, 1))
        self.assertNotIn("dimensions_ok", verify.parse_log("nothing"))

    def test_not_reached(self):
        self.assertEqual(verify.compare(self.BASE, {"reached_selftest": 0})[0], "FAIL")
        self.assertEqual(verify.compare(None, {"reached_selftest": 0})[0], "FAIL")

    def test_new(self):
        self.assertEqual(verify.compare(None, {"reached_selftest": 1})[0], "NEW")

    def test_fabric_mods(self):
        import tempfile
        import zipfile
        with tempfile.TemporaryDirectory() as d:
            jars = ""
            for name in ("tree-hollows", "dawn", "gone"):
                path = os.path.join(d, name + "-1.0.jar").replace("\\", "/")
                with zipfile.ZipFile(path, "w") as z:
                    z.writestr("fabric.mod.json", '{"id": "%s"}' % name)
                jars += "  jar [ok] fabric-1.20.1 %s-1.0.jar -> %s\n" % (name, path)
            m = verify.fabric_mods("x: Fabric 1.20.1 mods: 1 loaded, 1 failed; loaded [tree_hollows]; not loaded [dawn]\n", jars, {})
            self.assertEqual((1, 2), (m["mods_loaded_fabric"], m["mods_failed_fabric"]))
            self.assertEqual("not handed to Sinytra Connector", m["failed_mods_fabric"]["gone"])
            self.assertIn("gone", verify.failures_note(m))
            m = verify.fabric_mods("no such line", jars, {"tree-hollows": "java.lang.Error: boom"})
            self.assertEqual((0, 3), (m["mods_loaded_fabric"], m["mods_failed_fabric"]))
            self.assertEqual("java.lang.Error: boom", m["failed_mods_fabric"]["tree_hollows"])
            said = "[x] [Legacy Connector/]: Legacy Connector: gone-1.0.jar is not loaded: it needs Some Library, which no installed mod brings\n"
            m = verify.fabric_mods(said + "x: Fabric 1.20.1 mods: 2 loaded, 0 failed; loaded [dawn, tree_hollows]; not loaded []\n", jars, {})
            self.assertEqual((2, 0, 1), (m["mods_loaded_fabric"], m["mods_failed_fabric"], m["mods_left_out_fabric"]))
            self.assertIn("Some Library", m["left_out_mods_fabric"]["gone"])
            self.assertEqual("NEW", verify.compare(None, dict(m, reached_selftest=1))[0])
            self.assertIn("gone: it needs Some Library", verify.format_table([{"suite": "s", "status": "PASS", "metrics": m, "regressions": []}]))
        self.assertEqual({}, verify.fabric_mods("no Fabric mod", "  jar [ok] 1.20.1 a -> /x/a.jar\n", {}))

    def test_failed_mods_1201(self):
        log = "[x] Loading errors encountered:" + chr(10) + chr(9) + "- Mekanism (mekanism) has failed to load correctly" + chr(10) + chr(9) + "  java.lang.IncompatibleClassChangeError: boom" + chr(10) + chr(9) + "- Mod foo requires bar 0 or above" + chr(10) * 2 + chr(9) + "at x.y(Z.java)" + chr(10)
        m = verify.parse_log(log)
        self.assertEqual(m["mods_failed_1201"], 2)
        self.assertEqual(m["failed_mods_1201"]["mekanism"], "java.lang.IncompatibleClassChangeError: boom")
        self.assertIn("foo", m["failed_mods_1201"])
        self.assertEqual(verify.parse_log("Legacy 1.20.1 mods: 3 loaded, 0 failed")["mods_loaded_1201"], 3)


class ResumeTest(unittest.TestCase):
    def test_result_files_resume_and_collect(self):
        ok = {"suite": "a", "metrics": {"reached_selftest": 1}}
        with tempfile.TemporaryDirectory() as d:
            verify.write_result(d, "a", "run1", "rev1", ok)
            verify.write_result(d, "b", "run1", "rev1", {"suite": "b", "setup": "x"})
            verify.write_result(d, "c", "run1", "rev1", {"suite": "c", "metrics": {}, "note": "timed out after 900s"})
            verify.write_result(d, "e", "run2", "rev1", {"suite": "e", "metrics": {"reached_selftest": 1}})
            self.assertTrue(verify.reusable(d, "a", "run1", "rev1"))
            self.assertFalse(verify.reusable(d, "a", "run1", "rev2"))   # other revision
            self.assertFalse(verify.reusable(d, "a", "run2", "rev1"))   # other run
            self.assertFalse(verify.reusable(d, "b", "run1", "rev1"))   # SETUP runs again
            self.assertFalse(verify.reusable(d, "c", "run1", "rev1"))   # timeout runs again
            self.assertFalse(verify.reusable(d, "zz", "run1", "rev1"))
            self.assertEqual([r["suite"] for r in verify.collect(d, "run1", ["c", "a", "e"])], ["c", "a"])
            self.assertEqual(sorted(r["suite"] for r in verify.collect(d, "run1")), ["a", "b", "c"])
            with open(os.path.join(d, "verify-bad-result.json"), "w") as f:
                f.write("{half")
            self.assertEqual(len(verify.collect(d, "run1")), 3)

    def test_report_run(self):
        import contextlib
        import io
        with tempfile.TemporaryDirectory() as d:
            verify.write_result(d, "a", "r", "x", {"suite": "a", "metrics": {"reached_selftest": 1, "blocks_ok": 5}})
            base = os.path.join(d, "base.json")
            with open(base, "w") as f:
                f.write('{"a": {"reached_selftest": 1, "blocks_ok": 5}}')
            out = io.StringIO()
            with contextlib.redirect_stdout(out):
                rc = verify.main(["verify.py", "report", base, "--run", "r", "--dir", d])
            self.assertEqual(rc, 0)
            self.assertIn("PASS", out.getvalue())
            with contextlib.redirect_stderr(io.StringIO()):
                self.assertEqual(verify.main(["verify.py", "report", base, "--run", "nope", "--dir", d]), 2)


class SkippedTest(unittest.TestCase):
    def report(self, *results):
        with tempfile.TemporaryDirectory() as d:
            for name, value in (("base.json", {"a": {"reached_selftest": 1}}), ("results.json", results)):
                with open(os.path.join(d, name), "w", encoding="utf-8") as f:
                    json.dump(value, f)
            out = io.StringIO()
            with contextlib.redirect_stdout(out):
                code = verify.main(["verify.py", "report", os.path.join(d, "base.json"), os.path.join(d, "results.json")])
            return code, out.getvalue().splitlines()[-1]

    def test_a_suite_without_its_jar_is_no_pass(self):
        good, new, bad = ({"suite": n, "metrics": {"reached_selftest": r}} for n, r in (("a", 1), ("n", 1), ("f", 0)))
        skip = {"suite": "s", "skipped": "Foo"}
        self.assertEqual((0, "1 suite(s): 1 passed, 0 failed"), self.report(good))
        self.assertEqual((3, "2 suite(s): 1 passed, 0 failed, 1 SKIPPED, NOT TESTED: s"), self.report(good, skip))
        self.assertEqual((1, "2 suite(s): 0 passed, 1 failed, 1 SKIPPED, NOT TESTED: s"), self.report(skip, bad))
        self.assertEqual((0, "2 suite(s): 1 passed, 0 failed, 1 without a baseline (nothing compared)"), self.report(good, new))


class OwnChecksTest(unittest.TestCase):
    SUITE = "# expect: content_items == 21\n# expect-log: handler (?=.*ready)\n# reject-log: [1-9] error\n1.6.4 A\n"

    def test_checks_of_the_suite_file(self):
        good = {"content_items": 21}
        self.assertEqual([], verify.own_checks(self.SUITE, good, "handler A ready 0 error"))
        self.assertIn("content_items == 21 (measured 20)", verify.own_checks(self.SUITE, {"content_items": 20}, "handler A ready")[0])
        self.assertIn("no log line matches handler", verify.own_checks(self.SUITE, good, "nothing")[0])
        self.assertIn("log has [1-9] error", verify.own_checks(self.SUITE, good, "handler ready 3 error")[0])
        self.assertEqual([], verify.own_checks("1.6.4 A\n", {}, ""), "a suite without checks")

    def test_a_suite_with_a_script(self):
        suite = "# script: a 200 20\n# expect-log: DONE\n# reject-log: STUCK\n"
        self.assertEqual([], verify.own_checks(suite, {}, "x"), "the script did not run: what it should print is not judged")
        self.assertIn("(a 200 20)", verify.script_note(suite, "x"))
        self.assertIn("log has STUCK", verify.own_checks(suite, {}, "world STUCK at 1 of 289")[0], "a refused line counts whoever printed it")
        ran = "[Server thread/INFO] SERVERSCRIPT: "
        self.assertIn("no log line matches DONE", verify.own_checks(suite, {}, ran + "started")[0])
        self.assertEqual(([], ""), (verify.own_checks(suite, {}, ran + "DONE"), verify.script_note(suite, ran + "DONE")))
        self.assertEqual("", verify.script_note("# reject-log: STUCK\n", "x"), "no script")
        own = "[14:00:44] [Server thread/INFO] [LegacyConnector/ServerTickScript/]: WORLD "  # a script that prints through `log` itself
        self.assertEqual(([], ""), (verify.own_checks(suite, {}, own + "DONE"), verify.script_note(suite, own + "DONE")))
        self.assertIn("no log line matches DONE", verify.own_checks(suite, {}, own + "of overworld")[0])

    def test_verify_sh_fails_a_run_with_a_refused_line(self):
        """Through verify.sh itself, in a copy of its files: it writes its results into the checkout it lies in."""
        import ci_suite
        with tempfile.TemporaryDirectory() as d:
            here = os.path.dirname(os.path.abspath(__file__))
            dev, logs, suites = (os.path.join(d, *n) for n in (("tools", "dev"), ("logs",), ("suites",)))
            shutil.copytree(here, os.path.join(dev, "verify"), ignore=shutil.ignore_patterns("scenarios", "suites", "jars", "shaderpacks", "__pycache__", "test_*"))
            for path in glob.glob(os.path.join(os.path.dirname(here), "*.py")) + [os.path.join(os.path.dirname(here), "verify.sh")]:
                shutil.copy(path, dev)
            os.makedirs(logs)
            os.makedirs(suites)
            for name, said in (("stuck", "WORLD FINGERPRINT STUCK"), ("notrun", "nothing"), ("ran", "[LegacyConnector/ServerTickScript/]: DONE")):
                with open(os.path.join(suites, name + ".txt"), "w", encoding="utf-8") as f:
                    f.write("# script: world 200 20\n# expect-log: DONE\n# reject-log: FINGERPRINT STUCK\n1.7.10 A\n")
                with open(os.path.join(logs, name + ".log"), "w", encoding="utf-8") as f:
                    f.write(LOG.replace("java.lang.VerifyError: bad\n", "") + "[13Nov2026 13:25:56.000] [Server thread/INFO] [x]: " + said + "\n")
            env = dict(os.environ, VERIFY_FAKE=logs.replace("\\", "/"), VERIFY_SUITES_DIR=suites.replace("\\", "/"), JAR_ROOT=d.replace("\\", "/"),
                       PYTHON=sys.executable.replace("\\", "/"), VERIFY_OWN_CHECKS="1")
            for name, code, update in (("stuck", 1, []), ("notrun", 3, []), ("notrun", 3, ["--update"]), ("ran", 0, [])):
                run = subprocess.run([ci_suite.owed_checks.bash(), os.path.join(dev, "verify.sh").replace("\\", "/"), *update, name], env=env, capture_output=True, text=True,
                                     encoding="utf-8", errors="replace", timeout=120)
                self.assertEqual(code, run.returncode, run.stdout + run.stderr)
                self.assertEqual(name == "stuck", "log has FINGERPRINT STUCK" in run.stdout, run.stdout)
                self.assertEqual(name != "ran", "its script did not run (world 200 20)" in run.stdout, run.stdout)
                self.assertEqual(name == "notrun", "SKIPPED, NOT TESTED: notrun" in run.stdout, run.stdout)
                self.assertNotIn("notrun", verify.load(os.path.join(dev, "verify", "baseline.json"), {}))

    def test_a_failed_check_fails_a_suite_without_a_baseline(self):
        with tempfile.TemporaryDirectory() as d:
            suite, metrics, log = (os.path.join(d, n) for n in ("s.txt", "m.json", "l.log"))
            for path, text in ((suite, self.SUITE), (metrics, '{"content_items": 0, "reached_selftest": 1}'), (log, "handler ready")):
                with open(path, "w", encoding="utf-8") as f:
                    f.write(text)
            self.assertEqual(0, verify.main(["verify.py", "own-checks", suite, metrics, log, os.path.join(d, "none.txt")]))
            self.assertEqual("FAIL", verify.compare(None, verify.load(metrics, {}))[0])


if __name__ == "__main__":
    unittest.main()
