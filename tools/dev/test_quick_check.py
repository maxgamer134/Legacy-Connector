"""python -m unittest tools/dev/test_quick_check.py: names nothing declares, and the rows a stand-in class needs."""
import os, pathlib, sys, tempfile, unittest
from unittest import mock

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import check_forward_tables as tables
import quick_check
from javasource import Source, Walker


def names(body, head="class Made"):
    src = Source("Made.java", quick_check.repo, "package made;\nimport static made.Other.imported;\n%s {\n int field;\n%s\n}\n" % (head, body))
    return [x for _, x in quick_check.unknowns(src)]


class Nested(unittest.TestCase):
    def test_a_class_with_a_dollar_in_its_own_name(self):
        name = "legacyconnector/v1_7_10/net/minecraft/client/renderer/Tessellator$mcc$Recorder"
        self.assertEqual(name, quick_check.repo.load(name).name)
        self.assertIsNone(quick_check.repo.load(name + "$Absent"))


class Unknown(unittest.TestCase):
    def test_a_renamed_parameter_and_its_forgotten_use(self):
        self.assertEqual(["level"], names("void a(Level world, int x) { world.set(x); level.set(x); }"))
        self.assertEqual(["count"], names("int a(int amount) { return field + (count > 0 ? 1 : amount); }"))

    def test_what_a_method_can_see(self):
        self.assertEqual([], names("""
            <T> void a(java.util.List<T> list, int... rest) throws Exception {
                int a = 1, b, c = field; b = a + imported;
                for (int i = 0, j = 2; i < j; i++) use(i, b, c, this.other, net.made.Thing.VALUE);
                for (var e : list) { outer: while (true) { break outer; } }
                java.util.Map<String, int[]> map = null; int[] many = rest;
                list.forEach(one -> use(one)); map.forEach((key, value) -> { use(key, value, many); });
                if (list instanceof Pair(var left, int right) && left != null) use(right);
                try (Res res = open()) { res.run(); } catch (Error | Exception ex) { ex.fill(); }
                record Point(int px) { int twice() { return px * 2; } }
                @Named(value = "x") Runnable r = list::size;
                switch (a) { case 1 -> use(r); default -> { } }
            }"""))

    def test_an_unseen_super_class_may_declare_it(self):
        self.assertEqual([], names("int a() { return width; }", "class Made extends net.minecraft.client.gui.screens.Screen"))
        self.assertEqual([], names("Object a() { return new net.minecraft.world.Thing() { int b() { return hidden; } }; }"))
        self.assertEqual(["width"], names("int a() { return width; }", "class Made extends RuntimeException implements net.minecraft.world.Container"))


class Fields(unittest.TestCase):
    """What Walker takes for a field of the class: a local variable of the same name is none."""

    def read(self, body):
        entity = "legacyconnector/v1_7_10/net/minecraft/entity/passive/EntityCow"  # a real one: its super classes are looked up
        src = Source("src/main/java/%s.java" % entity, quick_check.repo,
                     "package legacyconnector.v1_7_10.net.minecraft.entity.passive;\nclass EntityCow extends EntityAnimal {\n void a() {\n%s\n }\n}\n" % body)
        out = []
        ty = src.all[0]
        for m in ty.methods:
            Walker(ty, lambda kind, owner, member, i: out.append(member) if kind == "get" and member and quick_check.is_phantom(entity, member) else None).walk(*m.body, m.params)
        return out

    def test_a_real_one_is_found(self):
        self.assertEqual(["height", "posY"], self.read("use(height); double x = 1, y = posY;"))

    def test_every_name_of_a_declaration_is_a_local(self):
        self.assertEqual([], self.read("float width = get(1, 2), height = get(3); use(width * height);"))
        self.assertEqual([], self.read("double posX, posY = 1, posZ; posX = posZ = posY;"))
        self.assertEqual([], self.read("for (double posX = 0, posY = 9; posX < posY; posX++) use(posY);"))
        self.assertEqual([], self.read("double[] posX = {1, 2}, posY = new double[] {3, 4}; use(posX[0] + posY[1]);"))

    def test_a_value_before_its_name_and_after_its_block_is_the_field(self):
        self.assertEqual(["height"], self.read("float a = height, height = 2; use(height);"))
        self.assertEqual(["height"], self.read("{ float a = 1, height = 2; use(height); } use(height);"))


class StandIns(unittest.TestCase):
    def problems(self, files):
        with tempfile.TemporaryDirectory() as tmp:
            root = pathlib.Path(tmp)
            for name, text in files.items():
                path = root / ("src" if name.endswith(".java") else "forward") / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(text, encoding="utf-8")
            found = {}
            with mock.patch.multiple(tables, ROOT=root, SRC=root / "src", FWD=root / "forward", _sources={}):
                tables.stand_in_rows(found.setdefault)
            return found

    def test_a_class_without_its_row(self):
        new = "org/kylebeep/legacyconnector/v1_14_4/migrate/New1144"
        files = {"1.14.4/mc-classes.tsv": "net/minecraft/Old\t%s\thand\n" % new, new + ".java": "package x;\nimport net.made.Base;\npublic final class New1144<T> extends Base.Inner<T> {}\n"}
        found = self.problems(files)
        self.assertEqual(["standin\t" + new], list(found))
        self.assertIn(new + "<tab>net/made/Base$Inner", found["standin\t" + new])
        for row, count in (("net/made/Base$Inner", 0), ("java/lang/Object", 1)):
            self.assertEqual(count, len(self.problems(dict(files, **{"1.14.4/stand-in-supers.tsv": "%s\t%s\n" % (new, row)}))))

    def test_a_class_of_another_stage_needs_it_for_a_super_class_only(self):
        other = "org/kylebeep/legacyconnector/v1_16_5/world/Other"
        table = {"1.17.1/mc-classes.tsv": "net/minecraft/Old\t%s\thand\n" % other}
        self.assertEqual({}, self.problems(dict(table, **{other + ".java": "public class Other {}\n"})))
        self.assertEqual(1, len(self.problems(dict(table, **{other + ".java": "public class Other extends Near {}\n"}))))


if __name__ == "__main__":
    unittest.main()
