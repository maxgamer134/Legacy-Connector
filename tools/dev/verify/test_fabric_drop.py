#!/usr/bin/env python3
"""python -m unittest test_fabric_drop (in tools/dev/verify)"""
import contextlib
import io
import json
import os
import sys
import tempfile
import unittest
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import client  # noqa: E402
import fabric_drop  # noqa: E402

TRANSFORM = """[11:06:53] [main/INFO] [Legacy Connector/]: Legacy Connector: 3 Fabric 1.20.1 mods
[11:06:56] [pool-2-thread-12/ERROR] [or.si.co.tr.ja.JarTransformInstance/]: Encountered error while transforming jar file /run/cache/fabric/acf4/mods/first-1.0.jar
java.lang.RuntimeException: Failed to execute task a/b/PlayerMixin.class
\tat java.base/java.util.concurrent.FutureTask.run(FutureTask.java:317) ~[?:?] {}
Caused by: java.util.concurrent.ExecutionException: java.lang.NullPointerException
Caused by: java.lang.NullPointerException: Cannot invoke it
[11:06:57] [pool-2-thread-9/ERROR] [or.si.co.tr.ja.JarTransformInstance/]: Encountered error while transforming jar file C:\\run\\mods\\second-2.0$inner-1.jar
java.lang.IllegalStateException: other
[11:07:05] [main/FATAL] [ne.ne.fm.ModLoader/CORE]: Error during pre-loading phase: [Connector] Error transforming file first-1.0.jar
"""
ENTRY = """[11:07:12] [main/FATAL] [ne.ne.fm.ModLoader/CORE]: Error during pre-loading phase: [Connector] Encountered error during early mod loading
java.lang.RuntimeException: Could not execute entrypoint stage 'main' due to errors, provided by 'third-mod' at 'x.Main'!
\tat TRANSFORMER/minecraft@1.21.1/net.minecraft.server.Main.main(Main.java:124) ~[?:?] {}
Caused by: java.lang.NoClassDefFoundError: lib/Config
Caused by: java.lang.ClassNotFoundException: lib.Config
[11:07:13] [main/ERROR] [minecraft/Main]: Failed to start the minecraft server
"""
SAFEGUARD = "[11:07:22] [main/ERROR] [x/]: Illegal format found `Found 1 incompatible Fabric mod. Details are provided below.\n\n" \
            "Mod file \xa7esecond-2.0.jar\xa7r has failing mixins:\n - \xa7csecond.mixins.json/SlabMixin\xa77#\xa73place\xa7r\n\n`\n"
TICK = """[11:09:00] [Server thread/ERROR] [minecraft/MinecraftServer]: Encountered an unexpected exception
java.lang.NullPointerException: tick
\tat TRANSFORMER/minecraft@1.21.1/net.minecraft.server.MinecraftServer.tick(MinecraftServer.java:1) ~[?:?] {}
\tat TRANSFORMER/third_mod@1.0/x.Main.tick(Main.java:9) ~[?:?] {}
"""
ATTACH = """Exception in thread "main" java.lang.RuntimeException: java.lang.reflect.InvocationTargetException
\tat MC-BOOTSTRAP/cpw.mods.modlauncher@11.0.5/a.B.c(B.java:1)
Caused by: org.spongepowered.asm.mixin.transformer.throwables.MixinTransformerError: An unexpected critical error was encountered
Caused by: org.spongepowered.asm.mixin.transformer.throwables.MixinPreProcessorException: Attach error for second.mixins.json:EntityMixin from mod second during activity: [Transform]
Caused by: java.lang.ClassNotFoundException: net.minecraft.client.Minecraft
"""
CLINIT = """Exception in thread "main" java.lang.RuntimeException: java.lang.reflect.InvocationTargetException
Caused by: java.lang.NoSuchFieldError: Class net.minecraft.world.item.ItemStack does not have member field 'java.text.NumberFormat FORMAT'
\tat TRANSFORMER/minecraft@1.21.1/net.minecraft.world.item.ItemStack.<clinit>(ItemStack.java:181)
"""
SURVIVED = """[13:00:01] [main/ERROR] [mojang/Sheets]: Sheets loaded too early
java.lang.IllegalStateException: Sheets loaded too early
\tat TRANSFORMER/minecraft@1.21.1/net.minecraft.client.renderer.Sheets.<clinit>(Sheets.java:227) ~[?:?] {}
\tat TRANSFORMER/first@1.0/a.Client.init(Client.java:9) ~[?:?] {}
[13:00:20] [Render thread/ERROR] [minecraft/Minecraft]: Reload failed
java.util.concurrent.CompletionException: java.lang.NoSuchMethodError: gone
Caused by: java.lang.NoSuchMethodError: gone
\tat TRANSFORMER/shared_lib@1.0/b.Loader.load(Loader.java:4) ~[?:?] {}
"""
MERGED = """java.lang.RuntimeException: java.lang.NoSuchMethodError: 'int x.Y.z()'
\tat TRANSFORMER/minecraft@1.21.1/net.minecraft.client.main.Main.main(Main.java:114) ~[x.jar%23206!/:?] {re:classloading}
Caused by: java.lang.NoSuchMethodError: 'int x.Y.z()'
\tat TRANSFORMER/minecraft@1.21.1/net.minecraft.core.Registry.handler$dkp000$third_mod$register(Registry.java:1027) ~[x.jar%23206!/:?] {re:mixin}
"""


def jar(folder, name, ident, nested=None):
    with zipfile.ZipFile(os.path.join(folder, name), "w") as z:
        z.writestr("fabric.mod.json", json.dumps({"id": ident}))
        if nested:
            data = io.BytesIO()
            with zipfile.ZipFile(data, "w") as inner:
                inner.writestr("fabric.mod.json", json.dumps({"id": nested}))
            z.writestr("META-INF/jars/" + nested + ".jar", data.getvalue())


class Drop(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.mods = os.path.join(self.temp.name, "mods", "fabric-1.20.1")
        os.makedirs(self.mods)
        jar(self.mods, "first-1.0.jar", "first")
        jar(self.mods, "second-2.0.jar", "second", "shared-lib")
        jar(self.mods, "third-3.0.jar", "third-mod", "shared-lib")

    def blamed(self, text):
        return {n: why for n, (why, _) in fabric_drop.culprits([text], fabric_drop.mods(self.mods)).items()}

    def test_every_jar_the_loader_names(self):
        self.assertEqual({"first-1.0.jar": "a/b/PlayerMixin: java.lang.NullPointerException: Cannot invoke it",
                          "second-2.0.jar": self.blamed(TRANSFORM)["second-2.0.jar"]}, self.blamed(TRANSFORM))

    def test_entrypoint_and_mixin_safeguard(self):
        self.assertEqual({"third-3.0.jar": "java.lang.ClassNotFoundException: lib.Config"}, self.blamed(ENTRY))
        found = self.blamed(SAFEGUARD)
        self.assertEqual(["second-2.0.jar"], list(found))
        self.assertIn("SlabMixin#place", found["second-2.0.jar"])

    def test_a_trace_names_a_mod_only_when_the_loader_names_none(self):
        self.assertEqual(["third-3.0.jar"], list(self.blamed(TICK)))
        self.assertEqual(["third-3.0.jar"], list(self.blamed(ENTRY + TICK)))
        self.assertEqual({}, self.blamed("[11:09:00] [main/ERROR] [x/]: out of memory\n"))

    def test_an_error_the_game_went_on_from_is_not_what_ended_it(self):
        self.assertEqual({"second-2.0.jar": "last trace with a mod in it: java.lang.NoSuchMethodError: gone"}, self.blamed(SURVIVED))
        self.assertEqual(["third-3.0.jar"], list(self.blamed(TICK.replace("/ERROR]", "/FATAL]", 1) + SURVIVED)))
        crash = "---- Minecraft Crash Report ----\n\njava.lang.NullPointerException: tick\n\tat TRANSFORMER/first@1.0/a.B.c(B.java:1)\n"
        found = fabric_drop.culprits([SURVIVED, crash], fabric_drop.mods(self.mods))
        self.assertEqual(["first-1.0.jar"], list(found))

    def test_a_crash_report_stacktrace_section_names_its_exception(self):
        crash = ("---- Minecraft Crash Report ----\n\nDescription: Ticking entity\n\njava.lang.NullPointerException: no attribute\n\tat a.b(C.java:1)\n\n"
                 "-- Head --\nStacktrace:\n\tat TRANSFORMER/first@1.0/a.B.c(B.java:1)\n")
        why = fabric_drop.culprits([crash], fabric_drop.mods(self.mods))["first-1.0.jar"][0]
        self.assertEqual("last trace with a mod in it: java.lang.NullPointerException: no attribute", why)

    def test_the_sheets_warning_alone_blames_nobody(self):
        only = ("[13:00:01] [Render thread/ERROR] [minecraft/Sheets]: net.minecraft.client.renderer.Sheets loaded too early, modded registry-based materials may not work correctly\n"
                "java.lang.IllegalStateException\n"
                "\tat TRANSFORMER/first@1.0/a.Client.init(Client.java:9) ~[?:?] {}\n")
        self.assertEqual({}, fabric_drop.culprits([only], {"first.jar": ["first"]}))

    def test_a_mixin_that_ends_the_game(self):
        self.assertEqual({"second-2.0.jar": "java.lang.ClassNotFoundException: net.minecraft.client.Minecraft"}, self.blamed(ATTACH))
        self.assertEqual(["third-3.0.jar"], list(self.blamed(MERGED)))

    def test_an_error_that_names_no_mod_is_the_one_the_layer_noted(self):
        folder = os.path.join(self.temp.name, ".legacyconnector")
        os.makedirs(folder)
        with open(os.path.join(folder, "fabric-failed.tsv"), "w", encoding="utf-8") as f:
            f.write("gone.jar|1|2\tb\t-\told\nsecond-2.0.jar|1|2\tb\t-\tjava.lang.NoSuchFieldError: FORMAT, from its mixin a/B\n")
        notes = fabric_drop.noted(self.mods)
        jars = fabric_drop.mods(self.mods)
        self.assertEqual({"second-2.0.jar": ("java.lang.NoSuchFieldError: FORMAT, from its mixin a/B", [])}, fabric_drop.culprits([CLINIT], jars, notes))
        self.assertEqual({}, fabric_drop.culprits([CLINIT], jars))
        self.assertEqual(["third-3.0.jar"], list(fabric_drop.culprits([ENTRY], jars, notes)), "the loader's own word comes first")

    def test_the_jar_leaves_the_folder_and_is_noted(self):
        aside, record = os.path.join(self.temp.name, "aside"), os.path.join(self.temp.name, "record.json")
        with contextlib.redirect_stdout(io.StringIO()) as said:
            fabric_drop.take_out(self.mods, aside, record, [ENTRY])
            fabric_drop.take_out(self.mods, aside, record, [TRANSFORM])
        self.assertEqual([], os.listdir(self.mods))
        with open(record, encoding="utf-8") as f:
            self.assertEqual({"first-1.0.jar", "second-2.0.jar", "third-3.0.jar"}, set(json.load(f)))
        self.assertIn("Fabric mod taken out: third-3.0.jar: ", said.getvalue())


class ClientStartsAgain(unittest.TestCase):
    def run_with(self, answers, blamed):
        sc = client.parse_scenario("x", "mods: fabric-1.20.1 a.jar\nmods: fabric-1.20.1 b.jar\nwait 1\n")
        starts, found = [], list(blamed)

        def scenarios(scs, out_root, without=()):
            starts.append(sorted(without))
            return [answers[len(starts) - 1]]
        old = client.run_scenarios, fabric_drop.take_out
        client.run_scenarios, fabric_drop.take_out = scenarios, lambda *a: found.pop(0)
        try:
            with contextlib.redirect_stdout(io.StringIO()):
                return client.run_group([sc], "out"), starts
        finally:
            client.run_scenarios, fabric_drop.take_out = old

    def test_the_folder_of_each_version_is_asked(self):
        sc = client.parse_scenario("x", "mods: fabric-1.19.2 a.jar\nmods: fabric-1.18.2 b.jar\nmods: . lib.jar\nwait 1\n")
        answers, asked = [("FAIL", "the game crashed: x before the world loaded"), ("PASS", "")], []
        old = client.run_scenarios, fabric_drop.take_out
        client.run_scenarios = lambda scs, out_root, without=(): [answers.pop(0)]
        fabric_drop.take_out = lambda folder, *a: asked.append(os.path.basename(folder)) or ({"a.jar": "why"} if folder.endswith("1.19.2") else {})
        try:
            with contextlib.redirect_stdout(io.StringIO()):
                result = client.run_group([sc], "out")
        finally:
            client.run_scenarios, fabric_drop.take_out = old
        self.assertEqual(["fabric-1.18.2", "fabric-1.19.2"], asked)
        self.assertIn("a.jar (why)", result[0][1])

    def test_without_the_mod_that_ended_it(self):
        crash = ("FAIL", "the game crashed: x before the world loaded")
        results, starts = self.run_with([crash, ("PASS", "")], [{"a.jar": "why"}])
        self.assertEqual([[], ["a.jar"]], starts)
        self.assertEqual("FAIL", results[0][0])
        self.assertIn("a.jar (why)", results[0][1])
        self.assertIn("PASS", results[0][1])

    def test_a_mod_left_out_for_a_missing_requirement_is_counted_apart(self):
        mods = [("fabric-1.20.1", "a-1.jar"), ("fabric-1.20.1", "b-1.jar"), ("fabric-1.20.1", "c-1.jar"), (".", "lib.jar")]
        log = ("[x/WARN]: Legacy Connector: b-1.jar is not loaded: it needs Porting Lib, which it expects another mod to bring\n"
               "[x/INFO]: Fabric 1.20.1 mods: 1 loaded, 0 failed; loaded [a]; not loaded []\n")
        self.assertEqual("Fabric mods: 1 loaded, 1 failed, 1 left out; left out: b-1.jar: it needs Porting Lib, which it expects another mod to bring",
                         client.fabric_note(mods, log))
        self.assertEqual("Fabric mods: 0 loaded, 3 failed, 0 left out", client.fabric_note(mods, ""))
        self.assertIsNone(client.fabric_note(mods[3:], log))

    def test_no_second_start_without_a_name_or_after_a_wrong_answer(self):
        self.assertEqual(1, len(self.run_with([("FAIL", "the game crashed: x")], [{}])[1]))
        self.assertEqual(1, len(self.run_with([("FAIL", "step line 3: wrong answer")], [])[1]))
        self.assertEqual(([("PASS", "")], [[]]), self.run_with([("PASS", "")], []))


if __name__ == "__main__":
    unittest.main()
