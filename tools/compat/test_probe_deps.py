#!/usr/bin/env python3
"""Tests of the probe's dependency download: what resolve_probe_deps.py looks for and what fetch_probe_mods.py accepts.

run: python tools/compat/test_probe_deps.py
"""
import io
import pathlib
import sys
import unittest
import zipfile

HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import fetch_probe_mods  # noqa: E402
import resolve_probe_deps  # noqa: E402


def jar(toml=None, classes=()):
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w") as z:
        if toml is not None:
            z.writestr("META-INF/mods.toml", toml)
        for c in classes:
            z.writestr(c, b"")
    return buf.getvalue()


TOML = '''modLoader="javafml"
[[mods]]
modId="parentmod"
[[dependencies.parentmod]]
    modId="forge"
    mandatory=true
[[dependencies.parentmod]]
    modId="libmod"
    mandatory=true
[[dependencies.parentmod]]
    modId="optionalmod"
    mandatory=false
[[dependencies.parentmod]]
    modId="clientlib"
    mandatory=true
    side="CLIENT"
'''


class OwnPackages(unittest.TestCase):
    def test_a_symbol_in_the_failing_jars_own_package_is_no_other_mods(self):
        records = [{"jar": "a.jar", "result": "unresolved", "missing": [
            "fuzs.easymagic.mixin.accessor.EnchantmentMenuAccessor.callGetEnchantmentList",   # the jar's own accessor
            "com.github.someauthor.someapi.client.Event"]}]                                     # another mod's class
        own = {"a.jar": {"fuzs.easymagic.mixin.accessor"}}
        roots = resolve_probe_deps.wanted_packages(records, lambda j: own.get(j, set()))
        self.assertEqual({"com.github.someauthor"}, set(roots))   # github is a code host: the author is the telling segment
        self.assertIn("someapi", roots["com.github.someauthor"]["terms"])
        # without the jar's packages both count, as before
        self.assertEqual(2, len(resolve_probe_deps.wanted_packages(records)))

    def test_an_overridden_final_method_asks_for_no_other_jar(self):
        records = [{"jar": "a.jar", "result": "unresolved", "missing": ["other.mod.Widget.isFocused<final, overridden by other.mod.Sub>"]}]
        self.assertEqual({}, dict(resolve_probe_deps.wanted_packages(records)))

    def test_jar_packages_lists_class_packages(self):
        tmp = pathlib.Path(__file__).with_name("_test_probe_deps.jar")
        try:
            tmp.write_bytes(jar(classes=["a/b/C.class", "a/b/D.class", "x/Y.class", "META-INF/versions/9/z/Z.class"]))
            self.assertEqual({"a.b", "x"}, resolve_probe_deps.jar_packages(tmp))
        finally:
            tmp.unlink(missing_ok=True)


class DeclaredDependencies(unittest.TestCase):
    def test_mandatory_toml_dependencies_no_jar_provides_are_wanted(self):
        jars = {"parent.jar": jar(TOML), "other.jar": jar('[[mods]]\nmodId="othermod"\n')}
        records = [{"jar": "parent.jar", "result": "unresolved", "missing": ["x.y.Z"]},
                   {"jar": "other.jar", "result": "links"}]
        self.assertEqual({"libmod": {"parent.jar"}}, resolve_probe_deps.declared_dependencies(records, jars.get))

    def test_a_dependency_another_jar_declares_is_not_wanted(self):
        jars = {"parent.jar": jar(TOML), "lib.jar": jar('[[mods]]\nmodId="libmod"\n')}
        records = [{"jar": "parent.jar", "result": "unresolved"}, {"jar": "lib.jar", "result": "links"}]
        self.assertEqual({}, resolve_probe_deps.declared_dependencies(records, jars.get))

    def test_records_with_their_own_missing_dependency_text_are_left_to_it(self):
        jars = {"parent.jar": jar(TOML)}
        records = [{"jar": "parent.jar", "result": "unresolved", "missingDependencies": ["Parent requires libmod"]}]
        self.assertEqual({}, resolve_probe_deps.declared_dependencies(records, jars.get))


def mod_jar(mcmod=None, classes=None):
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w") as z:
        if mcmod is not None:
            z.writestr("mcmod.info", mcmod)
        for name, body in (classes or {}).items():
            z.writestr(name, body)
    return buf.getvalue()


MOD = b"Lnet/minecraftforge/fml/common/Mod;"


class Candidates(unittest.TestCase):
    def test_the_jar_that_declares_the_id_beats_one_that_only_mentions_it(self):
        named = mod_jar('[{"modid": "artifacts"}]', {"artifacts/Artifacts.class": MOD + b"artifacts"})
        mentions = mod_jar('[{"modid": "treasuresmod"}]', {"com/x/treasuresmod/Main.class": MOD + b"artifacts"})
        self.assertEqual(2, resolve_probe_deps.id_match(named, "artifacts"))
        self.assertEqual(0, resolve_probe_deps.id_match(mentions, "artifacts"))
        self.assertEqual(2, resolve_probe_deps.id_match(jar(TOML), "parentmod"))
        self.assertEqual(0, resolve_probe_deps.id_match(jar(TOML), "libmod"))   # a dependency is not the jar's own id

    def test_a_jar_without_metadata_is_matched_by_its_mod_class(self):
        bare = mod_jar(None, {"a/Main.class": MOD + b"artifacts"})
        self.assertEqual(1, resolve_probe_deps.id_match(bare, "artifacts"))
        self.assertTrue(resolve_probe_deps.declares_id(bare, "artifacts"))

    def test_kotlin_runtime_packages_are_no_mods_package(self):
        records = [{"jar": "a.jar", "result": "unresolved",
                    "missing": ["kotlinx.coroutines.Job", "kotlin.jvm.functions.Function0", "com.example.thing.Api"]}]
        roots = resolve_probe_deps.wanted_packages(records)
        self.assertEqual(["com.example"], sorted(roots))


def classfile(name, methods=(), fields=()):
    """A minimal class file declaring those fields and methods (each ()V / I): enough for resolve_probe_deps.class_members."""
    import struct
    pool = []
    def utf8(t):
        pool.append(b"\x01" + struct.pack(">H", len(t)) + t.encode())
        return len(pool)
    this = utf8(name)
    pool.append(b"\x07" + struct.pack(">H", this)); this_class = len(pool)
    obj = utf8("java/lang/Object")
    pool.append(b"\x07" + struct.pack(">H", obj)); super_class = len(pool)
    pool.append(b"\x05" + bytes(8)); pool.append(None)   # a long: two entries
    members = []
    for group, desc in ((fields, "I"), (methods, "()V")):
        out = [struct.pack(">HHHH", 1, utf8(m), utf8(desc), 0) for m in group]
        members.append(struct.pack(">H", len(out)) + b"".join(out))
    cp = b"".join(e for e in pool if e is not None)
    return (b"\xca\xfe\xba\xbe" + struct.pack(">HHH", 0, 52, len(pool) + 1) + cp + struct.pack(">HHHH", 0x21, this_class, super_class, 0)
            + members[0] + members[1] + struct.pack(">H", 0))


def classjar(entries):
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w") as z:
        for n, data in entries.items():
            z.writestr(n, data)
    return buf.getvalue()


class BuildByMembers(unittest.TestCase):
    MISSING = ["com/corosus/modconfig/ConfigMod.onReload(Lnet/neoforged/fml/event/config/ModConfigEvent$Reloading;)V"]

    def test_member_of_splits_class_and_member(self):
        self.assertEqual(("com/corosus/modconfig/ConfigMod", "onReload"), resolve_probe_deps.member_of(self.MISSING[0]))
        self.assertEqual(("a/b/C", "f"), resolve_probe_deps.member_of("a/b/C.f:Ljava/util/List;"))
        self.assertEqual(("a/b/C$Inner", None), resolve_probe_deps.member_of("a.b.C$Inner"))

    def test_class_members_reads_fields_and_methods(self):
        self.assertEqual({"x", "onReload", "addConfigFile"},
                         resolve_probe_deps.class_members(classfile("a/C", methods=("onReload", "addConfigFile"), fields=("x",))))

    def test_the_newest_build_that_holds_the_members_wins_over_the_newest(self):
        newest = classjar({"com/corosus/modconfig/ConfigMod.class": classfile("com/corosus/modconfig/ConfigMod", methods=("addConfigFile",))})
        older = classjar({"com/corosus/modconfig/ConfigMod.class": classfile("com/corosus/modconfig/ConfigMod", methods=("addConfigFile", "onReload"))})
        oldest = older
        self.assertEqual(0, resolve_probe_deps.holds_members(newest, self.MISSING))
        self.assertEqual(1, resolve_probe_deps.holds_members(older, self.MISSING))
        self.assertEqual(1, resolve_probe_deps.pick_build([newest, older, oldest], self.MISSING))   # newest of those that hold it
        # none holds it: the newest, as before
        self.assertEqual(0, resolve_probe_deps.pick_build([newest, newest], self.MISSING))
        # no member asked for: the newest
        self.assertEqual(0, resolve_probe_deps.pick_build([newest, older], set()))


class FetchVersion(unittest.TestCase):
    def test_a_version_is_taken_by_its_game_versions_not_its_file_name(self):
        self.assertTrue(fetch_probe_mods.for_version({"game_versions": ["1.19", "1.19.2"], "files": [{"filename": "alexsmobs-1.21.1.jar"}]}, "1.19.2"))
        self.assertFalse(fetch_probe_mods.for_version({"game_versions": ["1.21.1"], "files": [{"filename": "lib-1.19.2.jar"}]}, "1.19.2"))
        self.assertFalse(fetch_probe_mods.for_version({}, "1.19.2"))


def user_class(owner, member):
    """A class file that calls owner.member()V (constant pool only, as much as class_references reads)."""
    import struct
    utf = lambda x: b"\x01" + struct.pack(">H", len(x)) + x.encode()
    pool = [utf("t/User"), b"\x07" + struct.pack(">H", 1), utf(owner), b"\x07" + struct.pack(">H", 3), utf(member), utf("()V"),
            b"\x0c" + struct.pack(">HH", 5, 6), b"\x0a" + struct.pack(">HH", 4, 7)]
    return b"\xca\xfe\xba\xbe" + struct.pack(">HHH", 0, 52, len(pool) + 1) + b"".join(pool) + struct.pack(">HHHHHHH", 1, 2, 0, 0, 0, 0, 0)


class SwapTest(unittest.TestCase):
    """A library is exchanged for an older build only when that helps more mods than it breaks."""
    def packed(self, **classes):
        buf = io.BytesIO()
        with zipfile.ZipFile(buf, "w") as z:
            for n, data in classes.items():
                z.writestr(n + ".class", data)
        return buf.getvalue()

    def test_mods_that_need_the_newer_build_count_against_an_older_one(self):
        new = self.packed(**{"lib/New": user_class("x/Y", "z"), "lib/Same": user_class("x/Y", "z")})
        old = self.packed(**{"lib/Old": user_class("x/Y", "z"), "lib/Same": user_class("x/Y", "z")})
        wants_new = self.packed(**{"a/A": user_class("lib/New", "f")})
        wants_old = self.packed(**{"b/B": user_class("lib/Old", "f")})
        neutral = self.packed(**{"c/C": user_class("lib/Same", "inherited"), "c/D": user_class("other/Mod", "f")})
        self.assertEqual((2, 1), resolve_probe_deps.swap_effect(new, old, [wants_new, wants_new, wants_old, neutral, b"no zip"]))

    def test_references_are_read_from_the_constant_pool(self):
        self.assertEqual({("t/User", None), ("lib/A", None), ("lib/A", "go")}, resolve_probe_deps.class_references(user_class("lib/A", "go")))
        self.assertEqual(set(), resolve_probe_deps.class_references(b"junk"))


if __name__ == "__main__":
    unittest.main()
