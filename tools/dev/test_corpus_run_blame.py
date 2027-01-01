import os
import tempfile
import unittest
import zipfile

import corpus_run_1201 as cr


def jar(dirname, name, mod_id, classes):
    p = os.path.join(dirname, name)
    with zipfile.ZipFile(p, "w") as z:
        z.writestr("META-INF/neoforge.mods.toml", '[[mods]]\nmodId="%s"\n' % mod_id)
        for c in classes:
            z.writestr(c + ".class", b"")
    return p


class BlameTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.dir = tempfile.mkdtemp()
        cls.lib = jar(cls.dir, "lib.jar", "lib", ["net/example/lib/api/Config"])
        cls.dep = jar(cls.dir, "dep.jar", "dep", ["org/example/dep/Dep"])
        cls.user = jar(cls.dir, "user.jar", "user", ["org/example/user/Thing"])
        # "user" is a native library that brings "lib" along: only its own build may be blamed
        cls.natives = {"lib": [cls.lib], "user": [cls.user, cls.lib]}

    def test_missing_member_of_a_native_class(self):
        trace = "java.lang.NoSuchMethodError: 'void net.example.lib.api.Config.register(java.lang.String)' | at TRANSFORMER/mod@1/mod.Main.<init>(Main.java:1)"
        self.assertEqual(["lib"], cr.blamed_natives(trace, self.natives))

    def test_exception_thrown_inside_the_native_mod(self):
        trace = ("java.lang.ExceptionInInitializerError: null | Caused by: java.lang.IllegalArgumentException: Class mod.Cfg is missing a @Config annotation"
                 " | at TRANSFORMER/lib@21.0/net.example.lib.api.Config.check(Config.java:9)")
        self.assertEqual(["lib"], cr.blamed_natives(trace, self.natives))

    def test_vanilla_and_layer_classes_blame_nobody(self):
        trace = "java.lang.NoSuchMethodError: 'void net.minecraft.world.level.block.Block.foo(net.minecraft.core.BlockPos)' | at TRANSFORMER/mod@1/mod.Main.<init>(Main.java:1)"
        self.assertEqual([], cr.blamed_natives(trace, self.natives))
        self.assertEqual([], cr.blamed_natives("", self.natives))


if __name__ == "__main__":
    unittest.main()


class PackLibraryTest(unittest.TestCase):
    def test_undeclared_use_of_a_declared_pack_library(self):
        import pathlib
        d = tempfile.mkdtemp()
        lib = pathlib.Path(d, "gecko.jar")
        with zipfile.ZipFile(lib, "w") as z:
            z.writestr("software/bernie/geckolib3/core/IAnimatable.class", b"")
            z.writestr("net/minecraft/shadow/Skip.class", b"")
        user = pathlib.Path(d, "user.jar")
        with zipfile.ZipFile(user, "w") as z:
            z.writestr("org/example/user/Mob.class", b"\x01software/bernie/geckolib3/core/IAnimatable")
        other = pathlib.Path(d, "other.jar")
        with zipfile.ZipFile(other, "w") as z:
            z.writestr("org/example/other/Thing.class", b"")
        index = {lib: {"ids": {"gecko"}, "deps": set()}, user: {"ids": {"user"}, "deps": set()},
                 other: {"ids": {"other"}, "deps": {"gecko"}}}   # "other" declares the library, "user" only uses it
        pk = cr.pack_library_packages(index, {})
        self.assertEqual({"gecko": {"software/bernie/geckolib3"}}, pk)
        self.assertEqual({"gecko"}, cr.implicit_deps(user, {"user"}, pk, {}))
        # a library nobody declares is not one (no package scan), and libraries.tsv ids are left to lib_packages
        self.assertEqual({}, cr.pack_library_packages(index, {"gecko": "x"}))


class DisplacingNativesTest(unittest.TestCase):
    def test_a_native_needing_a_translated_mods_native_is_dropped_but_not_for_a_served_library(self):
        import pathlib
        with tempfile.TemporaryDirectory() as d:
            j = lambda n, i: pathlib.Path(jar(d, n, i, []))
            creo, an5, cloth_nat, power = j("creo.jar", "ars_creo"), j("an5.jar", "ars_nouveau"), j("cloth.jar", "cloth_config"), j("powah.jar", "powah")
            pack = {pathlib.Path(d, n): {"ids": {i}} for n, i in
                    [("ArsCreo-1192.jar", "ars_creo"), ("ArsNouveau-1192.jar", "ars_nouveau"), ("cloth-1192.jar", "cloth_config"), ("Powah-1192.jar", "powah")]}
            by = {next(iter(v["ids"])): k for k, v in pack.items()}
            native_of = {by["ars_creo"]: [creo, an5], by["powah"]: [power, cloth_nat], cr.LIBS_KEY: [cloth_nat]}
            dropped = cr.drop_displacing_natives(native_of, pack, frozenset({"cloth_config"}))
            self.assertEqual([by["ars_creo"]], dropped)        # Ars Nouveau 3 runs translated: Ars Creo's native would push it aside
            self.assertIn(by["powah"], native_of)               # Cloth Config runs as its native library build: nothing is pushed aside
            self.assertIn(cr.LIBS_KEY, native_of)
            self.assertEqual([by["powah"]], cr.drop_displacing_natives(native_of, pack))   # without the served set it would be dropped

    def test_a_native_whose_mods_toml_requires_a_translated_mod_is_dropped(self):
        import pathlib
        with tempfile.TemporaryDirectory() as d:
            fix = pathlib.Path(d, "attributefix-21.jar")
            with zipfile.ZipFile(fix, "w") as z:
                z.writestr("META-INF/neoforge.mods.toml", '[[mods]]\nmodId="attributefix"\n[[dependencies.attributefix]]\nmodId="bookshelf"\ntype="required"\n'
                           '[[dependencies.attributefix]]\nmodId="jei"\ntype="optional"\n')
            pack = {pathlib.Path(d, "AttributeFix-1192.jar"): {"ids": {"attributefix"}}, pathlib.Path(d, "Bookshelf-1192.jar"): {"ids": {"bookshelf"}},
                    pathlib.Path(d, "jei-1192.jar"): {"ids": {"jei"}}}
            native_of = {pathlib.Path(d, "AttributeFix-1192.jar"): [fix]}
            self.assertEqual([pathlib.Path(d, "AttributeFix-1192.jar")], cr.drop_displacing_natives(native_of, pack))
            native_of = {pathlib.Path(d, "AttributeFix-1192.jar"): [fix]}
            self.assertEqual([], cr.drop_displacing_natives(native_of, pack, frozenset({"bookshelf"})))   # an optional dependency does not count

    def test_a_library_native_that_requires_a_mod_no_native_provides_falls_back(self):
        import pathlib
        with tempfile.TemporaryDirectory() as d:
            nd = pathlib.Path(d)
            fix = nd / "attributefix__attributefix-21.jar"
            with zipfile.ZipFile(fix, "w") as z:
                z.writestr("META-INF/neoforge.mods.toml", '[[mods]]\nmodId="attributefix"\n[[dependencies.attributefix]]\nmodId="bookshelf"\ntype="required"\n')
            balm = pathlib.Path(jar(d, "balm__balm-21.jar", "balm", []))
            libs = {"attributefix": "attributefix", "balm": "balm"}
            native_of = {cr.LIBS_KEY: [fix, balm]}
            no_lib = set()
            self.assertEqual(["attributefix"], cr.drop_unstartable_libs(native_of, libs, no_lib, nd))
            self.assertEqual({"attributefix"}, no_lib)
            self.assertEqual([balm], native_of[cr.LIBS_KEY])
            self.assertEqual([], cr.drop_unstartable_libs(native_of, libs, no_lib, nd))   # settled

    def test_only_the_libraries_the_set_ships_or_needs_are_installed(self):
        libs = {"balm": "balm", "photon": "photon-editor", "colorwheel": "colorwheel", "crafttweaker": "crafttweaker", "kotlinforforge": "kotlin-for-forge"}
        index = {
            "balm.jar": {"ids": {"balm"}, "deps": set()},                          # the pack ships the library
            "cooking.jar": {"ids": {"cookingforblockheads"}, "deps": {"balm"}},
            "kotlinmod.jar": {"ids": {"km"}, "deps": {"kotlinforforge"}},          # needed, not shipped
            "botania.jar": {"ids": {"botania"}, "deps": set()},                     # CraftTweaker is only optional there: not in deps
        }
        self.assertEqual({"balm": "balm", "kotlinforforge": "kotlin-for-forge"}, cr.needed_libs(libs, index))

    def test_an_optional_dependency_is_not_required(self):
        t = {"dependencies": {"mekanism": [{"modId": "crafttweaker", "mandatory": False}, {"modId": "forge", "mandatory": True},
                                           {"modId": "jei", "type": "optional"}, {"modId": "curios", "type": "required"}]}}
        self.assertEqual({"crafttweaker", "jei"}, cr.optional_deps(t))
        self.assertEqual({"curios"}, cr.required_deps(t))

    def test_a_native_library_lacking_classes_its_users_need_is_found_before_a_start(self):
        import tempfile, zipfile, pathlib
        d = pathlib.Path(tempfile.mkdtemp())
        def jar(name, classes):
            with zipfile.ZipFile(d / name, "w") as z:
                for c, body in classes.items():
                    z.writestr(c + ".class", body)
            return d / name
        lib = jar("lib.jar", {"a/lib/Api": b"", "a/lib/Gone": b"", "a/lib/Moved": b""})
        nat = jar("nat.jar", {"a/lib/Api": b"", "a/lib2/Moved": b""})
        user = jar("user.jar", {"u/Mod": b"\x01a/lib/Api\x01La/lib/Gone;\x01a/lib/Moved\x01u/Mod\x01java/lang/Object"})
        self.assertEqual({"user.jar": ["a/lib/Gone"]}, cr.missing_in_native(lib, [nat], [user], {"a/lib/Moved": "a/lib2/Moved"}))
        self.assertEqual({}, cr.missing_in_native(lib, [nat], [user], {"a/lib/Moved": "a/lib2/Moved"}, {"a/lib/Gone"}))
        # a class the table moves onto a class of the layer is provided by the layer
        self.assertEqual({}, cr.missing_in_native(lib, [nat], [user], {"a/lib/Moved": "a/lib2/Moved", "a/lib/Gone": "org/kylebeep/legacyconnector/x/Gone"}))
