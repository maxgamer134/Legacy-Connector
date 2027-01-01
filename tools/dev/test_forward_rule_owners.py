import pathlib, sys, unittest
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from forward_rule_owners import merge, unproven

COLOR = ("getMapColor", "()Lnet/minecraft/block/material/MapColor;")


def row(owner):
    return ["virtual", owner, "getMapColor", "()L{S}net/minecraft/block/material/MapColor;", "helper", "getMapColor"]


class ForwardRuleOwnersTest(unittest.TestCase):
    def test_a_new_name_only_rule_needs_a_proof(self):
        self.assertIn(COLOR, unproven([row("*")], {}))

    def test_unrelated_methods_need_a_note(self):
        methods = merge({"func_185909_g": {"net/minecraft/block/state/IBlockState"}, "func_181070_c": {"net/minecraft/block/BlockPlanks$EnumType"}})
        self.assertIn(COLOR, unproven([row("*")], {COLOR: (methods, "")}))
        self.assertEqual({}, unproven([row("*")], {COLOR: (methods, "the helper asks the type")}))

    def test_an_exact_owner_and_a_static_row_need_none(self):
        self.assertEqual({}, unproven([row("=net/minecraft/block/state/IBlockState"), ["static"] + row("net/minecraft/block/Block")[1:]], {}))

    def test_a_class_of_the_same_method_is_not_a_second_one(self):
        self.assertEqual("func_71038_i EntityLivingBase", merge({"func_71038_i": {"a/EntityLivingBase"}, "forge:": {"a/EntityLivingBase"}}))


if __name__ == "__main__":
    unittest.main()
