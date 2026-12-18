import json, os, sys, tempfile, unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gap_survey_rank as gr

DETAIL = """a.jar\trefs\t10
b.jar\trefs\t10
b.jar\tfield\tnet/minecraft/client/Options.renderDistance:I
b.jar\tfield\tnet/minecraft/client/Options.fov:D
c.jar\trefs\t10
c.jar\tfield\tnet/minecraft/client/Options.fov:D
c.jar\tclass\tnet/minecraft/world/level/ServerTickList
c.jar\tmethod\tnet/minecraft/world/level/chunk/ChunkGenerator.getBaseHeight(IILnet/minecraft/world/level/levelgen/Heightmap$Types;)I
d.jar\trefs\t10
d.jar\tmethod\tlegacyconnector/v1_17_1/world/StructureStart1171.foo()V
e.jar\trefs\t10
e.jar\tclass\tnet/minecraft/class_1937
e.jar\tclass\tcom/other/Lib
"""


class RankTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.path = os.path.join(self.tmp.name, "s.detail.tsv")
        with open(self.path, "w", encoding="utf-8") as f:
            f.write(DETAIL)

    def tearDown(self):
        self.tmp.cleanup()

    def test_analyse(self):
        r = gr.analyse(*gr.load(self.path))
        self.assertEqual(r["jars"], 5)
        self.assertEqual(r["blocked"], 3)          # b, c, d
        self.assertEqual(r["owners1"], 2)          # b (Options), d (the stand-in)
        self.assertEqual(r["owners3"], 3)
        self.assertEqual(r["distinct"], 5)
        self.assertEqual(r["intermediaryJars"], 1)
        self.assertEqual(len(r["ownJars"]["net/minecraft/client/Options"]), 2)
        self.assertEqual(sorted(r["sole"]["net/minecraft/client/Options"]), ["b.jar"])
        self.assertEqual(gr.area("net/minecraft/world/level/chunk/ChunkGenerator"), "World generation")
        self.assertEqual(gr.area("net/minecraft/world/level/ServerTickList"), "Level, chunk and server")
        self.assertEqual(gr.area("legacyconnector/v1_17_1/world/StructureStart1171"), "Layer stand-ins and facades")
        self.assertEqual(len(r["areaJars"]["Rendering and client"]), 2)

    def test_exclude_and_render(self):
        r = gr.analyse(*gr.load(self.path, {"d.jar"}))
        self.assertEqual(r["blocked"], 2)
        md = gr.render([("A", r), ("B", r)], 10)
        self.assertIn("| 2 / 2 | `net/minecraft/client/Options` | Rendering and client |", md)
        js = json.loads(gr.to_json([("A", r)], 5))
        self.assertEqual(js["A"]["blocked"], 2)


if __name__ == "__main__":
    unittest.main()
