import os, sys, tempfile, unittest, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import mixin_apply as ma

NATIVE = """APPLIED game.Screen
  handler$light$onDraw 1
  redirect$drawIcon 2
FAIL game.Compat
  MixinTransformerError: An unexpected critical error was encountered
  ClassNotFoundException: other.mod.Api
"""
TRANSLATED = """APPLIED game.Screen
  handler$oldDraw 1
FAIL game.Food
  MixinApplyError: Mixin [legacyconnector.mixins.json:FoodHookMixin from mod (unknown)] FAILED during APPLY
FAIL game.Rain
  MixinApplyError: Mixin [oldmod.mixins.json:RainMixin from mod (unknown)] FAILED during APPLY
"""
TOGETHER = """APPLIED game.Screen
  handler$light$onDraw 1
  handler$oldDraw 1
  redirect$drawIcon 0
FAIL game.Compat
  ClassNotFoundException: other.mod.Api
FAIL game.Level
  InvalidInjectionException: no target
FAIL game.Rain
  MixinApplyError: Mixin [oldmod.mixins.json:RainMixin from mod (unknown)] FAILED during APPLY
"""


class CompareTest(unittest.TestCase):
    def report(self, text):
        with tempfile.TemporaryDirectory() as d:
            p = os.path.join(d, "r.txt")
            with open(p, "w", encoding="utf-8") as f: f.write(text)
            return ma.parse(p)

    def test_a_config_that_cannot_prepare_is_no_result(self):
        self.assertIsNone(ma.unprepared(self.report(TOGETHER)))
        text = "FAIL game.Oven\n  MixinApplyError: Mixin [chat.mixins.json:Keys] from phase [DEFAULT] in config [chat.mixins.json] FAILED during PREPARE\nAPPLIED game.Screen\n"
        self.assertIn("chat.mixins.json", ma.unprepared(self.report(text)))

    def test_originals_are_not_native(self):
        with tempfile.TemporaryDirectory() as d:
            def jar(name, *entries):
                path = os.path.join(d, name)
                with zipfile.ZipFile(path, "w") as z:
                    for e in entries: z.writestr(e, "")
                return path
            forge, old = jar("forge.jar", "META-INF/mods.toml"), jar("old.jar", "mcmod.info")
            both, library = jar("both.jar", "META-INF/mods.toml", "META-INF/neoforge.mods.toml"), jar("library.jar", "a/B.class")
            self.assertEqual([forge, old], ma.originals([forge, both, old, library]))

    def test_only_what_the_combination_breaks(self):
        fails, lost = ma.compare([self.report(NATIVE), self.report(TRANSLATED)], self.report(TOGETHER))
        # Food: the layer's own mixin fails, so it counts although it fails without the native mods too; Compat and Rain fail alone
        self.assertEqual([c for c, _ in fails], ["game.Food", "game.Level"])
        self.assertEqual(lost, [("game.Screen", "redirect$drawIcon", 2, 0)])

    def test_nothing_to_report(self):
        run = self.report(NATIVE)
        self.assertEqual(ma.compare([run], run), ([], []))


if __name__ == "__main__": unittest.main()
