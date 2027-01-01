import pathlib, sys, unittest
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import check_forward_tables as check

A = "a/Rules"


class ForwardTablesTest(unittest.TestCase):
    def test_a_call_left_between_two_versions(self):
        first = [A, "register", "(I)V", "=args", "0,Helper.of@", "(IJ)V"]
        later = [A, "register", "(IJ)V", "Helper", "register", "(IJ)V"]
        self.assertEqual(1, len(check.halfway([("1.15.2", [(1, first)]), ("1.20.1", [(1, later)])])))
        self.assertEqual([], check.halfway([("1.15.2", [(1, later)]), ("1.20.1", [(1, [A, "other", "()V", "=", "last", "-"])])]))

    def test_constructors_go_on_from_row_to_row(self):
        first = [A, "<init>", "(I)V", "=args", "0,Helper.of@", "(IJ)V"]
        later = [A, "<init>", "(IJ)V", "Helper", "make", "(IJ)La/Rules;"]
        self.assertEqual([], check.halfway([("1.15.2", [(1, first)]), ("1.20.1", [(1, later)])]))

    def test_the_helper_after_a_constructor_takes_objects(self):
        check._sources["org/kylebeep/T"] = "public static void size(Entity entity, float width) {}\n    public static void made(Object made, Object id, float width) {}"
        row = lambda method, args: [A, "<init>", "(Lb/Id;F)V", "=args", ";org/kylebeep/T." + method + "@" + args, "()V"]
        self.assertIsNotNone(check.hook_wrong(row("size", "1")))
        self.assertIsNone(check.hook_wrong(row("made", "0+1")))


if __name__ == "__main__":
    unittest.main()
