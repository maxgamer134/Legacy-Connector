#!/usr/bin/env python3
"""Tests of drive_report.py."""
import os
import tempfile
import unittest

import drive_report

LOG = """[12:00:00] [Server thread/INFO] [LegacyConnector/Drive/]: DRIVE START: 3 subjects of 2 mods (a, b), 6000 ticks
[12:00:01] [Server thread/INFO] [LegacyConnector/Drive/]: DRIVE block a:machine (2 left)
[12:00:01] [Server thread/WARN] [LegacyConnector/Drive/]: DRIVE FAILED a a:machine use with iron_ingot: java.lang.NullPointerException (x is null), at a.Tile.use:12, mod a.Tile.use:12, layer org.kylebeep.legacyconnector.Bridge.call:40
[12:00:02] [Server thread/INFO] [LegacyConnector/Drive/]: DRIVE DONE: 3 subjects driven, 0 not reached, 0 cut off, 1 different failures, 100 ticks
[12:00:02] [Server thread/INFO] [LegacyConnector/Drive/]: DRIVE FAILED a a:machine use with iron_ingot: java.lang.NullPointerException (x is null), at a.Tile.use:12, mod a.Tile.use:12, layer org.kylebeep.legacyconnector.Bridge.call:40 (x4)
[12:00:02] [Server thread/INFO] [LegacyConnector/Drive/]: DRIVE GAPS == a
[12:00:02] [Server thread/INFO] [LegacyConnector/Drive/]: DRIVE GAPS   GAP     a.Block.use: block used with an empty hand (a:machine) x2, it never ran
[12:00:02] [Server thread/INFO] [LegacyConnector/Drive/]: DRIVE GAPS   suspect a.Block.onPlace: block placed by a player (a:machine) x1, it never ran
"""
OTHER = LOG.replace("FAILED a ", "FAILED b ").replace("== a", "== b").replace("a.Tile", "b.Tile").replace("a.Block", "b.Thing").replace("a:machine", "b:press")


class DriveReportTest(unittest.TestCase):
    def test_no_effect_is_listed_by_kind_and_a_kind_that_flags_most_is_left_out(self):
        lines = ("DRIVE CHECK food: 1 of 5 flagged\nDRIVE NOEFFECT a a:apple food: eating or drinking it changed nothing\n"
                 "DRIVE CHECK tool: 3 of 4 flagged\nDRIVE NOEFFECT a a:pick tool: slow\n")
        runs = [("drive-mc1201", drive_report.parse(lines))]
        entries, wrong = drive_report.no_effect(runs)
        self.assertEqual(["food"], [e["key"][0] for e in entries])
        self.assertEqual(["tool"], wrong)
        text = drive_report.render(drive_report.rank(runs), silent=(entries, wrong))
        self.assertIn("== ran without effect", text)
        self.assertIn("a (1.20.1): a:apple", text)
        self.assertEqual({}, drive_report.parse(lines)["failures"])

    def test_a_failure_counts_once_with_the_count_of_the_end(self):
        parsed = drive_report.parse(LOG)
        self.assertEqual([("a", "a:machine", "use with iron_ingot")], list(parsed["failures"]))
        self.assertEqual(4, list(parsed["failures"].values())[0][3])
        self.assertIsNone(parsed["unfinished"])

    def test_the_same_cause_and_method_of_two_mods_is_one_entry(self):
        unfinished, failures, sure, suspect = drive_report.rank(
            [("drive-mc1201", drive_report.parse(LOG)), ("drive-mc1710", drive_report.parse(OTHER))])
        self.assertEqual([], unfinished)
        self.assertEqual(1, len(failures))
        self.assertEqual({"a", "b"}, {m for m, _ in failures[0]["mods"]})
        self.assertEqual(8, failures[0]["count"])
        self.assertEqual([("use", "block used with an empty hand")], [e["key"] for e in sure])
        self.assertEqual(2, len(sure[0]["mods"]))
        self.assertEqual(1, len(suspect))
        text = drive_report.render((unfinished, failures, sure, suspect))
        self.assertIn("b (1.7.10)", text)
        self.assertLess(text.index("== failures"), text.index("== sure gaps"))
        self.assertLess(text.index("== sure gaps"), text.index("== suspects"))

    def test_a_run_without_an_end_names_its_last_subject(self):
        parsed = drive_report.parse("\n".join(LOG.splitlines()[:2]))
        self.assertIn("block a:machine", parsed["unfinished"])

    def test_a_failure_the_last_report_did_not_have_comes_first(self):
        runs = [("drive-mc1201", drive_report.parse(LOG))]
        ranked = drive_report.rank(runs)
        first = drive_report.render(ranked, previous={"failures": {}})
        self.assertIn("1 failures are new", first)
        self.assertIn("== new failures since the last report", first)
        second = drive_report.render(ranked, previous=drive_report.state(ranked, runs))
        self.assertIn("0 failures are new", second)

    def test_a_cause_is_remembered_while_its_run_does_not_finish(self):
        runs = [("drive-mc1201", drive_report.parse(LOG))]
        known = drive_report.state(drive_report.rank(runs), runs)
        crashed = [("drive-mc1201", drive_report.parse(LOG.splitlines()[0]))]
        self.assertEqual(known, drive_report.state(drive_report.rank(crashed), crashed, known))
        fixed = [("drive-mc1201", drive_report.parse(LOG.splitlines()[0] + "\nDRIVE DONE: 1"))]
        self.assertEqual({}, drive_report.state(drive_report.rank(fixed), fixed, known)["failures"])

    def test_a_folder_of_artifacts_stands_for_its_runs(self):
        with tempfile.TemporaryDirectory() as folder:
            for name in ("suite-drive-mc1122", "suite-drive-mc1122-full-log", "suite-drive-mc1201"):
                os.mkdir(os.path.join(folder, name))
            for name in ("suite-drive-mc1122", "suite-drive-mc1201"):
                with open(os.path.join(folder, name, "log.txt"), "w") as f:
                    f.write(LOG)
            runs = [drive_report.read(r)[0] for r in drive_report.expand(folder)]
        self.assertEqual(["drive-mc1122", "drive-mc1201"], runs)

    def test_the_driver_s_own_failure(self):
        parsed = drive_report.parse("DRIVE FAILED: the chunks of the driver's area did not load in 120 s")
        self.assertIn("did not load", parsed["unfinished"])
        self.assertEqual({}, parsed["failures"])


if __name__ == "__main__":
    unittest.main()
