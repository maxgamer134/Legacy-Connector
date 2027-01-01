"""python -m unittest tools/dev/test_check_former_enums.py: a class that replaces an enum is found on each of the three ways, an enum is not."""
import os, pathlib, sys, tempfile, unittest
from unittest import mock

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import check_former_enums as former

RES = "loader/src/main/resources/legacyconnector/"
CATEGORY = "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyCategory"
BY_HAND = "public final class %s { public static %s[] values() { return null; } public int ordinal() { return 0; } }"


class FormerEnums(unittest.TestCase):
    def found(self, sources):
        files = {RES + "legacy/%s/hierarchy.txt" % v: "" for v in former.SHIMS}
        files[RES + "legacy/1.12.2/hierarchy.txt"] = "net/minecraft/item/Item$Tier java/lang/Enum - 1\nnet/minecraft/item/Item java/lang/Object - 1\n"
        files[RES + "forward/1.20.1/mc-classes.tsv"] = "net/minecraft/Category\tLegacyCategory\n"
        files[former.LIST] = "# list\nnet/minecraft/Category\t1.18.2,1.20.1\nnet/minecraft/Gone\t1.20.1\n"
        files.update({"src/main/java/%s.java" % n: t for n, t in sources.items()})
        with tempfile.TemporaryDirectory() as root:
            for name, text in files.items():
                path = pathlib.Path(root, name)
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(text, encoding="utf-8")
            with mock.patch.object(former, "ROOT", root): return former.check()

    def test_the_shim_s_classes(self):
        name = "legacyconnector/v1_12_2/net/minecraft/item/Item"
        self.assertEqual([], self.found({name: "/** class Tier */ public class Item { public enum Tier { WOOD } }"}))
        self.assertEqual([name + "$Tier is not an enum: was an enum in 1.12.2"], self.found({name: "public class Item { public static final class Tier { } }"}))
        self.assertEqual([], self.found({name: "public class Item { }"}))

    def test_the_stand_ins_of_the_forward_tables(self):
        self.assertEqual([], self.found({CATEGORY: "public enum LegacyCategory { A }"}))
        self.assertEqual([CATEGORY + " is not an enum: stands in for the enum net/minecraft/Category of 1.18.2"], self.found({CATEGORY: "public class LegacyCategory { }"}))

    def test_a_class_written_to_look_like_one(self):
        self.assertEqual(["layer/Kind is not an enum: class Kind has values() and ordinal() of its own"], self.found({"layer/Kind": BY_HAND % ("Kind", "Kind")}))
        self.assertEqual([], self.found({"layer/Helper": BY_HAND % ("Helper", "Kind")}))

    def test_the_layer(self):
        self.assertEqual([], former.check())


if __name__ == "__main__":
    unittest.main()
