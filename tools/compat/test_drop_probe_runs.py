#!/usr/bin/env python3
"""run: python tools/compat/test_drop_probe_runs.py"""
import pathlib
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import drop_probe_runs as d  # noqa: E402


def run(mc, version, source="modrinth", date="2026-12-22"):
    return {"mc": mc, "version": version, "source": source, "date": date, "mods": [["A", "1", "links", ""]]}


class DropRuns(unittest.TestCase):
    def test_only_the_named_run_and_versions_go(self):
        old, bad, other, longer = run("1.12.2", "49"), run("1.12.2", "50"), run("1.6.4", "50"), run("1.12.2", "50.1")
        kept, drop = d.split_runs({"runs": [old, bad, other, longer]}, "50", {"1.12.2", "1.7.10"})
        self.assertEqual([bad], drop)
        self.assertEqual([old, other, longer], kept)

    def test_next_comparison_is_the_run_before_of_the_same_source(self):
        old, local = run("1.12.2", "49"), run("1.12.2", "49", "")
        self.assertIs(old, d.compared_with([local, old, run("1.6.4", "50")], run("1.12.2", "50")))
        self.assertIsNone(d.compared_with([local], run("1.12.2", "50")))

    def test_leftovers_are_probe_entries_of_that_run(self):
        e = lambda mc, src, v: {"name": "A", "mc": mc, "source": src, "notes": f"Automated check {v}: translates"}
        mods = {"mods": [e("1.12.2", "probe", "50"), e("1.12.2", "probe", "51"), e("1.12.2", "corpus", "50"), e("1.6.4", "probe", "50"), {"name": "B"}]}
        self.assertEqual([mods["mods"][0]], d.leftovers(mods, "50", {"1.12.2"}))


if __name__ == "__main__":
    unittest.main()
