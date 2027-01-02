#!/usr/bin/env python3
"""Log parsing, baseline comparison and report formatting for tools/dev/verify.sh (standard library only).

  verify.py parse <latest.log> [<crash-dir> [<degraded.txt> [<verify-jars.txt> [<report.txt>]]]] prints the metrics as JSON
  verify.py compare <baseline.json> <suite> <metrics.json>    prints {"status", "regressions"} as JSON
  verify.py report <baseline.json> <results.json> [--update]  prints the table, exit 1 when a suite failed, 3 when none failed but one was skipped
  verify.py report [<baseline.json>] --run <id> [--dir D] [--update]   same, rebuilt from the per-suite result files of run <id>
  verify.py result-write <dir> <suite> <run> <rev>            stdin: the suite's result object; writes <dir>/verify-<suite>-result.json
  verify.py resume-check <dir> <suite> <run> <rev>            exit 0 when that suite already has a finished result of this run and revision
  verify.py collect <dir> <run> [suite ...]                   prints the results of the run as a JSON array (the given order, else by finish time)
"""
import time
import json
import os
import re
import sys
import zipfile

BAD = ["b173_callbacks_failed", "b173_tests_failed", "mods_failed", "mods_failed_1201", "mods_failed_fabric", "blocks_problems", "entities_failed", "entities_not_spawned", "inplace_blocks_problems", "inplace_entities_problems", "silent_failed", "crash_reports", "blocks_lost", "stand_ins", "out_of_memory", "verify_errors", "real_level_sites", "mixins_not_applied", "village_overlaps", "village_streetless", "launcher_fatal"]
# blocks_lost: blocks of the block self test gone without a reason (not fallen, not a flowing fluid level, not refused by their own support check)
# stand_ins: 1.20.1 registry entries replaced by a plain stand-in; out_of_memory: 1 when the server ran out of memory
# launcher_fatal counts "!![Fatal]" and "Exception caught from launcher" lines: a launch the layer itself broke (startup smoke suites); never allowed, baseline or not
# out_of_memory: whatever such a server still counted is not the mod set's result
ALWAYS_BAD = ["launcher_fatal", "out_of_memory", "discovery_failed"]
GOOD = ["mixins_applied", "b173_mods_constructed", "b173_blocks", "mods_loaded_1201", "mods_loaded_fabric", "blocks_ok", "inplace_blocks_placed", "entities_alive", "placement_placed", "content_items", "content_blocks", "content_entities", "reached_selftest", "village_pieces", "village_blocks", "server_done"]
# the village self test stops once every handler has built something, so the number of villages it visits (6 to 14, and with it the totals) can move
# with the test, not with the layer. The ratio per village is recorded to read such a change by, and NOT compared: no tolerance is known for it.
# Logs of 2026-12-19 to 2026-12-22: no suite has two runs with different village counts (17 suites build pieces, 2 of them have a second run, at
# the same count). Within the two runs of 14 villages, the first 6 to 13 villages have -8 % to +30 % of the full run's pieces per village
# (villages164 3.79, fam164tc 1.93) and any 6 of the 14 up to 57 % more or less (standard deviation 14 % and 18 %): 2 % would report chance
PER_VILLAGE = {"village_pieces": "village_pieces_per_village", "village_blocks": "village_blocks_per_village"}
TOLERANCE = 0.02
# alive/removed after the entity self test is not deterministic (random despawns; Traincraft varies 308 to 319 between identical runs)
TOLERANCES = {"entities_alive": 0.10}
# a drop of this many (or fewer) is never a regression: the entity self test places the types at random spots, and a mod's explosive
# entity (Tinkers' slime explosive, a landmine) kills whichever neighbour happens to stand next to it
ABS_SLACK = {"entities_alive": 1}
# per-suite absolute slack (suite -> metric -> slack, replaces ABS_SLACK when larger); the global slack and the baseline numbers stay untouched.
# smoke-small1122: 16..19 alive of 42 in identical runs (measured 19 on master 9d9a52619, 18 on c7fd30f61, 16 by the lead): quark:arrow_explosive
# kills neighbours (quark:foxhound, quark:stoneling "KILLED, damage explosion") and botania:vine_ball discards itself when it finds no target.
# tc4 has the same kind of noise (33..35 alive of 50: eldritch crab, firebat, mind spider, tiny taintacle "KILLED, damage mob" by neighbouring
# hostile mobs) but keeps a floor in its baseline (entities_alive_min 31), which already covers it. entities_failed / entities_not_spawned stay strict.
SUITE_SLACK = {"smoke-small1122": {"entities_alive": 3}}
# the slack is for baselines recorded while test spawns could hurt each other: an entry that holds this metric was recorded with them shielded
# (EntitySelfTest), so its suite gets none. Remove SUITE_SLACK once no listed suite's entry lacks it.
SHIELDED_METRIC = "entity_hits_blocked"
# a suite whose count spreads more than that between identical runs (projectiles that may or may not hit the arena wall, mobs that may or may
# not kill a neighbour) keeps a floor in its baseline: "<metric>_min", the lowest count of several runs. With a floor only a count below it
# is a regression, and "--update" keeps the floor (one run cannot measure a spread)
FLOORS = ["entities_alive"]
# the diagnostics ledgers (LEDGER SUMMARY line of core/degraded/LedgerSummary): distinct keys per heading; more keys than the baseline is
# a regression past a small slack (stub hits and swallowed failures depend a little on tick timing); miss_name and miss_reflection are
# recorded but not compared (mods probe for absent names on purpose)
LEDGERS = ["swallowed", "stub_hit", "miss_reflection", "miss_class", "miss_name", "event_never_posted", "packet_dropped", "packet_failed", "gen_dropped",
           "gen_tile_lost", "gen_entity_rejected", "render_empty", "render_texture", "model_empty", "shader", "gap_sure", "gap_suspect"]
LEDGER_BAD = ["ledger_" + n for n in LEDGERS if n not in ("miss_reflection", "miss_name", "gap_suspect")] + ["ledger_event_never_posted_pairs"]
# ledger_event_never_posted_pairs: the (mod, event) pairs of the end-of-session logs/legacyconnector-degraded.txt, when the run wrote one. The
# summary line is written when the self test ends, before the session's last events (saves, shutdown, the last chunk loads) are posted, so
# its event_never_posted key count moves between identical runs (85, 91, 97 on one mod set), while the final file lists the same pairs every
# time. Both are measured; a suite's baseline compares the keys it holds, and "--update" stores the pairs without the summary count, so
# old baselines keep comparing the summary count until their next update.
NEVER_POSTED_HEADING = re.compile(r"^    legacy event with subscribers that the layer never posted: (?:more than )?(\d+) distinct")
COLUMNS = ["b173_mods_constructed", "b173_blocks", "b173_callbacks_failed", "b173_tests_failed", "mods_failed", "mods_failed_1201", "mods_loaded_1201", "mods_loaded_fabric", "mods_failed_fabric", "mods_left_out_fabric", "stand_ins", "blocks_placed", "blocks_ok", "blocks_fell", "blocks_flowed", "blocks_unsupported", "blocks_lost", "blocks_problems", "entities_alive", "entities_failed", "entities_not_spawned",
           "inplace_blocks_placed", "inplace_blocks_problems", "inplace_entities_alive", "inplace_entities_problems", "silent_failed", "placement_placed", "placement_total", "dimensions_ok", "dimensions_total", "dimensions_empty", "content_items", "content_blocks", "content_entities",
           "crash_reports", "out_of_memory", "jars_not_located", "discovery_failed", "verify_errors", "real_level_sites", "mixins_applied", "mixins_not_applied", "launcher_fatal", "server_done", "reached_selftest",
           "ledger_swallowed", "ledger_stub_hit", "ledger_gen_dropped", "selftest_probes"]
SHORT = {"ledger_swallowed": "swal", "ledger_stub_hit": "stub", "ledger_gen_dropped": "genDrop", "selftest_probes": "probe", "b173_mods_constructed": "b173Mod", "b173_blocks": "b173Blk", "b173_callbacks_failed": "b173CbF", "b173_tests_failed": "b173TstF", "mods_failed": "modF", "mods_failed_1201": "modF21", "mods_loaded_1201": "mod21", "mods_loaded_fabric": "modFab", "mods_failed_fabric": "modFFab", "mods_left_out_fabric": "modOutFab", "blocks_placed": "blkP", "blocks_ok": "blkOk", "blocks_problems": "blkBad",
         "stand_ins": "standIn", "blocks_fell": "blkFell", "blocks_flowed": "blkFlow", "blocks_unsupported": "blkSup", "blocks_lost": "blkLost", "out_of_memory": "oom", "jars_not_located": "jarLost", "discovery_failed": "discF", "entities_alive": "entOk",
         "inplace_blocks_placed": "ipBlk", "inplace_blocks_problems": "ipBlkBad", "inplace_entities_alive": "ipEnt", "inplace_entities_problems": "ipEntBad", "entities_failed": "entF", "entities_not_spawned": "entNS", "silent_failed": "silF", "placement_placed": "plcP",
         "placement_total": "plcT", "dimensions_ok": "dimOk", "dimensions_total": "dimT", "dimensions_empty": "dimEmp", "content_items": "items", "content_blocks": "blocks", "content_entities": "ents",
         "crash_reports": "crash", "verify_errors": "verr", "real_level_sites": "rlSite", "mixins_applied": "mixOk", "mixins_not_applied": "mixBad", "launcher_fatal": "fatal", "server_done": "done", "reached_selftest": "test"}

# (regex, [(metric, group)])
PATTERNS = [
    (r"B1\.7\.3 BEHAVIOUR TEST: (\d+) blocks; (\d+) legacy callbacks failed", [("b173_blocks", 1), ("b173_callbacks_failed", 2)]),
    (r"Legacy 1\.20\.1 mods: (\d+) loaded, (\d+) failed", [("mods_loaded_1201", 1), ("mods_failed_1201", 2)]),
    (r"Legacy mods loaded in \d+ ms \((\d+) failed\)", [("mods_failed", 1)]),
    (r"BLOCK SELF TEST: (\d+) placed, (\d+) still there after 60 ticks, (\d+) activated, (\d+) with problems",
     [("blocks_placed", 1), ("blocks_ok", 2), ("blocks_problems", 4)]),
    (r"BLOCK SELF TEST GONE: (\d+) fell, (\d+) flowed away, (\d+) without support, (\d+) without a reason",
     [("blocks_fell", 1), ("blocks_flowed", 2), ("blocks_unsupported", 3), ("blocks_lost", 4)]),
    (r"ENTITY SELF TEST SHIELD: (\d+) hits", [("entity_hits_blocked", 1)]),
    (r"ENTITY SELF TEST: (\d+) alive, (\d+) removed, (\d+) failed, (\d+) not spawned of (\d+) types",
     [("entities_alive", 1), ("entities_failed", 3), ("entities_not_spawned", 4)]),
    (r"IN-PLACE BLOCKS: (\d+) placed, (\d+) with a block entity, (\d+) did not stay, (\d+) with problems",
     [("inplace_blocks_placed", 1), ("inplace_blocks_problems", 4)]),
    (r"IN-PLACE ENTITIES: (\d+) types, (\d+) still there after \d+ ticks, (\d+) with problems",
     [("inplace_entities_alive", 2), ("inplace_entities_problems", 3)]),
    (r"SILENT FAILURE CHECKS: (\d+) passed, (\d+) failed", [("silent_failed", 2)]),
    (r"1\.12\.2 item placement: (\d+) of (\d+) placed", [("placement_placed", 1), ("placement_total", 2)]),
    (r"Legacy Connector mixins: (\d+) injectors applied, (\d+) not applied", [("mixins_applied", 1), ("mixins_not_applied", 2)]),
    (r"VILLAGE TEST SUMMARY: (\d+) villages, (\d+) legacy pieces, (\d+) blocks of mods in them, (\d+) overlapping, (\d+) away from a street",
     [("village_count", 1), ("village_pieces", 2), ("village_blocks", 3), ("village_overlaps", 4), ("village_streetless", 5)]),
    (r"Legacy content: \d+ mods, (\d+) items, (\d+) blocks, (\d+) entity types", [("content_items", 1), ("content_blocks", 2), ("content_entities", 3)]),
]


def parse_log(text, crash_dir=None, degraded_text=None, jars_text=None, report_text=None, taken_out=None):
    m = {}
    compiled = [(re.compile(p), g) for p, g in PATTERNS]
    for line in text.splitlines():
        for rx, groups in compiled:
            hit = rx.search(line)
            if hit:
                for name, idx in groups:
                    m[name] = int(hit.group(idx))  # the last occurrence wins
    # the 1.7.10 and the 1.12.2 lane report their mod dimensions apart
    dims = re.findall(r"DIMENSION SELF TEST: (\d+) of (\d+) mod dimensions generated(.*)", text)
    if dims:
        m["dimensions_ok"] = sum(int(d[0]) for d in dims)
        m["dimensions_total"] = sum(int(d[1]) for d in dims)
        # neither blocks nor a generator of the mod that ran without an error (a void world on purpose is not counted here)
        m["dimensions_empty"] = sum(int(n) for d in dims for n in re.findall(r"(\d+) EMPTY \[", d[2]))
    m["verify_errors"] = text.count("VerifyError")
    ledger = re.findall(r"LEDGER SUMMARY: (.*?); self-test probes (\d+)", text)
    if ledger:
        body, probes = ledger[-1]
        for name, keys in re.findall(r"(\w+)=(\d+)/\d+", body):
            m["ledger_" + name] = int(keys)
        m["selftest_probes"] = int(probes)
    # the real-level guard (core/worldgen/RealLevelGuard): call sites that reached the real level from a worldgen thread
    m["real_level_sites"] = text.count("REAL LEVEL GUARD: ")
    # Beta 1.7.3: mods constructed, and the server self tests that logged their own failure (the test names are the logger names)
    constructed = len(re.findall(r"b1\.7\.3 mod \S+ .*constructed", text))
    if constructed or "B1.7.3 BEHAVIOUR TEST" in text:
        m["b173_mods_constructed"] = constructed
        m["b173_tests_failed"] = len(re.findall(r"\[LegacyConnector/B173\w+/\]: B1\.7\.3 .*TEST failed", text))
    m["launcher_fatal"] = text.count("!![Fatal]") + text.count("Exception caught from launcher")
    m["discovery_failed"] = 1 if "legacy mod discovery failed" in text else 0
    m["out_of_memory"] = 1 if OUT_OF_MEMORY.search(text) else 0
    stand_ins = set(STAND_IN.findall(text))
    if stand_ins:
        m["stand_ins"] = len(stand_ins)
    m["server_done"] = 1 if re.search(r'\bDone \(\d+[.,]\d+s\)!', text) else 0
    m["reached_selftest"] = 1 if ("BLOCK SELF TEST" in text or "SILENT FAILURE CHECKS" in text) else 0
    failed = failed_mods_1201(text)
    if failed:
        # FML aborts the start at the first phase with errors: the mods it names are the failed ones (id -> first line of the cause)
        m["mods_failed_1201"] = len(failed)
        m["failed_mods_1201"] = failed
    m.update(fabric_mods(text, jars_text, failed, taken_out))
    jars = placed_jars(jars_text)
    if jars:
        unnamed = never_located(jars, text, report_text)
        # an archive without any mod in it has nothing to load: a note, not a failure
        api = [j for j in unnamed if api_only(jars[j])]
        if api:
            m["api_only_jars"] = api
        missing = [j for j in unnamed if j not in api]
        m["jars_not_located"] = len(missing)
        if missing:
            m["not_located_jars"] = missing
    contained = sorted(set(CONTAINED_1201.findall(text)) - set(m.get("failed_mods_1201", {})))
    if contained:
        m["contained_mods_1201"] = contained
    causes = handler_failures_1201(text)
    if causes:
        m["handler_failures_1201"] = causes
    for key, names in legacy_failed_mods(text).items():
        if names:
            m[key] = names
    n = 0
    if crash_dir and os.path.isdir(crash_dir):
        n = len([f for f in os.listdir(crash_dir) if os.path.isfile(os.path.join(crash_dir, f))])
    m["crash_reports"] = n
    if m.get("village_count"):
        for total, ratio in PER_VILLAGE.items():
            m[ratio] = round(m[total] / m["village_count"], 2)
    never = never_posted_pairs(degraded_text, text)
    if never is not None:
        m["ledger_event_never_posted_pairs"] = never
    return m


# a Java heap/metaspace error, or the JVM's own report when native memory ran out
OUT_OF_MEMORY = re.compile(r"java\.lang\.OutOfMemoryError|insufficient memory for the Java Runtime Environment")
STAND_IN = re.compile(r"Legacy Connector: (\S+) entry (\S+) could not be created on 1\.21\.1, a plain stand-in")
CONTAINED_1201 = re.compile(r"Legacy \S+ mod '?([\w.\-]+)'? cannot run here")


SUPPORTED = ("1.2.5", "1.3.2", "1.4.7", "1.5.2", "1.6.4", "1.7.10", "1.8.9", "1.9.4", "1.10.2", "1.11.2", "1.12.2", "1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.17.1",
             "1.18.2", "1.19.2", "1.20.1")


def supported_release(version):
    """The supported release of a version's line, whose folder a jar for one of its neighbours is sorted into (1.4.5 -> 1.4.7); the version itself without one."""
    line = version.split(".")[:2]
    return next((s for s in SUPPORTED if s.split(".")[:2] == line), version)


PLACED_JAR = re.compile(r"^\s*jar \[\w+\] (\S+) .*? -> (.+?)(?:\s+NOTE: .*)?$")


def placed_jars(jars_text):
    """{file name: source path} of the legacy jars verify.sh put into the run folder (its `jar [ok] <ver> <fragment> -> <path>` lines). `lib`
    lines are native NeoForge libraries, which the layer does not have to find."""
    out = {}
    for line in (jars_text or "").splitlines():
        hit = PLACED_JAR.match(line)
        if hit and hit.group(1) != "lib" and hit.group(2) != "<none>":
            path = hit.group(2).strip()
            out[re.split(r"[\\/]", path)[-1]] = path
    return out


FABRIC_LINE = re.compile(r"Fabric 1\.20\.1 mods: \d+ loaded, \d+ failed; loaded \[(.*?)\]; not loaded \[(.*?)\]")


LEFT_OUT = re.compile(r"Legacy Connector: (.+?\.jar) is not loaded: (it needs [^\r\n]+)")


def fabric_id(path):
    """The id of a Fabric mod's jar as its container has it, or None."""
    try:
        with zipfile.ZipFile(path) as z:
            ident = json.loads(z.read("fabric.mod.json").decode("utf-8-sig"), strict=False).get("id")
            return ident.replace("-", "_") if isinstance(ident, str) else None
    except (OSError, KeyError, ValueError, AttributeError, zipfile.BadZipFile, RuntimeError):
        return None


def fabric_mods(text, jars_text, errors, taken_out=None):
    """The metrics of the jars verify.sh put into mods/fabric-1.20.1: a mod counts as loaded only when the runtime names it at the end of loading. A start
    that ended earlier has loaded none; the mods FML blames keep their cause. taken_out: {jar file: reason} of fabric_drop.py."""
    placed = {}
    for line in (jars_text or "").splitlines():
        hit = PLACED_JAR.match(line)
        if hit and hit.group(1).startswith("fabric-") and hit.group(2) != "<none>":
            path = hit.group(2).strip()
            placed[fabric_id(path) or re.split(r"[\\/]", path)[-1]] = path
    line = FABRIC_LINE.search(text)
    if not placed and not line:
        return {}
    names = [[n for n in g.split(", ") if n] for g in line.groups()] if line else [[], []]
    failed = {n: "translated, but Sinytra Connector did not load it" for n in names[1]}
    for n in placed:
        if n not in names[0] and n not in failed:
            failed[n] = "not handed to Sinytra Connector" if line else "the start ended before the mods were loaded"
    # a jar the lane keeps out because something it needs is not installed, and says so: no fault of the translation
    needs = dict(LEFT_OUT.findall(text))
    lacking = {n: needs[f] for n, f in ((n, re.split(r"[\\/]", p)[-1]) for n, p in placed.items()) if n in failed and f in needs}
    for n in lacking:
        del failed[n]
    for n, why in (errors or {}).items():
        if n.replace("-", "_") in failed:
            failed[n.replace("-", "_")] = why
    for n, path in placed.items():
        why = (taken_out or {}).get(re.split(r"[\\/]", path)[-1])
        if why and n in failed:
            failed[n] = "ended the start, taken out: " + why
    out = {"mods_loaded_fabric": len(names[0]), "mods_failed_fabric": len(failed), "failed_mods_fabric": failed}
    if lacking:
        out["mods_left_out_fabric"] = len(lacking)
        out["left_out_mods_fabric"] = lacking
    return out


# class file and source markers of a mod: FML's @Mod of both generations, ModLoader's BaseMod
MOD_MARKERS = (b"cpw/mods/fml/common/Mod;", b"net/minecraftforge/fml/common/Mod;", b"BaseMod", b"@Mod(")
MOD_FILES = ("META-INF/mods.toml", "META-INF/neoforge.mods.toml", "fabric.mod.json", "litemod.json")
MOD_MANIFEST = re.compile(rb"^(FMLCorePlugin|TweakClass|FMLModType|FMLAT|MixinConfigs):", re.M)


def api_only(path):
    """Whether the archive holds no mod, only API code, decided from its contents (never its name): no mod metadata (mcmod.info with an id,
    mods.toml, a loading manifest entry), no nested archive, no @Mod or BaseMod, and every class or source file under an `api` package.
    False when it cannot be read. The loader's ApiOnlyArchive applies the same rules."""
    try:
        with zipfile.ZipFile(path) as z:
            code = 0
            for name in z.namelist():
                low = name.lower()
                if name.endswith("/"):
                    continue
                if name in MOD_FILES or low.endswith((".jar", ".zip")):
                    return False
                if name == "mcmod.info" and re.search(rb'"modid"\s*:\s*"[^"]+"', z.read(name)):
                    return False
                if name == "META-INF/MANIFEST.MF" and MOD_MANIFEST.search(z.read(name)):
                    return False
                if low.endswith((".class", ".java")):
                    parts = name.split("/")
                    if "api" not in parts[:-1] or parts[-1].startswith("mod_"):
                        return False
                    data = z.read(name)
                    if any(marker in data for marker in MOD_MARKERS):
                        return False
                    code += 1
            return code > 0
    except (OSError, zipfile.BadZipFile, RuntimeError, ValueError):
        return False


def never_located(jars, *texts):
    """The placed jars that neither the game log nor the compatibility report names. The layer names every jar it finds: translated, reused, or
    skipped with a reason (a library with a native build, an engine mod, an unsupported version). A jar named nowhere was never looked at, for
    example because its mods/<version>/ folder is not scanned. A whole file name only: Baubles.jar is not found by ActuallyBaubles.jar."""
    out = []
    for jar in jars:
        names = re.escape(jar)
        base, ext = os.path.splitext(jar)
        if ext.lower() in (".zip", ".jar"):
            # a mod zipped inside one root folder is read from a repacked "<name>-unwrapped.jar" and only named so
            names = "(?:%s|%s)" % (names, re.escape(base + "-unwrapped.jar"))
        rx = re.compile(r"(?:^|(?<=[\s/\\\"'\[\](){}=,:;!]))" + names + r"(?![\w-])", re.M)
        if not any(rx.search(t) for t in texts if t):
            out.append(jar)
    return out


LOADED_MODS = re.compile(r"Loading \d+ legacy mod\(s\): \[(.*)\]")
REPORT_MOD = re.compile(r"^  mod (.+?) -> (\S+)", re.M)
TRANSLATED = re.compile(r"Legacy Connector: translated (.+?\.(?:jar|zip|litemod))(?: for .+?)? \(\d+ classes")
AGAIN = re.compile(r"Legacy Connector: (.+?) is translated again: (.+)")


def mods_of(log, report):
    """The legacy mods of a launch: the ids of the compatibility report's mod lines and the runtime's own list."""
    out = {m.group(1) for m in REPORT_MOD.finditer(report or "")}
    for hit in LOADED_MODS.finditer(log or ""):
        out.update(n.split(" [")[0].strip() for n in hit.group(1).split(", ") if n.strip())
    return out


def launch_metrics(launches, jars_text="", mods_dir=None, place=""):
    """launches: [(metrics, log text, report text)] of a suite that starts its folder more than once, or with its jars in mods/ itself.
    Returns the first launch's metrics (the ones compared with the baseline) with launch_problems (each fails the suite, baseline or not)
    and launch_notes (printed)."""
    out = dict(launches[0][0])
    problems, notes, first = [], [], None
    for n, (m, log, report) in enumerate(launches, 1):
        head = "launch %d: " % n
        for key in ("discovery_failed", "out_of_memory", "launcher_fatal", "jars_not_located"):
            out[key] = max(out.get(key, 0), m.get(key, 0))
        if m.get("discovery_failed"):
            problems.append(head + "legacy mod discovery failed")
        if m.get("jars_not_located"):
            problems.append(head + "never named: " + ", ".join(m.get("not_located_jars", [])))
        if m.get("mods_failed") or m.get("mods_failed_1201"):
            problems.append(head + failures_note(m))
        if not m.get("server_done") or not m.get("reached_selftest"):
            problems.append(head + "the server did not start and run its self tests")
        mods = mods_of(log, report)
        if first is None:
            first = (mods, m.get("mods_loaded_1201"))
            if not mods and not m.get("mods_loaded_1201") and jars_text.strip() != "no mods on purpose":
                problems.append(head + "no legacy mod at all")
            continue
        if mods != first[0]:
            problems.append(head + "other mods than launch 1: missing [%s], new [%s]" % (", ".join(sorted(first[0] - mods)), ", ".join(sorted(mods - first[0]))))
        if m.get("mods_loaded_1201") != first[1]:
            problems.append(head + "%s 1.20.1 mods loaded, launch 1 had %s" % (m.get("mods_loaded_1201"), first[1]))
        reasons = dict(AGAIN.findall(log or ""))
        again = sorted(set(TRANSLATED.findall(log or "")))
        if again:
            notes.append(head + "translated again: " + "; ".join("%s (%s)" % (j, reasons.get(j, "no reason logged").strip()) for j in again))
    if place == "root" and mods_dir:
        # the point of putting them into mods/: each has to end up in its version folder, which the later launch then has to read
        for line in jars_text.splitlines():
            hit = PLACED_JAR.match(line)
            if hit and hit.group(1) != "lib" and hit.group(2) != "<none>":
                name = re.split(r"[\\/]", hit.group(2).strip())[-1]
                if not any(os.path.isfile(os.path.join(mods_dir, ver, name)) for ver in (hit.group(1), supported_release(hit.group(1)))):
                    problems.append("not sorted into mods/%s/: %s" % (hit.group(1), name))
    out["launches"] = len(launches)
    out["launch_problems"] = problems
    out["launch_notes"] = notes
    return out


def legacy_failed_mods(text):
    """{"failed_mods": [...], "partly_loaded_mods": [...]} from the failure summary of the 1.7.10 / 1.12.2 lifecycle (names with their phase)."""
    out = {}
    for key, head in (("failed_mods", r"failed to load and are disabled: "), ("partly_loaded_mods", r"loading stopped in the phase shown\): ")):
        names = []
        for hit in re.finditer(head + r"(.+?\))\.(?= |$)", text, re.M):
            names += [n for n in hit.group(1).split(", ") if n not in names]
        out[key] = names
    return out


def failures_note(metrics):
    """What went wrong in a run, in one line: the counts and the mods' names. Empty when nothing did."""
    parts = []
    for key, names_key, label in (("mods_failed", "failed_mods", "legacy mod(s) failed"), ("mods_failed_1201", "failed_mods_1201", "1.20.1 mod(s) failed"),
                                  ("mods_failed_fabric", "failed_mods_fabric", "Fabric mod(s) failed")):
        names = list(metrics.get(names_key) or [])
        if key == "mods_failed_1201":
            for more in ("contained_mods_1201", "handler_failures_1201"):
                names += [n for n in metrics.get(more) or [] if n not in names]
        count = metrics.get(key, 0)
        if count or names:
            parts.append("%s %s%s" % (count or len(names), label, ": " + ", ".join(names) if names else ""))
    if metrics.get("partly_loaded_mods"):
        parts.append("partly loaded: " + ", ".join(metrics["partly_loaded_mods"]))
    if metrics.get("stand_ins"):
        parts.append("%s entries replaced by stand-ins" % metrics["stand_ins"])
    if metrics.get("out_of_memory"):
        parts.append("OutOfMemoryError")
    return "; ".join(parts)


def baseline_entry(metrics):
    """What "--update" stores for a run: its metrics, without the summary's never-posted count once the stable pair count was measured."""
    out = dict(metrics)
    if "ledger_event_never_posted_pairs" in out:
        out.pop("ledger_event_never_posted", None)
    return out


def never_posted_pairs(degraded_text, log_text=""):
    """Distinct (mod, event) pairs subscribed and never posted, from the end-of-session degraded file (sum of its per-mod headings); None when
    there is no file or it was written before this log began (a leftover of an earlier run in the same folder)."""
    if not degraded_text:
        return None
    written = re.search(r"\(written (\d{4})-(\d\d)-(\d\d)T(\d\d):(\d\d):(\d\d)\)", degraded_text)
    began = re.search(r"\[(\d\d)([A-Z][a-z]{2})(\d{4}) (\d\d):(\d\d):(\d\d)", log_text or "")
    if written and began:
        months = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"]
        if began.group(2) in months:
            w = tuple(int(x) for x in written.groups())
            b = (int(began.group(3)), months.index(began.group(2)) + 1, int(began.group(1))) + tuple(int(began.group(i)) for i in (4, 5, 6))
            if w < b:
                return None
    return sum(int(h.group(1)) for h in (NEVER_POSTED_HEADING.match(l) for l in degraded_text.splitlines()) if h)


def failed_mods_1201(text):
    """The "Loading errors encountered:" block FML logs when mod loading fails: {mod id or name: first line of the cause}."""
    out = {}
    lines = text.splitlines()
    for i, line in enumerate(lines):
        if "Loading errors encountered:" not in line:
            continue
        for j in range(i + 1, len(lines)):
            hit = re.match(r"^	- (.*)$", lines[j])
            if not hit:
                if lines[j].strip() == "" or lines[j].startswith("	at "):
                    break
                continue
            msg = hit.group(1)
            ident = re.search(r"\(([\w.\-]+)\) has failed to load correctly", msg)
            ident = ident or re.search(r"\(([\w.\-]+)\) encountered an error", msg)
            mod = re.match(r"Mod (\S+) requires", msg)
            key = ident.group(1) if ident else (mod.group(1) if mod else msg[:60])
            cause = msg
            if ident and j + 1 < len(lines) and lines[j + 1].startswith("	  "):
                cause = lines[j + 1].strip()
            out.setdefault(key, cause[:300])
        break
    return out


HANDLER_FAILURES = re.compile(r"Legacy 1\.20\.1 mods (?:that cannot run here|whose load-phase handlers threw) \([^\r\n]*?\): \{([^\r\n]*)")


def handler_failures_1201(text):
    """{mod id: "phase: cause"} of the in-place mods whose load-phase handlers failed, from the two lists the runtime logs at load complete."""
    out = {}
    for hit in HANDLER_FAILURES.finditer(text):
        starts = list(re.finditer(r"(?:^|, )([a-z][a-z0-9_.\-]*)=(?=[A-Za-z])", hit.group(1)))
        for n, s in enumerate(starts):
            end = starts[n + 1].start() if n + 1 < len(starts) else len(hit.group(1))
            out[s.group(1)] = hit.group(1)[s.end():end].rstrip("}")[:300]
    return out


def suite_text(suite, suites_dir=None):
    d = suites_dir or os.environ.get("VERIFY_SUITES_DIR") or os.path.join(os.path.dirname(os.path.abspath(__file__)), "suites")
    try:
        with open(os.path.join(d, suite + ".txt"), encoding="utf-8") as f:
            return f.read()
    except OSError:
        return ""


EXPECTED_FAILURE = re.compile(r"^#\s*expected-failure:\s*(\S+)\s+/(.+)/\s+-\s*(\S.*)$", re.M)


def without_expected_failures(metrics, suite, suites_dir=None):
    """The metrics without the in-place mods that a suite file says cannot load there: lines '# expected-failure: <mod id> /<regex of the cause>/ - <reason>'.
    Only that mod with that cause is taken out of mods_failed_1201 (and named in expected_failures); every other failing mod, and that one with another
    cause, counts as before. A line whose mod did not fail that way is named in expected_failures_absent, so it can be removed. The same lines name a Fabric
    mod the server cannot have (a client-only one): taken out of mods_failed_fabric."""
    wanted = EXPECTED_FAILURE.findall(suite_text(suite, suites_dir))
    if not wanted or not metrics or "expected_failures" in metrics:
        return metrics
    out = dict(metrics)
    causes = dict(metrics.get("handler_failures_1201") or {})
    met, absent, forge = {}, [], 0
    fabric = dict(metrics.get("failed_mods_fabric") or {})
    for mod, cause, reason in wanted:
        if mod in fabric and re.search(cause, fabric[mod]):
            met[mod] = reason
            del fabric[mod]
            out["mods_failed_fabric"] = len(fabric)
            out["failed_mods_fabric"] = fabric
        elif metrics.get("mods_failed_1201", 0) > forge and re.search(cause, causes.get(mod, "")):
            met[mod] = reason
            forge += 1
            del causes[mod]
        else:
            absent.append(mod)
    out["expected_failures"] = met
    if absent:
        out["expected_failures_absent"] = absent
    if forge:
        out["mods_failed_1201"] = metrics["mods_failed_1201"] - forge
        out["handler_failures_1201"] = causes
        out["contained_mods_1201"] = [n for n in metrics.get("contained_mods_1201") or [] if n not in met]
    return out


def unstable_metrics(suite, suites_dir=None):
    """Metrics a suite file exempts from the comparison: lines '# unstable: <metric> - <reason>' (the reason is required). The value is still
    measured and printed; every other metric of the suite is compared as usual."""
    d = suites_dir or os.environ.get("VERIFY_SUITES_DIR") or os.path.join(os.path.dirname(os.path.abspath(__file__)), "suites")
    out = set()
    try:
        with open(os.path.join(d, suite + ".txt"), encoding="utf-8") as f:
            for line in f:
                m = re.match(r"#\s*unstable:\s*([a-z0-9_]+)\s*(?:-|\u2014)\s*\S", line)
                if m:
                    out.add(m.group(1))
    except OSError:
        pass
    return out


def compare(baseline, metrics, unstable=(), suite=None):
    """baseline: {metric: value} or None. Returns (status, [regression strings]). Metrics in unstable are not compared."""
    if unstable:
        baseline = None if baseline is None else {k: v for k, v in baseline.items() if k not in unstable}
        metrics = {k: v for k, v in metrics.items() if k not in unstable}
    regs = []
    if not metrics.get("reached_selftest"):
        regs.append("reached_selftest: baseline %s, measured 0" % (baseline or {}).get("reached_selftest", 1))
    for k in ALWAYS_BAD:
        if metrics.get(k, 0) > (baseline or {}).get(k, 0):
            regs.append("%s: baseline %s, measured %s" % (k, (baseline or {}).get(k, 0), metrics.get(k, 0)))
    # never held by a baseline: a jar the layer did not even find was not tested at all
    if metrics.get("jars_not_located"):
        regs.append("jars_not_located: %s: %s" % (metrics["jars_not_located"], ", ".join(metrics.get("not_located_jars", []))))
    regs += metrics.get("launch_problems") or []
    if baseline is None:
        return ("FAIL" if regs else "NEW"), regs
    for k in BAD:
        if k in baseline and metrics.get(k, 0) > baseline[k]:
            regs.append("%s: baseline %s, measured %s" % (k, baseline[k], metrics.get(k, 0)))
    for k in LEDGER_BAD:
        if k in baseline and k in metrics and metrics[k] > baseline[k] + max(2, -(-baseline[k] * 5 // 100)):
            regs.append("%s: baseline %s, measured %s" % (k, baseline[k], metrics[k]))
    for k in GOOD:
        if k == "reached_selftest" or k not in baseline:
            continue
        b, v = baseline[k], metrics.get(k, 0)
        if k in FLOORS and k + "_min" in baseline:
            if v < baseline[k + "_min"]:
                regs.append("%s: floor %s (baseline %s), measured %s" % (k, baseline[k + "_min"], b, v))
            continue
        slack = 0 if SHIELDED_METRIC in baseline else SUITE_SLACK.get(suite, {}).get(k, 0)
        if v < b * (1 - TOLERANCES.get(k, TOLERANCE)) and b - v > max(ABS_SLACK.get(k, 0), slack):
            regs.append("%s: baseline %s, measured %s" % (k, b, v))
    return ("FAIL" if regs else "PASS"), regs


def format_table(rows):
    """rows: list of dicts {suite, status, metrics, regressions, note}."""
    head = ["suite", "status"] + [SHORT[c] for c in COLUMNS]
    table = [head]
    for r in rows:
        mm = r.get("metrics") or {}
        table.append([r["suite"], r["status"]] + [str(mm[c]) if c in mm else "-" for c in COLUMNS])
    widths = [max(len(row[i]) for row in table) for i in range(len(head))]
    lines = ["  ".join(c.ljust(widths[i]) for i, c in enumerate(row)).rstrip() for row in table]
    for r in rows:
        for reg in r.get("regressions") or []:
            lines.append("  %s REGRESSION %s" % (r["suite"], reg))
        if r.get("note"):
            lines.append("  %s %s: %s" % (r["suite"], r["status"], r["note"]))
        for note in (r.get("metrics") or {}).get("launch_notes") or []:
            lines.append("  %s note: %s" % (r["suite"], note))
        api = (r.get("metrics") or {}).get("api_only_jars")
        if api:
            lines.append("  %s note: no mod in it (API only), not named by the layer: %s" % (r["suite"], ", ".join(api)))
        for name, why in sorted(((r.get("metrics") or {}).get("left_out_mods_fabric") or {}).items()):
            lines.append("  %s note: Fabric mod left out, %s: %s" % (r["suite"], name, why))
        # without a baseline nothing is compared: say what failed to load, or a run that lost mods reads like a good one
        for name, why in sorted(((r.get("metrics") or {}).get("expected_failures") or {}).items()):
            lines.append("  %s note: expected failure of %s: %s" % (r["suite"], name, why))
        for name in (r.get("metrics") or {}).get("expected_failures_absent") or []:
            lines.append("  %s note: %s did not fail as the suite file expects; if it loads now, remove its line" % (r["suite"], name))
        failures = failures_note(r.get("metrics") or {}) if r["status"] in ("NEW", "FAIL") else ""
        if failures:
            lines.append("  %s %s: %s" % (r["suite"], r["status"], failures))
    return "\n".join(lines)


def result_path(d, suite):
    return os.path.join(d, "verify-%s-result.json" % suite)


def write_result(d, suite, run, rev, entry):
    """One file per suite, written as soon as the suite finishes (temp name + rename, so a killed run never leaves a half file)."""
    os.makedirs(d, exist_ok=True)
    doc = {"run": run, "rev": rev, "finished": time.time(), "result": entry}
    path = result_path(d, suite)
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(doc, f)
    os.replace(tmp, path)


def read_result(d, suite):
    doc = load(result_path(d, suite), None)
    return doc if isinstance(doc, dict) and "result" in doc else None


def reusable(d, suite, run, rev):
    """A finished suite of this run and revision that actually ran (not SETUP/skipped, not timed out)."""
    doc = read_result(d, suite)
    if not doc or doc.get("run") != run or doc.get("rev") != rev:
        return False
    r = doc["result"]
    return bool(r.get("metrics")) and not r.get("note")


SKIPPED = 3  # exit code of a run that failed nothing but did not run everything it was asked for (a missing jar, a suite's script): no pass


def tally(asked, failed, skipped, what, new=0):
    """The last line of a run: how many passed, failed and never ran. What was skipped is named here too, a line far up in a long table is overlooked."""
    text = "%d %s(s): %d passed, %d failed" % (asked, what, asked - failed - len(skipped) - new, failed)
    text += ", %d without a baseline (nothing compared)" % new if new else ""
    return text + (", %d SKIPPED, NOT TESTED: %s" % (len(skipped), ", ".join(skipped)) if skipped else "")


def collect(d, run, suites=None):
    docs = []
    if suites:
        for s in suites:
            doc = read_result(d, s)
            if doc and doc.get("run") == run:
                docs.append(doc)
    else:
        for name in (os.listdir(d) if os.path.isdir(d) else []):
            m = re.match(r"verify-(.+)-result\.json$", name)
            doc = read_result(d, m.group(1)) if m else None
            if doc and doc.get("run") == run:
                docs.append(doc)
        docs.sort(key=lambda x: x.get("finished", 0))
    return [x["result"] for x in docs]


def load(path, default):
    try:
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    except (OSError, ValueError):
        return default


def script_note(suite_text, log):
    """What to say of a suite whose `# script:` left no output in the log: its other checks measured nothing. Empty for a suite without one, or when it ran."""
    import ci_suite
    script = ci_suite.headers(suite_text, "script")
    # a script that prints through `log` itself has no SERVERSCRIPT in front; the logger's name is there either way, and only when a script was given
    if not script or re.search(r"\bSERVERSCRIPT(?::| failed\b)|\bLegacyConnector/ServerTickScript\b", log):
        return ""
    return "its script did not run (%s): only its reject-log lines were judged; ci_suite.py, or GRADLE_EXTRA with -PserverTickScript, runs it" % script[0]


def own_checks(suite_text, metrics, log):
    """What the suite file's own checks (`# expect:`, `# expect-log:`, `# reject-log:`, `# control-log:`) say against a run. verify.sh does not
    start a suite's `# script:` itself: without the script's output in the log only the `# reject-log:` lines are judged, a line that must not be there is wrong
    whoever printed it (script_note says what was left out)."""
    import ci_suite  # it imports this module, so not at the top
    checks = {k: ci_suite.headers(suite_text, k) for k in ("expect", "expect-log", "reject-log", "control-log")}
    checks = {k: v for k, v in checks.items() if v}
    if script_note(suite_text, log):
        checks = {k: v for k, v in checks.items() if k == "reject-log"}
    if not checks:
        return []
    status, detail = ci_suite.owed_checks.evaluate(checks, metrics, log, [])
    return [] if status == "PASS" else ["the suite's own check: " + detail]


def main(argv):
    if len(argv) >= 5 and argv[1] == "own-checks":  # <suite file> <metrics.json, changed in place> <log ...>
        def whole(path):
            with open(path, encoding="utf-8", errors="replace") as f:
                return f.read()
        metrics = load(argv[3], {})
        suite_text, log = whole(argv[2]), "\n".join(whole(p) for p in argv[4:] if os.path.isfile(p))
        found, note = own_checks(suite_text, metrics, log), script_note(suite_text, log)
        if found:
            metrics["launch_problems"] = (metrics.get("launch_problems") or []) + found
        if note:
            metrics["launch_notes"] = (metrics.get("launch_notes") or []) + [note]
            metrics["script_not_run"] = 1  # the report calls the suite SKIP: what it is for was not measured
        if found or note:
            with open(argv[3], "w", encoding="utf-8") as f:
                json.dump(metrics, f, indent=1, sort_keys=True)
        return 0
    if len(argv) >= 3 and argv[1] == "parse":
        with open(argv[2], encoding="utf-8", errors="replace") as f:
            text = f.read()
        def optional(i):
            if len(argv) > i and os.path.isfile(argv[i]):
                with open(argv[i], encoding="utf-8", errors="replace") as f:
                    return f.read()
            return None

        print(json.dumps(parse_log(text, argv[3] if len(argv) > 3 else None, optional(4), optional(5), optional(6), load(argv[7], {}) if len(argv) > 7 else None), indent=1, sort_keys=True))
        return 0
    if len(argv) >= 8 and argv[1] == "launches":
        def text(path):
            try:
                with open(path, encoding="utf-8", errors="replace") as f:
                    return f.read()
            except OSError:
                return ""

        rest = argv[5:]
        runs = [(load(rest[i], {}), text(rest[i + 1]), text(rest[i + 2])) for i in range(0, len(rest) - 2, 3)]
        print(json.dumps(launch_metrics(runs, text(argv[2]), argv[3], argv[4]), indent=1, sort_keys=True))
        return 0
    if len(argv) >= 5 and argv[1] == "compare":
        base = load(argv[2], {}).get(argv[3])
        status, regs = compare(base, without_expected_failures(load(argv[4], {}), argv[3]), unstable_metrics(argv[3]), argv[3])
        print(json.dumps({"status": status, "regressions": regs}))
        return 0
    if len(argv) >= 6 and argv[1] == "result-write":
        write_result(argv[2], argv[3], argv[4], argv[5], json.loads(sys.stdin.read()))
        return 0
    if len(argv) >= 6 and argv[1] == "resume-check":
        return 0 if reusable(argv[2], argv[3], argv[4], argv[5]) else 1
    if len(argv) >= 4 and argv[1] == "collect":
        print(json.dumps(collect(argv[2], argv[3], argv[4:]), indent=1))
        return 0
    if len(argv) >= 3 and argv[1] == "report":
        args = argv[2:]
        run = rundir = None
        pos = []
        i = 0
        while i < len(args):
            if args[i] == "--run" and i + 1 < len(args):
                run = args[i + 1]
                i += 2
            elif args[i] == "--dir" and i + 1 < len(args):
                rundir = args[i + 1]
                i += 2
            else:
                if not args[i].startswith("--"):
                    pos.append(args[i])
                i += 1
        here = os.path.dirname(os.path.abspath(__file__))
        if run is not None:
            baseline_path = pos[0] if pos else os.path.join(here, "baseline.json")
            base = load(baseline_path, {})
            results = collect(rundir or os.path.join(here, "..", "..", "..", "build", "devtools"), run)
            if not results:
                sys.stderr.write("no results for run %s\n" % run)
                return 2
        else:
            if len(pos) < 2:
                sys.stderr.write(__doc__)
                return 2
            baseline_path = pos[0]
            base = load(baseline_path, {})
            results = load(pos[1], [])
        update = "--update" in argv
        rows = []
        for r in results:
            if r.get("setup"):
                rows.append({"suite": r["suite"], "status": "SETUP", "note": "ambiguous or drifted jar pick for: " + r["setup"] + " (see build/devtools/verify-" + r["suite"] + "-jars.txt)"})
                continue
            if r.get("skipped"):
                rows.append({"suite": r["suite"], "status": "SKIP", "note": "missing jar: " + r["skipped"]})
                continue
            r = dict(r, metrics=without_expected_failures(r["metrics"], r["suite"]))
            if r["metrics"].get("script_not_run") and not r.get("note") and compare(base.get(r["suite"]), r["metrics"], unstable_metrics(r["suite"]), r["suite"])[0] != "FAIL":
                rows.append({"suite": r["suite"], "status": "SKIP", "metrics": r["metrics"]})  # its note is one of the launch notes
                continue
            # never record a server that ran out of memory or lost a jar: it falls through to the comparison and fails
            if update and r["metrics"].get("reached_selftest") and not r["metrics"].get("out_of_memory") and not r["metrics"].get("jars_not_located") \
                    and not r["metrics"].get("launch_problems") and not r["metrics"].get("discovery_failed"):
                floors = {k + "_min": base[r["suite"]][k + "_min"] for k in FLOORS if k + "_min" in base.get(r["suite"], {})}
                base[r["suite"]] = dict(baseline_entry(r["metrics"]), **floors)
                rows.append({"suite": r["suite"], "status": "PASS", "metrics": r["metrics"], "regressions": [], "note": "baseline updated"})
                continue
            unstable = unstable_metrics(r["suite"])
            status, regs = compare(base.get(r["suite"]), r["metrics"], unstable, r["suite"])
            if r.get("note"):
                regs = regs + [r["note"]]
                status = "FAIL"
            seen = ", ".join("%s %s" % (k, r["metrics"][k]) for k in sorted(unstable) if k in r["metrics"])
            rows.append({"suite": r["suite"], "status": status, "metrics": r["metrics"], "regressions": regs,
                         "note": ("measured, not compared (unstable): " + seen) if seen else None})
        if update:
            with open(baseline_path, "w", encoding="utf-8") as f:
                json.dump(base, f, indent=1, sort_keys=True)
                f.write("\n")
        print(format_table(rows))
        failed = [r["suite"] for r in rows if r["status"] in ("FAIL", "SETUP")]
        skipped = [r["suite"] for r in rows if r["status"] == "SKIP"]
        print(tally(len(rows), len(failed), skipped, "suite", sum(1 for r in rows if r["status"] == "NEW")))
        return 1 if failed else SKIPPED if skipped else 0
    sys.stderr.write(__doc__)
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv))
