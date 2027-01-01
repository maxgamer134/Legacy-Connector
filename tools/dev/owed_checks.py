#!/usr/bin/env python3
"""Runs the "Server checks owed" of worker notes in as few server starts as possible and prints a pass/fail table.

usage: python tools/dev/owed_checks.py [--list] [--no-rerun] <note.md> [...]      (--list: the plan only, nothing is started)

In a note, under `## Server checks owed`, fenced blocks marked `checks` (format: tools/dev/agent-tasks/BRIEF.md, "Server checks owed"):
one check per paragraph, `key: value` lines. A section without such a block is listed as MANUAL, so nothing owed disappears silently.

Checks on the same suite share one run. Jar checks that only expect log lines or zero counts share one server start (their jars together);
one that fails there is run again alone before it is called failed. Run it under the build lock as a server turn (lc_acquire <name>).
Exit code 1 when a check failed, was invalid or did not run. Table: build/devtools/owed-report.txt.
"""
import glob
import json
import os
import re
import shutil
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
sys.path.insert(0, os.path.join(HERE, "verify"))
import picker  # noqa: E402
import verify  # noqa: E402

KEYS = {"check", "suite", "jar", "search", "launches", "place", "level-type", "alone", "command", "expect", "expect-log", "reject-log",
        "control", "control-log", "allow", "order"}
REPEAT = {"jar", "search", "expect", "expect-log", "reject-log", "control", "control-log", "allow"}
COMPARISON = re.compile(r"^\s*([a-z0-9_]+)\s*(==|!=|<=|>=|<|>)\s*(-?\d+)\s*$")
OPS = {"==": lambda a, b: a == b, "!=": lambda a, b: a != b, "<=": lambda a, b: a <= b, ">=": lambda a, b: a >= b,
       "<": lambda a, b: a < b, ">": lambda a, b: a > b}
# metrics that stay meaningful with other checks' jars in the same game, as long as the expectation is "none"
SHAREABLE = {"mods_failed", "mods_failed_1201", "crash_reports", "verify_errors", "blocks_problems", "entities_failed", "entities_not_spawned",
             "inplace_blocks_problems", "inplace_entities_problems", "silent_failed", "real_level_sites", "mixins_not_applied", "blocks_lost", "stand_ins"}
GROUP_JARS = 40


def sections(text):
    """The bodies of every `## Server checks owed` section."""
    out, current = [], None
    for line in text.splitlines():
        if line.startswith("## "):
            if current is not None:
                out.append("\n".join(current))
            current = [] if line[3:].strip().lower().startswith("server checks owed") else None
        elif current is not None:
            current.append(line)
    if current is not None:
        out.append("\n".join(current))
    return out


def parse_note(path, text=None):
    """(checks, problems): the checks of a note's fenced `checks` blocks; problems are [(name, status, detail)] rows for what cannot run."""
    if text is None:
        with open(path, encoding="utf-8", errors="replace") as f:
            text = f.read()
    note = os.path.basename(path)
    checks, problems = [], []
    for body in sections(text):
        blocks = re.findall(r"^```checks\s*\n(.*?)^```\s*$", body, re.M | re.S)
        if not blocks:
            if body.strip() and body.strip().lower() not in ("none", "none.", "- none"):
                problems.append((note, "MANUAL", "owed checks in free text only: read the note"))
            continue
        for block in blocks:
            for para in re.split(r"\n\s*\n", block.strip()):
                check, bad = {"note": note, "dir": os.path.dirname(os.path.abspath(path))}, []
                for line in para.splitlines():
                    line = line.strip()
                    if not line or line.startswith("#"):
                        continue
                    key, sep, value = line.partition(":")
                    key, value = key.strip(), value.strip()
                    if not sep or key not in KEYS or not value:
                        bad.append("unknown line: " + line)
                    elif key in REPEAT:
                        check.setdefault(key, []).append(value)
                    else:
                        check[key] = value
                if len(check) == 2 and not bad:
                    continue
                name = check.get("check", "?")
                if not check.get("order", "0").isdigit():
                    bad.append("order: takes a number")
                if "check" not in check:
                    bad.append("no 'check: <name>' line")
                if sum(k in check for k in ("suite", "jar", "command")) != 1:
                    bad.append("needs exactly one of suite:, jar:, command:")
                for key in ("expect", "control"):
                    bad += ["not '<metric> <op> <number>': " + v for v in check.get(key, []) if not COMPARISON.match(v)]
                    if "command" in check and check.get(key):
                        bad.append("a command: check takes only log expectations")
                for key in ("expect-log", "reject-log", "control-log"):
                    for v in check.get(key, []):
                        try:
                            re.compile(v)
                        except re.error as e:
                            bad.append("bad regex %s: %s" % (v, e))
                bad += ["not '<version> <path>': " + v for v in check.get("jar", []) if len(v.split(None, 1)) != 2]
                if not any(k in check for k in ("expect", "expect-log", "reject-log")) and "command" not in check and "suite" not in check:
                    bad.append("expects nothing")
                if bad:
                    problems.append(("%s/%s" % (note, name), "NOT RUN", "; ".join(bad)))
                else:
                    checks.append(check)
    return checks, problems


def jar_path(check, value, root=ROOT):
    """(version, absolute path) of a `jar:` line: a relative path is taken from the note's checkout, else from this one."""
    ver, path = value.split(None, 1)
    if not os.path.isabs(path):
        for base in (os.path.join(check["dir"], "..", ".."), root):
            if os.path.isfile(os.path.join(base, path)):
                path = os.path.join(base, path)
                break
        else:
            path = os.path.join(root, path)
    return ver, os.path.normpath(path).replace("\\", "/")


def shareable(check):
    """Whether a jar check gives the same answer with other jars beside it."""
    if "jar" not in check or check.get("alone") or check.get("launches") or check.get("place") or check.get("level-type"):
        return False
    for value in check.get("expect", []) + check.get("control", []):
        metric, op, number = COMPARISON.match(value).groups()
        if metric not in SHAREABLE or int(number) != 0 or op not in ("==", "<="):
            return False
    return True


def jar_keys(check, root=ROOT):
    """{mod stem per version: (version, file name)}: two checks that need different files of one mod cannot share a game."""
    out = {}
    for value in check.get("jar", []):
        ver, path = jar_path(check, value, root)
        name = os.path.basename(path)
        out[(ver, picker.stem(name))] = (ver, name)
    return out


def plan(checks, root=ROOT):
    """[{"name": suite name, "checks": [...], "repo": bool}] : one entry per server run. Command checks are not in it."""
    runs, by_suite, groups = [], {}, []
    for c in checks:
        if "command" in c:
            continue
        if "suite" in c:
            if c["suite"] not in by_suite:
                by_suite[c["suite"]] = {"name": c["suite"], "repo": True, "checks": []}
                runs.append(by_suite[c["suite"]])
            by_suite[c["suite"]]["checks"].append(c)
            continue
        keys = jar_keys(c, root)
        target = None
        if shareable(c):
            for g in groups:
                if all(g["jars"].get(k, v) == v for k, v in keys.items()) and len({**g["jars"], **keys}) <= GROUP_JARS:
                    target = g
                    break
        if target is None:
            target = {"name": "owed-%d" % (len(runs) + 1), "repo": False, "checks": [], "jars": {}}
            runs.append(target)
            if shareable(c):
                groups.append(target)
        target["jars"].update(keys)
        target["checks"].append(c)
    return runs


def order(check):
    return int(check.get("order", 100))


def stages(runs, commands):
    """[("suites", [runs]) | ("command", check)] in the order of the checks' `order:` (else as written); neighbouring runs form one stage."""
    units = [(min(map(order, r["checks"])), "suites", r) for r in runs] + [(order(c), "command", c) for c in commands]
    out = []
    for _, kind, unit in sorted(units, key=lambda u: u[0]):
        if kind == "command":
            out.append((kind, unit))
        elif out and out[-1][0] == kind:
            out[-1][1].append(unit)
        else:
            out.append((kind, [unit]))
    return out


def suite_text(run):
    """The suite file of a generated run."""
    lines = ["# generated by tools/dev/owed_checks.py for: " + ", ".join(c["check"] for c in run["checks"])]
    first = run["checks"][0]
    for key in ("launches", "place", "level-type"):
        if first.get(key):
            lines.append("# %s: %s" % (key, first[key]))
    lines += ["%s %s" % v for v in run["jars"].values()]
    return "\n".join(lines) + "\n"


# the compatibility report's remarks that name an error nobody threw (the loader's texts, whole lines only: another note still counts)
REMARK = re.compile(r"(?m)^\s*note: (?:"
                    r"\d+ method\(s\) use mods that are not installed; they throw NoClassDefFoundError if called"
                    r"|\d+ client class probe\(s\) \(catch NoClassDefFoundError\) now see the class as absent on this dedicated server"
                    r"|Mixin \S+ calls a mixin class of another mod that is not installed \([^\n]*\): \d+ call\(s\) throw NoClassDefFoundError when run"
                    r")[ \t\r]*$")


def without_remarks(log):
    """The log with the error names taken out of those remarks; the rest of each line stays."""
    return REMARK.sub(lambda m: re.sub(r"\bNo\w+Error\b", "an error", m.group(0)), log)


def evaluate(check, metrics, log, problems):
    """(status, detail) of one check against a run: metrics, its log text and the run's own failures (verify's regressions)."""
    def holds(value):
        metric, op, number = COMPARISON.match(value).groups()
        # only in-place mods (1.13.2 to 1.20.1) ran: their failures are counted under a name of their own
        if metric == "mods_failed" and metric not in metrics and metrics.get("mods_loaded_1201"):
            value, metric = value.replace(metric, "mods_failed_1201", 1), "mods_failed_1201"
        return metric in metrics and OPS[op](metrics[metric], int(number)), "%s (measured %s)" % (value, metrics.get(metric, "nothing"))

    controls = [d for ok, d in map(holds, check.get("control", [])) if not ok]
    controls += ["no log line matches " + rx for rx in check.get("control-log", []) if not re.search(rx, log, re.M)]
    if controls:
        return "INVALID", "control failed, the check measured nothing: " + "; ".join(controls)
    allowed = tuple(a + ":" for a in check.get("allow", []))
    failed = [p for p in problems if not (allowed and p.startswith(allowed))]
    failed += ["expected " + d for ok, d in map(holds, check.get("expect", [])) if not ok]
    failed += ["no log line matches " + rx for rx in check.get("expect-log", []) if not re.search(rx, log, re.M)]
    for rx in check.get("reject-log", []):
        hit = re.search(rx, without_remarks(log), re.M)
        if hit:
            failed.append("log has %s: %s" % (rx, hit.group(0)[:120]))
    return ("FAIL", "; ".join(failed)) if failed else ("PASS", "")


def run_problems(run, metrics, baseline, suites_dir):
    """What is wrong with a run whatever its checks expect."""
    base = baseline.get(run["name"]) if run["repo"] else None
    metrics = verify.without_expected_failures(metrics, run["name"], suites_dir)
    regs = verify.compare(base, metrics, verify.unstable_metrics(run["name"], suites_dir), run["name"])[1]
    if base is None:
        if not metrics.get("server_done"):
            regs.append("server_done: the server did not start")
        for key in ("mods_failed", "mods_failed_1201"):
            if metrics.get(key):
                regs.append("%s: %s" % (key, verify.failures_note(metrics)))
    return regs


def bash():
    # the one on PATH: subprocess alone would find Windows' own bash.exe (WSL) first
    return shutil.which("bash") or "bash"


def read(path):
    try:
        with open(path, encoding="utf-8", errors="replace") as f:
            return f.read()
    except OSError:
        return ""


def searches(run, root=ROOT):
    """The extra jar folders of a run. A folder can change what another suite's lines pick, so suites only share a verify.sh call with the same ones."""
    out = []
    for c in run["checks"]:
        out += [os.path.dirname(jar_path(c, v, root)[1]) for v in c.get("jar", [])]
        out += [s if os.path.isabs(s) else os.path.join(root, s) for s in c.get("search", [])]
    return list(dict.fromkeys(s.replace("\\", "/") for s in out))


def calls(runs, root=ROOT):
    """[(extra jar folders, [runs])]: one verify.sh call each. Generated suites pin file names and share one."""
    out = {}
    for run in runs:
        key = ("jars",) if not run["repo"] else ("repo",) + tuple(searches(run, root))
        folders, members = out.setdefault(key, ([], []))
        folders += [s for s in searches(run, root) if s not in folders]
        members.append(run)
    return list(out.values())


def execute(runs, label, root=ROOT):
    """Writes the suite files, runs verify.sh over them, returns {suite name: (metrics or None, log, why not run)}."""
    out_dir = os.path.join(root, "build", "devtools")
    suites = os.path.join(out_dir, "owed-suites-" + label)
    shutil.rmtree(suites, ignore_errors=True)
    os.makedirs(suites)
    for run in runs:
        target = os.path.join(suites, run["name"] + ".txt")
        if run["repo"]:
            source = os.path.join(root, "tools", "dev", "verify", "suites", run["name"] + ".txt")
            if os.path.isfile(source):
                shutil.copyfile(source, target)
        else:
            with open(target, "w", encoding="utf-8", newline="\n") as f:
                f.write(suite_text(run))
        for old in glob.glob(os.path.join(out_dir, "verify-%s-*" % run["name"])):
            if re.search(r"-(result\.json|metrics\.json|gradle(-launch\d+)?\.log)$", old):
                os.remove(old)
    for folders, members in calls(runs, root):
        env = dict(os.environ, VERIFY_SUITES_DIR=suites.replace("\\", "/"))
        if folders:
            env["SEARCH_EXTRA"] = ";".join(folders) + ";" + env.get("SEARCH_EXTRA", "")
        subprocess.run([bash(), "tools/dev/verify.sh"] + [r["name"] for r in members], cwd=root, env=env)
    results = {}
    for run in runs:
        name = run["name"]
        doc = verify.read_result(out_dir, name)
        entry = doc["result"] if doc else {}
        log = "".join(read(p) for p in sorted(glob.glob(os.path.join(out_dir, "verify-%s-gradle*.log" % name))))
        log += read(os.path.join(root, "run-verify", name, "logs", "legacyconnector-report.txt"))
        why = ""
        if entry.get("setup"):
            why = "ambiguous jar pick: " + entry["setup"]
        elif entry.get("skipped"):
            why = "missing: " + entry["skipped"]
        elif not entry.get("metrics"):
            why = "verify.sh wrote no result"
        metrics = entry.get("metrics")
        if metrics is not None and entry.get("note"):
            metrics = dict(metrics, launch_problems=(metrics.get("launch_problems") or []) + [entry["note"]])
        results[name] = (metrics, log, why)
    return results


def judge(runs, results, baseline, suites_dir):
    rows = []
    for run in runs:
        metrics, log, why = results[run["name"]]
        for c in run["checks"]:
            if why:
                status, detail = "NOT RUN", why
            else:
                status, detail = evaluate(c, metrics, log, run_problems(run, metrics, baseline, suites_dir))
            rows.append({"check": c, "run": run, "status": status, "detail": detail})
    return rows


def table(rows, problems):
    body = [("%s/%s" % (r["check"]["note"], r["check"]["check"]), r["run"]["name"] if r["run"] else "command", r["status"], r["detail"]) for r in rows]
    body += [(name, "-", status, detail) for name, status, detail in problems]
    head = ("check", "run", "status", "detail")
    widths = [max(len(str(row[i])) for row in body + [head]) for i in range(3)]
    return "\n".join("  ".join([str(row[i]).ljust(widths[i]) for i in range(3)] + [row[3]]).rstrip() for row in [head] + body)


def run_command(check, out_dir):
    done = subprocess.run([bash(), "-c", check["command"]], cwd=ROOT, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    log = done.stdout.decode("utf-8", "replace").replace("\r\n", "\n")
    with open(os.path.join(out_dir, "owed-%s.log" % re.sub(r"[^\w.-]", "_", check["check"])), "w", encoding="utf-8") as f:
        f.write(log)
    status, detail = evaluate(check, {}, log, ["exit code %d" % done.returncode] if done.returncode else [])
    return {"check": check, "run": None, "status": status, "detail": detail}


def shared_failures(rows):
    """The failed rows whose game other checks shared; a command check has no server run (run None) and is never one."""
    return [r for r in rows if r["status"] != "PASS" and r["run"] and len(r["run"]["checks"]) > 1 and not r["run"]["repo"]]


def main(argv):
    flags = [a for a in argv[1:] if a.startswith("--")]
    notes = [a for a in argv[1:] if not a.startswith("--")]
    if not notes or set(flags) - {"--list", "--no-rerun"}:
        sys.stderr.write(__doc__)
        return 2
    checks, problems = [], []
    for n in notes:
        c, p = parse_note(n)
        checks += c
        problems += p
    runs = plan(checks)
    commands = [c for c in checks if "command" in c]
    if "--list" in flags:
        for kind, unit in stages(runs, commands):
            if kind == "command":
                print("command %s: %s" % (unit["check"], unit["command"]))
                continue
            for run in unit:
                print("%s: %s" % (run["name"], ", ".join(c["check"] for c in run["checks"])))
                if not run["repo"]:
                    print("   " + suite_text(run).strip().replace("\n", "\n   "))
        for p in problems:
            print("%s: %s %s" % p)
        print("%d check(s), %d server run(s) and %d command(s)" % (len(checks), len(runs), len(commands)))
        return 0
    baseline = verify.load(os.path.join(HERE, "verify", "baseline.json"), {})
    out_dir = os.path.join(ROOT, "build", "devtools")
    os.makedirs(out_dir, exist_ok=True)
    rows = []
    for i, (kind, unit) in enumerate(stages(runs, commands)):
        if kind == "suites":
            rows += judge(unit, execute(unit, "stage%d" % i), baseline, os.path.join(out_dir, "owed-suites-stage%d" % i))
        else:
            rows.append(run_command(unit, out_dir))
        print(table(rows[-(len(unit) if kind == "suites" else 1):], []), flush=True)  # early answers while the rest runs
    # a failure in a shared game may be another check's jar: run it again alone
    again = shared_failures(rows)
    if again and "--no-rerun" not in flags:
        solo = []
        for i, r in enumerate(again, 1):
            solo.append({"name": "owed-solo-%d" % i, "repo": False, "checks": [r["check"]], "jars": jar_keys(r["check"])})
        for new in judge(solo, execute(solo, "solo"), baseline, os.path.join(out_dir, "owed-suites-solo")):
            rows = [r for r in rows if r["check"] is not new["check"]]
            if new["status"] == "PASS":
                new["detail"] = "passed alone, failed beside the others of its group"
            rows.append(new)
    text = table(rows, problems)
    with open(os.path.join(out_dir, "owed-report.txt"), "w", encoding="utf-8") as f:
        f.write(text + "\n")
    print(text)
    return 1 if any(r["status"] != "PASS" for r in rows) or any(p[1] != "MANUAL" for p in problems) else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
