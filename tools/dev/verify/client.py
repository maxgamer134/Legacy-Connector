#!/usr/bin/env python3
"""Scripted client scenarios for tools/dev/verify-client.sh (standard library only).

  client.py run <scenario> [...]       run scenarios (tools/dev/verify/scenarios/<name>.txt) in a real client, one at a time
  client.py check [<scenario> ...]     parse scenarios without a game (all without names; also --check): syntax and lint rules

A scenario file: header lines `mods: <version-folder> <jar fragment>` (folder `.`: the mods folder itself), `world: <preset>` and
`script: <version> <file>` (a legacy script beside the scenario, copied to legacy-scripts/<version>/; version `.`: to
scripts/, the original CraftTweaker's own folder) and `config: <name> <file beside the scenario>` (a mod's settings, copied to config/<name> before the
start) and `data: <zip fragment>` (a zip found
like the jars, extracted into the game directory: the part of a mod's archive its readme puts in the minecraft folder) and `server: [port]` (a
dedicated server with the same jars, started before the client in its own folder beside the game directory; default port VERIFY_SERVER_PORT or
25760; a bare `connect` step joins it) and `steps: <scenario>` (the steps of another scenario file run at that point, with this file's jars
and world: one check list for two jar sets, e.g. the same mod family on two Minecraft versions; only the steps are taken, a missing or circular
reference fails the scenario) and `prop: legacyconnector.<name>=<value>` (a system property of the layer for the client and the scenario's server,
e.g. an experimental lane that is off by default; such a scenario runs in a client of its own) and `heap: <class> ...` (ci_client.py: a failed heap count prints who holds the old instances, HeapPaths.java) and `failures: all` (a failed expect does not end
the scenario: the steps after it run too and every failure is reported) and `crashes: allowed` (the scenario wants a crash report; without it a
crash report of the game or its server, also one written while the world is saved on leaving, fails the scenario), and `later: <jar fragment>` (one of the `mods:` lines, not installed at the first start; see `restart`), then one step per line:
  any RemoteControl verb as is (cmd /..., wait n, slot n, look yaw pitch, use, useitem, holduse n, button 0|1|2 n, creative, ...)
  expect <regex> :: <JavaScript>   evaluate the JavaScript in the game; fails unless the answer matches the regex (re.search); retried for 15 s
  expect within <s> <regex> :: <JavaScript>   the same, asked once a second for up to <s> seconds (instead of a wait for something to happen);
                                   its JavaScript must only read: a call that acts (ACTING_CALL: set*, use, place, spawn, ...) is a parse error
  shot <name>                      screenshot, copied to build/devtools/verify-client/<scenario>/<name>.png
  restart [+<jar fragment>|-<jar fragment> ...]   saves and quits, puts the named jars of the `mods:` lines in the mods folder or takes them out, starts
                                   the game again and opens the same world, the player where it was (a scenario with it has a client of its own)
  shot <name> chat                 the same with the chat left in the picture (it is cleared before the others)
  logabsent <regex>                fails when logs/latest.log of the game contains the pattern
  serverexpect <regex> :: <JavaScript>   an expect evaluated on the dedicated server's thread (binding `server`; needs `server:`)
  serverlogabsent <regex>          the same for the scenario's dedicated server (needs `server:`)
  serverrestart                    the client leaves, the dedicated server saves and stops, a new java process opens the same world and the client
                                   joins it again (needs `server:`; what earlier serverexpect lines defined is gone)
  # comment
  player safe|mortal|falls|real    see `player:`; from this step on
The test player takes no harm and hovers where there is no ground within four blocks below it (ServerPlayerScript), so a scenario can place it anywhere, in
survival too. A header line `player: mortal` (takes harm), `player: falls` (falls) or `player: real` (both) says that a scenario needs otherwise. Without the
header a scenario whose steps look at harm (HARM) or at falling and flight (FALL) gets it by itself (player_mode).
A scenario also fails when the layer gave up a mod's renderer during it ("the renderer <class> failed and is left out from now on"), whatever its steps say.

Speed: one Gradle run per client.py run (writeScreenshotTestLaunch) builds the game and writes the client's java command; every scenario then
starts java itself in its game directory (tools/dev/quick-shots.sh, LAUNCH_FILE) instead of a Gradle run of its own. VERIFY_CLIENT_GRADLE=1: a
Gradle run per scenario as before. VERIFY_CLIENT_JOBS=N: up to N clients at once (scenarios with a `server:` header still run one at a time,
after the others); a client starts only while VERIFY_CLIENT_MIN_FREE_GB (default 6) of memory is free (Linux MemAvailable, Windows FreePhysicalMemory; checked again every minute).
Performance mods: PERFMODS (default <JAR_ROOT>/run-perfmods). A missing folder fails the run unless NOPERF=1 says to test without them.
Groups: scenarios that load the same mods in the same world type share one client, each in a new world (plan_units, run_group; at most
VERIFY_GROUP_MAX, default 8); --no-group or VERIFY_NO_GROUP=1 runs each alone.
"""
import concurrent.futures
import json
import os
import shlex
import re
import shutil
import subprocess
import sys
import threading
import time
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import fabric_drop  # noqa: E402
import original_world  # noqa: E402
import verify  # noqa: E402

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", "..", ".."))
def _main_checkout():
    """The checkout holding the gitignored jar folders: the parent of the shared .git directory (also from a worktree), else this checkout."""
    try:
        common = subprocess.run(["git", "rev-parse", "--path-format=absolute", "--git-common-dir"], cwd=ROOT, capture_output=True, text=True,
                                timeout=30).stdout.strip()
        if common:
            return os.path.dirname(common.rstrip("/\\"))
    except (OSError, subprocess.SubprocessError):
        pass
    return ROOT


JAR_ROOT = os.environ.get("JAR_ROOT") or _main_checkout()
PERFMODS = os.environ.get("PERFMODS") or os.path.join(JAR_ROOT, "run-perfmods")
SEARCH = ("test-mods-issues/113 test-mods-issues/328 test-mods-issues/329 test-mods-issues/310 test-mods-issues/335 test-mods-issues/327 test-mods-issues/248 test-mods-mcarchive/1.4.7 test-mods-issues/268 test-mods-issues/331 test-mods-issues/284 test-mods-issues/298 test-mods-issues/311 test-mods test-mods2 test-mods3 test-mods-1122 test-mods-147 test-mods-152 test-mods-164 test-mods-1710-extra test-mods-1201-a "
          "test-mods-1201-terramity test-mods-b173 run-subtest/mods run-subtest/mods.aside-20261113 run-screenshots/mods "
          "run-screenshots/mods.aside-20261113 run-subtest/mods-user").split()


def split_search_extra(value, root=None):
    """SEARCH_EXTRA's folders: separated by ';' on every system (remote runs join the folders they map with ';'), else by os.pathsep
    (':' outside Windows) when the value has one, else one folder when the whole value is a folder (absolute, or relative to JAR_ROOT; a path
    with spaces such as ".../GIT WORK/..."), else separated by whitespace (the old form, still read)."""
    value = (value or "").strip()
    if not value:
        return []
    if ";" in value:
        return [v.strip() for v in value.split(";") if v.strip()]
    if os.pathsep in value and not (os.pathsep == ":" and re.match(r"^[A-Za-z]:[\\/]", value) and value.count(":") == 1):
        return [v.strip() for v in value.split(os.pathsep) if v.strip()]
    if os.path.isdir(os.path.join(root or JAR_ROOT, value)):
        return [value]
    return value.split()


# SEARCH_EXTRA: more jar folders searched first (absolute, or relative to JAR_ROOT), e.g. a test-mods folder on another drive; see split_search_extra
SEARCH = split_search_extra(os.environ.get("SEARCH_EXTRA", "")) + SEARCH
# VERIFY_CLIENT_DIR: where the game directories go (default run-verify-client in this checkout), e.g. a folder on a data drive
CLIENT_DIR = os.path.abspath(os.environ.get("VERIFY_CLIENT_DIR") or os.path.join(ROOT, "run-verify-client"))
EXT = (".jar", ".zip", ".litemod")
# Iris Veil Compat crashes the mixin phase without the Veil library, which a real pack gets through Create Aeronautics/Sable
WORLD_TIMEOUT = int(os.environ.get("VERIFY_WORLD_TIMEOUT", "480"))   # seconds from the start of quick-shots.sh (the build included) to the player in the world
EXPECT_RETRY = 15


class ScenarioError(Exception):
    pass


class Step:
    def __init__(self, kind, line, no, text="", pattern=None, js=None, within=None):
        self.kind, self.line, self.no, self.text, self.pattern, self.js = kind, line, no, text, pattern, js
        self.within = within  # expect within <seconds>: how long the expect keeps asking (else EXPECT_RETRY)

    def __repr__(self):
        return "Step(%s, %r)" % (self.kind, self.line)


class Scenario:
    def __init__(self, name, mods, world, steps, scripts=(), data=(), server=None, steps_from=(), props=(), all_failures=False, heap=()):
        self.configs = []  # (name under config/, file beside the scenario) of `config:` headers
        self.name, self.mods, self.world, self.steps, self.scripts, self.data = name, mods, world, steps, list(scripts), list(data)
        self.server = server  # port of the dedicated server the scenario joins, or None
        self.kubejs = None  # folder under scenarios/kubejs that is the game's kubejs folder, as a player copies a pack's
        self.original = None  # spec of a world the original game's server makes first, as saves/original-<spec> (original_world.py)
        self.server_only = []  # jar fragments of `mods:` that only that original server gets: the client opens the world without them
        self.player = None  # `player:` header: safe, mortal, falls or real; None: what its steps ask for (player_mode)
        self.later = []  # jar fragments of `mods:` that are not installed at the first start
        self.props = list(props)  # "legacyconnector.<name>=<value>"
        self.crashes_allowed = False  # `crashes: allowed`: a crash report does not fail the scenario
        self.all_failures = all_failures  # goes on after a failed expect
        self.heap = list(heap)  # classes whose old instances a failed count of the heap (gcClassHistogram) has explained
        self.steps_from = list(steps_from)  # the scenarios whose steps a `steps:` line took, in order (nested ones too)


PROP = re.compile(r"^legacyconnector\.[A-Za-z0-9_.]+=[A-Za-z0-9_.,:-]+$")


def with_props(env, props):
    """The environment with the scenario's system properties. JAVA_TOOL_OPTIONS reaches the game however it is started (written launch, Gradle)."""
    if not props:
        return env
    return dict(env, JAVA_TOOL_OPTIONS=" ".join([env.get("JAVA_TOOL_OPTIONS", "")] + ["-D" + p for p in props]).strip())


def _check_regex(name, no, pat):
    try:
        re.compile(pat)
    except re.error as e:
        raise ScenarioError("%s:%d: bad regex: %s" % (name, no, e))


# Calls that change the game rather than read it. An expect within runs its JavaScript once a second from the start, so such a call would run
# sooner than a wait allowed and again every second (bc147-mining-below-zero's switchOrientation kept turning the engine). setAccessible only
# opens a field for reading; submit / executeBlocking only carry a read to the server thread. NBT/map put is left out: reads build maps too.
ACTING_CALL = re.compile(r"\.(set(?!Accessible\b)[A-Z]\w*|switch\w*|place\w*|use(?:On|Item\w*)?|click\w*|spawn\w*|addFreshEntity|addEntity|"
                         r"addPlayer\w*|remove\w*|discard|kill|hurt|attack\w*|interact\w*|teleport\w*|destroy\w*|performCommand|executeCommand|"
                         r"sendCommand|sendChat\w*|give\w*|drop\w*|insert\w*|extract\w*|fill\w*|drain\w*|grow\w*|onBlock\w*|onItem\w*|"
                         r"activate\w*|tick|explode|ignite|execute(?!Blocking)\w*)\s*\(")


def acting_call(js):
    """The first call in the JavaScript that changes the game (ACTING_CALL), or None."""
    m = ACTING_CALL.search(js)
    return m.group(1) if m else None


def included_steps(name, ref, no, scenario_dir, seen):
    """The steps of scenario `ref` for a `steps:` line of `name` (line `no`), and the names they came from (nested references included)."""
    if not ref or os.path.basename(ref) != ref or ref.endswith(".txt"):
        raise ScenarioError("%s:%d: steps needs '<scenario name>' (a file of the scenario folder, without .txt)" % (name, no))
    if ref in seen:
        raise ScenarioError("%s:%d: steps from %s is circular (%s)" % (name, no, ref, " -> ".join(list(seen) + [ref])))
    path = os.path.join(scenario_dir or os.path.join(HERE, "scenarios"), ref + ".txt")
    if not os.path.isfile(path):
        raise ScenarioError("%s:%d: steps from %s: no such scenario (%s)" % (name, no, ref, path))
    with open(path, encoding="utf-8") as f:
        other = parse_scenario(ref, f.read(), scenario_dir, seen + [ref])
    return other.steps, [ref] + other.steps_from


def parse_scenario(name, text, scenario_dir=None, seen=None):
    """scenario_dir: where `steps:` references are looked up (default: the scenarios folder); seen: the chain of names being parsed."""
    mods, world, steps, scripts, data, server, props = [], "minecraft:flat", [], [], [], None, []
    seen = list(seen) if seen else [name]
    steps_from, all_failures, heap = [], False, []
    original = kubejs = player = None
    crashes_allowed = False
    server_only, later, configs = [], [], []
    for no, raw in enumerate(text.splitlines(), 1):
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        low = line.lower()
        if low.startswith("mods:"):
            parts = line[5:].strip().split(None, 1)
            if len(parts) != 2:
                raise ScenarioError("%s:%d: mods needs '<version-folder> <jar fragment>'" % (name, no))
            mods.append((parts[0], parts[1].strip()))
        elif low.startswith("server-only:"):
            server_only.append(line[12:].strip())
        elif low.startswith("later:"):
            later.append(line[6:].strip())
        elif low.split()[0] == "restart":
            if any(a[0] not in "+-" or len(a) < 2 for a in line.split()[1:]):
                raise ScenarioError("%s:%d: restart takes +<jar fragment> and -<jar fragment>" % (name, no))
            steps.append(Step("restart", line, no, text=line))
        elif low == "serverrestart":
            steps.append(Step("serverrestart", line, no, text=line))
        elif low.startswith("server:"):
            val = line[7:].strip()
            if val and not val.isdigit():
                raise ScenarioError("%s:%d: server takes an optional port number" % (name, no))
            server = int(val) if val else int(os.environ.get("VERIFY_SERVER_PORT", "25760"))
        elif low.startswith("prop:"):
            val = line[5:].strip()
            if not PROP.match(val):
                raise ScenarioError("%s:%d: prop needs 'legacyconnector.<name>=<value>' (letters, digits and . , : _ - only)" % (name, no))
            props.append(val)
        elif low.startswith("failures:"):
            if low[9:].strip() != "all":
                raise ScenarioError("%s:%d: failures takes only 'all'" % (name, no))
            all_failures = True
        elif low.startswith("crashes:"):
            if low[8:].strip() != "allowed":
                raise ScenarioError("%s:%d: crashes takes only 'allowed'" % (name, no))
            crashes_allowed = True
        elif low.startswith("heap:"):
            heap = line[5:].split()
            if not heap or any(not re.match(r"[A-Za-z_][\w.$]*$", c) for c in heap):
                raise ScenarioError("%s:%d: heap needs '<class> ...' (full names, the owner first: a server, then its levels)" % (name, no))
        elif low.startswith("player:") or low.startswith("player "):
            mode = low[7:].strip()
            if mode not in PLAYER_MODES:
                raise ScenarioError("%s:%d: player takes %s" % (name, no, ", ".join(PLAYER_MODES)))
            if low[6] == ":":
                player = mode
            else:
                steps.append(Step("control", line, no, text="player " + mode))
        elif low.startswith("world:"):
            world = line[6:].strip()
        elif low.startswith("original:"):
            original = line[9:].strip()
            if not re.match(r"[a-z0-9]+$", original) or not os.path.isfile(os.path.join(HERE, "original", original + ".json")):
                raise ScenarioError("%s:%d: original needs the name of a spec under tools/dev/verify/original" % (name, no))
        elif low.startswith("kubejs:"):
            kubejs = line[7:].strip()
            if not re.match(r"[a-z0-9-]+$", kubejs) or not os.path.isdir(os.path.join(HERE, "scenarios", "kubejs", kubejs)):
                raise ScenarioError("%s:%d: kubejs needs the name of a folder under tools/dev/verify/scenarios/kubejs" % (name, no))
        elif low.startswith("steps:"):
            taken, names = included_steps(name, line[6:].strip(), no, scenario_dir, seen)
            steps.extend(taken)
            steps_from.extend(names)
        elif low.startswith("script:"):
            parts = line[7:].strip().split(None, 1)
            if len(parts) != 2 or os.path.basename(parts[1]) != parts[1]:
                raise ScenarioError("%s:%d: script needs '<version> <file beside the scenario>'" % (name, no))
            scripts.append((parts[0], parts[1].strip()))
        elif low.startswith("config:"):
            parts = line[7:].strip().split()
            if len(parts) != 2 or any(os.path.basename(x) != x for x in parts):
                raise ScenarioError("%s:%d: config needs '<name in config/> <file beside the scenario>'" % (name, no))
            configs.append((parts[0], parts[1]))
        elif low.startswith("data:"):
            frag = line[5:].strip()
            if not frag:
                raise ScenarioError("%s:%d: data needs '<zip fragment>'" % (name, no))
            data.append(frag)
        elif low.startswith("expect ") or low.startswith("serverexpect "):
            kind = low.split()[0]
            rest, within = line[len(kind) + 1:], None
            m = re.match(r"within\s+(\d+)\s+(.*)$", rest)
            if m:  # expect within <seconds> <regex> :: <JavaScript>: asks once a second until the answer matches or the time is up
                within, rest = int(m.group(1)), m.group(2)
            if " :: " not in rest:
                raise ScenarioError("%s:%d: %s needs '[within <seconds>] <regex> :: <JavaScript>'" % (name, no, kind))
            pat, js = rest.split(" :: ", 1)
            pat, js = pat.strip(), js.strip()
            if not pat or not js:
                raise ScenarioError("%s:%d: empty regex or JavaScript" % (name, no))
            _check_regex(name, no, pat)
            act = acting_call(js) if within is not None else None
            if act:
                raise ScenarioError("%s:%d: expect within asks once a second, but its JavaScript acts (%s): keep a wait before a plain expect, "
                                    "or move the action to a step of its own" % (name, no, act))
            steps.append(Step(kind, line, no, pattern=pat, js=js, within=within))
        elif low.startswith("logabsent ") or low.startswith("serverlogabsent "):
            kind = low.split()[0]
            pat = line[len(kind):].strip()
            _check_regex(name, no, pat)
            steps.append(Step(kind, line, no, pattern=pat))
        elif low.startswith("shot "):
            steps.append(Step("shot", line, no, text=line[5:].strip().split()[0]))
        else:
            steps.append(Step("control", line, no, text=line))
    if not steps:
        raise ScenarioError("%s: no steps" % name)
    known = {frag for _, frag in mods}
    for frag in later + [a[1:] for st in steps if st.kind == "restart" for a in st.line.split()[1:]]:
        if frag not in known:
            raise ScenarioError("%s: '%s' is not the fragment of a mods: line" % (name, frag))
    if server is not None and any(st.kind == "restart" for st in steps):
        raise ScenarioError("%s: restart is for a singleplayer world, not with a 'server:' header" % name)
    if server is None and any(st.kind == "control" and st.text.split()[0] == "connect" and len(st.text.split()) == 1 for st in steps):
        raise ScenarioError("%s: a bare 'connect' needs a 'server:' header" % name)
    for kind in ("serverlogabsent", "serverexpect", "serverrestart"):
        if server is None and any(st.kind == kind for st in steps):
            raise ScenarioError("%s: '%s' needs a 'server:' header" % (name, kind))
    if server is not None:
        for st in steps:
            if st.kind == "control" and st.text.strip() == "connect":
                st.text = "connect 127.0.0.1:%d" % server  # not localhost: it may resolve to ::1 where the server is not bound
    scenario = Scenario(name, mods, world, steps, scripts, data, server, steps_from, props, all_failures, heap)
    scenario.original = original
    scenario.kubejs = kubejs
    scenario.server_only = server_only
    scenario.later = later
    scenario.player = player
    scenario.crashes_allowed = crashes_allowed
    scenario.configs = configs
    return scenario


PLAYER_MODES = ("safe", "mortal", "falls", "real")
# what a scenario about harm to the player, or about falling and flight, has in its steps
HARM = re.compile(r"getHealth|getLastDamage|\.hurt\(|attackEntityFrom|damageSources|/damage |/kill (?:@s|@a|@p|Dev)|isDead|isDeadOrDying|isAlive|[gG]etEffect|"
                  r"hasEffect|isPotionActive|getActiveEffects|getAbsorption|setTarget|setAttackTarget|respawn|isOnFire|getRemainingFireTicks|invulnerab|DEAD")
FALL = re.compile(r"fallDamage true|fallDistance|isFallFlying|elytra|jet ?pack|parachute|glider|grappl|levitat|feather_?fall|slow_?fall|"
                  r"isFlying|onGround", re.I)


def player_mode(sc):
    """How the test player of the scenario behaves: its `player:` header, else what its steps look at."""
    if sc.player:
        return sc.player
    text = "\n".join(st.line for st in sc.steps)
    return {(False, False): "safe", (True, False): "mortal", (False, True): "falls", (True, True): "real"}[bool(HARM.search(text)), bool(FALL.search(text))]


def set_player_mode(cl, sc, server):
    mode = player_mode(sc)
    answer = cl.send("player " + mode, 60)
    if server is not None:
        server.eval('Java.type("org.kylebeep.legacyconnector.core.ServerPlayerScript").mode("%s")' % mode, 60)
    print("test player: %s" % answer, file=sys.stderr, flush=True)


def matches(pattern, answer):
    return re.search(pattern, answer.strip(), re.S) is not None


# a mod's renderer that threw: the layer goes on without it, so its blocks are drawn incompletely (TranslatedRenderGuard)
DROPPED_RENDERER = r"the renderer \S+ failed and is left out from now on"


def dropped_renderer(sc, log_text):
    """The failure text when a mod's renderer was given up during the scenario, whatever its steps said; None when not, or when a step of the scenario
    names that line itself."""
    if any("left out from now on" in st.line for st in sc.steps):
        return None
    hit = log_hit(DROPPED_RENDERER, log_text)
    return "log contains: " + hit[:200] if hit else None


def log_hit(pattern, log_text):
    """The first line of the log matching the pattern, or None. The stack samples of the layer's stall log (FrameStallLog: "server thread, 2 of 54
    samples:" and its "at" lines) are left out: they show what a slow thread was doing, e.g. the JDK making an exception it handles itself."""
    rx = re.compile(pattern)
    sample = False
    for l in log_text.splitlines():
        if re.match(r"    (render|server) thread, \d+ of \d+ samples:", l):
            sample = True
            continue
        sample = sample and l.startswith("        at ")
        if not sample and rx.search(l):
            return l.strip()
    return None


def step_timeout(step):
    """Seconds a step may take to answer: a minute plus the ticks it holds keys or waits."""
    if step.line.startswith(("reload", "connect", "newworld", "open ")):
        return 240
    if step.line.startswith("drive "):  # "drive <modid> [minutes]": the driver's ticks, and room for a slow machine
        words = step.line.split()
        return 900 + 180 * (int(words[2]) if len(words) > 2 and words[2].isdigit() else 2)
    if step.line.startswith("survey "):
        return 2700  # one step per type of the installed mods
    m = re.match(r"(wait|holduse|walk|attack|sneak|jump|button)\s+(?:\w+\s+)?(\d+)", step.line)
    return 60 + (int(m.group(2)) / 10 if m else 0)


def bad_control_answer(answer):
    a = answer.strip()
    return a.startswith(("error:", "unknown command", "use: no block", "screenshot failed", "holdkey: no key", "connect failed"))


SKIPPED = verify.SKIPPED  # exit code of a run that failed nothing but did not run everything it was asked for
tally = verify.tally


def format_result(name, status, detail=""):
    return "%-22s %s%s" % (name, status, (" " + detail) if detail else "")


# Minecraft versions a jar's folder or file name can name. A file name's version is its first whole dotted number that is one of these
# ("forestry_1.12.2-5.8.2" is 1.12.2, "Baubles-1.12-1.5.2" is 1.12.x, "citadel-1.8.1-1.16.5" is 1.16.5: 1.8.1 is Citadel's own version,
# and "alexsmobs-1.12.1" names none). A two-part number names the family (1.12 -> 1.12.x), only from 1.12 on, where mods name their family
# that way; an older two-part number ("1.7", "1.10") is far more often a mod's own version.
MC_VERSIONS = ("b1.7.3", "1.2.5", "1.3.1", "1.3.2", "1.4.7", "1.5.2", "1.6.4", "1.7.2", "1.7.10", "1.8", "1.8.8", "1.8.9", "1.9", "1.9.4", "1.10.2",
               "1.11.2", "1.12", "1.12.2", "1.13.2", "1.14.4", "1.15.2", "1.16", "1.16.5", "1.17", "1.17.1", "1.18", "1.18.2", "1.19", "1.19.2", "1.20", "1.20.1",
               "1.21", "1.21.1")
_FILE_VERSIONS = set(MC_VERSIONS) - {"1.3.1", "1.3.2", "1.8", "1.9", "1.17"}  # those are as often a mod's own version
_DOTTED = re.compile(r"(?<![\d.])b?\d+(?:\.\d+)+")


def folder_version(path, root=None):
    """The Minecraft version the nearest folder of a jar is named for (1.2.5, 1_2_5 or 1-2-5; below `root` when given, the root's own name
    included), or None."""
    rel = os.path.relpath(path, os.path.dirname(root)) if root else path
    for part in reversed(re.split(r"[\\/]", rel)[:-1]):
        part = re.sub(r"[_-]", ".", part)  # a folder may spell the version 1_2_5 or 1-2-5
        if part in MC_VERSIONS:
            return part
    return None


def file_version(path):
    """The Minecraft version a jar's file name names: its first whole dotted number that is one (see MC_VERSIONS), or None. A name may hold the
    mod's own version first (advancednetherite-1.10.2-1.18.1): when the range the jar declares rules that one out and holds another number of the
    name, the other is Minecraft's (also a release MC_VERSIONS does not list, such as 1.18.1)."""
    numbers = _DOTTED.findall(os.path.basename(path)[:-4])
    first = next((v for v in numbers if v in _FILE_VERSIONS), None)
    if first and len(numbers) > 1:
        spec = declared_range(path)
        if spec and not _in_maven_range(spec, first):
            return next((v for v in numbers if re.fullmatch(r"1\.\d\d?(\.\d\d?)?", v) and _in_maven_range(spec, v)), first)
    return first


def jar_version(path, root=None):
    """The Minecraft version a jar is for: the one its file name names (file_version), else its folder's (folder_version); None when neither
    names one. The file name comes first: a native jei-1.21.1-... filed in 1.12.2/ beside the legacy jars it serves is a 1.21.1 jar."""
    return file_version(path) or folder_version(path, root)


def version_matches(jar_ver, wanted):
    """Whether a jar marked `jar_ver` is for `wanted`: the same version, or `jar_ver` names its family (1.12 for 1.12.2)."""
    return jar_ver == wanted or wanted.startswith(jar_ver + ".")


def _vkey(v):
    """A release version as a comparable tuple (1.20.1 -> (1, 20, 1)); None for anything else (b1.7.3, snapshots)."""
    return tuple(int(x) for x in v.split(".")) if re.fullmatch(r"\d+(?:\.\d+)*", v or "") else None


_NAME_RANGE = re.compile(r"(?<![\d.])(?=(\d+(?:\.\d+)+)-(\d+(?:\.\d+)+)(?![\d.]))")   # overlapping: "3.3.0-1.18-1.20.4" holds 1.18-1.20.4


def _in_maven_range(spec, wanted):
    """Whether `wanted` lies in a Maven version range ("[1.19, 1.20.1]", "[1.13,)", "[1.20.1]", unions "[a,b),[c,d)"); a bare version is a soft
    requirement and only matches itself."""
    w = _vkey(wanted)
    if w is None:
        return False
    spec = spec.replace(" ", "")
    if not spec.startswith(("[", "(")):
        return spec == wanted
    for lo_br, body, hi_br in re.findall(r"([\[(])([^\])]*)([\])])", spec):
        lo, _, hi = body.partition(",") if "," in body else (body, None, body)
        lk, hk = _vkey(lo) if lo else None, _vkey(hi) if hi else None
        if lo and lk is None or hi and hk is None:
            continue
        if lk is not None and (w < lk or (lo_br == "(" and w == lk)):
            continue
        if hk is not None and (w > hk or (hi_br == ")" and w == hk)):
            continue
        return True
    return False


def declared_range(path):
    """The Minecraft version range a jar's own metadata declares (META-INF/mods.toml, its minecraft dependency), or None."""
    if not path.lower().endswith(".jar"):
        return None
    try:
        import zipfile
        with zipfile.ZipFile(path) as z:
            toml = z.read("META-INF/mods.toml").decode("utf-8", "replace")
    except Exception:  # not a zip, no mods.toml: no declared range
        return None
    for block in re.split(r"\[\[\s*dependencies\.", toml)[1:]:
        if re.search(r'modId\s*=\s*"minecraft"', block):
            m = re.search(r'versionRange\s*=\s*"([^"]*)"', block)
            return m.group(1) if m else None
    return None


def jar_serves(path, marked, wanted, by_name=True, by_metadata=True):
    """Whether a jar marked `marked` (jar_version) runs on `wanted`: its mark names it, its file name holds a version range containing it
    ("CrashAssistant-forge-1.19-1.20.1", "packetfixer-3.3.0-1.18-1.20.4"), or its own metadata declares a Minecraft range containing it (a mod's
    own version read as Minecraft's: "EuphoriaPatcher-1.7.2-r5.6.1" declares [1.13,)). A mark from a version folder (the name names none; by_name False) is meant:
    only the mark counts then; by_metadata False leaves the declared range out."""
    if marked and version_matches(marked, wanted):
        return True
    if not by_name:
        return False
    w = _vkey(wanted)
    if w is not None:
        for lo, hi in _NAME_RANGE.findall(os.path.basename(path)):
            lk, hk = _vkey(lo), _vkey(hi)
            if (lo in MC_VERSIONS or hi in MC_VERSIONS) and lk[0] == hk[0] == 1 and lk <= hk and lk <= w and (w <= hk or wanted.startswith(hi + ".")):
                return True
    spec = declared_range(path) if by_metadata else None
    return bool(spec) and _in_maven_range(spec, wanted)


def is_fabric(path):
    try:
        with zipfile.ZipFile(path) as z:
            return "fabric.mod.json" in z.namelist()
    except (OSError, zipfile.BadZipFile):
        return False


def find_jar(fragment, roots=None, version=None):
    """The jar whose file name contains `fragment` (case ignored), from the first search root that has one. With `version` (a scenario's
    version column; '.' = a version-independent jar, e.g. a native NeoForge 1.21.1 one) a jar marked for that version (folder or file name,
    see jar_version) wins over an unmarked one, and a jar marked for another version is never taken: the search goes on to the next root. A
    jar named for another version that only declares a range holding this one (thermal_foundation-1.18.2, [1.18.2,)) is taken when no later root has
    a jar named for this version. A tie between different jars of the winning kind is printed (the sorted first is taken), so a run never picks among look-alikes silently;
    a fragment that only other versions' jars match is printed too and stays missing."""
    frag = fragment.lower()
    fabric = (version or "").startswith("fabric-")  # "fabric-1.20.1": the folder of the Fabric lane; only a Fabric jar serves it
    want = None if version in (None, "", ".") else version.split("/")[0].replace("fabric-", "")  # "1.12.2/api": the API library folder of 1.12.2
    others, declared = [], None
    for r in (roots or [os.path.join(JAR_ROOT, s) for s in SEARCH] + [os.path.join(JAR_ROOT, "1.12.2 test mods")]):
        if not os.path.isdir(r):
            continue
        hits = []
        for dp, dirs, fn in os.walk(r):
            # a game folder's .legacyconnector holds the layer's translation outputs (cache/<name>-<hash>.jar): never a scenario's input jar
            dirs[:] = [x for x in dirs if x != ".legacyconnector"]
            for f in fn:
                if f.lower().endswith(EXT) and frag in f.lower() and (not fabric or is_fabric(os.path.join(dp, f))):
                    hits.append(os.path.join(dp, f))
        if not hits:
            continue
        if version is None:
            return sorted(hits)[0]
        whole = [h for h in hits if (fabric or version == ".") and os.path.basename(h).lower() == frag]
        if whole:  # named in full: a mod's own version may read like a Minecraft version (Couplings-1.9.4+1.20.jar, fabric-language-kotlin-1.14.4+...)
            return sorted(whole)[0]
        marked = {h: jar_version(h, r) for h in hits}
        # the only number of a file name, spelled out by the line, is the mod's own version (1.7.10 CodeChickenCore-1.5.2): only the folder marks such a jar
        spelled = [v for v in _DOTTED.findall(fragment) if want and v in _FILE_VERSIONS and not version_matches(v, want)]
        marked.update((h, folder_version(h, r)) for h in hits if file_version(h) in spelled and len(_DOTTED.findall(os.path.basename(h)[:-4])) == 1)
        if want:
            tiers = ([h for h in hits if marked[h] and jar_serves(h, marked[h], want, by_name=file_version(h) is not None)],
                     [h for h in hits if marked[h] is None])
        else:  # '.': a jar for the host (1.21.1), then one marked nowhere; never one marked for a legacy version (a Forge 1.18 Kotlin for
            # Forge filed in 1.18.2/)
            tiers = ([h for h in hits if marked[h] and version_matches(marked[h], "1.21.1")], [h for h in hits if marked[h] is None])
        if declared or want and tiers[0]:
            exact = [h for h in hits if marked[h] and jar_serves(h, marked[h], want, by_name=file_version(h) is not None, by_metadata=False)]
            if not exact:  # no name here holds the version: a later root may have the right one
                declared = declared or sorted(tiers[0])[0]
                continue
            tiers = (exact,)
        for tier in tiers:
            if tier:
                tier = sorted(tier)
                names = sorted({os.path.basename(t) for t in tier}, key=str.lower)
                if len(names) > 1:
                    print("jar: %s %s matches %d different jars (%s); taking %s" % (version, fragment, len(names), ", ".join(names),
                          os.path.basename(tier[0])), flush=True)
                return tier[0]
        others += ["%s (%s)" % (os.path.basename(h), marked[h]) for h in sorted(hits)]
    if declared:
        print("jar: %s %s: only %s, named for another version, declares this one" % (version, fragment, os.path.basename(declared)), flush=True)
        return declared
    if others:
        print("jar: %s %s matches only other versions' jars: %s" % (version, fragment, ", ".join(others)), flush=True)
    return None


# ---- runner ----

MTIME_SLACK = 2.0


def crash_report(game_dir, since=0.0):
    """The newest crash report of the game directory written at or after `since` (epoch seconds), or None."""
    d = os.path.join(game_dir, "crash-reports")
    try:
        names = [os.path.join(d, f) for f in os.listdir(d) if f.endswith(".txt")]
    except OSError:
        return None
    # file times come from a coarser clock than time.time() (NTFS: the system tick), so a report written right after `since` can carry a time
    # a few milliseconds before it; a report older than the run is older by far more than this slack
    names = [n for n in names if os.path.getmtime(n) >= since - MTIME_SLACK]
    return max(names, key=os.path.getmtime) if names else None


# FML's words once mod loading has failed for good: the game stays open on its error screen, often without a crash report
BROKEN_STATE = re.compile(r"Cowardly refusing to send event \S+ to a broken mod state|Failed to wait for future .+, [1-9]\d* errors? found")
BROKEN_GRACE = 8.0  # seconds a crash report, which says more, may still take
# the test closes a mod's screen that greets the player; one that opens again each time would be closed until the world wait runs out
GREETING = re.compile(r"Screenshot test: (\S+) \(.*\) was open on joining the world; closing it")
GREETING_LIMIT = 10


def greeting_loop(text):
    """The screen that came back GREETING_LIMIT times after the test closed it, or None."""
    seen = {}
    for name in GREETING.findall(text):
        seen[name] = seen.get(name, 0) + 1
        if seen[name] >= GREETING_LIMIT:
            return name
    return None


def broken_start(text):
    """What broke the mod state, from a log that says it is broken: the innermost cause (else the error) logged last before FML's message, or None."""
    m = BROKEN_STATE.search(text)
    if not m:
        return None
    before = text[:text.rfind("\n", 0, m.start()) + 1].splitlines()[-600:]
    for wanted in (r"Caused by: (.+)", r"((?:\w+\.)+\w*(?:Error|Exception)\b.*)", r"\[.*?/(?:ERROR|FATAL)\] (?:\[[^\]]*\]:? ?)?(.+)"):
        for line in reversed(before):
            found = re.match(wanted, line)
            if found:
                return "%s; %s" % (found.group(1).strip()[:400], m.group(0))
    return m.group(0)


def crash_failures(results, ran, dirs):
    """A crash report fails the scenario it was written in, whatever its steps said (`crashes: allowed` aside): the server that cannot save a world when
    the player leaves crashes after the last step. results: [(status, detail)]; ran: [(scenario, start time)] in the same order; a report belongs to
    the last scenario that started before it."""
    reports = []
    for d in dirs:
        folder = os.path.join(d, "crash-reports")
        try:
            reports += [os.path.join(folder, f) for f in os.listdir(folder) if f.endswith(".txt")]
        except OSError:
            pass
    out = list(results)
    for path in sorted(reports, key=os.path.getmtime):
        when = os.path.getmtime(path)
        owners = [i for i, (_, since) in enumerate(ran) if when >= since - MTIME_SLACK]
        if not owners:
            continue  # older than this run
        i = owners[-1]
        if ran[i][0].crashes_allowed:
            continue
        status, detail = out[i]
        why = "crash report: %s" % (crash_summary(path) or os.path.basename(path))
        if why not in detail:
            out[i] = ("FAIL", " | ".join(x for x in (detail, why) if x))
    return out


def crash_summary(path):
    """The crash's own words: NeoForge's mod loading failure message, else the report's description."""
    try:
        with open(path, encoding="utf-8", errors="replace") as f:
            text = f.read()
    except OSError:
        return ""
    for key in ("Failure message:", "Description:"):
        for line in text.splitlines():
            if line.strip().startswith(key):
                return line.strip()[len(key):].strip()
    return ""


class Client:
    def __init__(self, game_dir):
        self.dir = game_dir
        self.cin = os.path.join(game_dir, "control", "in")
        self.cout = os.path.join(game_dir, "control", "out")
        self.proc = None
        self.n = 0
        # a crash report written after this time fails the run at once: after a crash at mod loading the game stays open on its error
        # screen (the process does not exit) and would never answer, so the run waited out the whole world timeout
        self.started = time.time()
        self.starting = True  # until the player is in the world: a broken mod state in the log then ends the run (check_broken)
        self.log_checked = self.broken_since = 0.0
        self.broken = None

    def check_broken(self):
        """Raises when the log of this start says that mod loading failed and no crash report follows within BROKEN_GRACE."""
        if not self.starting:
            return
        now = time.time()
        if self.broken is None and now - self.log_checked >= 1:
            self.log_checked = now
            p = os.path.join(self.dir, "logs", "latest.log")
            if os.path.isfile(p) and os.path.getmtime(p) >= self.started - MTIME_SLACK:  # not the log of an earlier start
                self.broken, self.broken_since = broken_start(self.log()), now
        if self.broken is not None and now - self.broken_since >= BROKEN_GRACE:
            raise RuntimeError("the game crashed: mod loading failed (%s)" % self.broken)

    # Scenarios load their scripts from the checkout as mc.gameDirectory.toPath().resolve("../../tools/..."), which is the checkout only
    # when the game directory is run-verify-client/<scenario>; with VERIFY_CLIENT_DIR elsewhere the path is made absolute here
    GAME_RELATIVE = 'mc.gameDirectory.toPath().resolve("../../'

    def send(self, line, timeout):
        if self.GAME_RELATIVE in line:
            line = line.replace(self.GAME_RELATIVE, 'new java.io.File(%s).toPath().resolve("' % json.dumps(ROOT.replace("\\", "/")))
        self.n += 1
        cid = "v%04d" % self.n
        os.makedirs(self.cin, exist_ok=True)
        tmp = os.path.join(self.cin, cid + ".tmp")
        with open(tmp, "w", encoding="utf-8") as f:
            f.write(line)
        os.replace(tmp, os.path.join(self.cin, cid + ".cmd"))
        ans = os.path.join(self.cout, cid + ".txt")
        end = time.time() + timeout
        while time.time() < end:
            if os.path.isfile(ans):
                time.sleep(0.05)
                with open(ans, encoding="utf-8", errors="replace") as f:
                    return f.read().strip()
            if self.proc is not None and self.proc.poll() is not None:
                raise RuntimeError("the game exited (code %s)" % self.proc.returncode)
            crash = crash_report(self.dir, self.started)
            if crash:
                why = crash_summary(crash)
                raise RuntimeError("the game crashed: %s%s" % (crash, (" (" + why + ")") if why else ""))
            self.check_broken()
            time.sleep(0.2)
        raise TimeoutError("no answer to '%s' within %ds" % (line[:80], timeout))

    def log(self):
        """logs/latest.log; in a group (one client for several scenarios) without the span of the scenarios before this one (log_skip)."""
        p = os.path.join(self.dir, "logs", "latest.log")
        if not os.path.isfile(p):
            return ""
        with open(p, encoding="utf-8", errors="replace") as f:
            text = f.read()
        skip = getattr(self, "log_skip", None)
        return text[:skip[0]] + text[skip[1]:] if skip else text


def kill_client(game_dir):
    if os.name != "nt":  # Linux/macOS runners: the same match through /proc or ps
        subprocess.run([sys.executable, os.path.join(HERE, "kill_java.py"), "client", ROOT, os.path.abspath(game_dir)],
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        return
    ps = os.path.join(HERE, "kill-client.ps1")
    subprocess.run(["powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", ps, "-Root", ROOT, "-GameDir", os.path.abspath(game_dir)],
                   stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)


def extract_data(archive, game_dir):
    """Extract a data zip into the game directory (folders included: a mod may list an empty one it never creates). Returns the file count."""
    import zipfile
    root = os.path.realpath(game_dir)
    count = 0
    with zipfile.ZipFile(archive) as z:
        for e in z.infolist():
            name = e.filename.replace("\\", "/")
            target = os.path.realpath(os.path.join(root, name))
            if not name or name.startswith("/") or ".." in name.split("/") or ":" in name or not target.startswith(root + os.sep):
                raise ScenarioError("unsafe path in data archive %s: %s" % (archive, e.filename))
            if e.is_dir():
                os.makedirs(target, exist_ok=True)
                continue
            os.makedirs(os.path.dirname(target), exist_ok=True)
            with open(target, "wb") as f:
                f.write(z.read(e))
            count += 1
    return count


def perf_jars(perf, mods_dir):
    """The jars of the performance mod folder to copy into a game's mods folder, as quick-shots.sh chooses them (tools/dev/perfmods_filter.py),
    with one printed line per jar left out: a jar acting only on a shaderpack the game folder does not hold (EuphoriaPatcher without a
    Complementary pack copies a download link to the system clipboard on every start, and hidden test clients share the user's clipboard), and
    a jar whose mandatory dependency is absent (Iris Veil Compat without Veil)."""
    sys.path.insert(0, os.path.join(HERE, ".."))
    import perfmods_filter
    info = {os.path.join(perf, f): perfmods_filter.read_jar(os.path.join(perf, f)) for f in sorted(os.listdir(perf)) if f.endswith(".jar")}
    for jar in list(info):
        why = perfmods_filter.shaderpack_ok(info[jar][0], mods_dir)
        if why:
            print("perfmods: skipping %s (%s)" % (os.path.basename(jar), why), flush=True)
            del info[jar]
    kept, skipped = perfmods_filter.select(info)
    for jar, missing in skipped.items():
        print("perfmods: skipping %s (needs %s, not present)" % (os.path.basename(jar), ", ".join(missing)), flush=True)
    return kept


def prepare(jars, game_dir, scripts=(), data=(), kubejs=None, configs=()):
    # VERIFY_KEEP_SAVES=1: keep the saves of an earlier run (a scenario that reopens a world an earlier build or setting saved)
    keep = ("saves",) if os.environ.get("VERIFY_KEEP_SAVES") else ()
    # VERIFY_KEEP_CACHE=1: keep the translations of an earlier run, as a player's second start has them (every scenario translates anew otherwise)
    if os.environ.get("VERIFY_KEEP_CACHE"):
        keep += (os.path.join(".legacyconnector", "cache"),)
    for sub in tuple(x for x in ("mods", "saves", "logs", "control", "crash-reports", "legacy-scripts", "scripts", os.path.join(".legacyconnector", "cache"),
                os.path.join(".legacyconnector", "kubejs"), "kubejs") if x not in keep):
        shutil.rmtree(os.path.join(game_dir, sub), ignore_errors=True)
    os.makedirs(os.path.join(game_dir, "mods"), exist_ok=True)
    perf = PERFMODS
    if os.path.isdir(perf) and not os.environ.get("NOPERF"):
        for jar in perf_jars(perf, os.path.join(game_dir, "mods")):
            shutil.copy2(jar, os.path.join(game_dir, "mods", os.path.basename(jar)))
    for ver, jar in jars:
        d = os.path.join(game_dir, "mods", ver)
        os.makedirs(d, exist_ok=True)
        shutil.copy2(jar, d)
    for ver, name in scripts:
        d = os.path.join(game_dir, "scripts") if ver == "." else os.path.join(game_dir, "legacy-scripts", ver)
        os.makedirs(d, exist_ok=True)
        shutil.copy2(os.path.join(HERE, "scenarios", name), d)
    for target, name in configs:
        os.makedirs(os.path.join(game_dir, "config"), exist_ok=True)
        shutil.copy2(os.path.join(HERE, "scenarios", name), os.path.join(game_dir, "config", target))
    if kubejs:  # before the game starts: startup scripts run while the mods load
        shutil.copytree(os.path.join(HERE, "scenarios", "kubejs", kubejs), os.path.join(game_dir, "kubejs"))
    for archive in data:
        print("data: %d file(s) from %s" % (extract_data(archive, game_dir), os.path.basename(archive)))


def server_properties(port, world):
    """server.properties of a scenario's dedicated server: offline (the test client has no account), its own port, the scenario's world type."""
    props = ["server-port=%d" % port, "query.port=%d" % port, "online-mode=false", "enforce-secure-profile=false", "spawn-protection=0",
             "level-seed=1710", "max-tick-time=-1", "level-type=" + world.replace(":", "\\:"), "gamemode=survival"]
    if world == "minecraft:flat":  # a flat world needs its layers (an empty generator-settings logs "No key layers")
        props.append('generator-settings={"layers"\\:[{"block"\\:"minecraft\\:bedrock","height"\\:1},{"block"\\:"minecraft\\:dirt","height"\\:2},'
                     '{"block"\\:"minecraft\\:grass_block","height"\\:1}],"biome"\\:"minecraft\\:plains"}')
    return "\n".join(props + [""])


def offline_uuid(name):
    """The UUID an offline-mode server gives a player name (Java's UUID.nameUUIDFromBytes of "OfflinePlayer:<name>")."""
    import hashlib
    import uuid
    h = bytearray(hashlib.md5(("OfflinePlayer:" + name).encode("utf-8")).digest())
    h[6] = (h[6] & 0x0F) | 0x30
    h[8] = (h[8] & 0x3F) | 0x80
    return str(uuid.UUID(bytes=bytes(h)))


def server_ops(names):
    """ops.json making the test client's player an operator (level 4), so its commands (TooManyItems' /give in multiplayer) are allowed."""
    return json.dumps([{"uuid": offline_uuid(n), "name": n, "level": 4, "bypassesPlayerLimit": False} for n in names], indent=2)


SERVER_OVERRIDES = {"legacyconnector.autostopTicks": "0", "legacytest.autostop": "false", "legacyconnector.entitySelfTest": "false",
                    "legacyconnector.assetsSelfTest": "false"}


def server_command(lines):
    """The java command written by writeServerSubTestLaunch, made a plain long-lived server: no autostop, no self tests (they register test
    content the joining client does not have), not marked as an unattended test. The properties sit in an @argfile, and the last -D wins, so
    the overrides follow the JVM argfile (or the java executable when there is none); inline copies are rewritten as well."""
    out, at = [], 1
    for a in lines:
        if a.startswith("-D") and "=" in a and a[2:].split("=", 1)[0] in SERVER_OVERRIDES:
            k = a[2:].split("=", 1)[0]
            a = "-D%s=%s" % (k, SERVER_OVERRIDES[k])
        out.append(a)
        if a.startswith("@") and "VmArgs" in a:
            at = len(out)
    return out[:at] + ["-D%s=%s" % kv for kv in SERVER_OVERRIDES.items()] + out[at:]


class Server:
    """A scenario's dedicated server (header `server:`): the same jars as the client, java started directly from writeServerSubTestLaunch."""

    def __init__(self, game_dir, port):
        self.dir, self.port, self.proc, self.log = game_dir + "-server", port, None, None
        self.scripts, self.asked, self.starts = os.path.join(self.dir, "dev-scripts"), 0, 0

    def latest_log(self):
        """The server's logs/latest.log so far ("" before it exists)."""
        try:
            with open(os.path.join(self.dir, "logs", "latest.log"), encoding="utf-8", errors="replace") as f:
                return f.read()
        except OSError:
            return ""

    def whole_log(self):
        """The logs of every start of the server (`serverrestart`), the current one last."""
        out = []
        for n in range(1, self.starts + 1):
            try:
                with open(os.path.join(os.path.dirname(self.log), "server-start%d-latest.log" % n), encoding="utf-8", errors="replace") as f:
                    out.append(f.read())
            except OSError:
                pass
        return "\n".join(out + [self.latest_log()])

    def eval(self, js, timeout):
        """Evaluates the JavaScript on the server thread through the layer's ServerDevScript folder and returns what it printed or answered."""
        self.asked += 1
        name = os.path.join(self.scripts, "step%d" % self.asked)
        with open(name + ".tmp", "w", encoding="utf-8") as f:
            f.write(js)
        os.replace(name + ".tmp", name + ".js")  # the server must not read half a file
        end = time.time() + timeout
        while time.time() < end:
            if os.path.exists(name + ".js.done"):  # renamed after the answer is written
                with open(name + ".txt", encoding="utf-8", errors="replace") as f:
                    return f.read().strip()
            if self.proc is not None and self.proc.poll() is not None:
                return "error: the dedicated server has exited"
            time.sleep(0.2)
        return "error: no answer from the dedicated server after %ds" % timeout

    def start(self, jars, world, out_dir, timeout, props=()):
        for sub in ("mods", "world", "logs", "crash-reports", "dev-scripts", os.path.join(".legacyconnector", "cache")):
            shutil.rmtree(os.path.join(self.dir, sub), ignore_errors=True)
        os.makedirs(os.path.join(self.dir, "mods"), exist_ok=True)
        for ver, jar in jars:
            d = os.path.join(self.dir, "mods", ver)
            os.makedirs(d, exist_ok=True)
            shutil.copy2(jar, d)
        os.makedirs(self.scripts, exist_ok=True)
        with open(os.path.join(self.dir, "eula.txt"), "w") as f:
            f.write("eula=true\n")
        with open(os.path.join(self.dir, "server.properties"), "w") as f:
            f.write(server_properties(self.port, world))
        # VERIFY_SERVER_OPS: player names made operators (default Dev, the development client's name)
        with open(os.path.join(self.dir, "ops.json"), "w") as f:
            f.write(server_ops(os.environ.get("VERIFY_SERVER_OPS", "Dev").split()))
        # SERVER_LAUNCH_FILE: the server command written by the run's one Gradle call beside the client's (prepare_launch). A Gradle call of its
        # own here would build a new snapshot loader jar and delete the one the client's written launch names: the client would start
        # without the loader (no legacy mods) and the join fail on registry entries only the server has
        launch, envf = os.environ.get("SERVER_LAUNCH_FILE", ""), os.environ.get("SERVER_LAUNCH_ENV", "")
        if not (launch and os.path.isfile(launch)):
            glog = os.path.join(out_dir, "server-gradle.log")
            with open(glog, "w") as g:
                r = subprocess.run([os.environ.get("BASH_EXE", "bash"), "./gradlew", "writeServerSubTestLaunch", "-q"], cwd=ROOT, stdout=g, stderr=subprocess.STDOUT)
            launch = os.path.join(ROOT, "build", "moddev", "serverSubTestLaunch.txt")
            envf = os.path.join(ROOT, "build", "moddev", "serverSubTestLaunchEnv.txt")
            if r.returncode != 0 or not os.path.isfile(launch):
                raise RuntimeError("writeServerSubTestLaunch failed (see %s)" % glog)
        err = stale_launch_error(launch, "server")
        if err:
            raise RuntimeError(err)
        with open(launch, encoding="utf-8") as f:
            cmd = server_command([l.rstrip("\r\n") for l in f if l.strip()])
        # right after java: an @argfile later on does not name this property
        cmd.insert(1, "-Dlegacyconnector.serverDevScript=" + os.path.abspath(self.scripts))
        env = dict(os.environ)
        if os.path.isfile(envf):
            for kv in open(envf, encoding="utf-8").read().splitlines():
                if "=" in kv:
                    k, v = kv.split("=", 1)
                    env[k] = v
        env = with_props(env, props)
        self.log = os.path.join(out_dir, "server.log")
        self.cmd, self.env = cmd, env
        self.launch(timeout)

    def launch(self, timeout):
        """Starts java on the server folder as it is and waits until the server is ready."""
        cmd, env = self.cmd, self.env
        self.out = open(self.log, "w")
        self.proc = subprocess.Popen(cmd, cwd=self.dir, env=env, stdin=subprocess.PIPE, stdout=self.out, stderr=subprocess.STDOUT, text=True)
        end = time.time() + timeout
        while time.time() < end:
            if self.proc.poll() is not None:
                raise RuntimeError("the dedicated server exited (%d) before it was ready (see %s)" % (self.proc.returncode, self.log))
            with open(self.log, encoding="utf-8", errors="replace") as f:
                if re.search(r"\]: Done \(", f.read()):
                    return
            time.sleep(2)
        raise RuntimeError("the dedicated server was not ready after %ds (see %s)" % (timeout, self.log))

    def stop(self):
        if self.proc is None:
            return
        try:
            if self.proc.poll() is None:
                self.proc.stdin.write("stop\n")
                self.proc.stdin.flush()
                self.proc.wait(60)
        except Exception:
            pass
        if self.proc.poll() is None:
            self.proc.kill()
        self.out.close()
        sl = os.path.join(self.dir, "logs", "latest.log")
        if os.path.isfile(sl):
            shutil.copy2(sl, os.path.join(os.path.dirname(self.log), "server-latest.log"))

    def restart(self, timeout):
        """Stops the server and starts it again on the same folder (world, mods, configs and translated jars stay); None, or why it failed. A server
        whose log does not say after the stop that the world is saved is a failure: the next start would read an older one. The logs of the start that ended are kept as server-start<n>*.log."""
        if self.proc is None or self.proc.poll() is not None:
            return "the dedicated server is not running"
        before = len(self.latest_log())  # a save-all writes the same line
        self.stop()
        if "All dimensions are saved" not in self.latest_log()[before:]:
            return "the dedicated server ended without saving its world (exit %s)" % self.proc.returncode
        self.starts += 1
        out = os.path.dirname(self.log)
        for name, kept in (("server.log", "server-start%d.log"), ("server-latest.log", "server-start%d-latest.log")):
            if os.path.isfile(os.path.join(out, name)):
                os.replace(os.path.join(out, name), os.path.join(out, kept % self.starts))
        try:
            self.launch(timeout)
        except RuntimeError as e:
            return str(e)
        return None


def shot_dir(game_dir):
    """The -PshotDir value: relative to the checkout when the game directory is inside it (quick-shots.sh splits EXTRA on spaces), else absolute."""
    try:
        rel = os.path.relpath(game_dir, ROOT)
    except ValueError:  # another drive
        rel = ".."
    if not rel.startswith(".."):
        return rel.replace(os.sep, "/")
    if " " in game_dir:
        raise ValueError("VERIFY_CLIENT_DIR must not contain spaces: %s" % game_dir)
    return game_dir.replace(os.sep, "/")


def resolve(sc):
    """(jars, data archives, missing fragments) of a scenario; prints one jar: line per fragment (what a PASS ran on)."""
    jars, missing = [], []
    for ver, frag in sc.mods:
        j = find_jar(frag, version=ver)
        print("jar: %s %s -> %s" % (ver, frag, j or "(none)"), flush=True)  # what a PASS ran on, checkable afterwards
        (jars.append((ver, j)) if j else missing.append(frag))
    data = []
    for frag in sc.data:
        d = find_jar(frag)
        print("jar: data %s -> %s" % (frag, d or "(none)"), flush=True)
        (data.append(d) if d else missing.append(frag))
    return jars, data, missing


# A scenario runs in a client of its own (never in a group) when it has a server, legacy scripts or data files, or when its steps change what
# a new world does not reset: options, system properties, config or other files of the game folder, or leave the world themselves
SOLO_STEPS = re.compile(r"mc\.options|options\.txt|System\.setProperty|config/|\.toml\b|\.json5?\b|gameDirectory|"
                        r"^(title|connect|quit|newworld|forcekey|forcebutton)\b", re.M)


def solo_reason(sc):
    """Why the scenario cannot share a client with others (see SOLO_STEPS), or None."""
    if sc.server is not None:
        return "server"
    if sc.scripts or sc.data or sc.kubejs or sc.configs:
        return "scripts or data"
    if sc.props:
        return "prop"
    if sc.original:
        return "original world"
    if sc.later or any(st.kind == "restart" for st in sc.steps):
        return "restart"
    m = SOLO_STEPS.search("\n".join(st.line for st in sc.steps))
    return m.group(0) if m else None


# What every new world of a group gets before its scenario starts, as the first world does (WorldScreenshotTest, control scenario). The
# cycles stop BEFORE the time is set, so the clock stands at exactly 6000 as in the first world: legacy code that acts on time % n (BuildCraft
# 1.4.7's redstone engine adds energy only when the day time is a multiple of 20) sees the same frozen clock (a clock stopped at 6051 never fed it)
WORLD_SETUP = ("cmd /gamerule doDaylightCycle false", "cmd /gamerule doMobSpawning false", "cmd /gamerule doWeatherCycle false",
               "cmd /gamemode creative", "cmd /weather clear", "cmd /time set noon", "cmd /tp @s 0 150 0")


def copy_shots(game_dir, dest, since):
    out = os.path.join(game_dir, "control", "out")
    if os.path.isdir(out):
        for f in os.listdir(out):
            p = os.path.join(out, f)
            if f.endswith(".png") and os.path.getmtime(p) >= since - 1:
                shutil.copy2(p, os.path.join(dest, f))


def run_scenario(sc, out_root):
    return run_group([sc], out_root)[0]


def fabric_note(mods, log):
    """How many of the scenario's Fabric mods the game loaded, how many failed, and which ones the layer left out because something they need is not
    installed, with its sentence (verify.py counts them the same way); None for a scenario without Fabric mods. mods: the scenario's (version, jar)."""
    jars = {j for ver, j in mods if ver.startswith("fabric-")}
    if not jars:
        return None
    lacking = {j: why for j, why in verify.LEFT_OUT.findall(log) if j in jars}
    line = verify.FABRIC_LINE.search(log)
    loaded = len([n for n in line.group(1).split(", ") if n]) if line else 0
    text = "Fabric mods: %d loaded, %d failed, %d left out" % (loaded, max(0, len(jars) - loaded - len(lacking)), len(lacking))
    return text + "".join("; left out: %s: %s" % i for i in sorted(lacking.items()))


def run_group(scs, out_root):
    """run_scenarios; a Fabric mod that ends the game is taken out and the client started again (fabric_drop.py), so that it does not hide the others. The
    scenario fails then in any case, with each such mod and what the rest did."""
    out, begin = {}, time.time()
    shutil.rmtree(os.path.join(CLIENT_DIR, scs[0].name, "taken-out"), ignore_errors=True)
    failed = os.path.join(CLIENT_DIR, scs[0].name, ".legacyconnector", "fabric-failed.tsv")  # what the layer itself would leave out: an earlier run's
    if os.path.exists(failed):
        os.remove(failed)
    while True:
        results = run_scenarios(scs, out_root, out)
        status, detail = results[0]
        note = fabric_note(scs[0].mods, fabric_drop.read(os.path.join(CLIENT_DIR, scs[0].name, "logs", "latest.log"))) if status != "SKIP" else None
        if note:
            print("%s: %s" % (scs[0].name, note), flush=True)
        if len(scs) > 1 or not any(ver.startswith("fabric-") for ver, _ in scs[0].mods):
            return results
        game_dir = os.path.join(CLIENT_DIR, scs[0].name)
        again = status == "FAIL" and re.search(r"the game (?:crashed|exited)", detail) and len(out) < fabric_drop.MAX_STARTS and time.time() - begin < fabric_drop.BUDGET
        crash = crash_report(game_dir) if again else None
        found = {}
        for ver in sorted({v for v, _ in scs[0].mods if v.startswith("fabric-")}) if again else ():  # one folder per Minecraft version of the Fabric mods
            found.update(fabric_drop.take_out(os.path.join(game_dir, "mods", ver), os.path.join(game_dir, "taken-out"), os.path.join(game_dir, "taken-out", "taken-out.json"),
                                              [fabric_drop.read(os.path.join(game_dir, "logs", "latest.log")), fabric_drop.read(crash) if crash else ""]))
        sys.stdout.flush()
        out.update(found)
        if not found:
            if out:
                return [("FAIL", "taken out: %s; the others: %s %s" % ("; ".join("%s (%s)" % i for i in sorted(out.items())), status, detail))]
            return results
        print("starting again without %s" % ", ".join(sorted(out)), flush=True)


RESTART_WORLD = "restarts"  # the folder in saves/ of a scenario that starts the game more than once


def start_game(cl, env, glog):
    cl.started, cl.starting, cl.broken, cl.log_checked = time.time(), True, None, 0.0
    cl.proc = subprocess.Popen([os.environ.get("BASH_EXE", "bash"), "tools/dev/quick-shots.sh"], cwd=ROOT, env=env, stdout=glog, stderr=subprocess.STDOUT)
    threading.Thread(target=lower_priority, args=(cl.proc.pid,), daemon=True).start()


def wait_for_world(cl, shots):
    """None once the player is in the world, else why not."""
    end = time.time() + WORLD_TIMEOUT
    late = "player not in the world after %ds" % WORLD_TIMEOUT
    while True:
        left = end - time.time()
        if left <= 0:
            return late
        try:
            cl.check_broken()  # the error screen may still answer the question below
            if cl.send("js mc.player != null && mc.level != null && mc.screen == null", left) == "true":
                break
            log = os.path.join(cl.dir, "logs", "latest.log")
            if os.path.isfile(log) and os.path.getmtime(log) >= cl.started - MTIME_SLACK:  # not the log of an earlier start
                again = greeting_loop(cl.log())
                if again:
                    return "the screen %s came back %d times after being closed: the mod keeps opening it (set it off in its config)" % (again, GREETING_LIMIT)
        except TimeoutError:
            return late
        except RuntimeError as e:
            return str(e) + " before the world loaded (see %s/gradle.log)" % shots
        time.sleep(2)
    cl.starting = False
    return None


def change_mods(line, mods, jars, game_dir):
    """The jars a `restart` line names come and go. mods: the scenario's `mods:` lines, jars: their files, in the same order."""
    for a in line.split()[1:]:
        for (_, frag), (ver, jar) in zip(mods, jars):
            if frag != a[1:]:
                continue
            to = os.path.join(game_dir, "mods", ver, os.path.basename(jar))
            if a[0] == "+":
                os.makedirs(os.path.dirname(to), exist_ok=True)
                shutil.copy2(jar, to)
            elif os.path.isfile(to):
                os.remove(to)


def restart(cl, st, sc, jars, env, glog, shots):
    """The step `restart`: what a player does who quits, changes the mods folder and opens the world again. The log of the start that ended is kept as
    start<n>-latest.log beside the screenshots; the logabsent steps read the current one."""
    ans = cl.send("title", 120)  # the world is saved and closed when this answers
    if bad_control_answer(ans):
        return "answered: " + ans[:300]
    try:
        cl.send("quit", 30)
    except (TimeoutError, RuntimeError):
        pass  # gone before it could answer
    try:
        cl.proc.wait(timeout=90)
    except subprocess.TimeoutExpired:
        pass
    kill_client(cl.dir)
    log = os.path.join(cl.dir, "logs", "latest.log")
    if os.path.isfile(log):
        shutil.copy2(log, os.path.join(shots, "start%d-latest.log" % (1 + len([f for f in os.listdir(shots) if re.match(r"start\d+-latest\.log$", f)]))))
        os.remove(log)
    shutil.rmtree(cl.cin, ignore_errors=True)
    change_mods(st.line, sc.mods, jars, cl.dir)
    print("  restart line %d: %s" % (st.no, ", ".join(sorted(os.path.relpath(os.path.join(d, f), os.path.join(cl.dir, "mods")).replace("\\", "/")
                                                            for d, _, fs in os.walk(os.path.join(cl.dir, "mods")) for f in fs if f.endswith(EXT)))), file=sys.stderr, flush=True)
    start_game(cl, dict(env, SCENARIO="controlkeep"), glog)
    return wait_for_world(cl, shots)


def run_scenarios(scs, out_root, without=()):
    """Runs scenarios that load the same mods in one client, each in a new world of its own (RemoteControl newworld, set up as the first
    world is); [(status, detail)] in their order. The first failure ends the group: the scenarios after it run alone, each in its own client,
    and so do those after a new world that cannot be created. A single scenario runs exactly as before."""
    first = scs[0]
    jars, data, missing = resolve(first)
    jars = [j for j in jars if os.path.basename(j[1]) not in without]
    if missing:
        return [("SKIP", "missing: " + ", ".join(missing))] + [run_group([s], out_root)[0] for s in scs[1:]]
    for _, name in first.scripts + first.configs:
        if not os.path.isfile(os.path.join(HERE, "scenarios", name)):
            return [("FAIL", "missing script " + name)]
    game_dir = os.path.join(CLIENT_DIR, first.name)
    shots_of = {sc.name: os.path.join(out_root, sc.name) for sc in scs}
    for d in shots_of.values():
        shutil.rmtree(d, ignore_errors=True)
        os.makedirs(d, exist_ok=True)
    shots = shots_of[first.name]
    late = {jar for (_, frag), (_, jar) in zip(first.mods, jars) if frag in first.later} if first.later else set()
    prepare([j for j in jars if j[1] not in late and not any(os.path.basename(j[1]).startswith(f) for f in first.server_only)], game_dir, first.scripts, data, first.kubejs, first.configs)
    if first.original:
        try:
            original_world.write_config(first.original, game_dir)
            saves = os.path.join(game_dir, "saves", "original-" + first.original)
            made = os.environ.get("ORIGINAL_WORLDS")  # made by an earlier step (ci_client.py --original)
            if made and os.path.isdir(os.path.join(made, first.original)):
                shutil.copytree(os.path.join(made, first.original), saves)
            else:
                original_world.build(first.original, saves, [j for line, j in jars if line != "."])
        except original_world.Unavailable as e:
            return [("NO-SERVER", str(e))]
        except (Exception, SystemExit) as e:  # whatever goes wrong there is this scenario's failure
            return [("FAIL", "the original world was not made: %s" % e)]
    server = None
    if first.server is not None:
        server = Server(game_dir, first.server)
        try:
            server.start(jars, first.world, shots, WORLD_TIMEOUT, first.props)
        except RuntimeError as e:
            server.stop()
            return [("FAIL", str(e))]
    launch = os.environ.get("LAUNCH_FILE", "")
    if launch and os.path.isfile(launch):
        err = stale_launch_error(launch, "client")
        if err:
            print(err, file=sys.stderr, flush=True)
            if server is not None:
                server.stop()
            return [("FAIL", err)] * len(scs)
    cl = Client(game_dir)
    # VERIFY_EXTRA: more Gradle properties for the client (-PembeddedLibs for a scenario with a native Scala provider, whose module the
    # layer's own Scala library on the development class path would otherwise clash with)
    extra = ("-PshotDir=" + shot_dir(game_dir) + " " + os.environ.get("VERIFY_EXTRA", "")).strip()
    # LC_REPO_ROOT: the checkout, for scenario JavaScript that loads its helper files (the game folder may be elsewhere: VERIFY_CLIENT_DIR)
    restarts = any(st.kind == "restart" for st in first.steps)
    if restarts:
        extra += " -PshotLoadWorld=" + RESTART_WORLD  # made under this name at the first start, opened by the others
    env = dict(os.environ, SCENARIO="control", WORLD=first.world, EXTRA=extra, LC_REPO_ROOT=ROOT, QUICK_PERF_DONE="1")
    # a world opened without a mod it was saved with: the layer's question about what is missing gets a yes
    env = with_props(env, first.props + (["fml.queryResult=confirm"] if restarts else []))
    env.setdefault("JAVA_HOME", "C:/Program Files/Java/jdk-21")
    glog = open(os.path.join(shots, "gradle.log"), "w")
    start_game(cl, env, glog)
    results, ran, started = [], [], []
    current, since = first, time.time()
    try:
        failed = wait_for_world(cl, shots)
        if failed:
            results.append(("FAIL", failed))
        if not results:
            cl.send("wait 40", 60)
            launch_end = len(cl.log())
        for i, sc in enumerate(scs if not results else ()):
            current, since = sc, time.time()
            started.append((sc, since))
            if i > 0:
                # a new world: the log span of the scenarios before is left out of this one's logabsent checks (the launch part stays)
                print("=== scenario %s (same client as %s, new world)" % (sc.name, first.name), file=sys.stderr, flush=True)
                for ref in sc.steps_from:
                    print("steps from %s" % ref, file=sys.stderr, flush=True)
                cl.log_skip = None
                skip_from = len(cl.log())
                try:
                    ans = cl.send("newworld " + sc.world, 330)
                    if not ans.startswith("world ready"):
                        raise RuntimeError(ans)
                    for c in WORLD_SETUP:
                        cl.send(c, 60)
                    cl.send("wait 100", 70)
                    ready = time.time() + 30
                    while cl.send("js mc.levelRenderer.hasRenderedAllSections()", 30) != "true" and time.time() < ready:
                        time.sleep(1)
                    cl.send("wait 40", 60)
                except (TimeoutError, RuntimeError) as e:
                    print("new world for %s failed (%s): it and the rest run alone" % (sc.name, e), file=sys.stderr, flush=True)
                    break
                cl.log_skip = (launch_end, skip_from)
            status, detail, failures = "PASS", "", []
            set_player_mode(cl, sc, server)
            print("--- steps of " + sc.name, file=sys.stderr, flush=True)   # whose the step lines below are (ci_client.py)
            for st in sc.steps:
                gone = False
                try:
                    bad = restart(cl, st, sc, jars, env, glog, shots) if st.kind == "restart" else run_step(cl, st, server)
                except (TimeoutError, RuntimeError) as e:
                    bad, gone = str(e), True
                if bad:
                    dump_heap(cl, sc, st, shots_of[sc.name])
                    bad += player_state(cl)
                    try:
                        cl.send("shot failure%s" % ("-line%d" % st.no if sc.all_failures else ""), 20)
                    except Exception:
                        pass
                    failures.append("step line %d '%s': %s" % (st.no, st.line[:100], bad))
                    status, detail = "FAIL", " | ".join(failures)
                    if gone or not goes_on(sc, st):
                        break
                    print("  FAILED line %d, going on: %s" % (st.no, bad[:ANSWER_CHARS + 300]), file=sys.stderr, flush=True)
            dropped = dropped_renderer(sc, cl.log())
            if dropped:
                status, detail = "FAIL", " | ".join(failures + [dropped])
            copy_shots(game_dir, shots_of[sc.name], since)
            results.append((status, detail))
            ran.append(sc.name)
            if status == "FAIL":
                break
    finally:
        try:
            cl.send("quit", 15)
            cl.proc.wait(timeout=60)  # the world is saved on the way out, and a crash there writes its report
        except Exception:
            pass
        time.sleep(3)
        kill_client(game_dir)
        if cl.proc.poll() is None:
            cl.proc.terminate()
        glog.close()
        if current.name not in ran:
            copy_shots(game_dir, shots_of[current.name], since)
        lg = os.path.join(game_dir, "logs", "latest.log")
        for name in set(ran) | {current.name}:
            if os.path.isfile(lg):
                shutil.copy2(lg, os.path.join(shots_of[name], "latest.log"))
            if len(scs) > 1:
                with open(os.path.join(shots_of[name], "group.txt"), "w", encoding="utf-8") as f:
                    f.write("one client for: %s\n" % ", ".join(s.name for s in scs))
        if server is not None:
            server.stop()
    if results:
        dirs = [game_dir] + ([server.dir] if server is not None else [])
        # a break out of the loop (a new world that could not be made) leaves a scenario in `started` without a result
        results = crash_failures(results, started[:len(results)] or [(first, 0.0)], dirs)
    # the scenarios after a failure (or a new world that could not be made) run alone
    return results + [run_group([s], out_root)[0] for s in scs[len(results):]]


# What the player is when a step fails: a dead player or an open screen explains most walks, clicks and /give answers that did nothing
ANSWER_CHARS = 2000   # how much of an expect's answer the run keeps: recorded paths (300 cut the one that would have told where a web flew)
STATE_JS = ("(function(){var p=mc.player,s=mc.screen==null?'none':mc.screen.getClass().getSimpleName();if(p==null)return 'no player, screen '+s;"
            "return (p.isAlive()?'alive':'DEAD')+' '+mc.gameMode.getPlayerMode()+' at '+p.position()+' in '+mc.level.dimension().location()+', screen '+s;})()")


def player_state(cl):
    try:
        return " [player: %s]" % cl.send("js " + STATE_JS, 20)[:200]
    except Exception:  # the game is gone: the failure itself says so
        return ""


FALL_TICKS = 90  # from y 150 to the flat world's ground: about 96 ticks


def fatal_fall(sc):
    """The line of a '/gamemode survival' that drops the player to its death: the client starts in creative, flying at y 150 (WORLD_SETUP), and nothing puts
    the player elsewhere before it lands. None when there is none."""
    line, ticks = None, 0
    for st in sc.steps:
        text = st.line
        if re.match(r"cmd /gamerule fallDamage false|cmd /(?:tp|teleport|effect) |cmd /gamemode (?:creative|spectator)|(?:connect|reload|newworld|open)\b", text):
            if line is None and not text.startswith("cmd /gamemode"):
                return None  # stands somewhere of its own choice, or falls unhurt
            if line is not None and ticks < FALL_TICKS:
                return None
        floor = re.match(r"cmd /fill -?\d+ (\d+) -?\d+ -?\d+ (\d+) ", text)
        if line is None and floor and int(floor.group(1)) <= 148 <= int(floor.group(2)):
            return None  # a floor below the player before the flight ends
        if line is None and re.match(r"cmd /gamemode survival\b", text):
            line = st.no
        if line is not None:
            m = re.match(r"(?:wait|walk \w+) (\d+)", text)
            ticks += int(m.group(1)) if m else 20 if text.startswith("cmd ") else 1
            if ticks >= FALL_TICKS:
                return line
    return None


def goes_on(sc, st):
    """Whether the steps after this failed one still run: only with `failures: all`, and only after a check (a verb that failed leaves no known state;
    a survey's findings are its answer, and the game goes on)."""
    return sc.all_failures and (st.kind in ("expect", "serverexpect", "logabsent", "serverlogabsent") or st.line.startswith("survey "))


HEAP_DUMP = "held.hprof"


def dump_heap(cl, sc, st, folder):
    """After a failed count of the heap in a scenario with a `heap:` header: the live objects as a file for HeapPaths.java. Only where the caller reads
    and deletes it (ci_client.py sets VERIFY_HEAP_DUMP): it is as large as the heap and holds everything the game knew."""
    if not sc.heap or st.kind != "expect" or "gcClassHistogram" not in (st.js or "") or os.environ.get("VERIFY_HEAP_DUMP") != "1":
        return
    path = os.path.join(os.path.abspath(folder), HEAP_DUMP)
    if os.path.exists(path):
        return
    os.makedirs(folder, exist_ok=True)
    try:
        ans = cl.send("js (function(){Java.type('java.lang.management.ManagementFactory').getPlatformMBeanServer().invoke(new (Java.type("
                      "'javax.management.ObjectName'))('com.sun.management:type=HotSpotDiagnostic'),'dumpHeap',Java.to([%s,true],'java.lang.Object[]'),"
                      "Java.to(['java.lang.String','boolean'],'java.lang.String[]'));return 'dumped';})()" % json.dumps(path.replace("\\", "/")), 300)
    except (TimeoutError, RuntimeError) as e:
        ans = str(e)
    print("  heap dump: " + ans[:300], file=sys.stderr, flush=True)


def restart_server(cl, server):
    """The step `serverrestart`; None, or why it failed. The client leaves first: a connection the server ends would end the scenario's game."""
    ans = cl.send("title", 120)
    if bad_control_answer(ans):
        return "answered: " + ans[:300]
    bad = server.restart(WORLD_TIMEOUT)
    if bad:
        return bad
    ans = cl.send("connect 127.0.0.1:%d" % server.port, 120)
    return None if ans.startswith("connected") else "answered: " + ans[:300]


def run_step(cl, st, server=None):
    """Runs one step; returns None when it passed, else the failure text."""
    if st.kind == "serverrestart":
        return restart_server(cl, server)
    if st.kind == "logabsent":
        hit = log_hit(st.pattern, cl.log())
        return "log contains: " + hit[:200] if hit else None
    if st.kind == "serverlogabsent":
        hit = log_hit(st.pattern, server.whole_log() if server is not None else "")
        return "server log contains: " + hit[:200] if hit else None
    if st.kind in ("expect", "serverexpect"):
        end = time.time() + (st.within if st.within is not None else EXPECT_RETRY)
        first, asked = None, 0
        while True:
            ans = cl.send("js " + st.js, 60) if st.kind == "expect" else server.eval(st.js, 60)
            asked += 1
            first = ans if first is None else first
            if matches(st.pattern, ans):
                if asked > 1:   # JavaScript that acts acted again with every ask: who reads the run must see that the answer is not the first one
                    print("  %s line %d matched at ask %d, first answer: %s" % (st.kind, st.no, asked, first[:ANSWER_CHARS]), file=sys.stderr, flush=True)
                print("  %s line %d -> %s" % (st.kind, st.no, ans[:ANSWER_CHARS]), file=sys.stderr, flush=True)   # what a PASS saw, kept in the run's log
                return None
            if time.time() >= end:
                # the first answer leads: a later one may be to a world the line itself has changed
                return "expected /%s/ but the %s answered: %s%s" % (st.pattern, "game" if st.kind == "expect" else "server", first[:ANSWER_CHARS],
                                                                     "" if ans == first else " (and at ask %d: %s)" % (asked, ans[:ANSWER_CHARS]))
            time.sleep(1)
    if st.kind == "shot":
        ans = cl.send("shot " + st.text + (" chat" if st.line.split()[2:] == ["chat"] else ""), 60)
        return None if ans.startswith("saved") else ans
    ans = cl.send(st.text or st.line, step_timeout(st))
    if st.line.startswith(("js ", "survey ")):
        print("  js -> " + ans[:2000], file=sys.stderr, flush=True)   # a probe's answer, kept in the run's log
    return ("answered: " + ans[:300]) if bad_control_answer(ans) else None


def free_gb():
    """Free memory in GB: Linux MemAvailable (/proc/meminfo), Windows Win32_OperatingSystem.FreePhysicalMemory; None where it cannot be read."""
    if os.name == "nt":
        try:
            out = subprocess.run(["powershell", "-NoProfile", "-Command", "(Get-CimInstance Win32_OperatingSystem).FreePhysicalMemory"],
                                 capture_output=True, text=True, timeout=60).stdout.strip()
            return int(out) / 1048576   # KB
        except (OSError, ValueError, subprocess.SubprocessError):
            return None
    try:
        with open("/proc/meminfo") as f:
            for line in f:
                if line.startswith("MemAvailable:"):
                    return int(line.split()[1]) / 1048576
    except OSError:
        pass
    return None


def wait_for_memory(min_free):
    """Before a client starts: wait while less than min_free GB is free, checking once a minute."""
    told = False
    while True:
        g = free_gb()
        if g is None or g >= min_free:
            return
        if not told:
            print("only %.1f GB free, waiting for %.1f GB (checked every minute)" % (g, min_free), file=sys.stderr, flush=True)
            told = True
        time.sleep(60)


def with_heap(lines):
    """The client's java command with a heap: VERIFY_CLIENT_HEAP (default 3G) as -Xmx and VERIFY_CLIENT_HEAP_MIN (default 1G) as -Xms, put before
    -cp so they come after the captured JVM arguments file and win over a heap given there (the written launch had none: the JVM default, a
    quarter of the machine's memory, or the build's 12G screenshot default). A -PshotHeap=<size> in VERIFY_EXTRA is the default for -Xmx too.
    An empty value leaves that flag out."""
    flags = []
    shot = re.search(r"(?:^|\s)-PshotHeap=(\S+)", os.environ.get("VERIFY_EXTRA", ""))
    mx = os.environ.get("VERIFY_CLIENT_HEAP", shot.group(1) if shot else "3G").strip()
    ms = os.environ.get("VERIFY_CLIENT_HEAP_MIN", "1G").strip()
    if mx:
        flags.append("-Xmx" + mx)
    if ms:
        flags.append("-Xms" + ms)
    if not flags or not lines:
        return lines
    at = lines.index("-cp") if "-cp" in lines else 1   # without -cp: right after the java executable
    return lines[:at] + flags + lines[at:]


def _descendants(pid, table):
    """The process ids below pid in a (pid, parent pid, name) table."""
    out, todo = [], [pid]
    while todo:
        p = todo.pop()
        for c, parent, name in table:
            if parent == p and c not in out and c != pid:
                out.append(c)
                todo.append(c)
    return out


def _process_table():
    """(pid, parent pid, name) of every process, or [] when it cannot be read."""
    try:
        import psutil  # optional
        return [(p.pid, p.ppid(), p.name()) for p in psutil.process_iter()]
    except Exception:
        pass
    if os.name == "nt":
        ps = "Get-CimInstance Win32_Process | ForEach-Object { '{0},{1},{2}' -f $_.ProcessId,$_.ParentProcessId,$_.Name }"
        try:
            out = subprocess.run(["powershell.exe", "-NoProfile", "-Command", ps], capture_output=True, text=True, timeout=60).stdout
        except (OSError, subprocess.SubprocessError):
            return []
        rows = []
        for line in out.splitlines():
            parts = line.strip().split(",", 2)
            if len(parts) == 3 and parts[0].isdigit() and parts[1].isdigit():
                rows.append((int(parts[0]), int(parts[1]), parts[2]))
        return rows
    return []


def lower_priority(root_pid, wait=180, quiet=False):
    """Sets the java processes started below root_pid (the client's launcher shell: Git Bash does not hand a lower priority on to the java it
    starts) to below normal priority, by their process ids, once each; waits up to `wait` seconds for java to appear. VERIFY_CLIENT_PRIORITY=normal
    turns it off. Runs in a thread of its own."""
    if os.environ.get("VERIFY_CLIENT_PRIORITY", "").lower() == "normal":
        return
    done, end = set(), time.time() + wait
    while time.time() < end:
        table = _process_table()
        names = {p: n for p, _, n in table}
        java = [p for p in _descendants(root_pid, table) if names.get(p, "").lower().startswith("java") and p not in done]
        for p in java:
            ok = False
            try:
                import psutil  # optional
                proc = psutil.Process(p)
                proc.nice(psutil.BELOW_NORMAL_PRIORITY_CLASS if os.name == "nt" else 10)
                ok = True
            except Exception:
                if os.name == "nt":
                    ok = subprocess.run(["powershell.exe", "-NoProfile", "-Command", "(Get-Process -Id %d).PriorityClass = 'BelowNormal'" % p],
                                        capture_output=True, timeout=60).returncode == 0
                else:
                    ok = subprocess.run(["renice", "-n", "10", "-p", str(p)], capture_output=True, timeout=60).returncode == 0
            done.add(p)
            if not quiet:
                print("client java %d: %s" % (p, "below normal priority" if ok else "priority not changed"), file=sys.stderr, flush=True)
        if done:
            return
        time.sleep(3)


def _argfile_tokens(path):
    """The arguments of a java @argfile or written launch (one per line; a quoted line is one argument with its backslashes doubled)."""
    out = []
    with open(path, encoding="utf-8") as f:
        for line in f.read().splitlines():
            line = line.strip()
            if not line:
                continue
            if len(line) >= 2 and line[0] == line[-1] == '"':
                out.append(line[1:-1].replace("\\\\", "\\"))
            else:
                out.append(line)
    return out


def missing_launch_entries(launch):
    """The class path entries a written java launch names that no longer exist: the -cp list and every line of the file
    -DlegacyClassPath.file names (also inside @argfiles). Any Gradle call that rebuilds :loader:jar deletes the snapshot loader jar a kept
    launch names, and the game then starts with no legacy mods at all, without an error."""
    missing = []
    seen = set()

    def check(p):
        p = p.strip()
        if p and p not in seen:
            seen.add(p)
            if not os.path.exists(p):
                missing.append(p)

    def walk(path, depth):
        toks = _argfile_tokens(path)
        for i, a in enumerate(toks):
            if a.startswith("@") and depth < 2:
                if os.path.isfile(a[1:]):
                    walk(a[1:], depth + 1)
                else:
                    missing.append(a[1:])
            elif a in ("-cp", "-classpath", "--class-path") and i + 1 < len(toks):
                for e in toks[i + 1].split(os.pathsep):
                    check(e)
            elif a.startswith("-DlegacyClassPath.file="):
                f = a.split("=", 1)[1]
                if not os.path.isfile(f):
                    missing.append(f)
                    continue
                with open(f, encoding="utf-8") as cp:
                    for e in cp.read().splitlines():
                        check(e)
    walk(launch, 0)
    return missing


def stale_launch_error(launch, what):
    """None, or the error for a written launch that names files a later Gradle call deleted."""
    missing = missing_launch_entries(launch)
    if not missing:
        return None
    return ("the written %s launch %s is stale: %d class path entr%s no longer exist (first: %s); a Gradle call rebuilt the loader jar "
            "since it was written. Rerun without REUSE (a fresh launch)" % (what, launch, len(missing), "y" if len(missing) == 1 else "ies", missing[0]))


def prepare_launch(out_root, servers=False, fabric=False):
    """One Gradle run for the whole run: builds the game and writes the client's java command (writeScreenshotTestLaunch), copied to
    <out_root>/launch so a Gradle run of another job in this checkout cannot change it underneath. Returns the environment that makes
    quick-shots.sh start java directly, or {} (then every scenario runs its own Gradle start, as before). servers: a scenario has a
    dedicated server; the same Gradle run writes its command too (one snapshot loader jar for both). fabric: a scenario has a Fabric mod, and
    Sinytra Connector needs Minecraft without NeoForge's patches (-PvanillaClean)."""
    if os.environ.get("VERIFY_CLIENT_GRADLE") == "1":
        return {}
    d = os.path.join(out_root, "launch")
    os.makedirs(d, exist_ok=True)
    props = ["-PshotScenario=control", "-PshotWorldType=minecraft:flat", "-PshotTour=0", "-PshotRenderDistance=4", "-PshotBlocksPerMod=12",
             "-PshotItemsPerMod=12", "-PshotWidth=640", "-PshotHeight=360", "-PshotDir=" + shot_dir(os.path.join(CLIENT_DIR, "_launch"))]
    if fabric:
        props.append("-PvanillaClean")
    props += os.environ.get("VERIFY_EXTRA", "").split()
    tasks = "writeScreenshotTestLaunch writeServerSubTestLaunch" if servers else "writeScreenshotTestLaunch"
    cmd = "./gradlew " + tasks + " -q --max-workers=2 " + " ".join(shlex.quote(a) for a in props)
    env = dict(os.environ)
    env.setdefault("JAVA_HOME", "C:/Program Files/Java/jdk-21")
    with open(os.path.join(d, "gradle.log"), "w") as log:
        rc = subprocess.run([os.environ.get("BASH_EXE", "bash"), "-c", cmd], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT).returncode
    moddev = os.path.join(ROOT, "build", "moddev")
    names = ("screenshotTestLaunch.txt", "screenshotTestLaunchEnv.txt", "screenshotTestRunVmArgs.txt", "screenshotTestRunProgramArgs.txt")
    if rc != 0 or not all(os.path.isfile(os.path.join(moddev, n)) for n in names):
        print("writeScreenshotTestLaunch failed (see %s): every scenario starts through Gradle" % os.path.join(d, "gradle.log"), file=sys.stderr)
        return {}
    for n in names:
        shutil.copy2(os.path.join(moddev, n), os.path.join(d, n))
    lines = []
    with open(os.path.join(d, "screenshotTestLaunch.txt"), encoding="utf-8") as f:
        for a in f.read().splitlines():
            if a.startswith("@") and a.rstrip().endswith("screenshotTestRunVmArgs.txt"):
                a = "@" + os.path.join(d, "screenshotTestRunVmArgs.txt")
            elif a.startswith("@") and a.rstrip().endswith("screenshotTestRunProgramArgs.txt"):
                a = "@" + os.path.join(d, "screenshotTestRunProgramArgs.txt")   # quick-shots.sh copies it into each game directory
            lines.append(a)
    if os.environ.get("VERIFY_CLIENT_JAVA"):  # the game on another Java than the build (a mod compiled for a newer one)
        lines[0] = os.environ["VERIFY_CLIENT_JAVA"]
    lines = with_heap(lines)
    with open(os.path.join(d, "screenshotTestLaunch.txt"), "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lines) + "\n")
    print("client launch written once (%s); scenarios start java directly" % d, file=sys.stderr, flush=True)
    env = {"LAUNCH_FILE": os.path.join(d, "screenshotTestLaunch.txt"), "LAUNCH_ENV": os.path.join(d, "screenshotTestLaunchEnv.txt")}
    if servers:
        for n in ("serverSubTestLaunch.txt", "serverSubTestLaunchEnv.txt"):
            if os.path.isfile(os.path.join(moddev, n)):
                shutil.copy2(os.path.join(moddev, n), os.path.join(d, n))
        if os.path.isfile(os.path.join(d, "serverSubTestLaunch.txt")):
            env["SERVER_LAUNCH_FILE"] = os.path.join(d, "serverSubTestLaunch.txt")
            env["SERVER_LAUNCH_ENV"] = os.path.join(d, "serverSubTestLaunchEnv.txt")
    return env


def run_named(n, out_root):
    """(line, failed) for one scenario name."""
    p = os.path.join(HERE, "scenarios", n + ".txt")
    if not os.path.isfile(p):
        return format_result(n, "FAIL", "unknown scenario"), True
    try:
        with open(p, encoding="utf-8") as f:
            sc = parse_scenario(n, f.read())
        print("=== scenario %s" % n, file=sys.stderr, flush=True)
        for ref in sc.steps_from:
            print("steps from %s" % ref, file=sys.stderr, flush=True)
        status, detail = run_scenario(sc, out_root)
        return format_result(n, status, detail), status in ("FAIL", "NO-SERVER")
    except ScenarioError as e:
        return format_result(n, "FAIL", str(e)), True


def plan_units(names, group=True):
    """The run as units: lists of scenario names that share one client (same mods and world, none with a solo_reason; at most
    VERIFY_GROUP_MAX, default 8), in the order their first scenario was asked for. No groups when group is False (--no-group), when saves
    are kept or a world is loaded (VERIFY_KEEP_SAVES, -PshotLoadWorld: those scenarios need their own world folder)."""
    if not group or os.environ.get("VERIFY_KEEP_SAVES") or "shotLoadWorld" in os.environ.get("VERIFY_EXTRA", ""):
        return [[n] for n in names]
    cap = max(1, int(os.environ.get("VERIFY_GROUP_MAX", "8") or 8))
    units, open_units = [], {}
    for n in names:
        try:
            with open(os.path.join(HERE, "scenarios", n + ".txt"), encoding="utf-8") as f:
                sc = parse_scenario(n, f.read())
        except (OSError, ScenarioError):
            units.append([n])
            continue
        if not sc.mods or solo_reason(sc):
            units.append([n])
            continue
        key = (tuple(sorted(sc.mods)), sc.world)
        u = open_units.get(key)
        if u is None or len(u) >= cap:
            u = open_units[key] = []
            units.append(u)
        u.append(n)
    return units


def run_unit(unit, out_root):
    """{name: (line, failed)} for one unit of plan_units."""
    if len(unit) == 1:
        return {unit[0]: run_named(unit[0], out_root)}
    scs = []
    for n in unit:
        with open(os.path.join(HERE, "scenarios", n + ".txt"), encoding="utf-8") as f:
            scs.append(parse_scenario(n, f.read()))
    print("=== scenario %s (group of %d in one client: %s)" % (unit[0], len(unit), ", ".join(unit)), file=sys.stderr, flush=True)
    for ref in scs[0].steps_from:
        print("steps from %s" % ref, file=sys.stderr, flush=True)
    return {sc.name: (format_result(sc.name, st, detail), st in ("FAIL", "NO-SERVER")) for sc, (st, detail) in zip(scs, run_group(scs, out_root))}


def has_server(n):
    p = os.path.join(HERE, "scenarios", n + ".txt")
    try:
        with open(p, encoding="utf-8") as f:
            return any(re.match(r"\s*server:", l) for l in f)
    except OSError:
        return False


def has_fabric(n):
    p = os.path.join(HERE, "scenarios", n + ".txt")
    try:
        with open(p, encoding="utf-8") as f:
            return any(re.match(r"\s*mods:\s*fabric-", l) for l in f)
    except OSError:
        return False


def main(argv):
    # --no-group: every scenario in a client of its own (see plan_units)
    group = "--no-group" not in argv and not os.environ.get("VERIFY_NO_GROUP")
    argv = [a for a in argv if a != "--no-group"]
    names = argv or sorted(f[:-4] for f in os.listdir(os.path.join(HERE, "scenarios")) if f.endswith(".txt"))
    out_root = os.path.join(ROOT, "build", "devtools", "verify-client")
    if not os.environ.get("NOPERF") and not os.path.isdir(PERFMODS):
        # a run without them would still say "perf mods on": several defects only show with Sodium/C2ME (CLAUDE.md, graphical tests)
        print("no performance mods folder %s: set PERFMODS=<folder with the perf mod jars> (or JAR_ROOT), or NOPERF=1 to test without them"
              % PERFMODS, file=sys.stderr)
        return 2
    launch = prepare_launch(out_root, any(has_server(n) for n in names), any(has_fabric(n) for n in names))
    os.environ.update(launch)
    jobs = max(1, int(os.environ.get("VERIFY_CLIENT_JOBS", "1") or 1))
    if jobs > 1 and not launch:
        # a Gradle-started client's command line does not name its game directory, so stopping one would stop the others too
        print("VERIFY_CLIENT_JOBS needs the direct start (no VERIFY_CLIENT_GRADLE=1, launch written): one client at a time", file=sys.stderr)
        jobs = 1
    min_free = float(os.environ.get("VERIFY_CLIENT_MIN_FREE_GB", "6"))
    results = {}
    units = plan_units(names, group)
    if jobs > 1:
        alone = [u for u in units if any(has_server(n) for n in u)]   # a dedicated server: its port and kill-server are per checkout
        together = [u for u in units if u not in alone]
        with concurrent.futures.ThreadPoolExecutor(jobs) as pool:
            futs = {}
            for u in together:
                while True:   # one client at a time while memory is short, and a short gap so their startups do not all peak at once
                    running = sum(1 for f in futs.values() if not f.done())
                    g = free_gb()
                    if g is None or g >= min_free:
                        break
                    time.sleep(60 if running == 0 else 10)
                futs[tuple(u)] = pool.submit(run_unit, u, out_root)
                time.sleep(15)
            for u, f in futs.items():
                for n, r in f.result().items():
                    results[n] = r
                    print(r[0], flush=True)
    else:
        alone = units
    for u in alone:
        wait_for_memory(min_free)
        for n, r in run_unit(u, out_root).items():
            results[n] = r
            print(r[0], flush=True)
    lines = [results[n][0] for n in names]
    failed = any(results[n][1] for n in names)
    os.makedirs(out_root, exist_ok=True)
    with open(os.path.join(out_root, "report.txt"), "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    skipped = [n for n, line in zip(names, lines) if line.split()[1:2] == ["SKIP"]]
    print(tally(len(names), sum(1 for n in names if results[n][1]), skipped, "scenario"), flush=True)
    return 1 if failed else SKIPPED if skipped else 0


def check_main(argv):
    """client.py check [scenario ...] (or --check): parses the scenario files (all without names) as a run would, lint rules included
    (an expect within whose JavaScript acts); prints one line per bad file, exit code 1 when there is one."""
    d = os.path.join(HERE, "scenarios")
    names = argv or sorted(f[:-4] for f in os.listdir(d) if f.endswith(".txt"))
    bad = 0
    for n in names:
        try:
            with open(os.path.join(d, n + ".txt"), encoding="utf-8") as f:
                sc = parse_scenario(n, f.read())
                fall = fatal_fall(sc) if player_mode(sc) == "real" else None  # any other test player hovers or takes no harm
            if fall:  # a note, not an error: some scenarios need no living player
                print("%s: note: line %d sets survival while the player hovers at y 150: it falls to its death; first "
                      "'cmd /gamerule fallDamage false', or ground and /tp" % (n, fall))
        except (OSError, ScenarioError) as e:
            bad += 1
            print("%s: %s" % (n, e))
    print("%d scenario(s) checked, %d bad" % (len(names), bad))
    return 1 if bad else 0


if __name__ == "__main__":
    if len(sys.argv) >= 2 and sys.argv[1] in ("check", "--check"):
        sys.exit(check_main(sys.argv[2:]))
    if len(sys.argv) < 2 or sys.argv[1] != "run":
        print(__doc__)
        sys.exit(2)
    sys.exit(main(sys.argv[2:]))
