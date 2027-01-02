#!/usr/bin/env python3
"""Tests of leave_out.py: matching, the counts of a probe run, the worklist. usage: python3 -I -m unittest tools/compat/test_leave_out.py"""
import pathlib, sys, unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import leave_out as lo

LISTED = frozenset(lo.digest(n) for n in ("examplemobs", "Example and Mobs", "ExMo"))


class LeaveOut(unittest.TestCase):
    def test_matching(self):
        for t in ("examplemobs", "ExampleMobs-1.12.2v1.0.jar", "Example and Mobs: Extra", "ex&mo", "a crash with Example and Mobs 1.0"):
            self.assertTrue(lo.is_out(t, listed=LISTED), t)
        for t in ("Example", "Mobs and Example", "examplemobsters", "Ex's Mo"):
            self.assertFalse(lo.is_out(t, listed=LISTED), t)
        self.assertEqual(lo.scrub("crash with Example and Mobs here", LISTED), "crash with a mod here")

    def test_mods_and_reports(self):
        data = {"mods": [{"name": "Example and Mobs"}, {"name": "Other", "notes": "needs examplemobs"}]}
        self.assertEqual(lo.clean(data, LISTED), {"mods": [{"name": "Other", "notes": "needs a mod"}]})
        data = {"reports": [{"issue": 1, "mod": "X", "reported_as": "ExampleMobs 1.0"}, {"issue": 2, "mod": "Y", "reported_as": "Y"}]}
        self.assertEqual([r["issue"] for r in lo.clean(data, LISTED)["reports"]], [2])

    def test_run_counts_follow_the_rows(self):
        run = {"mc": "1.12.2", "counts": {"links": 2, "gap_mod": 1}, "assets": {"checked": 3, "layerRefs": 5, "modsWithLayerProblems": 2},
               "mods": [["Example and Mobs", "1", "links", "", 2, 0, []], ["Other", "1", "links", "", 3, 0, []], ["Third", "1", "gap_mod", "x"]],
               "stubCounts": {"examplemobs": 4, "Other": 1}, "stubMembers": 5}
        got = lo.clean({"runs": [run]}, LISTED)["runs"][0]
        self.assertEqual((got["counts"], len(got["mods"]), got["stubMembers"]), ({"links": 1, "gap_mod": 1}, 2, 1))
        self.assertEqual(got["assets"], {"checked": 2, "layerRefs": 3, "modsWithLayerProblems": 1})

    def test_worklist(self):
        text = "kind\tmember\tmods\tsites\texample mods\texample sites\ns\tm\t2\t3\tExample and Mobs, Other\ta/examplemobs/B.c, d/E.f\ns\tn\t1\t1\tExample and Mobs\tg\n"
        self.assertEqual(lo.clean_worklist(text, LISTED), "kind\tmember\tmods\tsites\texample mods\texample sites\ns\tm\t1\t3\tOther\td/E.f\n")


if __name__ == "__main__":
    unittest.main()
