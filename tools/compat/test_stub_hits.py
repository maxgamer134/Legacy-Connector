"""python tools/compat/test_stub_hits.py"""
import pathlib, sys, unittest

sys.path.insert(0, str(pathlib.Path(__file__).parent))
import stub_hits

LEDGER = """Degraded behaviour (written 2026-12-24T20:32:49): 3 distinct event(s) in 2 place(s)
  alpha
    call reached a stub or default return of the legacy API: 2 distinct, 9 time(s)
      net.minecraft.world.World.foo(I)V x8
          at alpha.Tick.run(Tick.java:3)
      net.minecraft.item.Item.bar()I x1: first call
    mixin not applied: 1 distinct, 1 time(s)
      other x5
  beta
    call reached a stub or default return of the legacy API: 1 distinct, 2 time(s)
      net.minecraft.world.World.foo(I)V x2
"""
LOG = "[12:00:00] [Server thread/INFO] [Synth/]: Legacy API net.minecraft.item.Item.bar()I is not implemented yet; using a default (1 distinct so far)\n"


class StubHits(unittest.TestCase):
    def test_ledger_sums_calls_per_mod_and_keeps_to_its_heading(self):
        got = stub_hits.read_ledger(LEDGER)
        self.assertEqual({"net.minecraft.world.World.foo(I)V": (10, {"alpha", "beta"}), "net.minecraft.item.Item.bar()I": (1, {"alpha"})}, got)

    def test_ledger_with_counts_per_stage(self):
        text = LEDGER.replace("foo(I)V x8", "foo(I)V x8: [playing 5, opening a world 0, loading 3]").replace("bar()I x1: first call", "bar()I x1: [playing 1, other calls not kept]")
        self.assertEqual(stub_hits.read_ledger(LEDGER), stub_hits.read_ledger(text))

    def test_more_runs_come_before_more_calls(self):
        rows = stub_hits.rank([("a", LEDGER), ("b", LOG)])
        self.assertEqual(["net.minecraft.item.Item.bar()I", "net.minecraft.world.World.foo(I)V"], [r[2] for r in rows])
        self.assertEqual((2, 1), rows[0][:2])


if __name__ == "__main__":
    unittest.main()
