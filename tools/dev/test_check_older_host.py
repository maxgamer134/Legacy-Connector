import io, os, struct, sys, tempfile, unittest, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import check_older_host as oh

NEW = "wrap$call"
OLD = "wrap$callOldBuild"


def known(*rows):
    return oh.Known("\t".join(row) for row in rows)


def class_file(name, parent, methods, long_constant=False):
    """A class file with nothing but names in it."""
    pool = [b"\x05" + bytes(8), None] if long_constant else []  # a long takes two entries

    def add(entry): pool.append(entry); return len(pool)

    def utf(text): return add(b"\x01" + struct.pack(">H", len(text)) + text.encode())

    def of(text): return add(b"\x07" + struct.pack(">H", utf(text)))
    this, above = of(name), of(parent)
    body = b"".join(struct.pack(">HHHH", 1, utf(m), utf(d), 0) for m, d in methods)
    return (b"\xca\xfe\xba\xbe" + struct.pack(">HHH", 0, 65, len(pool) + 1) + b"".join(e for e in pool if e)
            + struct.pack(">HHHHH", 1, this, above, 0, 0) + struct.pack(">H", len(methods)) + body + struct.pack(">H", 0))


class MixinsTest(unittest.TestCase):
    def test_a_handler_called_less_often_is_reported_and_one_called_more_often_is_not(self):
        now = ({"game.Screen": {"handler$draw": 2, "handler$tick": 1}}, {})
        old = ({"game.Screen": {"handler$draw": 1, "handler$tick": 3}}, {})
        self.assertEqual(["LOST\tgame.Screen\thandler$draw: called 1 time(s), with neo_version 2"], oh.compare_mixins(now, old, known()))
        self.assertEqual([], oh.compare_mixins(now, old, known(("LOST", "handler$draw", "game.Screen", "why"))))

    def test_a_class_that_fails_is_reported_whatever_the_list_says(self):
        now, old = ({"game.Screen": {"handler$draw": 1}}, {}), ({}, {"game.Screen": ["InjectionError: no target"]})
        self.assertEqual(["FAIL\tgame.Screen\tInjectionError: no target"], oh.compare_mixins(now, old, known(("LOST", "handler$draw", "game.Screen", "why"))))

    def test_a_class_the_older_build_does_not_have_is_reported(self):
        self.assertEqual(["LOST\tgame.Screen\tthe class is not there"], oh.compare_mixins(({"game.Screen": {}}, {}), ({}, {}), known()))

    def test_of_two_shapes_exactly_one_is_called(self):
        pair = known(("EITHER", NEW + "|" + OLD, "game.Net", "why"))
        now = ({"game.Net": {NEW: 1, OLD: 0}}, {})
        self.assertEqual([], oh.compare_mixins(now, ({"game.Net": {NEW: 0, OLD: 1}}, {}), pair))
        self.assertIn("called: none", oh.compare_mixins(now, ({"game.Net": {NEW: 0, OLD: 0}}, {}), pair)[0])
        self.assertIn("called: %s, %s" % (NEW, OLD), oh.compare_mixins(now, ({"game.Net": {NEW: 1, OLD: 1}}, {}), pair)[0])


class LinksTest(unittest.TestCase):
    ROW = "method\tnet/Hooks.can()V\tlayer/Use.it\tlayer.jar"

    def test_only_what_is_missing_on_the_older_build_alone_is_reported(self):
        self.assertEqual(["LINK\tnet/Hooks.can()V\tlayer/Use.it"], oh.compare_links({}, {"B-members": [self.ROW]}, known()))
        self.assertEqual([], oh.compare_links({"B-members": [self.ROW]}, {"B-members": [self.ROW]}, known()))

    def test_a_known_member_covers_the_place_that_asks_and_no_other(self):
        rows = known(("LINK", "net/Hooks.can()V", "layer/Use.it", "asks first"))
        other = self.ROW.replace("Use.it", "Use.other")
        self.assertEqual(["LINK\tnet/Hooks.can()V\tlayer/Use.other"], oh.compare_links({}, {"B-members": [self.ROW, other]}, rows))

    def test_a_missing_class_is_reported_for_each_user(self):
        found = oh.compare_links({"E-missing-classes": ["lib/A\t1\tlayer/X"]}, {"E-missing-classes": ["lib/A\t1\tlayer/X", "net/New\t2\tlayer/P,layer/Q"]}, known(("LINK", "net/New", "layer/P", "why")))
        self.assertEqual(["LINK\tnet/New\tlayer/Q"], found)

    def test_the_audit_names_a_jar_and_the_classes_in_it_are_found(self):
        folder = tempfile.TemporaryDirectory(); self.addCleanup(folder.cleanup)
        path = os.path.join(folder.name, "layer.jar")
        with zipfile.ZipFile(path, "w") as z:
            z.writestr("layer/P.class", class_file("layer/P", "net/neoforged/neoforge/New", []))
            z.writestr("layer/Q.class", class_file("layer/Q", "java/lang/Object", []))
        using = oh.users(path)
        self.assertEqual({"net/neoforged/neoforge/New": ["layer/P"]}, using)
        row = {"E-missing-classes": ["net/neoforged/neoforge/New\t1\tlayer.jar"]}
        self.assertEqual(["LINK\tnet/neoforged/neoforge/New\tlayer/P"], oh.compare_links({}, row, known(), using.get))
        self.assertEqual([], oh.compare_links({}, row, known(("LINK", "net/neoforged/neoforge/New", "layer/P", "why")), using.get))


class OverridesTest(unittest.TestCase):
    def test_an_override_nothing_calls_on_the_older_build_is_reported(self):
        now = {"net/minecraft/Menu": [None, [], {("open", "()V"), ("data", "()V")}]}
        old = {"net/minecraft/Menu": [None, [], {("open", "()V")}]}
        layer = {"layer/Base": [None, ["net/minecraft/Menu"], {("open", "()V")}], "layer/Table": ["layer/Base", [], {("data", "()V"), ("data", "(I)V")}]}
        self.assertEqual(["UNCALLED\tnet/minecraft/Menu.data()V\tlayer/Table.data"], oh.compare_overrides(layer, now, old, known()))
        self.assertEqual([], oh.compare_overrides(layer, now, old, known(("UNCALLED", "net/minecraft/Menu.data()V", "layer/Table.data", "why"))))
        self.assertEqual([], oh.compare_overrides(layer, now, now, known()))


class NamesTest(unittest.TestCase):
    def test_reads_names_of_a_class_file(self):
        name, parent, interfaces, members = oh.parse_class(class_file("net/minecraft/A", "net/minecraft/B", [("run", "()V")], long_constant=True))
        self.assertEqual(("net/minecraft/A", "net/minecraft/B", [], {("run", "()V")}), (name, parent, interfaces, members))

    def setUp(self):
        self.now = {"net/minecraft/A": ["net/minecraft/B", [], {("run", "()V"), ("run", "(I)V"), ("fresh", "()V")}], "net/minecraft/B": [None, [], set()], "net/neoforged/New": [None, [], set()]}
        self.old = {"net/minecraft/A": ["net/minecraft/B", [], {("run", "()V")}], "net/minecraft/B": [None, [], {("fresh", "()V")}]}
        self.lost = oh.gone(self.now, self.old)

    def named(self, line, path="t.tsv"):
        return [what for _, what in oh.named(line, path, *self.lost, self.old)]

    def test_a_member_that_moved_to_a_parent_is_still_there(self):
        self.assertEqual(({"net/neoforged/New"}, {("net/minecraft/A", "run"): ["(I)V"]}), self.lost)

    def test_of_several_methods_only_the_one_with_the_descriptor_counts(self):
        self.assertEqual([], self.named("net/minecraft/A run ()V"))
        self.assertEqual(["net/minecraft/A.run(I)V"], self.named("net/minecraft/A run (I)V"))

    def test_of_java_only_strings_are_read(self):
        self.assertEqual([], self.named("import net.neoforged.New; // net.neoforged.New", "A.java"))
        self.assertEqual(["net/neoforged/New"], self.named('Class.forName("net.neoforged.New")', "A.java"))


class KnownTest(unittest.TestCase):
    def test_a_row_without_a_reason_is_refused(self):
        for line in ("LINK\ta\tb", "LINK\ta\tb\t ", "ELSE\ta\tb\twhy"):
            with self.assertRaises(ValueError): oh.Known(io.StringIO(line))

    def test_a_row_nothing_fitted_is_named(self):
        rows = known(("LINK", "a", "b", "why"), ("LOST", "c", "d", "why"), ("EITHER", "e|f", "g", "why"))
        self.assertTrue(rows.has("LINK", "a", "b"))
        self.assertEqual([("LOST", "c", "d")], rows.unused())

    def test_the_repository_list_reads_and_the_versions_are_named(self):
        with open(oh.KNOWN, encoding="utf-8") as f: self.assertTrue(oh.Known(f).rows)
        for version in oh.properties()["neo_versions_checked"].split(","): self.assertRegex(version, r"^21\.1\.\d+$")


if __name__ == "__main__": unittest.main()
