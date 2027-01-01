#!/usr/bin/env python3
"""python tools/compat/test_forward_gaps.py"""
import pathlib, sys, tempfile, unittest
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import forward_gaps as g


class ForwardGaps(unittest.TestCase):
    def test_a_call_the_linker_fits_itself_is_no_gap(self):
        self.assertTrue(g.adapts("(I)Z", "(I)V") is False)
        self.assertTrue(g.adapts("(I)V", "(I)Z"))          # the result is dropped
        self.assertTrue(g.adapts("(FF)V", "(DD)V"))        # wider numbers
        self.assertFalse(g.adapts("(DD)V", "(FF)V"))
        self.assertFalse(g.adapts("(I)V", "(II)V"))

    def test_the_chain_reads_the_stages_that_apply(self):
        with tempfile.TemporaryDirectory() as d:
            for v in ("1.11.2", "1.9-1.10", "1.8.9"):
                (pathlib.Path(d) / v).mkdir()
                (pathlib.Path(d) / v / "t.tsv").write_text(f"# note\n{v}\tx\n", encoding="utf-8")
            seen = lambda version: [r[0] for r in g.rows(version, "t.tsv", pathlib.Path(d))]
            self.assertEqual(["1.11.2"], seen("1.11.2"))
            self.assertEqual(["1.11.2", "1.9-1.10"], seen("1.10.2"))
            self.assertEqual(["1.11.2", "1.9-1.10", "1.8.9"], seen("1.8.9"))

    def test_the_chains_are_the_loaders(self):
        java = (g.ROOT / "loader/src/main/java/org/kylebeep/legacyconnector/loader/LegacyVersion.java").read_text(encoding="utf-8")
        for version, chain in g.CHAINS.items():
            for table in chain:
                self.assertIn(f'"{table}"', java, version)

    def test_the_index_tells_live_from_stub(self):
        with tempfile.TemporaryDirectory() as d:
            s = g.SHIM
            (pathlib.Path(d) / "shim-index.txt").write_text(f"C {s}net/minecraft/A java/lang/Object -\nM a ()V 1\n", encoding="utf-8")
            (pathlib.Path(d) / "shim-liveness.txt").write_text(f"M L {s}net/minecraft/A.a()V\nK x {s}net/minecraft/A.b()V\n", encoding="utf-8")
            supers, methods, _, live, stub = g.load_index(pathlib.Path(d))
            self.assertIn(("a", "()V"), methods["net/minecraft/A"])
            self.assertEqual({"net/minecraft/A.a()V"}, live)
            self.assertEqual({"net/minecraft/A.b()V"}, stub)


if __name__ == "__main__":
    unittest.main()
