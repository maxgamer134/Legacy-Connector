#!/usr/bin/env python3
import io, unittest, zipfile

import dead_overrides as dead
import old_game_callers

PUBLIC, BRIDGE, SYNTHETIC = 0x0001, 0x0040, 0x1000


def game(alive=()):
    """A game of one class, mc/Item, that still calls the listed (owner, name, descriptor)."""
    return dead.Game({"old/Item": "net/minecraft/Item"}, {"m_1_": "oldHook", "method_2": "fabricHook"},
                     {"net/minecraft/Item": ["java/lang/Object"]}, lambda key: key in alive)


def mod(name, *methods, sup="old/Item"):
    return name, {f"{name}/Thing": (f"{name}/Thing", sup, [], list(methods))}


def listed(jars, alive=(), named=0):
    return sorted((m, d, old, len({w[0] for w in where})) for (m, d, old), where in dead.dead(jars, game(alive), named).items())


class OldGameCallers(unittest.TestCase):
    def test_ids_of_both_mapping_files(self):
        tsrg = "tsrg2 left right\na net/minecraft/A 1\n\tb (I)V m_1_ 2\n"
        self.assertEqual({("a", "b", "(I)V")}, old_game_callers.srg_methods(tsrg)["m_1_"])
        tiny = "tiny\t2\t0\tofficial\tintermediary\nc\ta\tnet/minecraft/class_1\n\tm\t(I)V\tb\tmethod_2\n"
        self.assertEqual({("a", "b", "(I)V")}, old_game_callers.intermediary_methods(tiny)["method_2"])

    def test_only_the_calls_rows_that_run_a_mods_own_override_mark_a_method(self):
        rows = [["mc/Item", "use", "()V@virtual", "H", "use"], ["mc/Item", "other", "()V", "H", "other"]]
        self.assertEqual({("use", "()V")}, dead.virtual_rows(rows))


class Scan(unittest.TestCase):
    def test_a_method_under_an_old_id_that_nothing_calls_is_listed(self):
        jars = [mod("a", (PUBLIC, "m_1_", "()V")), mod("b", (PUBLIC, "method_2", "()V"))]
        self.assertEqual([("fabricHook", "()V", "method_2", 1), ("oldHook", "()V", "m_1_", 1)], listed(jars))
        self.assertEqual([], listed(jars, {("net/minecraft/Item", "oldHook", "()V"), ("net/minecraft/Item", "fabricHook", "()V")}))

    def test_a_plain_name_needs_several_mods(self):
        jars = [mod(n, (PUBLIC, "platformHook", "()V")) for n in ("a", "b", "c")] + [mod("d", (PUBLIC, "ownMethod", "()V"))]
        self.assertEqual([], listed(jars))
        self.assertEqual([("platformHook", "()V", "platformHook", 3)], listed(jars, named=3))

    def test_a_library_bundled_by_many_jars_counts_once(self):
        bundled = mod("lib", (PUBLIC, "platformHook", "()V"))[1]
        self.assertEqual([], listed([("a", bundled), ("b", bundled), ("c", bundled)], named=2))

    def test_a_generic_override_is_reached_through_its_bridge(self):
        specific = "(Lmod/Kind;D)V"
        generic = "(Ljava/lang/Object;D)V"
        jars = [mod("a", (PUBLIC, "m_1_", specific), (PUBLIC | BRIDGE | SYNTHETIC, "m_1_", generic))]
        self.assertEqual([], listed(jars, {("net/minecraft/Item", "oldHook", generic)}))
        self.assertEqual(1, len(listed(jars, {("net/minecraft/Item", "other", generic)})))
        # a method a build left under its Mojang name has its bridge under the id
        jars = [mod(n, (PUBLIC, "create", specific), (PUBLIC | BRIDGE | SYNTHETIC, "m_1_", generic)) for n in ("a", "b")]
        self.assertEqual([], listed(jars, {("net/minecraft/Item", "oldHook", generic)}, named=1))

    def test_a_predicate_of_the_jdk_is_not_listed(self):
        jars = [mod("a", (PUBLIC, "test", "(Lmod/Context;)Z"), (PUBLIC | BRIDGE | SYNTHETIC, "test", "(Ljava/lang/Object;)Z"))]
        self.assertEqual([], listed(jars, named=1))

    def test_static_private_object_methods_and_classes_below_unknown_types_are_left_out(self):
        jars = [mod("a", (0x0009, "m_1_", "()V"), (0x0002, "m_1_", "(I)V"), (PUBLIC, "toString", "()Ljava/lang/String;")),
                mod("b", (PUBLIC, "m_1_", "()V"), sup="other/Base")]
        self.assertEqual([], listed(jars, named=1))

    def test_a_base_class_of_another_jar_is_followed(self):
        jars = [mod("a", (PUBLIC, "m_1_", "()V"), sup="lib/Base")]
        library = {"lib/Base": ("lib/Base", "old/Item", [], [])}
        self.assertEqual([], listed(jars))
        self.assertEqual([("oldHook", "()V", "m_1_", 1)], sorted((m, d, old, len(w)) for (m, d, old), w in dead.dead(jars, game(), 0, [library]).items()))

    def test_a_default_method_of_a_mod_interface_counts_for_its_implementers(self):
        hook = {"a/Hook": ("a/Hook", "java/lang/Object", [], [(PUBLIC, "m_1_", "()V"), (PUBLIC | 0x0400, "m_1_", "(I)V")])}
        thing = {"a/Thing": ("a/Thing", "old/Item", ["a/Hook"], [])}
        found = dead.dead([("a", {**thing, **hook})], game())
        self.assertEqual({("oldHook", "()V", "m_1_")}, set(found))
        self.assertEqual({("a", "Hook", "net/minecraft/Item")}, found["oldHook", "()V", "m_1_"])

    def test_mod_names_and_descriptors(self):
        self.assertEqual(dead.mod_name("create-mc1.16.5_v0.3.2g.jar"), dead.mod_name("create-1.20.1-6.0.8.jar"))
        self.assertEqual(["I", "[Lx/Y;", "J"], dead.arguments("(I[Lx/Y;J)V"))
        self.assertEqual("ILJV", dead.shape("(I[Lx/Y;J)V"))


class Names(unittest.TestCase):
    CLIENT = "net.minecraft.Item -> a:\n    boolean use(net.minecraft.Item,int) -> b\n"

    def test_intermediary_is_joined_to_mojang_over_the_obfuscated_names(self):
        v2 = "tiny\t2\t0\tofficial\tintermediary\nc\ta\tnet/minecraft/class_1\n\tm\t(La;I)Z\tb\tmethod_7\n"
        v1 = "v1\tofficial\tintermediary\nCLASS\ta\tnet/minecraft/class_1\nMETHOD\ta\t(La;I)Z\tb\tmethod_7\n"
        for tiny in (v2, v1):
            self.assertEqual(({"net/minecraft/class_1": "net/minecraft/Item"}, {"method_7": "use"}), dead.intermediary(tiny, self.CLIENT))


class Jars(unittest.TestCase):
    def test_a_fabric_jar_and_its_nested_jars(self):
        def jar(entries):
            out = io.BytesIO()
            with zipfile.ZipFile(out, "w") as z:
                for name, data in entries:
                    z.writestr(name, data)
            return out.getvalue()

        classes, fabric = dead.classes_of(jar([("fabric.mod.json", "{}"), ("META-INF/jars/inner.jar", jar([("x.txt", "")]))]))
        self.assertTrue(fabric)
        self.assertEqual({}, classes)


if __name__ == "__main__":
    unittest.main()
