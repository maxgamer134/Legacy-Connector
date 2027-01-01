#!/usr/bin/env python3
"""The tools that read logs/legacyconnector-report.txt give the same answer with and without what a played session adds to it."""
import pathlib
import re
import sys
import tempfile
import unittest

HERE = pathlib.Path(__file__).resolve().parent
sys.path[:0] = [str(HERE), str(HERE.parent / "survey")]
import corpus_client_1201
import corpus_run_1201
import issue_digest
import survey

SECTION = """Unfinished API called while playing (written 2026-12-31T12:00)
  Old mods use parts of old Minecraft and Forge that Legacy Connector has not finished.
  alpha: 14 calls, 2 different
    9 x World.dropFailedItem(int), and 4 x at other times; first from alpha.Tile.update(Tile.java:3)
    of the 2 unfinished members its jar refers to: 1 called while playing, 0 only at other times, 1 with no call seen
  The whole list is in logs/legacyconnector-degraded.txt.

"""
OLD = """Legacy Connector 1 legacy mod report - now
======

one.jar  [1.7.10, mcmod.info]
  mod alpha -> alpha  (Alpha 1.0)
  0 unresolved link(s) - every legacy API reference links
  Synthesized legacy APIs (link, but have no behaviour yet) [2]
    - legacyconnector.v1_7_10.a.World.dropFailedItem(I)V   <- alpha.Tile
    - legacyconnector.v1_7_10.a.World.other()V   <- alpha.Tile (+2 more)

Runtime diagnostics ledgers (swallowed failures)
none noted

Runtime problems (written now)
  problems alpha: missing_texture=2 total=2
total: 2 problem(s) in 1 mod(s)
"""
MARKED = OLD.replace("<- alpha.Tile\n", "<- alpha.Tile   [called while playing]\n").replace("(+2 more)", "(+2 more)   [no call seen]")
NEW = MARKED.replace("Runtime diagnostics ledgers", SECTION + "Runtime diagnostics ledgers")


class ReportReaders(unittest.TestCase):
    def both(self, read):
        with tempfile.TemporaryDirectory() as d:
            out = []
            for name, text in (("old", OLD), ("new", NEW)):
                f = pathlib.Path(d, name, "legacyconnector-report.txt")
                f.parent.mkdir()
                f.write_text(text, encoding="utf-8")
                out.append(read(f))
            return out

    def test_the_samples_differ(self):
        self.assertEqual(2, len(re.findall(r"\[(?:called|no call)", NEW)))
        self.assertIn(SECTION, NEW)

    def test_corpus_run(self):
        old, new = self.both(corpus_run_1201.report_blocks)
        self.assertEqual(old["one.jar"]["unresolved"], new["one.jar"]["unresolved"])
        # the member dropFailedItem of the section is no note of the last jar
        self.assertFalse([n for n in new["one.jar"]["notes"] if n.startswith("9 x")], new)
        self.assertEqual(old["__runtime__"], new["__runtime__"])

    def test_corpus_client(self):
        old, new = self.both(corpus_client_1201.runtime_problems)
        self.assertEqual({"missing_texture": 2, "total": 2}, new["alpha"]["counts"])
        self.assertEqual(old, new)

    def test_issue_digest(self):
        old, new = self.both(lambda f: issue_digest.analyze_report(str(f)))
        self.assertEqual(1, len(new["jars"]))
        self.assertEqual(issue_digest.section_counts(old["jars"][0]), issue_digest.section_counts(new["jars"][0]))
        self.assertEqual(issue_digest.render_report(old, {"unresolved": 5}), issue_digest.render_report(new, {"unresolved": 5}))

    def test_survey(self):
        old, new = self.both(survey.parse_report)
        self.assertTrue(old)
        self.assertEqual(old, new)


if __name__ == "__main__":
    unittest.main()
