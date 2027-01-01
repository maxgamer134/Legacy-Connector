#!/usr/bin/env python3
"""Tests of the probe's rating rules: soft/hard reachability, the kind of a record (engine, native, soft, ...), merge precedence and the engine table.

run: python tools/compat/test_rating.py     (the reachability test compiles a tiny jar with the javac of JAVA_HOME or PATH and is skipped without one)
"""
import json
import os
import pathlib
import shutil
import subprocess
import sys
import tempfile
import unittest
import zipfile

HERE = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import card_numbers  # noqa: E402
import engine_mods  # noqa: E402
import probe  # noqa: E402
import soft_links  # noqa: E402


def javac():
    home = os.environ.get("JAVA_HOME")
    for c in ([pathlib.Path(home) / "bin" / "javac"] if home else []) + [pathlib.Path(shutil.which("javac") or "")]:
        for cand in (c, c.with_suffix(".exe")):
            if cand.is_file():
                return str(cand)
    return None


SOURCES = {
    # stand-ins that are compiled against and then left out of the jar: they are the "unresolved" classes
    "net/minecraftforge/fml/common/Mod.java": "package net.minecraftforge.fml.common; public @interface Mod { String value(); }",
    "net/minecraft/Missing.java": "package net.minecraft; public class Missing { public static void hard() {} public static void dead() {} public static void alive() {} public static void generated() {} public static void gathered() {} }",
    "other/mod/api/Thing.java": "package other.mod.api; public class Thing { public static void call() {} public static void optional() {} }",
    # the jar: Main (@Mod) -> Used (hard symbol) and -> compat.JeiPlugin (integration class, optional symbol); Orphan nothing reaches
    "a/Main.java": "package a; @net.minecraftforge.fml.common.Mod(\"a\") public class Main { public void go() { new Used().run(); new a.compat.JeiPlugin().register(); Helper.used(); new Marked().go(); new Recipes(); new Gather(); } }",
    # Helper is reached, but its static method unused() is called by nothing in the jar: what only it holds sits in dead code
    "a/Helper.java": "package a; public class Helper { public static void unused() { net.minecraft.Missing.dead(); } public static void used() { net.minecraft.Missing.alive(); } }",
    # a translated jar: the layer's stand-in leaves the reference as a marker string ("symbol @ holder") for its runtime
    "a/Marked.java": "package a; public class Marked { public void go() { note(\"net/minecraft/Missing.marked()V @ a/Marked\"); } static void note(String s) {} }",
    # a data generator the mod class hands to the data event: what only it holds never runs in a game
    "net/minecraft/data/DataProvider.java": "package net.minecraft.data; public interface DataProvider {}",
    "a/Recipes.java": "package a; public class Recipes implements net.minecraft.data.DataProvider { public void run() { net.minecraft.Missing.generated(); } }",
    "net/minecraftforge/data/event/GatherDataEvent.java": "package net.minecraftforge.data.event; public class GatherDataEvent {}",
    "a/Gather.java": "package a; public class Gather { public void gather(net.minecraftforge.data.event.GatherDataEvent e) { net.minecraft.Missing.gathered(); } }",
    "a/Used.java": "package a; public class Used { public void run() { net.minecraft.Missing.hard(); } }",
    "a/Orphan.java": "package a; public class Orphan { public void run() { other.mod.api.Thing.call(); } }",
    "a/compat/JeiPlugin.java": "package a.compat; public class JeiPlugin { public void register() { other.mod.api.Thing.optional(); } }",
}


@unittest.skipUnless(javac(), "no javac")
class Reachability(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tmp = pathlib.Path(tempfile.mkdtemp(prefix="rating-test-"))
        src, out = cls.tmp / "src", cls.tmp / "classes"
        files = []
        for name, text in SOURCES.items():
            f = src / name
            f.parent.mkdir(parents=True, exist_ok=True)
            f.write_text(text, encoding="utf-8")
            files.append(str(f))
        subprocess.run([javac(), "-d", str(out), "-proc:none", *files], check=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
        cls.jar = cls.tmp / "mod.jar"
        with zipfile.ZipFile(cls.jar, "w") as z:
            for f in out.rglob("*.class"):
                rel = f.relative_to(out).as_posix()
                if rel.startswith(("a/",)):
                    z.write(f, rel)

    @classmethod
    def tearDownClass(cls):
        shutil.rmtree(cls.tmp, ignore_errors=True)

    def entry(self, syms):
        return soft_links.scan_entry(self.jar, syms)

    def test_symbol_in_class_reached_from_mod_is_hard(self):
        e = self.entry([("method", "net/minecraft/Missing.hard()V")])
        self.assertEqual(e["syms"][0]["holderClass"], "a/Used")
        self.assertEqual(soft_links.soft_verdict(e)[:2], (False, 1))

    def test_symbol_in_class_nothing_reaches_is_soft(self):
        e = self.entry([("method", "other/mod/api/Thing.call()V")])
        self.assertEqual(e["syms"][0]["holderClass"], "a/Orphan")
        self.assertEqual(e["syms"][0]["reach"], 0)
        self.assertEqual(soft_links.soft_verdict(e)[:2], (True, 0))

    def test_symbol_only_in_a_reachable_integration_class_is_soft(self):
        e = self.entry([("method", "other/mod/api/Thing.optional()V")])
        self.assertEqual(e["syms"][0]["holderClass"], "a/compat/JeiPlugin")
        self.assertEqual(e["syms"][0]["reach"], 1)
        self.assertTrue(soft_links.soft_verdict(e)[0])

    def test_symbol_only_in_a_static_method_nothing_calls_is_soft(self):
        e = self.entry([("method", "net/minecraft/Missing.dead()V")])
        self.assertEqual(e["syms"][0]["holderClass"], "a/Helper")
        self.assertEqual(e["syms"][0]["reachnoninteg"], 1)   # the class is reached ...
        self.assertTrue(e["syms"][0]["dead"])                # ... the method is not
        self.assertEqual(soft_links.soft_verdict(e)[:2], (True, 0))

    def test_symbol_in_a_static_method_the_jar_calls_is_hard(self):
        e = self.entry([("method", "net/minecraft/Missing.alive()V")])
        self.assertFalse(e["syms"][0]["dead"])
        self.assertEqual(soft_links.soft_verdict(e)[:2], (False, 1))

    def test_a_soft_link_marker_string_is_a_holder(self):
        e = self.entry([("method", "net/minecraft/Missing.marked()V")])
        self.assertEqual(e["syms"][0]["holderClass"], "a/Marked")
        self.assertEqual(e["syms"][0]["reachnoninteg"], 1)
        self.assertFalse(e["syms"][0]["dead"])
        self.assertEqual(soft_links.soft_verdict(e)[:2], (False, 1))

    def test_symbol_only_in_a_data_generator_is_soft(self):
        e = self.entry([("method", "net/minecraft/Missing.generated()V")])
        self.assertEqual(e["syms"][0]["holderClass"], "a/Recipes")
        self.assertEqual(soft_links.soft_verdict(e)[:2], (True, 0))

    def test_symbol_only_in_a_data_event_handler_is_soft(self):
        e = self.entry([("method", "net/minecraft/Missing.gathered()V")])
        self.assertTrue(e["syms"][0]["dead"])
        self.assertEqual(soft_links.soft_verdict(e)[:2], (True, 0))

    def test_one_hard_symbol_makes_the_jar_hard(self):
        e = self.entry([("method", "other/mod/api/Thing.call()V"), ("method", "net/minecraft/Missing.hard()V")])
        self.assertEqual(soft_links.soft_verdict(e)[:2], (False, 1))


class Cause(unittest.TestCase):
    def test_intermediary_names_in_a_forge_jar_are_not_ours(self):
        self.assertEqual("gap_mod", probe.cause(["net.minecraft.class_1041"]))
        self.assertEqual("gap_shim", probe.cause(["net.minecraft.class_1041", "net.minecraft.world.level.Level.gone"]))
        self.assertEqual("gap_shim", probe.cause(["net.minecraft.class_1041"], fabric=True))


class FabricOnlyMixins(unittest.TestCase):
    """A multi-loader jar whose Forge side names no mixin config: the mixins fabric.mod.json's configs list are Fabric's (FallingTree 2.11.7)."""

    def zip_of(self, entries):
        import io
        buf = io.BytesIO()
        with zipfile.ZipFile(buf, "w") as z:
            for n, data in entries.items():
                z.writestr(n, data)
        return zipfile.ZipFile(io.BytesIO(buf.getvalue()))

    BASE = {"fabric.mod.json": '{"schemaVersion": 1, "id": "a", "mixins": ["a.mixins.json"]}',
            "a.mixins.json": '{"package": "a.fabric.mixin", "mixins": ["WorldMixin"], "client": ["ScreenMixin"]}',
            "a/forge/Main.class": b"\xca\xfe\xba\xbe forge side"}

    def test_the_fabric_configs_mixins_are_listed(self):
        z = self.zip_of(self.BASE)
        self.assertEqual({"a/fabric/mixin/WorldMixin", "a/fabric/mixin/ScreenMixin"}, soft_links.fabric_only_mixin_classes(z))
        self.assertIsNone(soft_links.forge_mixin_classes(z))

    def test_a_class_that_names_the_config_keeps_them(self):
        z = self.zip_of(dict(self.BASE, **{"a/forge/Boot.class": b"\xca\xfe\xba\xbe Mixins.addConfiguration a.mixins.json"}))
        self.assertEqual(set(), soft_links.fabric_only_mixin_classes(z))

    def test_a_forge_only_jar_has_none(self):
        z = self.zip_of({"a/forge/Main.class": b"\xca\xfe\xba\xbe"})
        self.assertEqual(set(), soft_links.fabric_only_mixin_classes(z))


class Verdict(unittest.TestCase):
    def sym(self, **kw):
        base = {"k": "class", "s": "x/Y", "area": "mc", "dep": "Minecraft/Forge", "depid": None, "holders": 1, "reach": 0, "integ": 0, "mixin": 0,
                "super": 0, "reachsuper": 0, "reachnoninteg": 0, "holderClass": "a/B"}
        base.update(kw)
        return base

    def test_mixin_symbols_are_always_hard(self):
        e = {"syms": [self.sym(mixin=1)], "deps": {}}
        self.assertFalse(soft_links.soft_verdict(e)[0])

    def test_other_mods_api_is_hard_only_when_that_mod_is_mandatory(self):
        s = self.sym(area="dep", dep="JEI", depid="jei", reachnoninteg=1)
        self.assertTrue(soft_links.soft_verdict({"syms": [s], "deps": {"jei": False}})[0])
        self.assertFalse(soft_links.soft_verdict({"syms": [s], "deps": {"jei": True}})[0])
        self.assertFalse(soft_links.soft_verdict({"syms": [s], "deps": {}})[0])   # not declared at all: not known to be optional

    def test_a_fabric_name_no_class_of_the_jar_holds_is_soft(self):
        s = self.sym(area="fabric", dep="Fabric intermediary names", holders=0)
        self.assertTrue(soft_links.soft_verdict({"syms": [s], "deps": {}})[0])
        # held by a class that runs: hard as before
        self.assertFalse(soft_links.soft_verdict({"syms": [self.sym(area="fabric", holders=1, reach=1, reachnoninteg=1)], "deps": {}})[0])
        # a Minecraft name nothing holds stays hard
        self.assertFalse(soft_links.soft_verdict({"syms": [self.sym(k="method", holders=0)], "deps": {}})[0])

    def test_a_jar_without_symbols_is_not_soft(self):
        self.assertFalse(soft_links.soft_verdict({"syms": [], "deps": {}})[0])


def classes(pkg, count, *marks):
    return frozenset([f"{pkg}/C{i}.class" for i in range(count)] + list(marks))


class Builds(unittest.TestCase):
    """split_builds: which archives of a folder are builds of one mod, and which of them stands (the shapes of real probe folders)."""

    def test_a_forks_own_version_numbers_do_not_beat_the_mod(self):
        # the other mods of the set link against the archive that stands: the fork gets its own pass, not the mod
        kept, older, passes = probe.split_builds({
            "Reactor-.1.0.27_X53.jar": classes("reactor", 53, "modid:reactor", "modname:reactor"),
            "Reactor-[1.0.27_X87].jar": classes("reactor", 44, "modid:reactor", "modname:reactor"),
            "Reactor-[1.0.26].jar": classes("reactor", 60, "modid:reactor", "modname:reactor"),
            "MY-Reactor-[3.3_X1000].jar": classes("reactor", 40, "modid:reactor", "modname:myreactor"), "user-1.jar": classes("user", 9)}, "1.7.10")
        self.assertEqual(["Reactor-[1.0.27_X87].jar", "user-1.jar"], kept)
        self.assertEqual([(["MY-Reactor-[3.3_X1000].jar", "user-1.jar"], ["MY-Reactor-[3.3_X1000].jar"])], passes)

    def test_a_small_library_without_a_new_declared_version(self):
        self.assertEqual(["Core1.12.2-V1.2.jar"], probe.split_builds({f"Core1.12.2-V1.{i}.jar": classes("core", 4, "modid:core") for i in (1, 2)}, "1.12.2")[0])

    def test_two_mods_with_one_bundled_library_are_no_builds_of_each_other(self):
        jars = {"campfire-1.jar": classes("scala", 90, "modid:campfire"), "sounds-36.jar": classes("scala", 99, "modid:sounds"),
                "ChickLib-1.3.jar": classes("chick/lib", 50), "ChickCore-1.5.jar": classes("chick/lib", 60)}
        self.assertEqual((sorted(jars), {}, []), probe.split_builds(jars, "1.7.10"))

    def test_an_edition_with_its_own_id_and_the_same_name_is_a_build(self):
        kept, older, passes = probe.split_builds({"Map_FP21.10.40.jar": classes("map", 30, "modid:mapfair", "modname:map"),
                                                  "Map_21.10.44.jar": classes("map", 30, "modid:map", "modname:map")}, "1.7.10")
        self.assertEqual(({"Map_FP21.10.40.jar": "Map_21.10.44.jar"}, []), (older, passes))

    def test_a_server_build_never_stands_for_the_client_one(self):
        for client, server in (("Rails_Client_5.0.zip", "Rails_Server_5.0.zip"), ("EE2ClientV1.4.jar", "EE2ServerV1.4.jar"),
                               ("trees-client-A-1.4.jar", "trees-server-A-1.4.jar"), ("mod_zSolarPanel_3_0_client.zip", "mod_zSolar_Panel_3_0_bukkit_r2.zip")):
            self.assertEqual(([client], {server: client}, []), probe.split_builds({client: classes("m", 20), server: classes("m", 21)}, "1.2.5"))
        self.assertFalse(probe.server_build("serverlistfixer-1.0.jar"))


class Kinds(unittest.TestCase):
    def rec(self, **kw):
        r = {"jar": "a.jar", "mc": "1.20.1", "mods": [{"id": "a", "name": "A", "version": "1"}], "result": "links"}
        r.update(kw)
        return r

    def test_an_overridden_final_method_is_not_missing_code_of_another_mod(self):
        sym = probe.dotted("method", "other/mod/Widget.isFocused()Z<final, overridden by other/mod/Sub>")
        self.assertEqual(sym, "other.mod.Widget.isFocused<final, overridden by other.mod.Sub>")
        self.assertEqual(probe.dotted("method", "other/mod/Widget.<final class, extended by other/mod/Sub>"), "other.mod.Widget.<final class, extended by other.mod.Sub>")
        self.assertEqual(probe.dotted("method", "a/B.<init>(I)V"), "a.B.<init>")
        rec = self.rec(result="unresolved", unresolved=1, missing=[sym])
        self.assertEqual(probe.kind(rec), "gap_shim")
        text = probe.note(rec, "x")
        self.assertIn("overridden by other.mod.Sub", text)
        self.assertNotIn("another mod", text)

    def test_kind_precedence(self):
        self.assertEqual(probe.kind(self.rec()), "links")
        self.assertEqual(probe.kind(self.rec(result="unresolved", missing=["net.minecraft.X"])), "gap_shim")
        self.assertEqual(probe.kind(self.rec(result="unresolved", missing=["net.minecraft.X"], soft=True)), "soft")
        self.assertEqual(probe.kind(self.rec(result="unresolved", missing=["other.mod.X.m"])), "gap_mod")
        self.assertEqual(probe.kind(self.rec(result="unresolved", soft=True, hasNative=True)), "soft")   # a native build no longer takes the mod out of the rating
        self.assertEqual(probe.kind(self.rec(result="unresolved", soft=True, hasNative=True, engine="x")), "engine")
        self.assertEqual(probe.kind(self.rec(result="obsolete", hasNative=True, nativeLibrary=True)), "native")   # skipped by the layer itself, nothing to rate
        self.assertEqual(probe.kind(self.rec(result="obsolete", notTranslated="Fabric")), "obsolete")

    def test_forge_language_providers_are_recognised_in_the_jar_and_nested(self):
        """A Forge LANGPROVIDER jar is claimed unloaded by the game (its NeoForge build runs): probe.language_provider, as LegacyModLocator decides it."""
        import io as _io
        with tempfile.TemporaryDirectory() as d:
            def jar(name, entries):
                p = pathlib.Path(d) / name
                with zipfile.ZipFile(p, "w") as z:
                    for n, data in entries.items():
                        z.writestr(n, data)
                return p
            provider = "Manifest-Version: 1.0\r\nFMLModType: LANGPROVIDER\r\n"
            buf = _io.BytesIO()
            with zipfile.ZipFile(buf, "w") as z:
                z.writestr("META-INF/MANIFEST.MF", provider)
            self.assertTrue(probe.language_provider(jar("scala.jar", {"META-INF/MANIFEST.MF": provider})))
            self.assertTrue(probe.language_provider(jar("kff.jar", {"META-INF/MANIFEST.MF": "FMLModType: LIBRARY\r\n",
                                                                   "META-INF/jarjar/lang.jar": buf.getvalue()})))
            self.assertFalse(probe.language_provider(jar("lib.jar", {"META-INF/MANIFEST.MF": "FMLModType: LIBRARY\r\n"})))
            self.assertFalse(probe.language_provider(jar("neo.jar", {"META-INF/MANIFEST.MF": provider, "META-INF/neoforge.mods.toml": ""})))

    def test_a_proven_mod_defect_keeps_the_rating_and_explains_it(self):
        table = {("1.20.1", "a"): {"x.Api.call": "the interface has no such method on Forge either"}}
        rec = probe.annotate_mod_defects(self.rec(result="unresolved", missing=["x.Api.call", "net.minecraft.Y"]), table)
        self.assertEqual(rec["modDefects"], {"x.Api.call": "the interface has no such method on Forge either"})
        self.assertEqual(probe.kind(rec), probe.kind(self.rec(result="unresolved", missing=["x.Api.call", "net.minecraft.Y"])))
        self.assertIn("Not a layer gap (call, the mod's own defect): the interface has no such method on Forge either.", probe.note_links(rec, ""))
        other = probe.annotate_mod_defects(self.rec(result="unresolved", missing=["x.Other.call"]), table)
        self.assertNotIn("modDefects", other)
        self.assertTrue(probe.mod_defects().get(("1.20.1", "betteradvancements")), "the shipped table parses")

    def test_engine_annotation_uses_the_loader_table_per_version(self):
        recs = [self.rec(mc="1.20.1", mods=[{"id": "embeddium", "name": "Embeddium", "version": "1"}]),
                self.rec(mc="1.7.10", mods=[{"id": "embeddium", "name": "x", "version": "1"}]),
                self.rec(mc="1.7.10", result="obsolete", mods=[{"id": "FastCraft", "name": "FastCraft", "version": "1"}]),
                self.rec(mc="1.7.10", mods=[{"id": "inventorytweaks", "name": "Inventory Tweaks", "version": "1"}])]
        probe.annotate_engine(recs)
        self.assertEqual([bool(r.get("engine")) for r in recs], [True, False, True, False])

    def test_a_backport_is_not_needed_only_in_a_compared_version(self):
        recs = [self.rec(mc="1.7.10", result="obsolete", mods=[{"id": "backtonew", "name": "Back To New", "version": "r1.0.0"}]),
                self.rec(mc="1.7.10", mods=[{"id": "backtonew", "name": "Back To New", "version": "99"}]),
                self.rec(mc="1.20.1", mods=[{"id": "copperandtuffbackport", "name": "x", "version": "1.3.0"}]),
                self.rec(mc="1.7.10", mods=[{"id": "backtonew", "version": "r1.0.0"}, {"id": "other", "version": "1"}])]
        probe.annotate_engine(recs)
        self.assertEqual([bool(r.get("engine")) for r in recs], [True, False, False, False])
        self.assertEqual(probe.kind(recs[0]), "engine")
        self.assertIn("mods.loadBackports", probe.note_links(recs[0], ""))
        self.assertIsNone(engine_mods.find("1.7.10", mod_names=["Back To New"]), "a name does not say which version it is")

    def test_an_unresolved_engine_mod_counts_as_engine_in_the_summary(self):
        recs = [self.rec(mc="1.20.1", result="unresolved", missing=["net.minecraft.X"], mods=[{"id": "modernfix", "name": "ModernFix", "version": "5"}]),
                self.rec(mc="1.20.1", result="unresolved", missing=["net.minecraft.X"], mods=[{"id": "somemod", "name": "Some", "version": "1"}]),
                self.rec(mc="1.20.1")]
        probe.annotate_engine(recs)
        self.assertEqual(probe.kind(recs[0]), "engine")
        self.assertEqual(probe.result_counts(recs), {"engine": 1, "unresolved": 1, "links": 1})

    def test_engine_table_names_and_replacement(self):
        row = engine_mods.find("1.7.10", mod_names=["OptiFine HD"])
        self.assertEqual(row["id"], "optifine")
        self.assertIn("Sodium", row["replacement"])
        self.assertIsNone(engine_mods.find("1.7.10", mod_names=["Journeymap"]))
        self.assertIsNone(engine_mods.find("1.7.10", mod_ids=["fastcraft", "other"]))


class Merge(unittest.TestCase):
    def setUp(self):
        self.tmp = pathlib.Path(tempfile.mkdtemp(prefix="rating-merge-"))
        probe.DATA = self.tmp / "mods.json"

    def tearDown(self):
        shutil.rmtree(self.tmp, ignore_errors=True)

    def data(self, mods):
        probe.DATA.write_text(json.dumps({"mods": mods, "hidden": ["Hidden Engine"], "hidden_by_mc": {}}), encoding="utf-8")

    def rec(self, name, **kw):
        r = {"jar": name + ".jar", "mc": "1.20.1", "mods": [{"id": name.lower(), "name": name, "version": "1"}], "result": "links"}
        r.update(kw)
        return r

    def statuses(self, data):
        return {e["name"]: (e["status"], e["source"], e.get("nativeUrl")) for e in data["mods"]}

    def test_soft_loads_native_and_engine_statuses(self):
        self.data([])
        recs = [self.rec("Soft", result="unresolved", unresolved=1, missing=["x.Y"], soft=True, softOff=["JEI"]),
                self.rec("Hard", result="unresolved", unresolved=1, missing=["net.minecraft.Z"], soft=False),
                self.rec("Nat", hasNative=True, nativeUrl="https://modrinth.com/mod/nat"),
                self.rec("NatBad", result="unresolved", unresolved=1, missing=["net.minecraft.Z"], soft=False, hasNative=True, nativeUrl="https://modrinth.com/mod/natbad"),
                self.rec("Eng", engine="e", engineReplacement="Sodium", engineReason="renderer")]
        data, added, _, _, _ = probe.merge(recs, "1.20.1", "2026-11-23", "t")
        st = self.statuses(data)
        self.assertEqual(st["Soft"][0], "loads")
        self.assertEqual(st["Hard"][0], "fails")
        self.assertEqual(st["Nat"], ("loads", "probe", "https://modrinth.com/mod/nat"))   # rated like the rest, with the native hint (2026-12-21)
        self.assertEqual(st["NatBad"], ("fails", "probe", "https://modrinth.com/mod/natbad"))
        self.assertEqual(st["Eng"][0], "engine")
        self.assertIn("JEI", [e for e in data["mods"] if e["name"] == "Soft"][0]["notes"])

    def test_a_coremod_container_counts_as_a_mod_and_says_so(self):
        self.data([])
        r = self.rec("Core", mc="1.7.10")
        r["mods"][0]["source"] = "coremod container"
        data, added, _, _, _ = probe.merge([r], "1.7.10", "2026-12-20", "t")
        self.assertEqual(added, 1)
        e = data["mods"][0]
        self.assertEqual(e["status"], "loads")
        self.assertIn("mod container", e["notes"])

    def test_a_better_source_is_never_overwritten_but_gets_the_native_hint(self):
        self.data([{"name": "Nat", "version": "1", "mc": "1.20.1", "source": "client", "date": "2026-11-01", "status": "works", "notes": "played"}])
        data, _, _, skipped, _ = probe.merge([self.rec("Nat", hasNative=True, nativeUrl="https://modrinth.com/mod/nat")], "1.20.1", "2026-11-23", "t")
        self.assertEqual(skipped, 1)
        e = data["mods"][0]
        self.assertEqual((e["status"], e["source"], e["nativeUrl"]), ("works", "client", "https://modrinth.com/mod/nat"))

    def test_engine_entry_is_added_next_to_a_corpus_result_and_listed_although_hidden(self):
        self.data([{"name": "Hidden Engine", "version": "1", "mc": "1.7.10", "source": "corpus", "date": "d", "status": "fails", "notes": "n"}])
        r = self.rec("Hidden Engine", mc="1.7.10", result="obsolete", engine="h", engineReason="patch")
        data, added, _, _, _ = probe.merge([r], "1.7.10", "2026-11-23", "t")
        self.assertEqual(sorted((e["source"], e["status"]) for e in data["mods"]), [("corpus", "fails"), ("probe", "engine")])


class Cards(unittest.TestCase):
    def test_native_and_engine_are_left_out_of_the_card(self):
        mods = [{"name": "A", "mc": "1.20.1", "source": "probe", "status": "loads"}, {"name": "B", "mc": "1.20.1", "source": "probe", "status": "fails"},
                {"name": "C", "mc": "1.20.1", "source": "probe", "status": "native"}, {"name": "D", "mc": "1.20.1", "source": "probe", "status": "engine"},
                {"name": "E", "mc": "1.20.1", "source": "client", "status": "works"}, {"name": "E", "mc": "1.20.1", "source": "probe", "status": "engine"},
                {"name": "F", "mc": "1.20.1", "source": "corpus", "status": "loads"}, {"name": "F", "mc": "1.20.1", "source": "probe", "status": "engine"}]
        c = card_numbers.cards(mods)["1.20.1"]
        self.assertEqual((c["mods"], c["start_and_run_pct"], c["confirmed_working"], c["native"], c["engine"]), (3, 67, 1, 1, 2))


if __name__ == "__main__":
    unittest.main()
