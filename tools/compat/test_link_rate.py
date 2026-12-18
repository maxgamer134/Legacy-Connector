import os, sys, unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import link_rate_1192 as lr

DETAIL = """a.jar\trefs\t100
b.jar\trefs\t100
b.jar\tmethod\tnet/minecraft/world/level/Level.getLogicalHeight()I
c.jar\trefs\t100
c.jar\tclass\tcom/example/othermod/Api
d.jar\trefs\t100
d.jar\tmethod\tlegacyconnector/v1_17_1/world/StructureStart1171.getBoundingBox()Lnet/minecraft/world/level/levelgen/structure/BoundingBox;
e.jar\trefs\t100
e.jar\tclass\tnet/minecraft/class_1937
e.jar\tmethod\tnet/minecraft/class_1297.method_5773()V
e.jar\tmethod\tcom/example/Foo.bar(Lnet/minecraft/class_2338;)V
e.jar\tfield\tnet/minecraft/world/entity/Entity.field_6002:Lnet/minecraft/world/level/Level;
f.jar\trefs\t100
f.jar\tclass\tnet/fabricmc/api/ModInitializer
f.jar\tfield\torg/kylepitcock/legacyconnector/v1_16_5/Foo.bar:I
f.jar\tmethod\tnet/minecraft/world/level/Level.foo()V
"""


class ClassifyTest(unittest.TestCase):
    def test_groups(self):
        self.assertEqual(lr.classify("net/minecraft/world/level/Level.getLogicalHeight()I"), "mc")
        self.assertEqual(lr.classify("legacyconnector/v1_17_1/X.y()V"), "layer")
        self.assertEqual(lr.classify("org/kylepitcock/legacyconnector/v1_16_5/Foo.bar:I"), "layer")
        self.assertEqual(lr.classify("net/minecraft/class_1937"), "intermediary")
        self.assertEqual(lr.classify("com/example/Foo.bar(Lnet/minecraft/class_2338;)V"), "intermediary")
        self.assertEqual(lr.classify("net/minecraft/world/entity/Entity.field_6002:Lnet/minecraft/world/level/Level;"), "intermediary")
        self.assertEqual(lr.classify("net/fabricmc/api/ModInitializer"), "intermediary")
        self.assertEqual(lr.classify("com/example/othermod/Api"), "other")
        # an SRG id (1.16) is no intermediary name
        self.assertEqual(lr.classify("net/minecraft/entity/Entity.field_70170_p:Lnet/minecraft/world/World;"), "mc")
        self.assertEqual(lr.classify("[Lnet/minecraft/class_1799;"), "intermediary")

    def test_owner(self):
        self.assertEqual(lr.owner("a/B.c(Ld/E;)V"), "a/B")
        self.assertEqual(lr.owner("a/B.c:I"), "a/B")
        self.assertEqual(lr.owner("a/B$C"), "a/B$C")


class RateTest(unittest.TestCase):
    def test_new_counting(self):
        r = lr.rate_lines(DETAIL.splitlines(True))
        self.assertEqual(r["jars"], 6)
        # a and e link fully (e: only intermediary), c links but for other mods; b (mc), d (layer), f (mc + layer) do not link
        self.assertEqual(r["fully"], 2)
        self.assertEqual(r["links"], 3)
        self.assertEqual(r["otherOnly"], 1)
        self.assertEqual(r["layerJars"], 2)
        self.assertEqual(r["layerOnlyJars"], 1)
        self.assertEqual(r["intermediaryJars"], 2)
        self.assertEqual(r["intermediarySymbols"], 5)

    def test_legacy_counting(self):
        r = lr.rate_lines(DETAIL.splitlines(True), legacy=True)
        # old: d (layer) counted as other mods -> links; e (intermediary) counted as missing Minecraft
        self.assertEqual(r["fully"], 1)
        self.assertEqual(r["links"], 3)   # a, c, d
        self.assertNotIn("layerJars", r)


if __name__ == "__main__":
    unittest.main()
