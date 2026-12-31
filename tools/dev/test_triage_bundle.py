#!/usr/bin/env python3
"""Offline CLI tests for triage_bundle.py using synthetic reports."""
import subprocess
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path


SCRIPT = Path(__file__).with_name("triage_bundle.py")
STUB_HEADING = "call reached a stub or default return of the legacy API"
LEDGER = f"""Degraded behaviour: synthetic fixture
  mod-a
    {STUB_HEADING}: 2 distinct, 13 time(s)
      example/OldApi.first()V x4
      example/OldApi.second()V x9
    exception swallowed by the layer: 1 distinct, 50 time(s)
      unrelated failure x50
  mod-b
    {STUB_HEADING}: 1 distinct, 2 time(s)
      example/OtherApi.call()V x2
"""
SUMMARY = f"""Runtime diagnostics ledgers (per mod)
Degraded behaviour: synthetic fixture
  mod-a
    {STUB_HEADING}: 9 distinct, 900 time(s)
      example/OldApi.first()V x4
      ...(+8 more)
Runtime problems
  not a ledger owner
    {STUB_HEADING}: 1 distinct, 99 time(s)
      example/Unrelated.report()V x99
"""


STAGED = f"""Degraded behaviour: synthetic fixture
  mod-a
    {STUB_HEADING}: more than 200 distinct, 1030 time(s)
      example/OldApi.loading()V x1000: [playing 0, opening a world 1, loading 999]
          at example.Main.load(Main.java:1)
      example/OldApi.played(I)V x13: [playing 9, opening a world 0, loading 4]
          at example.Main.load(Main.java:2)
          first call while playing:
          at example.Tile.tick(Tile.java:3)
      ...(others, not kept: 17 time(s))
      ...(of the others, called while playing: 1)
      example/OldApi.late()V x12: [playing 12, other calls not kept]
          at example.Tile.tick(Tile.java:4)
  mod-b
    {STUB_HEADING}: 1 distinct, 5000 time(s)
      example/OtherApi.call()V x5000: [playing 3, opening a world 0, loading 4997]
    member missing in 1.21.1 answered by a stand-in (default / no-op / thrown): 1 distinct, 3 time(s)
      example.Soft.link()V x3: member missing in 1.21.1, no-op (the mod was built for 1.20.1) [playing 3, opening a world 0, loading 0]
"""


class TriageBundleTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.folder = Path(folder.name)

    def text_input(self, name, text):
        path = self.folder / name
        path.write_text(text, encoding="utf-8")
        return path

    def run_triage(self, path, *options):
        return subprocess.run([sys.executable, str(SCRIPT), str(path), *options],
                              check=True, capture_output=True, encoding="utf-8").stdout

    def test_stub_view_filters_and_sorts_by_count(self):
        path = self.text_input("legacyconnector-degraded.txt", LEDGER)
        out = self.run_triage(path, "--stubs-only")
        self.assertIn("mod-a: 13 listed hit(s)", out)
        self.assertIn("mod-b: 2 listed hit(s)", out)
        self.assertLess(out.index("mod-a"), out.index("mod-b"))
        self.assertLess(out.index("second()V x9"), out.index("first()V x4"))
        self.assertNotIn("unrelated failure", out)
        self.assertNotIn("mod-b", self.run_triage(path, "--stubs-only", "--top", "1"))

    def test_hits_while_playing_come_first(self):
        path = self.text_input("legacyconnector-degraded.txt", STAGED)
        out = self.run_triage(path, "--stubs-only")
        self.assertIn("  mod-a: 1025 listed hit(s), 21 while playing\n"
                      "    example/OldApi.late()V x12  (12 while playing; other calls not kept)\n"
                      "    example/OldApi.played(I)V x13  (9 while playing, 0 opening a world, 4 loading)\n"
                      "    example/OldApi.loading()V x1000  (0 while playing, 1 opening a world, 999 loading)\n"
                      "  mod-b: 5000 listed hit(s), 3 while playing\n", out)
        self.assertNotIn("Soft.link", out)

    def test_an_older_file_reads_as_before(self):
        path = self.text_input("legacyconnector-degraded.txt", LEDGER)
        self.assertEqual(self.run_triage(path, "--stubs-only"),
                         "RECORDED RUNTIME STUB HITS (synthesized APIs or legacy default returns)\n"
                         "  mod-a: 13 listed hit(s)\n    example/OldApi.second()V x9\n    example/OldApi.first()V x4\n"
                         "  mod-b: 2 listed hit(s)\n    example/OtherApi.call()V x2\n")

    def test_report_with_the_players_section_counts_each_hit_once(self):
        section = "Unfinished API called while playing (written now)\n  mod-a: 9 calls, 1 different\n    9 x OldApi.played(int)\n\n"
        path = self.text_input("legacyconnector-report.txt", section + "Runtime diagnostics ledgers (per mod)\n" + STAGED + "\nRuntime problems (now)\n")
        self.assertIn("mod-a: 1025 listed hit(s), 21 while playing", self.run_triage(path, "--stubs-only"))

    def test_bundle_prefers_full_ledger_over_summary(self):
        path = self.folder / "legacyconnector-bundle-test.zip"
        with zipfile.ZipFile(path, "w") as bundle:
            bundle.writestr("logs/legacyconnector-report.txt", SUMMARY)
            bundle.writestr("logs/legacyconnector-degraded.txt", LEDGER)
            bundle.writestr("legacyconnector-probe-test.txt", "probe details")
        out = self.run_triage(path, "--stubs-only")
        self.assertIn("mod-a: 13 listed hit(s)", out)
        self.assertNotIn("Report summary", out)
        self.assertNotIn("probe details", out)
        self.assertNotIn("Runtime problems", out)
        default = self.run_triage(path)
        self.assertIn("SUSPECTS", default)
        self.assertIn("[swallowed failure] unrelated failure x50", default)
        self.assertIn("RUNTIME PROBLEMS", default)
        self.assertIn("probe details", default)
        self.assertNotIn("RECORDED RUNTIME STUB HITS", default)

    def test_report_summary_counts_only_visible_stub_rows(self):
        path = self.text_input("legacyconnector-report.txt", SUMMARY)
        out = self.run_triage(path, "--stubs-only")
        self.assertIn("Report summary may omit entries", out)
        self.assertIn("mod-a: 4 listed hit(s)", out)
        self.assertNotIn("900", out)
        self.assertNotIn("Unrelated", out)

    def test_no_recorded_stub_hits_does_not_imply_no_calls(self):
        path = self.text_input("legacyconnector-degraded.txt", """Degraded behaviour: synthetic fixture
  mod-a
    member missing in 1.21.1: 1 distinct, 3 time(s)
      example/LinkOnly.call()V x3
""")
        out = self.run_triage(path, "--stubs-only")
        self.assertIn("This does not establish that no stubs were called.", out)
        self.assertNotIn("LinkOnly", out)


if __name__ == "__main__":
    unittest.main()