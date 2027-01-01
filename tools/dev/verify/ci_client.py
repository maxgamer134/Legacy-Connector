#!/usr/bin/env python3
"""Client scenarios on a machine without our jar folders and without a screen (.github/workflows/client-scenario.yml): downloads their pinned jars
(jars/client/<scenario>.json), runs tools/dev/verify/client.py for them under the X display it is started in (xvfb-run) and judges each by its own steps.

usage: xvfb-run ... python3 tools/dev/verify/ci_client.py <scenario> ...    exit 0 only when client.py says PASS for each and every expect line got its
                                                                       answer. Scenarios with the same jars and world type share a client, each in a
                                                                       new world (client.py, "One client per group"); the others get clients of their
                                                                       own, one after the other, in game folders of their own
       python3 tools/dev/verify/ci_client.py --check [<scenario> ...]        offline: are they pinned, and can they be judged here (default: all)
       python3 tools/dev/verify/ci_client.py --matrix                       reads $SCENARIOS (names, `default`, `more`, `new` = jars/client/<group>.txt, a
                                                                       Minecraft version = every pinned scenario with a jar of it, `all`), prints
                                                                       matrix=<json>, one entry per job (up to PER_JOB clients, see pack), count=<jobs>
                                                                       and left_out=<each word or scenario that cannot run, and why>; exit 2 for too many

SKIP, a timeout, no result, a crash report, a missing game log or an expect line without an answer is a failure. No performance mods (NOPERF=1),
no sound (quick-shots.sh sets OpenAL's null driver). Published in build/ci-client/: result.json, report.md, a trimmed log, and in shots/ the
scenarios' screenshots, heap-<scenario>.txt (who holds the old instances after a failed heap count; the dump itself is deleted here) (PNG files only; the workflow uploads them, for 3 days, only when its input 'screenshots' is ticked). Never a jar, a translated class or a full log.
"""
import glob
import gzip
import json
import os
import re
import shutil
import struct
import subprocess
import sys
import threading
import time

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import ci_suite  # noqa: E402
import client  # noqa: E402
import original_world  # noqa: E402
import suite_jars  # noqa: E402

ROOT = ci_suite.ROOT
SCENARIOS = os.path.join(HERE, "scenarios")
OUT = os.path.join(ROOT, "build", "ci-client")
ORIGINALS = os.path.join(ROOT, "build", "original-worlds")
GROUPS = ("default", "more", "new")
LIVE_SERVER = "net.minecraft.client.Minecraft.instance.singleplayerServer"
HEAP_TIMEOUT = 600
STALL_DUMPS = (900, 1200)  # seconds after which a run still going has its threads written out (the upload takes heap-*.txt)
PER_CLIENT, MAX_JOBS = 6, 200  # GitHub takes at most 256 jobs in one matrix
PER_JOB = 3  # clients one job plays one after the other: a job's setup and build (about 2.7 minutes) took longer than a client (about 2)
LOG_LIMIT = 200 << 20  # bytes of one game log: a game that only writes its log is ended there, before the disk is full
RUN_TIMEOUT = 3600  # seconds for the scenarios of one client, its start included
JOB_TIMEOUT = 4200  # seconds for all clients of the call; the workflow's own limit lies above it
SEEN = re.compile(r"^  (?:server)?expect line (\d+) -> (.*)$", re.M)
EXPECTS = ("expect", "serverexpect")
SECTION = re.compile(r"^--- steps of (\S+)$", re.M)


def known():
    names = [os.path.basename(p)[:-5] for p in glob.glob(os.path.join(suite_jars.CLIENT, "*.json"))]
    return sorted(n for n in names if suite_jars.NAME.match(n) and os.path.isfile(os.path.join(SCENARIOS, n + ".txt")))


def manifest(name):
    with open(os.path.join(suite_jars.CLIENT, name + ".json"), encoding="utf-8") as f:
        return json.load(f)


CAUGHT = re.compile(r"""r\+=\s*(["'])(\s*err(?:or)?\b[^"']*)\1\s*\+""")
START = re.compile(r"""\br\s*=\s*(["'])([^"']*)\1""")


def takes_an_error(step):
    """True when the expect also matches the answer its own JavaScript gives after an exception (r="WORD"; catch(x){r+=" err "+x;}): it cannot fail."""
    if step.kind not in EXPECTS or not step.js:
        return False
    start, caught = START.search(step.js), CAUGHT.search(step.js)
    if not start or not caught:
        return False
    pattern = step.pattern.pattern if hasattr(step.pattern, "pattern") else step.pattern
    return re.search(pattern, start.group(2) + caught.group(2) + "java.lang.IllegalStateException: x") is not None


def problems(name, sc):
    """Why this scenario cannot run here."""
    doc = manifest(name)
    out = suite_jars.bad_entries(name, doc)
    if doc["missing"] or sorted(e["line"] for e in doc["jars"]) != sorted(map(list, sc.mods)):
        out.append("%s: the scenario's mods changed since its jars were pinned (suite_jars.py pin-client)" % name)
    # a data archive one of the scenario's own generators writes beside its jar: {"data": [{"file": ..., "generator": ...}]}
    built = [d["file"].lower() for d in doc.get("data", []) if d["generator"] in {e.get("generator") for e in doc["jars"]}]
    if any(not any(frag.lower() in f for f in built) for frag in sc.data):
        out.append("%s: its data archive has no pinned source" % name)
    if not any(st.kind in EXPECTS for st in sc.steps):
        out.append("%s: no expect line, nothing here could judge it" % name)
    out += ["%s:%d: this expect also takes the answer of a failed probe (WORD err ...): name the value that proves the fix" % (name, st.no)
            for st in sc.steps if takes_an_error(st)]
    return out


def group(name):
    with open(os.path.join(suite_jars.CLIENT, name + ".txt"), encoding="utf-8") as f:
        return [l.split("#")[0].strip() for l in f if l.split("#")[0].strip()]


def load(name):
    with open(os.path.join(SCENARIOS, name + ".txt"), encoding="utf-8") as f:
        return client.parse_scenario(name, f.read())


def chosen(text):
    """(the scenarios an input names that can run, none twice; an entry for each that cannot, as suite_jars.chosen)."""
    out, left, names = [], {}, known()
    of = {n: {e["line"][0] for e in manifest(n)["jars"]} for n in names}  # read once each, not once per version
    versions = {v: [n for n in names if v in of[n]] for v in client.MC_VERSIONS}
    for w in [w for w in re.split(r"[\s,]+", text.strip()) if w] or ["default"]:
        for name in names if w == "all" else group(w) if w in GROUPS else versions.get(w) or [w]:
            if name in out or name in left:
                continue
            if not suite_jars.NAME.match(name) or not os.path.isfile(os.path.join(SCENARIOS, name + ".txt")):
                left[name] = "unknown scenario"
            elif name not in names:
                left[name] = "no manifest, its jars are not on Modrinth or not pinned"
            else:
                try:
                    bad = problems(name, load(name))
                except (client.ScenarioError, ValueError) as e:
                    bad = ["cannot be read: %s" % e]
                if bad:
                    left[name] = "; ".join(b[len(name) + 2:] if b.startswith(name + ": ") else b for b in bad)
                else:
                    out.append(name)
    return out, [suite_jars.why_left_out(n, r) for n, r in left.items()]


def jobs(names):
    """One list of names per client: the same jars, version for version, and the same world type; client.py's reasons for a client of its own hold."""
    out, place = [], {}
    for name in names:
        sc = load(name)
        key = (sc.world, tuple(sorted((e["line"][0], e["sha512"]) for e in manifest(name)["jars"])), tuple(sorted(sc.mods)))
        if client.solo_reason(sc):
            out.append([name])
        elif key in place and len(place[key]) < PER_CLIENT:
            place[key].append(name)
        else:
            place[key] = [name]
            out.append(place[key])
    return out


def job_kind(names):
    """Clients of one kind can follow each other in a job: they are built with the same options. None: a job of its own (an original world, a server)."""
    scs = [load(n) for n in names]
    if any(sc.original or sc.server is not None for sc in scs):
        return None
    return str(name_tables(manifest(names[0]))), any(m[0].startswith("fabric-") for sc in scs for m in sc.mods)


def pack(plan):
    """The clients of jobs() as jobs: lists of at most PER_JOB clients of one kind, as few and as even as that allows."""
    out, kinds = [], {}
    for names in plan:
        kind = job_kind(names)
        if kind is None:
            out.append([names])
        else:
            kinds.setdefault(kind, []).append(names)
    for clients in kinds.values():
        count = -(-len(clients) // PER_JOB)
        out += [clients[i * len(clients) // count:(i + 1) * len(clients) // count] for i in range(count)]
    return out


def matrix(packed):
    return {"include": [{"first": job[0][0], "name": job[0][0] + (" and %d more" % (sum(map(len, job)) - 1) if sum(map(len, job)) > 1 else ""),
                         "scenarios": " ".join(n for names in job for n in names)} for job in packed]}


def sections(output):
    """{scenario: what client.py printed during its steps}; the last run of a scenario counts (after a failure the others start again alone)."""
    parts = SECTION.split(output)
    return dict(zip(parts[1::2], parts[2::2]))


def dump_threads(path, after):
    """The threads of every Java process, appended to {@code path}: a run that stalls says where. Never raises."""
    try:
        home = os.environ.get("JAVA_HOME", "")
        jcmd = os.path.join(home, "bin", "jcmd") if home else "jcmd"
        listed = subprocess.run([jcmd, "-l"], capture_output=True, text=True, timeout=60).stdout.splitlines()
        with open(path, "a", encoding="utf-8") as out:
            for line in listed:
                pid = line.split()[0]
                if "jdk.jcmd" in line:
                    continue
                out.write("=== after %d s: %s\n" % (after, line[:300]))
                out.write(subprocess.run([jcmd, pid, "Thread.print"], capture_output=True, text=True, timeout=60).stdout)
    except (OSError, subprocess.SubprocessError, IndexError) as e:
        print("no thread dump: %s" % e)


def judge(name, sc, code, output, results, log, limit=RUN_TIMEOUT):
    """(problems, rows) of one scenario: code is client.py's exit code or None for a timeout, results the text of its report.txt."""
    out = []
    line = next((l for l in results.splitlines() if l.split()[:1] == [name]), "")
    if code is None:
        out.append("timed out after %ds" % limit)
    if line.split()[1:] != ["PASS"]:
        out.append("result: " + (line or "none"))
    if not log.strip():
        out.append("no game log")
    seen = {int(n): answer for n, answer in SEEN.findall(sections(output).get(name, ""))}
    rows = [(st.no, st.pattern, seen.get(st.no)) for st in sc.steps if st.kind in EXPECTS]
    out += ["expect line %d got no matching answer" % no for no, _, answer in rows if answer is None]
    if not rows:
        out.append("no expect line")
    return out, rows


def client_problems(code, verdicts, crashes):
    """What went wrong with the game itself, whichever scenario it hit."""
    out = ["crash report: " + c for c in crashes]
    if code not in (0, None) and not any(verdicts):
        out.append("client.py ended with code %d" % code)
    return out


def report(name, bad, rows, notes):
    cell = ci_suite.cell
    lines = ["## client scenario %s: %s" % (name, "FAIL" if bad else "PASS"), ""]
    lines += ["- FAILED: " + cell(b) for b in bad] + ["- " + cell(n) for n in notes]
    lines += ["", "| line | expected | answer |", "|---|---|---|"]
    lines += ["| %d | %s | %s |" % (no, cell(getattr(p, "pattern", p)), cell(a if a is not None else "none")) for no, p, a in rows]
    return "\n".join(lines) + "\n"


def publish_shots(name, folder, dest):
    """Copies a scenario's screenshots, only files that are PNG pictures; their count."""
    count = 0
    for path in sorted(glob.glob(os.path.join(folder, "*.png"))):
        with open(path, "rb") as f:
            if os.path.islink(path) or f.read(8) != b"\x89PNG\r\n\x1a\n":
                continue
        os.makedirs(dest, exist_ok=True)
        shutil.copyfile(path, os.path.join(dest, "%s-%s" % (name, re.sub(r"[^A-Za-z0-9._-]", "_", os.path.basename(path)))))
        count += 1
    return count


def original_specs(names):
    return [s for s in (load(n).original for n in names) if s]


def no_server(error):
    """The result of a job that tested nothing because the original game's files could not be downloaded."""
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, "result.json"), "w", encoding="utf-8") as f:
        json.dump({"status": "NO-SERVER", "reason": str(error), "scenarios": []}, f, indent=1)
    with open(os.path.join(OUT, "report.md"), "w", encoding="utf-8") as f:
        f.write("## original server could not be downloaded\n\nNothing was tested, this says nothing about the commit. %s\n" % error)
    print("::error title=Original server could not be downloaded::%s" % str(error).replace("\n", " "), flush=True)
    return 1


def install_originals(names):
    """The original servers alone, before any mod is near their folders: what the Actions cache keeps."""
    for spec in original_specs(names):
        plan = original_world.plan_of(spec)
        try:
            original_world.install(plan["mc"], plan["forge"])
        except original_world.Unavailable as e:
            return no_server(e)
    return 0


def make_originals(names):
    """The worlds of the original game these scenarios open, made before anything else is built: a server that does not start fails in minutes."""
    for name in names:
        spec = load(name).original
        if not spec:
            continue
        jars = suite_jars.download(manifest(name), os.path.join(ROOT, "test-mods-ci", "original-" + name))
        try:
            original_world.build(spec, os.path.join(ORIGINALS, spec), [path for line, path in jars if line != "."])
        except original_world.Unavailable as e:
            return no_server(e)
        except (Exception, SystemExit) as e:
            os.makedirs(OUT, exist_ok=True)
            with open(os.path.join(OUT, "log.txt"), "a", encoding="utf-8") as f:
                f.write("%s: the original world was not made: %s\n" % (name, e))
            print("::error::%s: %s" % (name, str(e).splitlines()[0]), flush=True)
            return 1
    return 0


def main(argv):
    if argv[1:2] == ["--original"]:
        return make_originals(argv[2:])
    if argv[1:2] == ["--install-originals"]:
        return install_originals(argv[2:])
    if argv[1:2] == ["--original-key"]:
        specs = original_specs(argv[2:])
        key, prefix = original_world.cache_key(specs) if specs else ("", "")
        # the other lines of the download's retries go to stderr: stdout is the step's output
        print("key=%s\nprefix=%s" % (key, prefix))
        return 0
    if argv[1:] == ["--matrix"]:
        try:
            names, left = chosen(os.environ.get("SCENARIOS", ""))
            plan = pack(jobs(names))
            if len(plan) > MAX_JOBS:
                raise ValueError("%d jobs, at most %d in one run: choose a group or a Minecraft version" % (len(plan), MAX_JOBS))
        except ValueError as e:
            print(e, file=sys.stderr)
            return 2
        suite_jars.print_plan(matrix(plan), len(plan), left)
        if left:
            print("known: " + " ".join(known()), file=sys.stderr)
        return 0
    check = argv[1:2] == ["--check"]
    names = argv[2:] or known() if check else argv[1:]
    unknown = [n for n in names if not suite_jars.NAME.match(n) or n not in known()]
    if not names or unknown or len(set(names)) != len(names):
        sys.stderr.write(__doc__ + "\nnot known: %s\nknown scenarios: %s\n" % (" ".join(unknown), " ".join(known())))
        return 2
    scs = {n: load(n) for n in names}
    bad = [p for n in names for p in problems(n, scs[n])]
    if check:
        bad += ["%s.txt: %s" % (g, n) for g in GROUPS for n in group(g) if n not in known()]
        print("\n".join(bad) or "%d scenario(s) ok" % len(names))
        return 1 if bad else 0
    plan = jobs(names)
    if bad or len(pack(plan)) != 1:
        raise SystemExit("; ".join(bad) or "these scenarios cannot share a job: " + " ".join(names))
    if sys.platform.startswith("linux") and not os.environ.get("DISPLAY"):
        print("no DISPLAY: start this under xvfb-run", file=sys.stderr)
        return 2
    if any(sc.server is not None or sc.original for sc in scs.values()) and os.environ.get("MINECRAFT_EULA") != "true":  # client.py writes eula.txt
        print("Read https://aka.ms/MinecraftEULA and set MINECRAFT_EULA=true if you accept it.", file=sys.stderr)
        return 2
    return run_all(plan, scs)


def run_all(plan, scs, play=None, clock=time.monotonic):
    """One client after the other. result.json names every scenario from the start: one that was not reached is a failure."""
    shutil.rmtree(OUT, ignore_errors=True)
    os.makedirs(OUT)
    end = clock() + JOB_TIMEOUT
    general, rows = [], {n: {"scenario": n, "status": "FAIL", "problems": ["not played"], "expects": []} for names in plan for n in names}

    def write():
        failed = general or any(r["problems"] for r in rows.values())
        with open(os.path.join(OUT, "result.json"), "w", encoding="utf-8") as f:
            json.dump({"status": "FAIL" if failed else "PASS", "client": general, "scenarios": list(rows.values())}, f, indent=1)
        return 1 if failed else 0

    write()
    for names in plan:
        left = int(min(RUN_TIMEOUT, end - clock()))
        try:
            if left <= 0:
                raise SystemExit("not played: the job's time was used up by the clients before it")
            wrong, done = (play or run)(names, {n: scs[n] for n in names}, left)
            general += [w if len(plan) == 1 else names[0] + ": " + w for w in wrong]
            rows.update((r["scenario"], r) for r in done)
        except (Exception, SystemExit) as e:  # the clients after it still play
            if len(plan) == 1:
                raise
            for n in names:
                rows[n]["problems"] = [str(e) or type(e).__name__]
                publish(report(n, rows[n]["problems"], [], []) + "\n")
        for n in names:  # the worlds of the run, for a run of another build
            saves = os.path.join(ROOT, "run-verify-client", n, "saves")
            if os.path.isdir(saves):
                shutil.copytree(saves, os.path.join(ROOT, "build", "ci-worlds", n), dirs_exist_ok=True)
        if len(plan) > 1:  # room for the next client, and none of its mods can come from here
            for path in [jar_folder(names)] + [os.path.join(ROOT, "run-verify-client", n) for n in names]:
                shutil.rmtree(path, ignore_errors=True)
        write()
    return write()


def publish(summary):
    with open(os.path.join(OUT, "report.md"), "a", encoding="utf-8") as f:
        f.write(summary)
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as f:
            f.write(summary)
    print(summary.replace("::", ": :"), flush=True)


def jar_folder(names):
    return os.path.join(ROOT, "test-mods-ci", "client-" + names[0])  # gitignored


def heap_paths(name, sc, folder, dest):
    """Turns the heap dump client.py left after a failed count into the ways to the old instances (text), and deletes it; a note for the report or None."""
    dump = os.path.join(folder, client.HEAP_DUMP)
    if not os.path.isfile(dump):
        return None
    java = os.path.join(os.environ["JAVA_HOME"], "bin", "java") if os.environ.get("JAVA_HOME") else "java"
    size = os.path.getsize(dump) >> 20
    try:
        done = subprocess.run([java, "-Xmx6g", os.path.join(ROOT, "tools", "dev", "HeapPaths.java"), dump, "--live", LIVE_SERVER] + sc.heap,
                              stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=HEAP_TIMEOUT)
        text = done.stdout.decode("utf-8", "replace") + ("" if done.returncode == 0 else "\nHeapPaths.java ended with code %d\n" % done.returncode)
    except (OSError, subprocess.TimeoutExpired) as e:
        text = "HeapPaths.java did not finish: %s\n" % e
    finally:
        os.remove(dump)
    with open(os.path.join(dest, "heap-%s.txt" % name), "w", encoding="utf-8") as f:
        f.write(text)
    return "heap dump of %d MB read: %s; who holds them is in heap-%s.txt" % (size, (text.strip().splitlines() or ["no text"])[0][:300], name)


def name_tables(doc):
    """A development build has no name tables of 1.0 to 1.3.2 and of the releases next to 1.4.7, 1.5.2 and 1.6.4, and leaves the mods of those versions out; verify.sh asks for them the same way."""
    return {"VERIFY_EXTRA": "-Pmappings125"} if {e["line"][0] for e in doc["jars"]} & ({"1.0", "1.1", "1.2.5", "1.3.2"} | set(suite_jars.picker.NEIGHBOURS)) else {}


def end_endless_logs(games, stop, every=10):
    """Ends the client of a game folder whose log passes LOG_LIMIT, until {@code stop} is set; the judge then finds its steps unanswered."""
    while not stop.wait(every):
        for g in games:
            for log in glob.glob(os.path.join(g, "logs", "*.log")):
                if os.path.getsize(log) > LOG_LIMIT:
                    print("ended: %s has %d MB" % (os.path.relpath(log, ROOT), os.path.getsize(log) >> 20), flush=True)
                    dump_threads(os.path.join(OUT, "heap-threads.txt"), 0)
                    client.kill_client(g)
                    return


# what a player carries in the world that is handed over, as the release writes a stack: its name and how many
POCKETS = {"forms1122-updated": ("tconstruct:slime", "immersiveengineering:stone_device", "tconstruct:slime_2", "biomesoplenty:dirt"),
           "forms1165-names-moved": ("minecraft:stone",), "forms1165-signs": ("minecraft:stone",)}  # a player who looks up: what is drawn first does not depend on the start point


def pockets(level, names):
    """Puts a player with these items into the level.dat of a server's world, which has none."""
    if not names:
        return

    def name(s):
        return struct.pack(">H", len(s)) + s.encode()
    items = b"".join(b"\x01" + name("Slot") + struct.pack(">b", 10 + i) + b"\x08" + name("id") + name(n) + b"\x03" + name("count") + struct.pack(">i", 7) + b"\x00" for i, n in enumerate(names))
    player = (b"\x0a" + name("Player") + b"\x03" + name("DataVersion") + struct.pack(">i", 3955) + b"\x08" + name("Dimension") + name("minecraft:overworld")
              + b"\x03" + name("playerGameType") + struct.pack(">i", 1) + b"\x09" + name("Pos") + b"\x06" + struct.pack(">i3d", 3, 0.5, 130.0, 0.5)
              + b"\x09" + name("Rotation") + b"\x05" + struct.pack(">i2f", 2, 0.0, -90.0)
              + b"\x09" + name("Inventory") + b"\x0a" + struct.pack(">i", len(names)) + items + b"\x00")
    with gzip.open(level, "rb") as f:
        data = f.read()
    at = b"\x0a" + name("Data")
    if data.count(at) != 1 or b"\x0a" + name("Player") in data:
        raise SystemExit("no place for a player in " + level)
    with gzip.open(level, "wb") as f:
        f.write(data.replace(at, at + player))


def other_names(text):
    """The names of another game folder: in up to 40 pairs of subtypes of one mod each has the other's name."""
    lines = text.split("\n")
    rows = [i for i, l in enumerate(lines) if l and l[0] != "#" and len(l.split("\t")) == 3]
    step, pairs = max(2, len(rows) // 40), 0
    for at in range(0, len(rows) - 1, step):
        a, b = lines[rows[at]].split("\t"), lines[rows[at + 1]].split("\t")
        if a[0] == b[0] and a[2] != b[2]:
            lines[rows[at]], lines[rows[at + 1]] = "\t".join(a[:2] + b[2:]), "\t".join(b[:2] + a[2:])
            pairs += 1
    return "\n".join(lines), pairs


def run(names, scs, limit=RUN_TIMEOUT):
    """(what went wrong with the client itself, one row of result.json per scenario) of the scenarios that share a client."""
    jars = jar_folder(names)
    settings = dict(NOPERF="1", JAR_ROOT=ROOT, SEARCH_EXTRA=jars, ALSOFT_DRIVERS="null", PYTHONUNBUFFERED="1", VERIFY_HEAP_DUMP="1")
    if os.path.isdir(ORIGINALS):
        settings["ORIGINAL_WORLDS"] = ORIGINALS
    for key in ("VERIFY_EXTRA", "VERIFY_KEEP_SAVES", "VERIFY_CLIENT_DIR", "VERIFY_CLIENT_GRADLE", "VERIFY_NO_GROUP", "LAUNCH_FILE"):
        os.environ.pop(key, None)
    settings.update(name_tables(manifest(names[0])))
    handed = os.path.join(HERE, "handed-worlds.tsv")  # scenario, run, scenario there, world there: the world this one starts in
    for row in open(handed, encoding="utf-8").read().splitlines() if os.path.isfile(handed) else []:
        n, number, there, world, *config = row.split("\t")  # and the folder in that world which holds the game's config/legacyconnector; the scenario then opens "old" itself
        if n in names:
            came = [at for at, _, _ in os.walk(os.path.join(ROOT, "build", "came", number)) if at.replace(os.sep, "/").endswith("/" + there + "/" + world)]
            if len(came) != 1:
                raise SystemExit("the world %s of %s did not come: %s" % (world, there, came))
            shutil.copytree(came[0], os.path.join(ROOT, "run-verify-client", n, "saves", "old" if config else "restarts"))
            if config:  # what each name stood for when the release saved it; the game writes level.dat anew
                shutil.copy(os.path.join(came[0], "level.dat"), os.path.join(ROOT, "run-verify-client", n, "saves", "old", "level-of-the-release.dat"))
                pockets(os.path.join(ROOT, "run-verify-client", n, "saves", "old", "level.dat"), POCKETS.get(n, ()))
            names_of = os.path.join(ROOT, "run-verify-client", n, "config", "legacyconnector")
            if config and config[0] == "other":  # another game's folder: its list of names alone, with pairs of names exchanged
                text, pairs = other_names(open(os.path.join(came[0], "config-own", "learned-names.txt"), encoding="utf-8").read())
                os.makedirs(names_of)
                with open(os.path.join(names_of, "learned-names.txt"), "w", encoding="utf-8") as f:
                    f.write(text)
                print("%s: %d pairs of names exchanged" % (n, pairs), flush=True)
            elif config and config[0] != "none":
                shutil.copytree(os.path.join(came[0], config[0]), names_of)
            settings["VERIFY_KEEP_SAVES"] = settings["VERIFY_NO_GROUP"] = "1"
    env = dict(os.environ, **settings)
    suite_jars.download(manifest(names[0]), jars)
    client.JAR_ROOT, client.SEARCH = ROOT, [jars]
    for n in names:
        picked = [(ver, os.path.basename(path)) for ver, path in client.resolve(scs[n])[0]]
        want = {tuple(e["line"]): (e["line"][0], e["file"]) for e in manifest(n)["jars"]}
        if picked != [want[m] for m in map(tuple, scs[n].mods)]:
            raise SystemExit("client.py would not take the pinned files: %s" % picked)
    work = os.path.join(ROOT, "build", "devtools", "verify-client")
    results, printed = os.path.join(work, "report.txt"), os.path.join(work, "ci-output.txt")
    games = [os.path.join(ROOT, "run-verify-client", n) for n in names]
    servers = [os.path.join(ROOT, "run-verify-client", n + "-server") for n in names if scs[n].server is not None]
    for n in names:  # an earlier dump must not be read as this run's
        if os.path.exists(os.path.join(work, n, client.HEAP_DUMP)):
            os.remove(os.path.join(work, n, client.HEAP_DUMP))
    for old in [results] + [os.path.join(work, n) for n in names] + [os.path.join(g, d) for g in games + servers for d in ("crash-reports", "logs/kubejs")]:
        shutil.rmtree(old, ignore_errors=True) if os.path.isdir(old) else os.path.exists(old) and os.remove(old)
    os.makedirs(work, exist_ok=True)
    dumps = [threading.Timer(after, dump_threads, (os.path.join(OUT, "heap-threads.txt"), after)) for after in STALL_DUMPS]
    for t in dumps:
        t.daemon = True
        t.start()
    watched = threading.Event()
    threading.Thread(target=end_endless_logs, args=(games, watched), daemon=True).start()
    with open(printed, "w", encoding="utf-8") as f:
        try:
            code = subprocess.run([sys.executable, os.path.join(HERE, "client.py"), "run"] + names, cwd=ROOT, env=env, stdout=f, stderr=subprocess.STDOUT,
                                  timeout=limit).returncode
        except subprocess.TimeoutExpired:
            code = None
            for g in games:
                client.kill_client(g)
    watched.set()
    for t in dumps:
        t.cancel()
    read = ci_suite.read
    output, answers = read(printed), read(results)
    crashes = [c for g in games + servers for c in sorted(glob.glob(os.path.join(g, "crash-reports", "*.txt")))]
    summary, rows_out, logs = "", [], {}
    for n, g in zip(names, games):
        log = read(os.path.join(work, n, "latest.log")) or read(os.path.join(g, "logs", "latest.log"))
        for early in sorted(glob.glob(os.path.join(work, n, "start*-latest.log"))):  # the starts before the last one (step `restart`)
            logs.setdefault(read(early), []).append("%s, %s" % (n, os.path.basename(early)[:-11]))
        logs.setdefault(log, []).append(n)
        if scs[n].server is not None:
            server_log = read(os.path.join(work, n, "server-latest.log"))
            logs.setdefault(server_log, []).append(n + ", its server")
            if not server_log.strip():
                answers = "\n".join(l for l in answers.splitlines() if l.split()[:1] != [n])  # no log of its server: no result
        bad, rows = judge(n, scs[n], code, output, answers, log, limit)
        notes = ["%d screenshot(s), uploaded only on request (input screenshots)" % publish_shots(n, os.path.join(work, n), os.path.join(OUT, "shots"))]
        notes += [m.group(0) for m in re.finditer(r"=== \d+ legacy mod\(s\) failed to load[^\n]*", log)][:1]
        notes += [note for note in [heap_paths(n, scs[n], os.path.join(work, n), OUT)] if note]
        notes += [note for note in [client.fabric_note(scs[n].mods, log)] if note]
        summary += report(n, bad, rows, notes) + "\n"
        rows_out.append({"scenario": n, "status": "FAIL" if bad else "PASS", "problems": bad, "expects": [[no, a] for no, _, a in rows]})
    general = client_problems(code, [r["problems"] for r in rows_out], [client.crash_summary(c) or os.path.basename(c) for c in crashes])
    summary += "".join("- FAILED: the client: %s\n" % ci_suite.cell(p) for p in general)
    start = "" if any(logs) else read(os.path.join(work, "launch", "gradle.log"))[-10000:] + read(os.path.join(work, names[0], "gradle.log"))[-10000:]
    with open(os.path.join(OUT, "log.txt"), "a", encoding="utf-8") as f:
        f.write("client.py:\n" + "\n".join(l[:ci_suite.LINE_CHARS] for l in output.splitlines()[-600:]) + "\n")
        f.write("".join("\ngame (%s):\n%s" % (", ".join(of), ci_suite.trim(log)) for log, of in logs.items()))
        f.write("".join(ci_suite.script_logs(g) for g in games + servers))
        f.write("".join("\ncrash report:\n" + ci_suite.trim(read(c)) for c in crashes[:3]) + start)
    publish(summary)
    return general, rows_out


if __name__ == "__main__":
    sys.exit(main(sys.argv))
