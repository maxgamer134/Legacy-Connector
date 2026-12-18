import os, sys, tempfile, unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import mixin_check_summary as ms

REPORT = """mixin triage: 3 jars
...
@JAR\ta.jar\t4\t10\t0\t0\t0\t0\t0\t0
@JAR\tb.jar\t2\t5\t2\t1\t0\t1\t0\t1
@JAR\tc.jar\t1\t3\t0\t0\t1\t0\t0\t0
@MISS\tb.jar\tInject\tnet/minecraft/world/entity/LivingEntity.livingTick\ttrue
@MISS\tb.jar\t@At\tnet/minecraft/world/level/Level.foo\tfalse\tresolves
@MISS\tc.jar\ttarget class\tnet/minecraft/world/level/ServerTickList\tfalse
"""


class SummaryTest(unittest.TestCase):
    def test_summary(self):
        with tempfile.TemporaryDirectory() as d:
            p = os.path.join(d, "r.txt")
            with open(p, "w", encoding="utf-8") as f:
                f.write(REPORT)
            r = ms.summarise(*ms.load(p))
            self.assertEqual(r["jarsWithMixins"], 3)
            self.assertEqual(r["mixinClasses"], 7)
            self.assertEqual(r["unresolved"], 3)
            self.assertEqual(r["refmapResolvable"], 1)
            self.assertEqual(r["jarsUnresolved"], 2)
            self.assertEqual(r["jarsClean"], 1)
            self.assertEqual(r["jarsOnlyRefmap"], 0)
            self.assertEqual(r["droppedClasses"], 1)
            self.assertEqual(r["mcpResolves"], 1)
            self.assertEqual(r["jarsOnlyMcp"], 0)
            self.assertEqual(r["byKind"]["Inject"], 1)
            md = ms.render([("A", r)], 5)
            self.assertIn("| Unresolved in 1.21.1 | 3 |", md)


if __name__ == "__main__":
    unittest.main()
