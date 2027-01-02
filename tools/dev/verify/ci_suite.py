#!/usr/bin/env python3
"""One regression suite on a machine without our jar folders (.github/workflows/suites.yml): downloads the suite's pinned jars (suite_jars.py), runs
tools/dev/verify.sh for it, judges the run and the notes' owed checks on it, and leaves what may be published in build/ci/<suite>/.

usage: MINECRAFT_EULA=true python3 tools/dev/verify/ci_suite.py <suite>        exit 0 only for a run that started, tested, saved and lost nothing

Header lines of a suite file this script reads (verify.sh judges the last kind too, of a suite whose script did not run only reject-log; it takes the others for comments):
  # script: [lib+]<name> <autostop ticks> <first tick>    a file of tools/dev/server-scripts (or its scenarios/), run on every server tick
  # answers: <note file> / <check>                        that owed check is judged on this run although the note names other jars (the header says which differ)
  # expect: | expect-log: | reject-log: | control-log:    a check of the suite itself, as in the notes' check blocks
(`# fresh-world: yes`, `# no-mods: yes` and `# env:` are verify.sh's own: a new world per launch, whose fingerprints this script compares and reports,
world_compare.py; a game without mods on purpose)

A jar without a public source is named, the suite then runs without it and is NOT compared with its baseline (it was recorded with that jar).
Always a failure, whatever the baseline says: no result, a timeout, an exit code other than 0, a crash report, a server that did not finish its self
tests. Published: metrics, this report and a log of the layer's own lines, errors and stack frames; never a jar or a translated class. A FAILED run
also leaves the game's whole output, compressed (full/, uploaded with a short life): the trimmed log drops what a cause often needs.
A server that writes nothing for QUIET seconds is stuck: the threads of the Java processes are taken (log.txt), the server is stopped and the run fails.
"""
import glob
import gzip
import json
import os
import re
import shutil
import subprocess
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(HERE)))
sys.path[:0] = [HERE, os.path.dirname(HERE)]
import owed_checks  # noqa: E402
import picker  # noqa: E402
import suite_jars  # noqa: E402
import verify  # noqa: E402
import world_compare  # noqa: E402

DRIVE_CHARS = 1200  # the driver's failure line ends in the frames that say whose it is (tools/dev/drive_report.py)
LINE_CHARS, FRAMES, SCRIPT_LINES, TEST_LINES, LOG_BYTES, AFTER, HITS = 300, 12, 200, 40, 2 << 20, 5, 40
DUMP_FRAMES = 60  # of each thread of a hang report (StuckThreads): the frames that say why are below the JDK's waiting ones
THREAD = re.compile(r"^  \S.* \[(?:NEW|RUNNABLE|BLOCKED|WAITING|TIMED_WAITING|TERMINATED)\]$")
QUIET, POLL, DUMPS, DUMP_GAP = 300, 5, 2, 15  # seconds of silence that mean a hang; two dumps tell a loop from a wait
STAMPED = re.compile(r"^\[[^\]]{4,40}\] \[")
WANTED = re.compile(r"/(?:ERROR|FATAL)\]|Legacy ?Connector|Legacy mods|Legacy content|Legacy \d|\d content registered|SELF TEST|SUMMARY|SILENT FAILURE|"
                    r"SERVERSCRIPT|SOLIDITY|BEHAVIOUR TEST|REAL LEVEL GUARD|item placement|Loading \d+ legacy|\bDone \(|Test autostop|All dimensions are saved|"
                    r"marked as removed already|UUID of added entity already exists")
SCRIPT_LOG = re.compile(r"^\[\d\d:\d\d:\d\d\] \[[A-Z]+ *\]")
TRACE = re.compile(r"^(?:Caused by: |\s*Suppressed: |Exception in thread |[\w.$]+(?:Exception|Error)\b)")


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


def stop_server():
    """Kills the test server of this checkout and no other, as verify.sh does at a timeout."""
    here = os.path.join(ROOT, "tools", "dev", "verify")
    if os.name == "nt":
        subprocess.run(["powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", os.path.join(here, "kill-server.ps1"), "-Root", ROOT])
    else:
        subprocess.run([sys.executable, os.path.join(here, "kill_java.py"), "server", ROOT])


def watch(proc, logs, dump, stop, quiet=QUIET, clock=time.monotonic, sleep=time.sleep):
    """Waits for {@code proc} (verify.sh). When the files {@code logs()} names exist and none has grown for {@code quiet} seconds, {@code dump(seconds)}
    is called DUMPS times and then {@code stop()}. Returns the silence of each hang, in seconds."""
    hangs, seen, since = [], None, clock()
    while proc.poll() is None:
        sleep(POLL)
        sizes = []
        for path in logs():
            try:
                sizes.append((path, os.path.getsize(path)))
            except OSError:
                pass
        if sizes != seen or not sizes:  # before the game there is nothing to be silent
            seen, since = sizes, clock()
        elif clock() - since >= quiet:
            silent = int(clock() - since)
            print("ci_suite: nothing written for %d s: thread dump, then the server is stopped" % silent, flush=True)
            for n in range(DUMPS):
                if n:
                    sleep(DUMP_GAP)
                dump(silent + n * DUMP_GAP)
            stop()
            hangs.append(silent)
            since = clock()
    return hangs


def suite_copy(text, doc):
    """The suite file with every line naming its exact file; lines whose jar has no source are left out. Its `# launches:` and other settings stay."""
    files = {tuple(e["line"]): e["file"] for e in doc["jars"]}
    out = []
    for line in text.splitlines():
        parts = line.strip().split(None, 1)
        if len(parts) < 2 or parts[0].startswith("#"):
            out.append(line)
        elif (parts[0], parts[1]) in files:
            out.append("%s %s" % (parts[0], files[(parts[0], parts[1])]))
    return "\n".join(out) + "\n"


def wrong_picks(doc, folder):
    """Lines for which verify.sh would take another file than the pinned one."""
    folder = folder.replace("\\", "/")
    roots, out = [(folder, picker.listing(folder))], []
    for e in doc["jars"]:
        status, path, note = picker.pick(e["line"][0], e["file"], roots, folder + "/lib")
        if status != "ok" or path != "%s/%s/%s" % (folder, e["line"][0], e["file"]):
            out.append("%s %s: %s %s %s" % (e["line"][0], e["file"], status, path, note))
    return out


def trim(text):
    """The lines worth publishing: the layer's own, errors, and the first frames of each trace. What a mod prints over several lines is dropped."""
    out, frames, size, script, test, limit = [], 0, 0, 0, 0, FRAMES
    lines = text.splitlines()
    for at, line in enumerate(lines):
        if STAMPED.match(line):
            # (Sinytra Connector lists the failing mixins on the lines after)
            limit = FRAMES
            frames, script = 0, SCRIPT_LINES if "SERVERSCRIPT" in line else 40 if "incompatible Fabric mod" in line else 0
            # (the report of a slow server is a tree of methods and what the levels hold)
            test = TEST_LINES if "LegacyConnector/" in line and "SELF TEST" in line else 70 if "LegacyConnector/Stall" in line else 700 if "LegacyConnector/GenerationStall" in line else 0
            if not WANTED.search(line):
                continue
        elif line.startswith("[LegacyConnector]"):  # what the layer prints to stderr before there is a logger: a mixin plugin that failed
            frames, limit = 0, FRAMES
        elif THREAD.match(line):
            frames, limit = 0, DUMP_FRAMES
        elif script:  # a server script's result goes on over several lines; the scripts are ours
            script -= 1
        elif test and line.startswith("  "):  # our self tests name each block, item or dimension with a problem on a line of its own
            test -= 1
        elif TRACE.match(line):
            frames = 0
        elif re.match(r"^\s+at [\w.$/<>@%+-]+\(", line):
            frames += 1
            if frames > limit:
                continue
        else:
            continue
        line = line[:DRIVE_CHARS if "LegacyConnector/Drive" in line else LINE_CHARS]
        size += len(line.encode("utf-8", "replace")) + 1
        if size > LOG_BYTES:
            out.append("... (cut)")
            # that a driver's run ended is said however much stood before it
            out += [later[:DRIVE_CHARS] for later in lines[at:] if "DRIVE DONE:" in later]
            break
        out.append(line)
    return "\n".join(out) + "\n"


def keep_whole(out, logs):
    """The whole logs of a failed run as <out>/full/<name>.gz; an empty one leaves no file."""
    for name, text in logs.items():
        if not text:
            continue
        os.makedirs(os.path.join(out, "full"), exist_ok=True)
        with gzip.open(os.path.join(out, "full", name + ".gz"), "wb") as f:
            f.write(text.encode("utf-8", "replace"))


def gameplay(run):
    """What the gameplay gap recorder found in a run folder (logs/legacyconnector-gameplay.txt), to the size of a log's share; "" without one."""
    text = read(os.path.join(run, "logs", "legacyconnector-gameplay.txt")).strip()
    return "\ngameplay gaps (%s):\n%s\n" % (os.path.basename(run), "\n".join(l[:LINE_CHARS] for l in text.splitlines())[:LOG_BYTES // 2]) if text else ""


def script_logs(run):
    """What KubeJS wrote about the scripts of a game folder (logs/kubejs): its own stamped lines, each cut before any JSON (a mod's recipe, a loot table)."""
    out = ""
    for path in sorted(glob.glob(os.path.join(run, "logs", "kubejs", "*.txt")) + glob.glob(os.path.join(run, "logs", "kubejs", "*.log"))):
        lines = [line.split("{")[0][:LINE_CHARS] for line in read(path).splitlines() if SCRIPT_LOG.match(line)]
        if len(lines) > SCRIPT_LINES:
            half = SCRIPT_LINES // 2
            lines[half:-half] = ["... (%d lines cut)" % (len(lines) - 2 * half)]
        out += "\nkubejs %s:\n%s\n" % (os.path.basename(path), "\n".join(lines))
    return out


def complaints(log, checks):
    """The lines the checks' reject-log patterns find, whoever printed them, each with what follows of its trace (AFTER lines): trim() may drop them."""
    lines, out = owed_checks.without_remarks(log).splitlines(), []
    for rx in dict.fromkeys(rx for c in checks for rx in c.get("reject-log", [])):
        hits = [i for i, line in enumerate(lines) if re.search(rx, line)]
        if hits:
            out.append("reject-log %s: %d line(s)" % (rx, len(hits)))
        for i in hits[:HITS]:
            after = [a for a in lines[i + 1:i + 1 + AFTER] if STAMPED.match(a) and WANTED.search(a) or TRACE.match(a) or re.match(r"^\s+(?:at |\.\.\. \d+ more)", a)]
            hit = re.search(rx, lines[i])
            start = max(0, hit.end() - LINE_CHARS)  # the match itself is always in the part that is kept
            out += [lines[i][start:start + LINE_CHARS]] + [a[:LINE_CHARS] for a in after]
    return "lines the checks complain about:\n" + "\n".join(out) + "\n\n" if out else ""


def headers(text, key):
    return [m.strip() for m in re.findall(r"(?m)^#[ \t]*%s:[ \t]*(.+?)[ \t\r]*$" % re.escape(key), text)]


def script_run(text, root=ROOT):
    """(source text, autostop ticks, first tick) of a suite's `# script:` line, or None."""
    lines = headers(text, "script")
    if not lines:
        return None
    hit = re.match(r"^(lib\+)?([a-z0-9][a-z0-9-]*) (\d{1,5}) (\d{1,4})$", lines[0])
    if len(lines) > 1 or not hit:
        raise ValueError("bad script line: " + "; ".join(lines))
    folder, source = os.path.join(root, "tools", "dev", "server-scripts"), ""
    for name in ([hit.group(1)[:-1]] if hit.group(1) else []) + [hit.group(2)]:
        path = next((p for p in (os.path.join(folder, "scenarios", name + ".js"), os.path.join(folder, name + ".js")) if os.path.isfile(p)), None)
        if not path:
            raise ValueError("no server script " + name)
        source += read(path) + "\n"
    return source, int(hit.group(3)), int(hit.group(4))


def printed(log):
    """What scenario-check.sh and run-server-script.sh would have printed of a log: the text a note's `command:` check is written for."""
    out, script = [], False
    for line in log.splitlines():
        if STAMPED.match(line):
            script = "SERVERSCRIPT" in line
            if script or re.search(r"Server thread/(?:ERROR|WARN)|Loading \d+ legacy mod|failed during|No constructor of|failed to load|SELF TEST|"
                                   r"content registered| failed in|Done \(", line):
                out.append(line)
        elif script:
            out.append(line)
    return "\n".join(out) + "\n"


def owed(suite, doc, notes, text=""):
    """The checks this suite answers: the notes' that name it, their jar checks whose files are all in it, and its own (header lines of its file)."""
    checks = []
    for note in notes:
        checks += owed_checks.parse_note(note)[0]
    have = {(e["line"][0], e["file"]) for e in doc["jars"]}
    answers = headers(text, "answers")
    own = {k: headers(text, k) for k in ("expect", "expect-log", "reject-log", "control-log") if headers(text, k)}
    out = [dict(own, note=suite + ".txt", check="the suite's own")] if own else []
    for c in checks:
        named = "%s / %s" % (c["note"][:-3], c["check"])
        if named in answers:
            answers.remove(named)
            out.append(dict(c, substitute=True))
        elif c.get("suite") == suite:  # (its `search:` folders are ours; here the pinned files are the pick)
            out.append(c)
        elif "jar" in c and owed_checks.shareable(c) and {(v.split(None, 1)[0], re.split(r"[\\/]", v)[-1]) for v in c["jar"]} <= have:
            out.append(c)
    # a check that left the notes is said, never silently dropped
    return out + [{"note": a.split(" / ")[0], "check": a.split(" / ")[-1], "gone": True} for a in answers]


def judge(suite, doc, entry, exits, baseline, checks, log, suites_dir=None):
    """(status, problems, notes, owed rows). entry: the suite's result object of verify.sh or None; exits: exit code per launch as text."""
    problems, notes = [], []
    entry = entry or {}
    metrics = entry.get("metrics")
    if not metrics:
        why = entry.get("setup") or entry.get("skipped")
        return "FAIL", ["no result: " + ("jars not found: " + why if why else "verify.sh wrote none")], notes, []
    if entry.get("note"):
        problems.append(entry["note"])
    metrics = verify.without_expected_failures(metrics, suite, suites_dir)
    notes += ["expected failure of %s: %s" % e for e in sorted((metrics.get("expected_failures") or {}).items())]
    notes += ["%s did not fail as the suite file expects; if it loads now, remove its line" % n for n in metrics.get("expected_failures_absent") or []]
    launches = metrics.get("launches", 1)
    if len(exits) != launches:
        problems.append("%d exit code(s) for %d launch(es)" % (len(exits), launches))
    problems += ["the game exited with code " + code for code in exits if code != "0"]
    for key in ["crash_reports"] + verify.ALWAYS_BAD:
        if metrics.get(key):
            problems.append("%s: %s" % (key, metrics[key]))
    for key in ("server_done", "reached_selftest"):
        if not metrics.get(key):
            problems.append("%s: the server did not get there" % key)
    if "All dimensions are saved" not in log:
        problems.append("the server did not save and stop")
    # whatever ended it: a run of the gameplay driver that did not say it is done tried only a part
    if suite.startswith("drive-") and "DRIVE DONE:" not in log:
        left = re.findall(r"(?m)DRIVE [a-z]+ .*\((\d+) left\)[ \t\r]*$", log)
        problems.append("the driver did not finish (no DRIVE DONE): %s" % ("%s subjects left" % left[-1] if left else "it did not start"))
    complete = not doc["missing"]
    base = baseline.get(suite) if complete else None
    regressions = verify.compare(base, metrics, verify.unstable_metrics(suite, suites_dir), suite)[1]
    if complete and base is None:
        notes.append("no baseline: only checked for failures")
        regressions += ["%s: %s" % (k, verify.failures_note(metrics)) for k in ("mods_failed", "mods_failed_1201", "mods_failed_fabric") if metrics.get(k)]
    if not complete:
        notes.append("NOT COMPARED with the baseline, jars without a public source: " + ", ".join(e["file"] or e["line"][1] for e in doc["missing"]))
        if verify.failures_note(metrics):
            notes.append("in this incomplete set: " + verify.failures_note(metrics))
    problems += [r for r in regressions if r not in problems]
    if metrics.get("dimensions_empty"):
        notes.append("%s of %s mod dimensions EMPTY: see DIMENSION SELF TEST in the log" % (metrics["dimensions_empty"], metrics.get("dimensions_total")))
    stalls = log.count("SELF TEST STALL: ")
    if stalls:
        notes.append("%d SELF TEST STALL line(s) in the log: they name the code the time went to" % stalls)
    rows = []
    for c in checks:
        if c.get("gone"):
            status, detail = "NOT RUN", "no longer in the notes"
        elif not complete:
            status, detail = "NOT RUN", "the suite is not complete here"
        else:
            status, detail = owed_checks.evaluate(c, metrics, printed(log) if "command" in c else log, problems)
            detail = "; ".join(filter(None, [detail, "what differs from the note: the suite file's header" if c.get("substitute") else ""]))
        rows.append((c["note"], c["check"], status, detail))
    failed = problems or any(r[2] in ("FAIL", "INVALID") for r in rows)
    return ("FAIL" if failed else "PASS" if complete else "NOT COMPARED"), problems, notes, rows


def cell(text):
    return re.sub(r"[|`<>\r\n]", " ", str(text))[:LINE_CHARS]


def ledger_top(log):
    """The swallowed exceptions and stubs that ran, as the self test names them (LedgerSummary.top); every launch's, each once."""
    return list(dict.fromkeys(re.findall(r"(?m)LEDGER TOP (.+?)\r?$", log)))


def report(suite, status, problems, notes, rows, metrics, top=()):
    lines = ["## %s: %s" % (suite, status), ""]
    lines += ["- FAILED: " + cell(p) for p in problems] + ["- " + cell(n) for n in notes]
    if rows:
        lines += ["", "| owed check | note | result | |", "|---|---|---|---|"]
        lines += ["| %s | %s | %s | %s |" % tuple(map(cell, (r[1], r[0], r[2], r[3]))) for r in rows]
    if metrics:
        names = [k for k in verify.COLUMNS if k in metrics]
        lines += ["", "Measured: " + ", ".join("%s %s" % (k, metrics[k]) for k in names)]
    if top:
        lines += ["", "Swallowed exceptions and stubs that ran:"] + ["- " + cell(t) for t in top]
    return "\n".join(lines) + "\n"


def read(path):
    return owed_checks.read(path)


def main(argv):
    if len(argv) != 2 or not suite_jars.NAME.match(argv[1]) or argv[1] not in suite_jars.known():
        sys.stderr.write(__doc__ + "\nknown suites: " + " ".join(suite_jars.known()) + "\n")
        return 2
    if os.environ.get("MINECRAFT_EULA") != "true":
        print("Read https://aka.ms/MinecraftEULA and set MINECRAFT_EULA=true if you accept it.", file=sys.stderr)
        return 2
    suite, doc = argv[1], suite_jars.manifest(argv[1])
    text = read(os.path.join(suite_jars.SUITES, suite + ".txt"))
    out = os.path.join(ROOT, "build", "ci", suite)
    work = os.path.join(ROOT, "build", "devtools")
    suites = os.path.join(ROOT, "build", "ci-suites")
    jars = os.path.join(ROOT, "test-mods-ci", suite)  # gitignored
    for folder in (out, suites):
        shutil.rmtree(folder, ignore_errors=True)
        os.makedirs(folder)
    for old in glob.glob(os.path.join(work, "verify-%s-*" % suite)):
        os.remove(old)
    suite_jars.fetch(suite, jars)
    wrong = wrong_picks(doc, jars)
    if wrong:
        raise SystemExit("the jar picker would not take the pinned files: " + "; ".join(wrong))
    with open(os.path.join(suites, suite + ".txt"), "w", encoding="utf-8", newline="\n") as f:
        f.write(suite_copy(text, doc))
    env = dict(os.environ, VERIFY_OWN_CHECKS="0", VERIFY_SUITES_DIR=suites.replace("\\", "/"), JAR_ROOT=ROOT.replace("\\", "/"), SEARCH_EXTRA=jars.replace("\\", "/"),
               ATM10_MODS=jars.replace("\\", "/") + "/lib", PYTHON=sys.executable)
    script = script_run(text)
    if script:
        js = os.path.join(suites, suite + ".js").replace("\\", "/")
        if re.search(r"\s", js):
            raise SystemExit("the checkout's path must not hold spaces (GRADLE_EXTRA): " + js)
        with open(js, "w", encoding="utf-8", newline="\n") as f:
            f.write(script[0])
        env.update(AUTOSTOP=str(script[1]), VERIFY_SPRINT="0", GRADLE_EXTRA="-PserverTickScript=%s -PserverTickScriptFrom=%d" % (js, script[2]))
    run = os.path.join(ROOT, "run-verify", suite)
    threads = os.path.join(out, "hang-threads.txt")
    proc = subprocess.Popen([owed_checks.bash(), "tools/dev/verify.sh", suite], cwd=ROOT, env=env)  # its own verdict knows neither exit codes nor missing jars
    # each launch's console goes to its own verify-<suite>-gradle*.log: those are what a silent server stops writing
    hangs = watch(proc, lambda: sorted(glob.glob(os.path.join(work, "verify-%s-gradle*.log" % suite))), lambda after: dump_threads(threads, after), stop_server)
    result = verify.read_result(work, suite)
    entry = result["result"] if result else None
    game = "".join(read(p) for p in sorted(glob.glob(os.path.join(work, "verify-%s-gradle*.log" % suite))))
    log = game + read(os.path.join(run, "logs", "legacyconnector-report.txt"))
    checks = owed(suite, doc, sorted(glob.glob(os.path.join(ROOT, "docs", "agent-notes", "worker-*.md"))), text)
    status, problems, notes, rows = judge(suite, doc, entry, read(os.path.join(work, "verify-%s-exit.txt" % suite)).split(),
                                          verify.load(os.path.join(HERE, "baseline.json"), {}), checks, log, suites)
    metrics = (entry or {}).get("metrics") or {}
    if hangs:
        status = "FAIL"
        problems = problems + ["the server wrote nothing for %d s and was stopped: its threads are at the end of log.txt" % s for s in hangs]
    worlds = []
    if headers(text, "fresh-world") == ["yes"]:
        launches = int((headers(text, "launches") or ["1"])[0])
        logs = [read(os.path.join(work, "verify-%s-gradle%s.log" % (suite, "" if n == 1 else "-launch%d" % n))) for n in range(1, launches + 1)]
        # the suite without mods is what the others are measured against: it is reported whole
        control = None if headers(text, "no-mods") == ["yes"] else world_compare.control()
        bad, worlds = world_compare.compare(os.path.join(run, "fingerprint"), launches, logs, control,
                                            require_villages="LC_FINGERPRINT_VILLAGE=1" in headers(text, "env"))
        if not bad:
            metrics = dict(metrics, world=world_compare.measure(os.path.join(run, "fingerprint")))
        problems, status = problems + bad, "FAIL" if bad else status
        notes = notes + worlds + (["without a recorded control run (verify/world-control.json): what the game itself does differently is in these numbers"]
                                  if control is None and headers(text, "no-mods") != ["yes"] else [])
    summary = report(suite, status, problems, notes, rows, metrics, ledger_top(log))
    with open(os.path.join(out, "metrics.json"), "w", encoding="utf-8") as f:
        json.dump(metrics, f, indent=1, sort_keys=True)
    with open(os.path.join(out, "report.md"), "w", encoding="utf-8") as f:
        f.write(summary)
    crashes = "".join(trim(read(p)) for p in sorted(glob.glob(os.path.join(run, "crash-reports", "*.txt")))[:3])
    left_out = "".join("start that ended early, %s:\n%s\n" % (os.path.basename(p), "\n".join(read(p).splitlines()[:400])[:LOG_BYTES // 8])
                       for p in sorted(glob.glob(os.path.join(work, "verify-%s-taken-out-*.txt" % suite))))
    build = "" if game else read(os.path.join(work, "verify-launch-gradle.log"))[-20000:]
    stuck = read(threads)[:LOG_BYTES]
    with open(os.path.join(out, "log.txt"), "w", encoding="utf-8") as f:
        f.write(left_out + "".join("two worlds, one seed: %s\n" % w for w in worlds) + complaints(log, checks) + trim(game) + script_logs(run) + gameplay(run) + ("\ncrash reports:\n" + crashes if crashes else "") + build
                + ("\nthread dumps of the stuck server:\n" + stuck if stuck else ""))
    driven = read(os.path.join(run, "logs", "legacyconnector-drive.txt"))
    if driven:  # whole: log.txt keeps only the first 200 lines of its gap report
        with open(os.path.join(out, "legacyconnector-drive.txt"), "w", encoding="utf-8") as f:
            f.write(driven[:LOG_BYTES])
    if status == "FAIL":
        keep_whole(out, {"latest.log": read(os.path.join(run, "logs", "latest.log")), "game-output.log": game})
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as f:
            f.write(summary)
    print(summary.replace("::", ": :"))  # a line of a mod is no command to the runner
    return 1 if status == "FAIL" else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
