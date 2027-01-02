import contextlib
import io
import os
import re
import sys
import tempfile
import unittest
import unittest.mock
import shutil
import subprocess
import threading
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import client

TEXT = """# comment
mods: 1.7.10 Thaumcraft-1.7.10
mods: 1.12.2 some mod.jar
world: minecraft:normal

cmd /give @s minecraft:bow
wait 20
expect ^a :: b :: c
logabsent Stack.*Error
shot one
"""


class ParseTest(unittest.TestCase):
    def _dir(self, files):
        d = tempfile.mkdtemp()
        self.addCleanup(shutil.rmtree, d, True)
        for n, t in files.items():
            with open(os.path.join(d, n + ".txt"), "w", encoding="utf-8") as f:
                f.write(t)
        return d

    def test_steps_from_another_scenario(self):
        d = self._dir({"shared": "mods: 1.7.10 Other-1.7.10\nworld: minecraft:normal\nwait 5\nexpect ^ok$ :: 'ok'\nshot shared",
                       "inner": "mods: 1.6.4 X\nsteps: shared"})
        sc = client.parse_scenario("v164", "mods: 1.6.4 Mod-1.6.4\nwait 1\nsteps: shared\nlogabsent Error", d)
        # only this file's jars and world; the referenced steps run where the line stands
        self.assertEqual(sc.mods, [("1.6.4", "Mod-1.6.4")])
        self.assertEqual(sc.world, "minecraft:flat")
        self.assertEqual([st.kind for st in sc.steps], ["control", "control", "expect", "shot", "logabsent"])
        self.assertEqual(sc.steps_from, ["shared"])
        # nested references are followed and listed
        self.assertEqual(client.parse_scenario("outer", "steps: inner", d).steps_from, ["inner", "shared"])

    def test_failures_all_goes_on_after_a_check_only(self):
        steps = "expect ^a :: 1\nwait 5\nlogabsent x"
        sc = client.parse_scenario("s", "failures: all\n" + steps)
        self.assertEqual([True, False, True], [client.goes_on(sc, st) for st in sc.steps])
        sc = client.parse_scenario("s", steps)
        self.assertEqual([False] * 3, [client.goes_on(sc, st) for st in sc.steps])
        with self.assertRaises(client.ScenarioError):
            client.parse_scenario("s", "failures: some\n" + steps)

    def test_steps_from_a_missing_scenario_fails(self):
        d = self._dir({})
        with self.assertRaisesRegex(client.ScenarioError, "steps from nope: no such scenario"):
            client.parse_scenario("x", "mods: 1.6.4 Mod\nsteps: nope", d)
        for bad in ("steps:", "steps: a/b", "steps: a.txt"):
            with self.assertRaises(client.ScenarioError):
                client.parse_scenario("x", bad, d)

    def test_circular_steps_fail(self):
        d = self._dir({"a": "steps: b", "b": "wait 1\nsteps: a"})
        with self.assertRaisesRegex(client.ScenarioError, "circular"):
            client.parse_scenario("a", "steps: b", d)
        with self.assertRaisesRegex(client.ScenarioError, "circular"):
            client.parse_scenario("self", "steps: self", self._dir({"self": "steps: self"}))

    def test_parse(self):
        sc = client.parse_scenario("x", TEXT)
        self.assertEqual(sc.mods, [("1.7.10", "Thaumcraft-1.7.10"), ("1.12.2", "some mod.jar")])
        self.assertEqual(sc.world, "minecraft:normal")
        self.assertEqual([s.kind for s in sc.steps], ["control", "control", "expect", "logabsent", "shot"])
        e = sc.steps[2]
        self.assertEqual((e.pattern, e.js, e.no), ("^a", "b :: c", 8))
        self.assertEqual(sc.steps[4].text, "one")

    def test_expect_within(self):
        sc = client.parse_scenario("x", "expect within 90 ^done :: a()\nexpect ^b :: c()")
        self.assertEqual([(s.within, s.pattern, s.js) for s in sc.steps], [(90, "^done", "a()"), (None, "^b", "c()")])
        with self.assertRaises(client.ScenarioError):
            client.parse_scenario("x", "expect within 90 ^done")

    def test_expect_within_asks_until_the_answer_matches(self):
        answers = iter(["not yet", "not yet", "done 3"])
        sent = []

        class Cl:
            def send(self, line, timeout):
                sent.append(line)
                return next(answers)
        saved = client.time.sleep
        client.time.sleep = lambda s: None
        try:
            st = client.parse_scenario("x", "expect within 30 ^done :: f()").steps[0]
            self.assertIsNone(client.run_step(Cl(), st))
            self.assertEqual(sent, ["js f()"] * 3)
            st = client.parse_scenario("x", "expect within 0 ^done :: f()").steps[0]   # the limit passed: one ask, then the failure
            answers = iter(["not yet"])
            self.assertIn("expected /^done/", client.run_step(Cl(), st))
        finally:
            client.time.sleep = saved

    def test_a_failed_expect_tells_its_first_answer(self):
        """The first ask places a block and answers; from the second on the block is there and the line answers otherwise."""
        class Cl:
            asks = 0

            def send(self, line, timeout):
                self.asks += 1
                clock[0] += 10
                return "fence wall" if self.asks == 1 else "no block"
        clock = [0]
        saved = client.time.sleep, client.time.time
        client.time.sleep, client.time.time = lambda s: None, lambda: clock[0]
        try:
            st = client.parse_scenario("x", "expect ^fence wall torch$ :: f()").steps[0]
            self.assertEqual("expected /^fence wall torch$/ but the game answered: fence wall (and at ask 2: no block)", client.run_step(Cl(), st))
            st = client.parse_scenario("x", "expect ^no block$ :: f()").steps[0]
            out = io.StringIO()
            with contextlib.redirect_stderr(out):
                self.assertIsNone(client.run_step(Cl(), st))
            self.assertIn("line 1 matched at ask 2, first answer: fence wall", out.getvalue())
        finally:
            client.time.sleep, client.time.time = saved

    def test_fatal_fall(self):
        def line(text):
            return client.fatal_fall(client.parse_scenario("x", text))
        self.assertEqual(line("cmd /gamemode survival\nwait 60\ncmd /clear\nwait 40"), 1)
        self.assertEqual(line("cmd /gamemode survival\n" + "cmd /fill 0 148 0 1 148 1 stone\n" * 4 + "cmd /tp @s 0 149 0"), 1)  # sonicraft1201-portal's first run
        self.assertIsNone(line("cmd /gamerule fallDamage false\ncmd /gamemode survival\nwait 200"))
        self.assertIsNone(line("cmd /tp @s 0 149 0\ncmd /gamemode survival\nwait 200"))
        self.assertIsNone(line("cmd /gamemode survival\ncmd /tp @s 0 149 0\nwait 200"))
        self.assertIsNone(line("cmd /fill -6 148 -6 6 148 6 minecraft:stone\ncmd /gamemode survival\nwait 200"))
        self.assertIsNone(line("wait 200\ncmd /clear"))

    def test_player_mode(self):
        def mode(text):
            return client.player_mode(client.parse_scenario("x", text))
        self.assertEqual("safe", mode("cmd /gamemode survival\ncmd /tp @s 0 149 0\nshot a"))
        self.assertEqual("mortal", mode("expect ^20 :: mc.player.getHealth()"))
        self.assertEqual("falls", mode("expect true :: mc.player.isFallFlying()"))
        self.assertEqual("real", mode("cmd /gamerule fallDamage true\nexpect ^1 :: mc.player.getHealth()"))
        self.assertEqual("safe", mode("player: safe\nexpect ^20 :: mc.player.getHealth()"))
        # placing the player as a scenario did before says nothing about falling
        self.assertEqual("safe", mode("js p.getAbilities().flying=true;p.onUpdateAbilities()"))
        self.assertEqual(["player real"], [s.text for s in client.parse_scenario("x", "player real").steps])
        with self.assertRaises(client.ScenarioError):
            client.parse_scenario("x", "player: immortal\nwait 1")

    def test_player_state(self):
        class Cl:
            def send(self, line, timeout):
                return "DEAD SURVIVAL"

        class Gone:
            def send(self, line, timeout):
                raise RuntimeError("the game exited")
        self.assertEqual(client.player_state(Cl()), " [player: DEAD SURVIVAL]")
        self.assertEqual(client.player_state(Gone()), "")

    def test_scripts(self):
        sc = client.parse_scenario("x", "mods: . kubejs-neoforge\nscript: 1.12.2 a.zs\nwait 1")
        self.assertEqual(sc.mods, [(".", "kubejs-neoforge")])
        self.assertEqual(sc.scripts, [("1.12.2", "a.zs")])
        self.assertEqual(client.parse_scenario("x", "wait 1").scripts, [])
        for bad in ["script: 1.12.2\nwait 1", "script: 1.12.2 ../a.zs\nwait 1"]:
            with self.assertRaises(client.ScenarioError, msg=bad):
                client.parse_scenario("x", bad)

    def test_data(self):
        sc = client.parse_scenario("x", "mods: b1.7.3 Millenaire_0.9_b173\ndata: Millenaire_0.9_data_b173\nwait 1")
        self.assertEqual(sc.data, ["Millenaire_0.9_data_b173"])
        self.assertEqual(client.parse_scenario("x", "wait 1").data, [])
        with self.assertRaises(client.ScenarioError):
            client.parse_scenario("x", "data:\nwait 1")

    def test_extract_data(self):
        import tempfile, zipfile
        with tempfile.TemporaryDirectory() as tmp:
            archive = os.path.join(tmp, "d.zip")
            with zipfile.ZipFile(archive, "w") as z:
                z.writestr("mod/plans/custom/", "")
                z.writestr("mod/config.txt", "a=1")
            game = os.path.join(tmp, "game")
            os.makedirs(game)
            self.assertEqual(client.extract_data(archive, game), 1)
            self.assertTrue(os.path.isdir(os.path.join(game, "mod", "plans", "custom")), "empty folders are kept")
            bad = os.path.join(tmp, "bad.zip")
            with zipfile.ZipFile(bad, "w") as z:
                z.writestr("../escape.txt", "x")
            with self.assertRaises(client.ScenarioError):
                client.extract_data(bad, game)

    def test_default_world(self):
        self.assertEqual(client.parse_scenario("x", "wait 1").world, "minecraft:flat")

    def test_errors(self):
        for bad in ["expect nothing", "expect (  :: js", "logabsent (", "mods: onlyversion\nwait 1", "# nothing"]:
            with self.assertRaises(client.ScenarioError, msg=bad):
                client.parse_scenario("x", bad)

    def test_shipped_scenarios_parse(self):
        d = os.path.join(os.path.dirname(os.path.abspath(__file__)), "scenarios")
        for f in (x for x in os.listdir(d) if x.endswith(".txt")):
            with open(os.path.join(d, f), encoding="utf-8") as fh:
                client.parse_scenario(f, fh.read())


class ActingExpectTest(unittest.TestCase):
    """An expect within runs its JavaScript once a second: JavaScript that acts must keep a wait and a plain expect."""

    def parse(self, js):
        return client.parse_scenario("x", "expect within 20 ^ok :: " + js)

    def test_acting_calls_are_refused(self):
        for js in ["e.legacy().switchOrientation()", "l.setBlock(p, s, 3)", "l.addFreshEntity(z)", "p.teleportTo(0,0,0)",
                   "mc.options.setCameraType(x)", "z.discard()", "mc.execute(function(){})", "w.useOn(ctx)", "t.removePlayerTeam(t)"]:
            with self.assertRaises(client.ScenarioError, msg=js) as cm:
                self.parse(js)
            self.assertIn("acts", str(cm.exception))

    def test_reads_pass(self):
        for js in ["server.executeBlocking(function(){r=l.getBlockState(p)})", "f.setAccessible(true); f.get(o)", "server.submit(s).get()",
                   "p.onGround()", "o.push(x); m.put('a', 1)"]:
            self.assertEqual(self.parse(js).steps[0].within, 20, js)

    def test_plain_expect_may_act(self):
        # a plain expect keeps its short retry after a wait: the rule is about expect within only
        self.assertEqual(client.parse_scenario("x", "wait 100\nexpect ^ok :: e.switchOrientation()").steps[1].kind, "expect")

    def test_check_command(self):
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            self.assertEqual(client.check_main(["bc147-mining-below-zero"]), 0)
        self.assertIn("1 scenario(s) checked, 0 bad", out.getvalue())


class GroupTest(unittest.TestCase):
    """plan_units: scenarios with the same mods and world share one client; solo_reason keeps the others apart."""

    def setUp(self):
        self.tmp = tempfile.mkdtemp()
        os.makedirs(os.path.join(self.tmp, "scenarios"))
        self.saved_here, self.env = client.HERE, dict(os.environ)
        client.HERE = self.tmp
        for k in ("VERIFY_KEEP_SAVES", "VERIFY_EXTRA", "VERIFY_GROUP_MAX"):
            os.environ.pop(k, None)

    def tearDown(self):
        client.HERE = self.saved_here
        os.environ.clear()
        os.environ.update(self.env)
        shutil.rmtree(self.tmp, ignore_errors=True)

    def write(self, name, text):
        with open(os.path.join(self.tmp, "scenarios", name + ".txt"), "w", encoding="utf-8") as f:
            f.write(text)

    def test_same_mods_and_world_share_a_client(self):
        self.write("a", "mods: 1.7.10 X\nwait 1")
        self.write("b", "mods: 1.7.10 Y\nwait 1")
        self.write("c", "mods: 1.7.10 X\nexpect ^x :: 1")
        self.write("d", "mods: 1.7.10 X\nworld: minecraft:normal\nwait 1")
        self.write("e", "wait 1")   # no mods: alone
        self.assertEqual(client.plan_units(["a", "b", "c", "d", "e", "zz"]), [["a", "c"], ["b"], ["d"], ["e"], ["zz"]])
        self.assertEqual(client.plan_units(["a", "c"], group=False), [["a"], ["c"]])
        os.environ["VERIFY_KEEP_SAVES"] = "1"
        self.assertEqual(client.plan_units(["a", "c"]), [["a"], ["c"]])

    def test_group_size_cap(self):
        for n in "abc":
            self.write(n, "mods: 1.7.10 X\nwait 1")
        os.environ["VERIFY_GROUP_MAX"] = "2"
        self.assertEqual(client.plan_units(["a", "b", "c"]), [["a", "b"], ["c"]])

    def test_solo_reasons(self):
        def reason(text):
            return client.solo_reason(client.parse_scenario("x", "mods: 1.7.10 X\n" + text))
        self.assertIsNone(reason("cmd /gamerule doMobSpawning true\nexpect ^1 :: server.overworld().getGameTime()"))
        self.assertEqual(reason("server:\nwait 1"), "server")
        self.assertEqual(reason("script: 1.7.10 a.zs\nwait 1"), "scripts or data")
        self.assertEqual(reason("js mc.options.narrator().set(x)"), "mc.options")
        self.assertEqual(reason("title"), "title")
        self.assertEqual(reason("expect ^a :: java.lang.System.setProperty('a','b')"), "System.setProperty")
        self.assertEqual(reason("expect ^a :: read('config/x.toml')"), "config/")

    def test_restart_and_later(self):
        head = "mods: 1.12.2 Old\nmods: 1.20.1 New\nlater: New\n"
        sc = client.parse_scenario("x", head + "wait 1\nrestart +New\nrestart\nrestart -New")
        self.assertEqual(["New"], sc.later)
        self.assertEqual(["control", "restart", "restart", "restart"], [st.kind for st in sc.steps])
        self.assertEqual("restart", client.solo_reason(sc))
        self.assertEqual("restart", client.solo_reason(client.parse_scenario("x", "mods: 1.12.2 Old\nlater: Old\nwait 1")))
        for bad in ("restart New", "restart +Newer", "restart -"):
            with self.assertRaises(client.ScenarioError):
                client.parse_scenario("x", head + bad)
        with self.assertRaises(client.ScenarioError):
            client.parse_scenario("x", "mods: 1.12.2 Old\nlater: New\nwait 1")
        with self.assertRaises(client.ScenarioError):
            client.parse_scenario("x", "server:\nmods: 1.12.2 Old\nrestart")

    def test_mods_come_and_go(self):
        with tempfile.TemporaryDirectory() as d:
            jars = []
            for ver, name in (("1.12.2", "Old-1.jar"), ("1.20.1", "New-2.jar"), (".", "lib.jar")):
                p = os.path.join(d, "jars", name)
                os.makedirs(os.path.dirname(p), exist_ok=True)
                open(p, "w").close()
                jars.append((ver, p))
            mods, game = [("1.12.2", "Old"), ("1.20.1", "New"), (".", "lib")], os.path.join(d, "game")

            def there():
                return sorted(f for _, _, fs in os.walk(os.path.join(game, "mods")) for f in fs)
            client.change_mods("restart +Old +lib +New", mods, jars, game)
            self.assertEqual(["New-2.jar", "Old-1.jar", "lib.jar"], there())
            self.assertTrue(os.path.isfile(os.path.join(game, "mods", "1.20.1", "New-2.jar")))
            client.change_mods("restart -New", mods, jars, game)
            self.assertEqual(["Old-1.jar", "lib.jar"], there())
            client.change_mods("restart -New", mods, jars, game)
            client.change_mods("restart", mods, jars, game)
            self.assertEqual(["Old-1.jar", "lib.jar"], there())

    def test_new_world_clock_stops_before_it_is_set(self):
        # a clock set to noon and stopped a few ticks later stands at 6051, not 6000 (BuildCraft 1.4.7's redstone engine then never runs)
        setup = list(client.WORLD_SETUP)
        self.assertLess(setup.index("cmd /gamerule doDaylightCycle false"), setup.index("cmd /time set noon"))

    def test_log_leaves_out_the_earlier_scenarios_of_a_group(self):
        d = os.path.join(self.tmp, "game")
        os.makedirs(os.path.join(d, "logs"))
        with open(os.path.join(d, "logs", "latest.log"), "w", encoding="utf-8") as f:
            f.write("launch|first scenario|second scenario")
        cl = client.Client(d)
        self.assertEqual(cl.log(), "launch|first scenario|second scenario")
        cl.log_skip = (len("launch|"), len("launch|first scenario|"))
        self.assertEqual(cl.log(), "launch|second scenario")


class ServerTest(unittest.TestCase):
    def test_server_header_and_bare_connect(self):
        sc = client.parse_scenario("t", "mods: b1.7.3 Rei\nserver: 25799\nconnect\nwait 5\n")
        self.assertEqual(25799, sc.server)
        self.assertEqual("connect 127.0.0.1:25799", sc.steps[0].text)
        self.assertEqual("wait 5", sc.steps[1].text)

    def test_default_port_and_explicit_address_kept(self):
        sc = client.parse_scenario("t", "server:\nconnect example.test:1\n")
        self.assertEqual(int(client.os.environ.get("VERIFY_SERVER_PORT", "25760")), sc.server)
        self.assertEqual("connect example.test:1", sc.steps[0].text)

    def test_bare_connect_without_server_is_an_error(self):
        with self.assertRaises(client.ScenarioError):
            client.parse_scenario("t", "connect\n")
        with self.assertRaises(client.ScenarioError):
            client.parse_scenario("t", "server: abc\nwait 1\n")

    def test_serverrestart_needs_a_server(self):
        sc = client.parse_scenario("t", "server:\nconnect\nserverrestart\n")
        self.assertEqual("serverrestart", sc.steps[1].kind)
        with self.assertRaises(client.ScenarioError):
            client.parse_scenario("t", "serverrestart\n")

    def restarted(self, saves):
        """A stand-in server process restarted once: (what restart answered, the server, its result folder's files)."""
        import sys
        import tempfile
        with tempfile.TemporaryDirectory() as d:
            os = client.os
            server = client.Server(os.path.join(d, "game"), 25760)
            os.makedirs(os.path.join(server.dir, "world"))
            out = os.path.join(d, "out")
            os.makedirs(out)
            server.log = os.path.join(out, "server.log")
            server.env = dict(os.environ)
            os.makedirs(os.path.join(server.dir, "logs"))
            # its log has the line of an earlier save-all; only what comes after the stop counts
            server.cmd = [sys.executable, "-c", "import os, sys; f = open('logs/latest.log', 'w'); "
                          "f.write('All dimensions are saved\\nstart of %%d\\n' %% os.getpid()); f.flush(); print('[x]: Done (1s)', flush=True); "
                          "sys.stdin.readline(); f.write(%r); f.close()" % ("ThreadedAnvilChunkStorage: All dimensions are saved" if saves else "Stopping server")]
            server.launch(60)
            first = server.proc.pid
            bad = server.restart(60)
            running = server.proc.poll() is None
            new = server.proc.pid != first
            self.starts_seen = len(re.findall(r"start of \d+", server.whole_log()))
            server.stop()
            return bad, running and new, os.path.isdir(os.path.join(server.dir, "world")), sorted(os.listdir(out))

    def test_a_restart_is_a_new_process_on_the_same_world(self):
        self.assertEqual((None, True, True, ["server-latest.log", "server-start1-latest.log", "server-start1.log", "server.log"]), self.restarted(True))
        self.assertEqual(2, self.starts_seen, "serverlogabsent reads the first start's log too")

    def test_a_server_that_did_not_save_fails_the_restart(self):
        bad, running, world, _ = self.restarted(False)
        self.assertIn("without saving its world", bad)
        self.assertFalse(running)
        self.assertTrue(world)

    def test_the_client_leaves_before_the_server_stops_and_joins_again(self):
        done = []

        class Cl:
            def send(self, text, timeout):
                done.append(text)
                return "ok" if text == "title" else "connected 127.0.0.1:25760"

        class Srv:
            port = 25760

            def restart(self, timeout):
                done.append("restart")

        self.assertIsNone(client.run_step(Cl(), client.Step("serverrestart", "serverrestart", 1), Srv()))
        self.assertEqual(["title", "restart", "connect 127.0.0.1:25760"], done)

    def test_server_properties(self):
        props = client.server_properties(25760, "minecraft:flat")
        self.assertIn("server-port=25760", props)
        self.assertIn("online-mode=false", props)
        self.assertIn("level-type=minecraft\\:flat", props)
        self.assertIn("generator-settings=", props)
        self.assertNotIn("generator-settings=", client.server_properties(25760, "minecraft:normal"))

    def test_serverexpect_asks_the_dedicated_server(self):
        sc = client.parse_scenario("x", "server:\nserverexpect ^players 1$ :: 'players ' + server.getPlayerCount()\n")
        self.assertEqual("serverexpect", sc.steps[0].kind)
        self.assertEqual("^players 1$", sc.steps[0].pattern)
        with self.assertRaises(client.ScenarioError):
            client.parse_scenario("x", "serverexpect a :: b\n")
        d = tempfile.mkdtemp()
        try:
            srv = client.Server(os.path.join(d, "g"), 25799)
            os.makedirs(srv.scripts)

            def answer():
                js = os.path.join(srv.scripts, "step1.js")
                while not os.path.exists(js):
                    time.sleep(0.02)
                with open(os.path.join(srv.scripts, "step1.txt"), "w") as f:
                    f.write("players 1\n")
                os.replace(js, js + ".done")
            t = threading.Thread(target=answer)
            t.start()
            self.assertIsNone(client.run_step(None, sc.steps[0], srv))
            t.join()
            self.assertIn("no answer", srv.eval("1", 0.1))
        finally:
            shutil.rmtree(d)

    def test_serverlogabsent_reads_the_server_log(self):
        sc = client.parse_scenario("x", "server:\nserverlogabsent invalid dist\n")
        self.assertEqual("serverlogabsent", sc.steps[0].kind)
        self.assertEqual("invalid dist", sc.steps[0].pattern)
        with self.assertRaises(client.ScenarioError):
            client.parse_scenario("x", "serverlogabsent invalid dist\n")
        d = tempfile.mkdtemp()
        try:
            srv = client.Server(d, 25799)
            self.assertIsNone(client.run_step(None, sc.steps[0], srv))  # no log yet
            os.makedirs(os.path.join(srv.dir, "logs"))
            with open(os.path.join(srv.dir, "logs", "latest.log"), "w") as f:
                f.write("ok\n[ERROR]: Attempted to load class x for invalid dist DEDICATED_SERVER\n")
            self.assertIn("invalid dist", client.run_step(None, sc.steps[0], srv))
        finally:
            shutil.rmtree(d, ignore_errors=True)
            shutil.rmtree(d + "-server", ignore_errors=True)

    def test_server_command_is_long_lived(self):
        ov = ["-D%s=%s" % kv for kv in client.SERVER_OVERRIDES.items()]
        cmd = client.server_command(["java", "-Dlegacyconnector.autostopTicks=700", "-Dlegacytest.autostop=true", "-Xmx3G", "Main", "--nogui"])
        self.assertEqual(["java"] + ov + ["-Dlegacyconnector.autostopTicks=0", "-Dlegacytest.autostop=false", "-Xmx3G", "Main", "--nogui"], cmd)
        # properties in an argfile: the overrides follow it (the last -D wins) and come before the main class
        cmd = client.server_command(["java", "-Xmx3G", "@build/serverSubTestRunVmArgs.txt", "-cp", "x", "Main", "@build/serverSubTestRunProgramArgs.txt"])
        self.assertEqual(["java", "-Xmx3G", "@build/serverSubTestRunVmArgs.txt"] + ov + ["-cp", "x", "Main", "@build/serverSubTestRunProgramArgs.txt"], cmd)
        self.assertIn("-Dlegacyconnector.entitySelfTest=false", ov)

    def test_offline_uuid_matches_java(self):
        # Java: UUID.nameUUIDFromBytes("OfflinePlayer:Notch".getBytes(UTF_8))
        self.assertEqual("b50ad385-829d-3141-a216-7e7d7539ba7f", client.offline_uuid("Notch"))
        self.assertIn('"name": "Dev"', client.server_ops(["Dev"]))

    def test_connect_answers(self):
        self.assertTrue(client.bad_control_answer("connect failed: Connection refused"))
        self.assertFalse(client.bad_control_answer("connected localhost:25760"))
        self.assertEqual(240, client.step_timeout(client.Step("control", "connect", 1, text="connect localhost:1")))


class MatchTest(unittest.TestCase):
    def test_matches(self):
        self.assertTrue(client.matches("LegacyScreen", "x.y.LegacyScreen\n"))
        self.assertTrue(client.matches("^15$", " 15 \n"))
        self.assertFalse(client.matches("^15$", "150"))
        self.assertTrue(client.matches("a.b", "a\nb"))
        self.assertFalse(client.matches("true", "none"))

    def test_log_hit(self):
        self.assertEqual(client.log_hit("Stack.*Error", "a\n  java.lang.StackOverflowError: x\nb"), "java.lang.StackOverflowError: x")
        self.assertIsNone(client.log_hit("Stack.*Error", "fine"))

    def test_log_hit_skips_stall_samples(self):
        samples = ("[WARN] frame took 900 ms\n    server thread, 2 of 54 samples:\n        at java.lang.Error.<init>(Error.java:67)\n"
                   "        at java.lang.IncompatibleClassChangeError.<init>(IncompatibleClassChangeError.java:54)\n")
        self.assertIsNone(client.log_hit("IncompatibleClassChangeError", samples))
        self.assertEqual(client.log_hit("IncompatibleClassChangeError", samples + "java.lang.IncompatibleClassChangeError: x"),
                         "java.lang.IncompatibleClassChangeError: x")

    def test_a_dropped_renderer_fails_the_scenario(self):
        log = "[Render thread/ERROR] Legacy Connector: the renderer a.b.TotemRenderer failed and is left out from now on (its blocks draw without it)\n"
        plain = client.parse_scenario("x", "wait 1\nshot one")
        self.assertIn("a.b.TotemRenderer", client.dropped_renderer(plain, log))
        self.assertIsNone(client.dropped_renderer(plain, "fine"))
        asks = client.parse_scenario("x", "wait 1\nlogabsent the renderer .* is left out from now on")
        self.assertIsNone(client.dropped_renderer(asks, log))

    def test_control_answers(self):
        self.assertTrue(client.bad_control_answer("error: java.lang.NullPointerException"))
        self.assertTrue(client.bad_control_answer("use: no block in reach"))
        self.assertFalse(client.bad_control_answer("ok"))
        self.assertFalse(client.bad_control_answer("useitem -> SUCCESS"))

    def test_timeout_and_format(self):
        sc = client.parse_scenario("x", "holduse 300\nwait 40\ncmd /x")
        self.assertEqual([client.step_timeout(s) for s in sc.steps], [90, 64, 60])
        self.assertEqual(client.format_result("a", "PASS"), "a                      PASS")


class JarTest(unittest.TestCase):
    def test_search_extra_splits_on_semicolon_everywhere(self):
        # a remote run maps each folder of a ';' list to the container (/home/x/cdrive/...): spaces stay inside one folder
        self.assertEqual(client.split_search_extra("/home/u/cdrive/C/GIT WORK/a;/home/u/lc/b"), ["/home/u/cdrive/C/GIT WORK/a", "/home/u/lc/b"])
        self.assertEqual(client.split_search_extra("a b"), ["a", "b"])   # the old whitespace form, when no folder of that name exists

    def test_find_jar_skips_translation_outputs(self):
        # a pack's game folder searched as a root holds the layer's translated copies under .legacyconnector/cache: only mods/ is an input
        with tempfile.TemporaryDirectory() as d:
            os.makedirs(os.path.join(d, ".legacyconnector", "cache"))
            os.makedirs(os.path.join(d, "mods", "1.20.1"))
            open(os.path.join(d, ".legacyconnector", "cache", "alltheores-1.20.1-2.2.4-0a1b2c3d.jar"), "w").close()
            real = os.path.join(d, "mods", "1.20.1", "alltheores-1.20.1-2.2.4.jar")
            open(real, "w").close()
            with contextlib.redirect_stdout(io.StringIO()):
                self.assertEqual(client.find_jar("alltheores-1.20.1", [d], "1.20.1"), real)

    def test_find_jar(self):
        with tempfile.TemporaryDirectory() as d:
            os.makedirs(os.path.join(d, "sub"))
            p = os.path.join(d, "sub", "Thaumcraft-1.7.10-4.2.jar")
            open(p, "w").close()
            open(os.path.join(d, "readme.txt"), "w").close()
            self.assertEqual(client.find_jar("thaumcraft-1.7.10", [d]), p)
            self.assertIsNone(client.find_jar("nothing", [d]))

    @staticmethod
    def jars(root, *paths):
        out = []
        for rel in paths:
            p = os.path.join(root, *rel.split("/"))
            os.makedirs(os.path.dirname(p), exist_ok=True)
            open(p, "w").close()
            out.append(p)
        return out

    def find(self, fragment, roots, version):
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            got = client.find_jar(fragment, roots, version)
        return got, buf.getvalue()

    def test_same_fragment_in_two_version_folders(self):
        """A short fragment ("forestry") names a jar in two version folders: each scenario version gets its own, whatever the sort order."""
        with tempfile.TemporaryDirectory() as d:
            old, new = self.jars(d, "1.4.7/forestry-A-2.0.0.11.jar", "1.12.2/forestry_1.12.2-5.8.2.427.jar")
            self.assertEqual(self.find("forestry", [d], "1.4.7"), (old, ""))
            self.assertEqual(self.find("forestry", [d], "1.12.2"), (new, ""))

    def test_a_version_the_line_spells_out_is_the_mods_own(self):
        """CodeChickenCore-1.5.2.jar is a 1.7.10 jar: a 1.7.10 line that writes the number takes it, one that does not leaves it to 1.5.2; its folder still counts."""
        with tempfile.TemporaryDirectory() as d:
            jar, = self.jars(d, "jars/CodeChickenCore-1.5.2.jar")
            self.assertEqual(self.find("CodeChickenCore-1.5.2", [d], "1.7.10")[0], jar)
            self.assertIsNone(self.find("CodeChickenCore", [d], "1.7.10")[0])
            self.assertEqual(self.find("CodeChickenCore-1.5.2", [d], "1.5.2")[0], jar)
        with tempfile.TemporaryDirectory() as d:
            self.jars(d, "1.5.2/CodeChickenCore-1.5.2.jar")
            self.assertIsNone(self.find("CodeChickenCore-1.5.2", [d], "1.7.10")[0])

    def test_underscore_and_hyphen_folder_spellings(self):
        """A folder named 1_2_5 or 1-4-7 marks its jars like 1.2.5 and 1.4.7 (a 1.4.7 line never takes the 1.2.5 build); a folder name that only
        contains a version-like run (test-mods-1122) marks nothing."""
        with tempfile.TemporaryDirectory() as d:
            old, new, b173 = self.jars(d, "pool/1_2_5/RedPowerCore-2.0pr5b2.zip", "pool/1-4-7/RedPowerCore-2.0pr6.zip",
                                       "pool/b1_7_3/RedPowerCore-x.zip")
            self.assertEqual(client.jar_version(old), "1.2.5")
            self.assertEqual(client.jar_version(new), "1.4.7")
            self.assertEqual(client.jar_version(b173), "b1.7.3")
            self.assertEqual(self.find("RedPowerCore", [d], "1.4.7"), (new, ""))
            self.assertEqual(self.find("RedPowerCore", [d], "1.2.5"), (old, ""))
            (plain,) = self.jars(d, "test-mods-1122/Some-mod.jar")
            self.assertIsNone(client.jar_version(plain))

    def test_named_version_in_a_later_root_beats_a_declared_open_range(self):
        """A 1.18.2 jar whose metadata declares [1.18.2,) is only the last resort for a 1.20.1 line: a later root may hold the 1.20.1 jar."""
        import zipfile
        with tempfile.TemporaryDirectory() as d:
            old, plain, new = self.jars(d, "a/thermal_foundation-1.18.2-9.2.2.jar", "b/thermal_foundation.jar", "c/thermal_foundation-1.20.1-11.0.6.jar")
            with zipfile.ZipFile(old, "w") as z:
                z.writestr("META-INF/mods.toml", '[[dependencies.thermal]]\nmodId="minecraft"\nversionRange="[1.18.2,)"\n')
            a, b, c = (os.path.join(d, x) for x in "abc")
            self.assertEqual(self.find("thermal_foundation", [a, b, c], "1.20.1"), (new, ""))
            self.assertEqual(self.find("thermal_foundation", [a, b, c], "1.18.2"), (old, ""))
            got, said = self.find("thermal_foundation", [a, b], "1.20.1")
            self.assertEqual(got, old)
            self.assertIn("named for another version", said)

    def test_dot_takes_a_host_jar_filed_in_a_version_folder(self):
        """A '.' line takes a native jar whose name says 1.21.1 even when it is filed inside a version folder beside the legacy jars it serves
        (1_12_2/jei-1.21.1-...), but never a jar that names nothing and sits in another version's folder."""
        with tempfile.TemporaryDirectory() as d:
            native, legacy = self.jars(d, "g/1_12_2/jei-1.21.1-neoforge-19.76.1.484.jar", "g/1_12_2/jei_1.12.2-4.16.1.301.jar")
            self.assertEqual(self.find("jei-1.21.1-neoforge", [os.path.join(d, "g")], "."), (native, ""))
            self.assertEqual(self.find("jei", [os.path.join(d, "g")], "1.12.2")[0], legacy)
            self.jars(d, "k/1.18.2/kotlinforforge-3.12.0-all.jar")
            got, out = self.find("kotlinforforge", [os.path.join(d, "k")], ".")
            self.assertIsNone(got)
            self.assertIn("only other versions' jars: kotlinforforge-3.12.0-all.jar (1.18.2)", out)

    def test_file_name_marks_the_version(self):
        """No version folders: the file name's first Minecraft version token decides; a family token (1.12) serves 1.12.2, and a mod's own
        version later in the name (ecologics 1.18.2-1.7.11) is not read as Minecraft 1.7."""
        with tempfile.TemporaryDirectory() as d:
            b1710, b112, eco = self.jars(d, "Baubles-1.7.10-1.0.1.10.jar", "Baubles-1.12-1.5.2.jar", "ecologics-forge-1.18.2-1.7.11.jar")
            self.assertEqual(self.find("baubles", [d], "1.7.10")[0], b1710)
            self.assertEqual(self.find("baubles", [d], "1.12.2")[0], b112)
            self.assertEqual(self.find("ecologics", [d], "1.18.2")[0], eco)
            self.assertEqual(client.jar_version(eco), "1.18.2")

    def test_a_mods_own_version_is_not_minecrafts(self):
        """Only a whole dotted number that is a Minecraft version marks a jar: Citadel's 1.8.1 and Alex's Mobs' 1.12.1 are their own."""
        with tempfile.TemporaryDirectory() as d:
            citadel, mobs = self.jars(d, "citadel-1.8.1-1.16.5.jar", "alexsmobs-1.12.1.jar")
            self.assertEqual(client.jar_version(citadel), "1.16.5")
            self.assertIsNone(client.jar_version(mobs))
            self.assertEqual(self.find("citadel", [d], "1.16.5"), (citadel, ""))
            self.assertEqual(self.find("alexsmobs", [d], "1.16.5"), (mobs, ""))

    def test_a_version_range_in_the_name_or_the_metadata_serves_the_versions_inside(self):
        """A file name with a Minecraft range (CrashAssistant-forge-1.19-1.20.1, packetfixer-3.3.0-1.18-1.20.4) serves the versions in it; a jar
        whose name holds the mod's own version (EuphoriaPatcher-1.7.2-r5.6.1, Towns-and-Towers-1.12) serves what its mods.toml declares; a jar
        in a version folder keeps that folder's version whatever it declares."""
        import zipfile

        def toml_jar(path, rng):
            os.makedirs(os.path.dirname(path), exist_ok=True)
            with zipfile.ZipFile(path, "w") as z:
                z.writestr("META-INF/mods.toml", '[[dependencies.x]]\n    modId = "forge"\n[[dependencies.x]]\n    modId = "minecraft"\n'
                                                 '    versionRange = "%s"\n' % rng)
            return path

        with tempfile.TemporaryDirectory() as d:
            crash, fixer = self.jars(d, "CrashAssistant-forge-1.19-1.20.1-1.10.10.jar", "packetfixer-3.3.0-1.18-1.20.4-merged.jar")
            self.assertEqual(self.find("CrashAssistant", [d], "1.20.1"), (crash, ""))
            self.assertEqual(self.find("packetfixer", [d], "1.20.1"), (fixer, ""))
            self.assertIsNone(self.find("CrashAssistant", [d], "1.21.1")[0])
            self.assertIsNone(self.find("packetfixer", [d], "1.16.5")[0])
            euph = toml_jar(os.path.join(d, "EuphoriaPatcher-1.7.2-r5.6.1-forge.jar"), "[1.13,)")
            towns = toml_jar(os.path.join(d, "Towns-and-Towers-1.12-Fabric+Forge.jar"), "[1.19.3, )")
            got, said = self.find("EuphoriaPatcher", [d], "1.20.1")
            self.assertEqual(got, euph)
            self.assertIn("declares this one", said)  # taken for its metadata alone: said in the log
            got, said = self.find("Towns-and-Towers", [d], "1.20.1")
            self.assertEqual(got, towns)
            self.assertIn("declares this one", said)
            self.assertIsNone(self.find("Towns-and-Towers", [d], "1.18.2")[0])
            held = toml_jar(os.path.join(d, "pool", "1.18.2", "Wide-1.0.jar"), "[1.18,)")
            self.assertIsNone(self.find("Wide", [d], "1.20.1")[0])
            self.assertEqual(self.find("Wide", [d], "1.18.2"), (held, ""))
        with tempfile.TemporaryDirectory() as d:
            own = toml_jar(os.path.join(d, "advancednetherite-1.10.2-1.18.1.jar"), "[1.18,1.19)")
            self.assertEqual(client.jar_version(own), "1.18.1")  # 1.10.2 is the mod's own version
            self.assertEqual(self.find("advancednetherite", [d], "1.18.2")[0], own)
            self.assertIsNone(self.find("advancednetherite", [d], "1.10.2")[0])
        self.assertTrue(client._in_maven_range("[1.19, 1.20.1]", "1.20.1"))
        self.assertFalse(client._in_maven_range("[1.20,1.20.1)", "1.20.1"))
        self.assertTrue(client._in_maven_range("[1.20.1]", "1.20.1"))
        self.assertFalse(client._in_maven_range("1.20", "1.20.1"))

    def test_only_other_versions_stays_missing_and_says_so(self):
        with tempfile.TemporaryDirectory() as d:
            self.jars(d, "thermal_expansion-1.18.2-9.2.2.24.jar")
            got, out = self.find("thermal_expansion", [d], "1.20.1")
            self.assertIsNone(got)
            self.assertIn("matches only other versions' jars: thermal_expansion-1.18.2-9.2.2.24.jar (1.18.2)", out)

    def test_api_library_folder_takes_its_versions_jar(self):
        with tempfile.TemporaryDirectory() as d:
            (right,) = self.jars(d, "Library-1.12.2-2.13.jar")
            self.assertEqual(self.find("Library-1.12.2", [d], "1.12.2/api"), (right, ""))
            self.assertIsNone(self.find("Library-1.12.2", [d], "1.7.10/api")[0])

    def test_next_root_when_the_first_has_only_other_versions(self):
        with tempfile.TemporaryDirectory() as d:
            self.jars(d, "a/1.12.2/forestry_1.12.2-5.8.2.427.jar")
            (right,) = self.jars(d, "b/1.4.7/forestry-A-2.0.0.11.jar")
            self.assertEqual(self.find("forestry", [os.path.join(d, "a"), os.path.join(d, "b")], "1.4.7"), (right, ""))

    def test_marked_version_wins_over_unmarked(self):
        with tempfile.TemporaryDirectory() as d:
            unmarked, marked = self.jars(d, "mixed/coremod-x.jar", "mixed/coremod-1.7.10-x.jar")
            self.assertEqual(self.find("coremod", [d], "1.7.10")[0], marked)
            self.assertEqual(self.find("coremod", [d], "1.12.2")[0], unmarked)

    def test_look_alikes_without_a_version_hint_are_printed(self):
        """A mixed folder where nothing names a version: the run takes the sorted first, but never silently."""
        with tempfile.TemporaryDirectory() as d:
            a, b = self.jars(d, "mixed/somelib-a.jar", "mixed/somelib-b.jar")
            got, out = self.find("somelib", [d], "1.7.10")
            self.assertEqual(got, a)
            self.assertIn("matches 2 different jars (somelib-a.jar, somelib-b.jar); taking somelib-a.jar", out)

    def test_dot_takes_the_host_build(self):
        """'.' (a version-independent jar such as Kotlin for Forge): a jar naming 1.21.1 or nothing, never an older Forge build's."""
        with tempfile.TemporaryDirectory() as d:
            self.jars(d, "1.18.2/kotlinforforge-3.12.0-all.jar")
            (native,) = self.jars(d, "kotlinforforge-5.13.0-all.jar")
            self.assertEqual(self.find("kotlinforforge", [d], ".")[0], native)


class CrashTest(unittest.TestCase):
    def test_a_crash_report_fails_the_scene_it_was_written_in(self):
        def scene(name, extra=""):
            return client.parse_scenario(name, extra + "shot a\n")
        with tempfile.TemporaryDirectory() as game, tempfile.TemporaryDirectory() as server:
            first, second, wanted = scene("first"), scene("second"), scene("wanted", "crashes: allowed\n")
            self.assertTrue(wanted.crashes_allowed)
            now = time.time()
            for folder, name, when in ((game, "old.txt", now - 100), (server, "leave.txt", now + 15), (game, "meant.txt", now + 25)):
                os.makedirs(os.path.join(folder, "crash-reports"), exist_ok=True)
                path = os.path.join(folder, "crash-reports", name)
                with open(path, "w", encoding="utf-8") as f:
                    f.write("Description: Saving entity NBT\n")
                os.utime(path, (when, when))
            results = client.crash_failures([("PASS", "")] * 3, [(first, now), (second, now + 10), (wanted, now + 20)], [game, server])
        self.assertEqual(["PASS", "FAIL", "PASS"], [status for status, _ in results])
        self.assertIn("crash report: Saving entity NBT", results[1][1])

    """A crash at mod loading leaves the game open on its error screen: the run fails on the crash report, not after the world timeout."""

    def test_crash_report_fails_a_waiting_send_at_once(self):
        import time
        with tempfile.TemporaryDirectory() as d:
            cl = client.Client(d)
            self.assertIsNone(client.crash_report(d, cl.started))
            os.makedirs(os.path.join(d, "crash-reports"))
            path = os.path.join(d, "crash-reports", "crash-fml.txt")
            with open(path, "w", encoding="utf-8") as f:
                f.write("---- Minecraft Crash Report ----\nDescription: Mod loading failures have occurred\n"
                        "-- Mod loading issue --\n\tFailure message: Mod sodium_extra requires sodium 0.8.15+mc1.21.1\n")
            t0 = time.time()
            with self.assertRaises(RuntimeError) as e:
                cl.send("js 1", 60)
            self.assertLess(time.time() - t0, 5)
            self.assertIn("crash-fml.txt", str(e.exception))
            self.assertIn("Mod sodium_extra requires sodium", str(e.exception))

    BROKEN = """[11:48:08.183] [Worker-Main-4/INFO] [LegacyConnector/Render/]: textures
java.util.concurrent.CompletionException: java.lang.AbstractMethodError: Receiver class mod.Model does not define resolveParents
\tat java.base/java.util.concurrent.CompletableFuture.encodeThrowable(CompletableFuture.java:315) ~[?:?]
Caused by: java.lang.AbstractMethodError: Receiver class mod.Model does not define resolveParents
\tat TRANSFORMER/minecraft@1.21.1/net.minecraft.client.renderer.block.model.MultiVariant.resolveParents(MultiVariant.java:59) ~[?:?]
[11:48:08.872] [modloading-worker-0/FATAL] [net.neoforged.fml.ModLoader/LOADING]: Failed to wait for future Registration events, 1 errors found
[11:48:08.983] [Worker-Main-10/ERROR] [net.neoforged.fml.ModLoader/]: Cowardly refusing to send event net.x.ModelEvent$RegisterAdditional to a broken mod state
"""

    def with_log(self, d, text, stamp=None):
        os.makedirs(os.path.join(d, "logs"), exist_ok=True)
        path = os.path.join(d, "logs", "latest.log")
        with open(path, "w", encoding="utf-8") as f:
            f.write(text)
        if stamp is not None:
            os.utime(path, (stamp, stamp))

    def test_a_broken_mod_state_in_the_log_ends_the_start(self):
        import time
        grace, client.BROKEN_GRACE = client.BROKEN_GRACE, 0.5
        try:
            with tempfile.TemporaryDirectory() as d:
                cl = client.Client(d)
                self.with_log(d, self.BROKEN)
                t0 = time.time()
                with self.assertRaises(RuntimeError) as e:
                    cl.send("js 1", 60)
                self.assertLess(time.time() - t0, 10)
                # "the game crashed" is what run_group repeats a start with a failed Fabric mod on
                self.assertRegex(str(e.exception), "^the game crashed: mod loading failed .java.lang.AbstractMethodError: Receiver class mod.Model")
                self.assertIn("Failed to wait for future Registration events", str(e.exception))
        finally:
            client.BROKEN_GRACE = grace

    def test_a_crash_report_wins_over_the_log(self):
        with tempfile.TemporaryDirectory() as d:
            cl = client.Client(d)
            self.with_log(d, self.BROKEN)
            os.makedirs(os.path.join(d, "crash-reports"))
            with open(os.path.join(d, "crash-reports", "crash-fml.txt"), "w", encoding="utf-8") as f:
                f.write("Description: Mod loading failures have occurred\n")
            with self.assertRaisesRegex(RuntimeError, "crash-fml.txt"):
                cl.send("js 1", 60)

    def test_the_log_counts_only_for_this_start_and_before_the_world(self):
        grace, client.BROKEN_GRACE = client.BROKEN_GRACE, 0
        try:
            with tempfile.TemporaryDirectory() as d:
                cl = client.Client(d)
                self.with_log(d, self.BROKEN, 1000)
                cl.check_broken()
                self.with_log(d, "[Render thread/INFO]: fine\n")
                cl.log_checked = 0
                cl.check_broken()
                cl.starting = False
                self.with_log(d, self.BROKEN)
                cl.log_checked = 0
                cl.check_broken()
        finally:
            client.BROKEN_GRACE = grace

    def test_what_broke_the_state(self):
        self.assertIsNone(client.broken_start("[main/ERROR] [x/]: something else\n"))
        self.assertIsNone(client.broken_start("[main/INFO] [x/]: Failed to wait for future A, 0 errors found\n"))
        line = "[w/FATAL] [net.neoforged.fml.ModLoader/LOADING]: Failed to wait for future Registration events, 2 errors found"
        self.assertEqual("Failed to wait for future Registration events, 2 errors found", client.broken_start(line))
        self.assertIn("Registry x is frozen; Failed", client.broken_start("[main/ERROR] [x/]: Registry x is frozen\n" + line))

    def test_an_older_crash_report_is_ignored(self):
        with tempfile.TemporaryDirectory() as d:
            os.makedirs(os.path.join(d, "crash-reports"))
            path = os.path.join(d, "crash-reports", "old.txt")
            with open(path, "w", encoding="utf-8") as f:
                f.write("Description: old\n")
            os.utime(path, (1000, 1000))
            self.assertIsNone(client.crash_report(d, 2000))
            self.assertEqual(path, client.crash_report(d, 0))
            self.assertEqual("old", client.crash_summary(path))

    def test_a_report_stamped_just_before_the_start_counts(self):
        # the file clock runs behind time.time(): a report written right after the start can be stamped a little before it
        with tempfile.TemporaryDirectory() as d:
            os.makedirs(os.path.join(d, "crash-reports"))
            path = os.path.join(d, "crash-reports", "new.txt")
            with open(path, "w", encoding="utf-8") as f:
                f.write("Description: new\n")
            os.utime(path, (1999.99, 1999.99))
            self.assertEqual(path, client.crash_report(d, 2000))


class RunTest(unittest.TestCase):
    """main(): the perf-mods check, the one-time launch and the order of results when clients run at once (no game started)."""

    def setUp(self):
        self.tmp = tempfile.mkdtemp()
        self.saved = (client.PERFMODS, client.run_named, client.prepare_launch, client.has_server, client.free_gb, client.ROOT, client.time.sleep)
        self.env = dict(os.environ)
        client.ROOT = self.tmp
        client.time.sleep = lambda s: None
        self.servers = []
        client.prepare_launch = lambda out, servers=False, fabric=False: (self.servers.append(servers), {"LAUNCH_FILE": "launch.txt"})[1]
        client.free_gb = lambda: None

    def tearDown(self):
        (client.PERFMODS, client.run_named, client.prepare_launch, client.has_server, client.free_gb, client.ROOT, client.time.sleep) = self.saved
        os.environ.clear()
        os.environ.update(self.env)
        shutil.rmtree(self.tmp, ignore_errors=True)

    def test_missing_perfmods_fails_unless_noperf(self):
        client.PERFMODS = os.path.join(self.tmp, "none")
        client.run_named = lambda n, out: (n + " PASS", False)
        os.environ.pop("NOPERF", None)
        self.assertEqual(client.main(["a"]), 2)
        os.environ["NOPERF"] = "1"
        self.assertEqual(client.main(["a"]), 0)

    def test_parallel_keeps_order_and_runs_server_scenarios_alone(self):
        client.PERFMODS = self.tmp
        seen = []
        client.run_named = lambda n, out: (seen.append((n, os.environ.get("LAUNCH_FILE"))), (n + (" FAIL" if n == "b" else " PASS"), n == "b"))[1]
        client.has_server = lambda n: n == "s"
        os.environ["VERIFY_CLIENT_JOBS"] = "3"
        self.assertEqual(client.main(["a", "s", "b", "c"]), 1)
        self.assertEqual(seen[-1][0], "s")                       # the server scenario after the others
        self.assertEqual({n for n, _ in seen}, {"a", "s", "b", "c"})
        self.assertTrue(all(lf == "launch.txt" for _, lf in seen))  # every scenario sees the one launch
        with open(os.path.join(self.tmp, "build", "devtools", "verify-client", "report.txt")) as f:
            self.assertEqual(f.read().split("\n")[:4], ["a PASS", "s PASS", "b FAIL", "c PASS"])   # the order asked for

    def test_a_skipped_scenario_is_no_pass(self):
        client.PERFMODS = self.tmp
        status = {"a": "PASS", "b": "SKIP", "c": "FAIL"}
        client.run_named = lambda n, out: (client.format_result(n, status[n], "missing: Foo" if n == "b" else ""), n == "c")
        for names, code, last in ((["a"], 0, "1 scenario(s): 1 passed, 0 failed"),
                                  (["a", "b"], 3, "2 scenario(s): 1 passed, 0 failed, 1 SKIPPED, NOT TESTED: b"),
                                  (["a", "b", "c"], 1, "3 scenario(s): 1 passed, 1 failed, 1 SKIPPED, NOT TESTED: b")):
            out = io.StringIO()
            with contextlib.redirect_stdout(out):
                self.assertEqual(code, client.main(names))
            self.assertEqual(last, out.getvalue().splitlines()[-1])

    def test_has_server(self):
        self.assertFalse(client.has_server("no-such-scenario"))

    def test_the_launch_includes_the_server_only_when_a_scenario_has_one(self):
        client.PERFMODS = self.tmp
        client.run_named = lambda n, out: (n + " PASS", False)
        client.has_server = lambda n: n == "s"
        client.main(["a", "b"])
        client.main(["a", "s"])
        self.assertEqual([False, True], self.servers)


class LaunchTest(unittest.TestCase):
    """prepare_launch / Server.start: a server scenario's server command comes from the run's one Gradle call (a Gradle call of the server's
    own would build a new snapshot loader jar and delete the one the client's written launch names)."""

    def setUp(self):
        self.tmp = tempfile.mkdtemp()
        self.saved = (client.ROOT, client.CLIENT_DIR, client.subprocess.run, client.subprocess.Popen)
        self.env = dict(os.environ)
        client.ROOT = self.tmp
        client.CLIENT_DIR = os.path.join(self.tmp, "clients")
        self.calls = []
        moddev = os.path.join(self.tmp, "build", "moddev")

        def fake_run(args, **kw):
            self.calls.append(args)
            os.makedirs(moddev, exist_ok=True)
            names = ["screenshotTestLaunch.txt", "screenshotTestLaunchEnv.txt", "screenshotTestRunVmArgs.txt", "screenshotTestRunProgramArgs.txt"]
            if "writeServerSubTestLaunch" in " ".join(args):
                names += ["serverSubTestLaunch.txt", "serverSubTestLaunchEnv.txt"]
            for n in names:
                with open(os.path.join(moddev, n), "w") as f:
                    f.write("java\nMain\n" if n.endswith("Launch.txt") else "")
            return client.subprocess.CompletedProcess(args, 0)
        client.subprocess.run = fake_run

    def tearDown(self):
        (client.ROOT, client.CLIENT_DIR, client.subprocess.run, client.subprocess.Popen) = self.saved
        os.environ.clear()
        os.environ.update(self.env)
        shutil.rmtree(self.tmp, ignore_errors=True)

    def test_one_gradle_call_writes_the_server_launch_too(self):
        os.environ.pop("VERIFY_CLIENT_GRADLE", None)
        out = os.path.join(self.tmp, "out")
        env = client.prepare_launch(out, False)
        self.assertNotIn("writeServerSubTestLaunch", " ".join(self.calls[-1]))
        self.assertNotIn("SERVER_LAUNCH_FILE", env)
        env = client.prepare_launch(out, True)
        self.assertEqual(2, len(self.calls))   # one Gradle call per run
        self.assertIn("writeScreenshotTestLaunch writeServerSubTestLaunch", " ".join(self.calls[-1]))
        self.assertEqual(os.path.join(out, "launch", "serverSubTestLaunch.txt"), env["SERVER_LAUNCH_FILE"])
        self.assertTrue(os.path.isfile(env["SERVER_LAUNCH_FILE"]))

    def test_a_fabric_scenario_asks_for_minecraft_without_neoforges_patches(self):
        os.environ.pop("VERIFY_CLIENT_GRADLE", None)
        client.prepare_launch(os.path.join(self.tmp, "out"))
        self.assertNotIn("-PvanillaClean", " ".join(self.calls[-1]))
        client.prepare_launch(os.path.join(self.tmp, "out"), False, True)
        self.assertIn("-PvanillaClean", " ".join(self.calls[-1]))
        self.assertTrue(client.has_fabric("fabric1201-start"))
        self.assertTrue(client.has_fabric("fabric1201-start-alone"))
        self.assertFalse(client.has_fabric("no-such-scenario"))

    def test_the_server_starts_from_the_written_launch_without_gradle(self):
        launch = os.path.join(self.tmp, "serverSubTestLaunch.txt")
        with open(launch, "w") as f:
            f.write("java\n-Xmx2G\nMain\n--nogui\n")
        os.environ["SERVER_LAUNCH_FILE"] = launch
        os.environ["SERVER_LAUNCH_ENV"] = os.path.join(self.tmp, "none.txt")
        started = []

        class Exited:
            returncode = 1

            def __init__(self, cmd, **kw):
                started.append(cmd)

            def poll(self):
                return 1
        client.subprocess.Popen = Exited
        srv = client.Server(os.path.join(self.tmp, "game"), 25799)
        with self.assertRaises(RuntimeError):   # the fake process exits at once
            srv.start([], "minecraft:flat", self.tmp, 5)
        srv.out.close()
        self.assertEqual([], self.calls)        # no Gradle call of the server's own
        self.assertEqual("java", started[0][0])
        self.assertIn("Main", started[0])


class StaleLaunchTest(unittest.TestCase):
    """A kept launch names the snapshot loader jar of the Gradle call that wrote it; a later call that rebuilds :loader:jar deletes it, and the
    game would start with no legacy mods. The run fails with the missing path instead."""

    def setUp(self):
        self.tmp = tempfile.mkdtemp()

    def tearDown(self):
        shutil.rmtree(self.tmp, ignore_errors=True)

    def write(self, name, text):
        p = os.path.join(self.tmp, name)
        with open(p, "w", encoding="utf-8") as f:
            f.write(text)
        return p

    def launch(self):
        game = self.write("game.jar", "")
        loader = os.path.join(self.tmp, "loader-snapshot.1.jar")
        open(loader, "w").close()
        cpfile = self.write("legacy cp.txt", game + "\n" + loader + "\n")
        quoted = '"-DlegacyClassPath.file=' + cpfile.replace("\\", "\\\\") + '"'
        vm = self.write("vm.txt", "-Dfoo=1\n" + quoted + "\n")
        return self.write("launch.txt", "java\n@" + vm + "\n-cp\n" + game + "\nMain\n"), loader

    def test_freshLaunchHasNothingMissing(self):
        launch, _ = self.launch()
        self.assertEqual([], client.missing_launch_entries(launch))
        self.assertIsNone(client.stale_launch_error(launch, "client"))

    def test_deletedLoaderJarMakesTheLaunchStale(self):
        launch, loader = self.launch()
        os.remove(loader)
        self.assertEqual([loader], client.missing_launch_entries(launch))
        err = client.stale_launch_error(launch, "client")
        self.assertIn(loader, err)
        self.assertIn("Rerun without REUSE", err)

    def test_deletedClassPathEntryAndArgfileAreReported(self):
        launch, _ = self.launch()
        os.remove(os.path.join(self.tmp, "vm.txt"))
        os.remove(os.path.join(self.tmp, "game.jar"))
        missing = client.missing_launch_entries(launch)
        self.assertIn(os.path.join(self.tmp, "vm.txt"), missing)
        self.assertIn(os.path.join(self.tmp, "game.jar"), missing)


class PerfJarsTest(unittest.TestCase):
    """The client copies the performance mods as quick-shots.sh does: EuphoriaPatcher only beside a Complementary shaderpack (without one it
    writes a download link to the system clipboard, which hidden test clients share with the user)."""

    def setUp(self):
        self.tmp = tempfile.mkdtemp()

    def tearDown(self):
        shutil.rmtree(self.tmp, ignore_errors=True)

    def jar(self, folder, name, mod_id):
        import zipfile
        os.makedirs(folder, exist_ok=True)
        p = os.path.join(folder, name)
        with zipfile.ZipFile(p, "w") as z:
            z.writestr("META-INF/neoforge.mods.toml", '[[mods]]\nmodId="%s"\n' % mod_id)
        return p

    def test_shaderpackPatcherOnlyBesideItsPack(self):
        perf = os.path.join(self.tmp, "perf")
        game = os.path.join(self.tmp, "game")
        mods = os.path.join(game, "mods")
        os.makedirs(mods)
        sodium = self.jar(perf, "sodium.jar", "sodium")
        patcher = self.jar(perf, "EuphoriaPatcher.jar", "euphoria_patcher")
        import io
        import contextlib
        out = io.StringIO()
        with contextlib.redirect_stdout(out):
            kept = client.perf_jars(perf, mods)
        self.assertEqual([sodium], kept)
        self.assertIn("skipping EuphoriaPatcher.jar", out.getvalue())
        os.makedirs(os.path.join(game, "shaderpacks"))
        open(os.path.join(game, "shaderpacks", "ComplementaryReimagined_r5.zip"), "w").close()
        with contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(sorted([sodium, patcher]), sorted(client.perf_jars(perf, mods)))


@unittest.skipIf(os.name == "nt", "kill_java.py is the Linux/macOS path (Windows uses kill-client.ps1)")
class KillTest(unittest.TestCase):
    """kill_java.py client: a client that names its game directory is stopped alone, and a game directory is not a prefix match."""

    def run_kill(self, procs, game_dir):
        import kill_java
        killed = []
        saved = (kill_java.processes, kill_java.os.kill)
        kill_java.processes = lambda: iter(procs)
        kill_java.os.kill = lambda pid, sig: killed.append(pid)
        try:
            kill_java.main(["kill_java.py", "client", "/r", game_dir])
        finally:
            kill_java.processes, kill_java.os.kill = saved
        return killed

    def test_named_client_only(self):
        procs = [(11, "java -Dx=/r/build @/g/a/.lc-launch/screenshotTestRunProgramArgs.txt"),
                 (12, "java -Dx=/r/build @/g/a-1122/.lc-launch/screenshotTestRunProgramArgs.txt")]
        self.assertEqual(self.run_kill(procs, "/g/a"), [11])
        self.assertEqual(self.run_kill(procs, "/g/a-1122"), [12])

    def test_other_direct_client_survives_when_own_has_exited(self):
        procs = [(12, "java -Dx=/r/build @/g/a-1122/.lc-launch/screenshotTestRunProgramArgs.txt")]
        self.assertEqual(self.run_kill(procs, "/g/a"), [])

    def test_gradle_started_client_still_found(self):
        procs = [(21, "java -Dx=/r/build @/r/build/moddev/screenshotTestRunProgramArgs.txt"), (22, "java -jar other.jar")]
        self.assertEqual(self.run_kill(procs, "/g/a"), [21])


def _java_exe():
    """A java of 11 or newer (the dummy processes run a single source file): JAVA_HOME's first, then the one on PATH; None if neither is."""
    import re as _re
    for j in (os.path.join(os.environ.get("JAVA_HOME", ""), "bin", "java.exe") if os.environ.get("JAVA_HOME") else None, shutil.which("java")):
        if not j or not os.path.isfile(j):
            continue
        try:
            out = subprocess.run([j, "-version"], capture_output=True, text=True, timeout=60).stderr
        except (OSError, subprocess.SubprocessError):
            continue
        m = _re.search(r'version "(\d+)(?:\.(\d+))?', out)
        if m and (int(m.group(1)) >= 11 or False):
            return j
    return None


_JAVA = _java_exe() if os.name == "nt" else None


@unittest.skipUnless(os.name == "nt" and _JAVA and shutil.which("powershell"), "the Windows kill path: needs Windows, java 11+ and powershell")
class WindowsKillTest(unittest.TestCase):
    """kill_client on Windows (kill-client.ps1) against real, idle java.exe processes whose command lines carry what a client's carries: the
    checkout and the game directory (direct start: <game>\\.lc-launch\\...), or the checkout's shared Gradle arguments file. No game starts:
    each process runs a one-line sleeping Java program. Everything lives in a fresh temporary folder, so only the test's own processes match.
    Covers a group's client (the group runs in its first scenario's game directory) and the look-alike directory of another scenario."""

    def setUp(self):
        self.tmp = tempfile.mkdtemp(prefix="lc-killtest-")
        self.root = os.path.join(self.tmp, "Check[out] 1")   # brackets and a space: matched as plain text, not as a wildcard class
        self.games = os.path.join(self.root, "run-verify-client")
        os.makedirs(self.games)
        self.src = os.path.join(self.tmp, "Idle.java")
        with open(self.src, "w") as f:
            f.write("public class Idle { public static void main(String[] a) throws Exception { Thread.sleep(120000); } }\n")
        self.procs = []
        self.saved_root = client.ROOT
        client.ROOT = self.root

    def tearDown(self):
        client.ROOT = self.saved_root
        for p in self.procs:
            if p.poll() is None:
                p.kill()
            p.wait(30)
        shutil.rmtree(self.tmp, ignore_errors=True)

    def start(self, *marks):
        p = subprocess.Popen([_JAVA] + ["-Dlc.mark%d=%s" % (i, m) for i, m in enumerate(marks)] + [self.src],
                             stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        self.procs.append(p)
        return p

    def wait_until_listed(self, procs):
        # the command line is readable as soon as the process exists; give the launcher a moment so none exits before the check
        time.sleep(3)
        for p in procs:
            self.assertIsNone(p.poll(), "a dummy java process ended by itself")

    def test_kills_only_the_group_client(self):
        group_dir = os.path.join(self.games, "quark1201-chestitems")         # a group runs in its first scenario's game directory
        mine = self.start(os.path.join(self.root, "build"), os.path.join(group_dir, ".lc-launch", "screenshotTestRunProgramArgs.txt"))
        look_alike = self.start(os.path.join(self.root, "build"),
                                os.path.join(self.games, "quark1201-chestitems-2", ".lc-launch", "screenshotTestRunProgramArgs.txt"))
        other_checkout = self.start(os.path.join(self.tmp, "other", "build"),   # the same scenario in another worktree: its own game directory
                                    os.path.join(self.tmp, "other", "run-verify-client", "quark1201-chestitems", ".lc-launch",
                                                 "screenshotTestRunProgramArgs.txt"))
        solo_rerun = self.start(os.path.join(self.root, "build"),   # a scenario after a group failure runs alone in its own directory
                                os.path.join(self.games, "quark1201-runetooltip", ".lc-launch", "screenshotTestRunProgramArgs.txt"))
        self.wait_until_listed([mine, look_alike, other_checkout, solo_rerun])
        client.kill_client(group_dir)
        mine.wait(30)
        time.sleep(1)
        self.assertIsNotNone(mine.poll(), "the group's client was not stopped")
        for p, what in ((look_alike, "the look-alike game directory's client"), (other_checkout, "another checkout's client"),
                        (solo_rerun, "the solo rerun's client")):
            self.assertIsNone(p.poll(), what + " was stopped too")
        client.kill_client(os.path.join(self.games, "quark1201-runetooltip"))   # and that one is found by its own directory
        solo_rerun.wait(30)
        self.assertIsNone(look_alike.poll())

    def test_server_of_this_checkout_only(self):
        # kill-server.ps1 (verify.sh suite timeouts, corpus runs): this checkout's serverSubTest java, never a worktree below it, another
        # checkout whose path starts the same, or a java without the server's arguments file
        args = os.path.join("build", "moddev", "serverSubTestRunProgramArgs.txt")
        mine = self.start(os.path.join(self.root, args))
        nested = self.start(os.path.join(self.root, ".claude", "worktrees", "w1", args))
        prefix = self.start(os.path.join(self.root + "-2", args))
        other = self.start(os.path.join(self.tmp, "other", args))
        not_server = self.start(os.path.join(self.root, "build", "moddev", "clientRunProgramArgs.txt"))
        self.wait_until_listed([mine, nested, prefix, other, not_server])
        subprocess.run(["powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", os.path.join(client.HERE, "kill-server.ps1"),
                        "-Root", self.root.replace("\\", "/")], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, timeout=120)
        mine.wait(30)
        time.sleep(1)
        for p, what in ((nested, "a worktree's server"), (prefix, "the look-alike checkout's server"), (other, "another checkout's server"),
                        (not_server, "a java without the server's arguments")):
            self.assertIsNone(p.poll(), what + " was stopped too")

    def test_gradle_started_client_of_this_checkout(self):
        gradle = self.start(os.path.join(self.root, "build", "moddev", "screenshotTestRunProgramArgs.txt"))
        foreign = self.start(os.path.join(self.tmp, "other", "build", "moddev", "screenshotTestRunProgramArgs.txt"))
        self.wait_until_listed([gradle, foreign])
        client.kill_client(os.path.join(self.games, "x"))
        gradle.wait(30)
        self.assertIsNone(foreign.poll(), "another checkout's Gradle-started client was stopped")


class MemoryTest(unittest.TestCase):
    """The free-memory guard reads physical free memory on Windows too, and a client start waits for it."""

    def test_windows_reads_free_physical_memory(self):
        calls = []

        class Done:
            stdout = "6291456\r\n"   # KB

        def run(cmd, **kw):
            calls.append(cmd)
            return Done()

        with unittest.mock.patch.object(client.os, "name", "nt"), unittest.mock.patch.object(client.subprocess, "run", run):
            self.assertEqual(client.free_gb(), 6.0)
        self.assertIn("FreePhysicalMemory", calls[0][-1])

    def test_unreadable_memory_does_not_block(self):
        def run(cmd, **kw):
            raise OSError("no powershell")

        with unittest.mock.patch.object(client.os, "name", "nt"), unittest.mock.patch.object(client.subprocess, "run", run):
            self.assertIsNone(client.free_gb())

    def test_start_waits_until_enough_is_free(self):
        readings = iter([4.0, 5.9, 7.5])
        sleeps = []
        with unittest.mock.patch.object(client, "free_gb", lambda: next(readings)), \
                unittest.mock.patch.object(client.time, "sleep", sleeps.append), contextlib.redirect_stderr(io.StringIO()):
            client.wait_for_memory(6)
        self.assertEqual(sleeps, [60, 60])


class GreetingTest(unittest.TestCase):
    def test_a_screen_that_keeps_coming_back_is_named(self):
        line = "[x/WARN]: Screenshot test: forge.net.mca.client.gui.DestinyScreen (gui.title) was open on joining the world; closing it\n"
        self.assertIsNone(client.greeting_loop(line * (client.GREETING_LIMIT - 1)))
        self.assertEqual(client.greeting_loop(line * client.GREETING_LIMIT), "forge.net.mca.client.gui.DestinyScreen")

    def test_a_config_header(self):
        sc = client.parse_scenario("s", "config: mca.json s.mca.json\nwait 1")
        self.assertEqual(sc.configs, [("mca.json", "s.mca.json")])
        self.assertEqual(client.solo_reason(sc), "scripts or data")
        with self.assertRaises(client.ScenarioError):
            client.parse_scenario("s", "config: ../x s.json\nwait 1")


if __name__ == "__main__":
    unittest.main()
