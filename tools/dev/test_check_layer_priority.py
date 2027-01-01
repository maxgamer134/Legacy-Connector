import os, sys, unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from check_layer_priority import INJECTORS, OVERWRITE, inside_body, low_priority_problems, replaced, source_priority


class SourcePriorityTest(unittest.TestCase):
    def test_priority(self):
        self.assertEqual(source_priority("@Mixin(value = Level.class, priority = 1100)\nclass A {}", 1000), 1100)
        self.assertEqual(source_priority("@Mixin(\n  priority = 900,\n  targets = {\"a.B\", \"a.C\"})", 1000), 900)

    def test_default(self):
        self.assertEqual(source_priority("/** {@code @Mixin(priority = 5)} */\n@Mixin(Level.class)\nclass A { @Inject(method = \"a\") void b() {} }", 1000), 1000)

    def test_unknown(self):
        self.assertIsNone(source_priority("@Mixin(value = Level.class, priority = Order.LATE)", 1000))
        self.assertIsNone(source_priority("class A {}", 1000))


class LowPriorityTest(unittest.TestCase):
    def problems(self, text, low=None):
        return low_priority_problems({"AMixin": 100} if low is None else low, text, lambda mixin: {"oldMethod", "helper"}, {"oldMethod"})

    def test_listed(self):
        self.assertEqual(self.problems("# comment\nAMixin\thook-point\toldMethod\n"), [])
        self.assertEqual(self.problems("AMixin\torder\tinnermost\n"), [])

    def test_refused(self):
        self.assertEqual(len(self.problems("")), 1)
        self.assertEqual(len(self.problems("AMixin\torder\t\n")), 2)  # the bad line, and no reason
        self.assertEqual(len(self.problems("AMixin\thook-point\tgone\n")), 1)
        self.assertEqual(len(self.problems("AMixin\thook-point\thelper\n")), 1)  # no mod's mixin is sent there
        self.assertEqual(len(self.problems("AMixin\torder\tinnermost\n", {})), 1)

    def test_not_compiled(self):
        self.assertEqual(low_priority_problems({}, "AMixin\torder\tinnermost\n", None, set(), {"AMixin"}), [])


class ReplacedTest(unittest.TestCase):
    def test_inside_body(self):
        inject = "Lorg/spongepowered/asm/mixin/injection/Inject;"
        self.assertIn(inject, INJECTORS)
        self.assertFalse(inside_body(inject, {"at": [{"type": "At", "v": {"value": "HEAD"}}]}))
        self.assertTrue(inside_body(inject, {"at": [{"type": "At", "v": {"value": "RETURN"}}, {"type": "At", "v": {"value": "INVOKE"}}]}))
        self.assertFalse(inside_body("Lcom/llamalad7/mixinextras/injector/wrapmethod/WrapMethod;", {}))

    def test_replaced(self):
        info = {"annots": [], "methods": {("a", "()V"): 1, ("b", "()V"): 1, ("c", "()V"): 1, ("d", "()V"): 1},
                "mannots": {("m", "a", "()V"): [{"type": OVERWRITE, "v": {}}], ("m", "c", "()V"): [{"type": "Lx/Hook;", "v": {"method": ["z"]}}]}}
        self.assertEqual(list(replaced(info, ["T"], {("T", "b"), ("T", "c")})), [("a", "()V"), ("b", "()V")])


if __name__ == "__main__":
    unittest.main()
