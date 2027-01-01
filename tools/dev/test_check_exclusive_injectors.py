import os, sys, unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from check_exclusive_injectors import compare, injectors, read_list


class InjectorsTest(unittest.TestCase):
    def test_finds_each_kind_with_its_handler(self):
        source = '''@Mixin(A.class)
abstract class AMixin {
    @Redirect(method = "a", at = @At(value = "INVOKE", target = "La/B;c(I)V"), require = 0)
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void lc$a(B b, int i) {}
    @org.spongepowered.asm.mixin.injection.ModifyConstant(method = "b", constant = @Constant(intValue = 40))
    private int lc$b(int old) { return call(old); }
    /** @author x */
    @Overwrite
    public final boolean equals(Object o) { return this == o; }
}'''
        self.assertEqual(injectors(source), [("lc$a", "Redirect", 3), ("lc$b", "ModifyConstant", 6), ("equals", "Overwrite", 9)])

    def test_ignores_comments_strings_and_other_classes(self):
        source = '@Mixin(A.class) class A {\n /** not a {@code @Redirect(x)} */ // @Overwrite\n String s = "/* @ModifyConstant(";\n @WrapOperation(method = "a") void b() {} }'
        self.assertEqual(injectors(source), [])
        self.assertEqual(injectors("class A { @Redirect(x) void b() {} }"), [])

    def test_list(self):
        rows, problems = read_list("# note\nAMixin\tlc$a\tRedirect\twhy\nBMixin\tlc$b\tRedirect\t\nAMixin\tlc$a\tRedirect\tagain\n")
        self.assertEqual(rows, {("AMixin", "lc$a", "Redirect"): "why"})
        self.assertEqual(len(problems), 2)

    def test_compare(self):
        a, b = ("AMixin", "lc$a", "Redirect"), ("BMixin", "lc$b", "Redirect")
        self.assertEqual(compare({a: "A.java:1"}, {a: "why"}), [])
        self.assertIn("A.java:1", compare({a: "A.java:1"}, {})[0])
        self.assertIn("remove the line", compare({}, {b: "why"})[0])


if __name__ == "__main__":
    unittest.main()
