#!/usr/bin/env python3
"""One ranked list from the "DRIVE" lines of several runs of the automatic driver (docs/wiki/Diagnostics.md, "The driver").

    python tools/dev/drive_report.py [--limit N] [--expect "<name> ..."] [--state-in F] [--state-out F] <run> [<run> ...]

A run is a log (latest.log, a suite's log.txt, logs/legacyconnector-drive.txt) or a folder that holds one; `name=path` names it, else the name is the
`drive-...` part of the path. Order of the list: runs that did not finish, failures (the same cause in one entry, most mods first), sure gaps, suspects
(the same method and occasion in one entry, most mods first). With the state an earlier report wrote (--state-in), failures that one did not have
come first of all. --expect names runs that must be there: a missing one is listed as unfinished. Standard library only; the logs are read as text, nothing of them is run.
"""
import argparse
import json
import os
import re
import sys

VERSIONS = {"mc125": "1.2.5", "mc1710": "1.7.10", "mc172": "1.7.2", "mc189": "1.8.9", "mc194": "1.9.4", "mc1102": "1.10.2", "mc1112": "1.11.2", "mc1122": "1.12.2", "mc1122b": "1.12.2",
            "mc1132": "1.13.2", "mc1144": "1.14.4", "mc1152": "1.15.2", "mc1165": "1.16.5", "mc1182": "1.18.2", "mc1192": "1.19.2", "mc120": "1.20",
            "mc1201": "1.20.1", "mc1201b": "1.20.1", "mc1204": "1.20.4", "mc1206": "1.20.6", "fabric1165": "Fabric 1.16.5", "fabric1182": "Fabric 1.18.2",
            "fabric1192": "Fabric 1.19.2", "fabric1201": "Fabric 1.20.1", "b173": "Beta 1.7.3"}
LOG_NAMES = ("legacyconnector-drive.txt", "latest.log", "log.txt")
PREFIX = re.compile(r"^\[[^\]]*\].*?\]: ")
FAILED = re.compile(r"^DRIVE FAILED (?!the )(?P<mod>\S+) (?P<object>tooltips \d+|\S+) (?P<step>.*?): (?P<type>[\w.$]+) \((?P<message>.*)\), at (?P<rest>.*?)"
                    r"(?: \(x(?P<count>\d+)\))?$")
DRIVER_FAILED = re.compile(r"^DRIVE FAILED: (?P<what>.*)$")
SUBJECT = re.compile(r"^DRIVE (?P<what>(?:block|item|entity|effect|enchantment|command|advancement|screen|feature|player) .*?)(?: \((?P<left>\d+) left\))?$")
GAP = re.compile(r"^(?:DRIVE GAPS )?\s*(?P<tier>GAP|suspect)\s+(?P<method>\S+): (?P<happened>.*?) x(?P<count>\d+), (?P<why>.*)$")
NOEFFECT = re.compile(r"^DRIVE NOEFFECT (?P<mod>\S+) (?P<object>\S+) (?P<check>\S+): (?P<what>.*)$")
CHECK = re.compile(r"^DRIVE CHECK (?P<check>\S+): (?P<flagged>\d+) of (?P<tried>\d+) flagged")
MOD = re.compile(r"^(?:DRIVE GAPS )?\s*== (?P<mod>\S+)$")


def messages(text):
    for line in text.splitlines():
        yield PREFIX.sub("", line, count=1).rstrip()


def parse(text):
    """{failures: {(mod, object, step): (type, message, frames, count)}, gaps: {(mod, method, occasion): (tier, count, why)}, unfinished: reason or None}"""
    failures, gaps = {}, {}
    noeffect, checks = {}, {}
    mod = None
    started = done = False
    last = driver = left = None
    for line in messages(text):
        if line.startswith(("DRIVE START:", "DRIVE CLIENT START")):
            started = True
        elif line.startswith(("DRIVE DONE:", "DRIVE CLIENT DONE")):
            done = True
        elif (m := DRIVER_FAILED.match(line)):
            driver = m["what"]
        elif (m := FAILED.match(line)):
            key = (m["mod"], m["object"], m["step"])
            count = int(m["count"] or 1)
            # the first sight of a failure has no count, the list at the end has it
            failures[key] = (m["type"], m["message"], m["rest"], max(count, failures.get(key, (0, 0, 0, 0))[3]))
        elif (m := NOEFFECT.match(line)):
            noeffect[(m["mod"], m["object"], m["check"])] = m["what"]
        elif (m := CHECK.match(line)):
            checks[m["check"]] = (int(m["flagged"]), int(m["tried"]))
        elif (m := MOD.match(line)):
            mod = m["mod"]
        elif (m := GAP.match(line)) and mod:
            occasion = re.sub(r" \([^()]*\)$", "", m["happened"])
            key = (mod, m["method"], occasion)
            count = int(m["count"])
            gaps[key] = (m["tier"], max(count, gaps.get(key, ("", 0, ""))[1]), m["why"])
        elif (m := SUBJECT.match(line)):
            last, left = m["what"], m["left"] or left
    unfinished = None
    if driver:
        unfinished = driver
    elif started and not done:
        unfinished = "no DRIVE DONE (crash, hang, time limit or a cut log); %sthe last subject named: %s" % (
            "%s subjects left, " % left if left else "", last or "none")
    return {"failures": failures, "gaps": gaps, "unfinished": unfinished, "noeffect": noeffect, "checks": checks}


def cause(kind, rest):
    """The same cause: the exception and the first frame of the layer, else of the mod, else the top one; without line numbers."""
    frames = dict(re.findall(r"(mod|layer) (\S+?)(?=,|$)", rest))
    top = rest.split(",")[0]
    frame = frames.get("layer") or frames.get("mod") or top
    return kind, re.sub(r":-?\d+$", "", frame)


def no_effect(runs):
    """(entries, left out): what ran without effect, one entry per kind of check over all mods; a kind that flags most of all is left out."""
    totals, found = {}, {}
    for name, r in runs:
        for check, (flagged, tried) in r.get("checks", {}).items():
            before = totals.get(check, (0, 0))
            totals[check] = (before[0] + flagged, before[1] + tried)
        for (mod, obj, check), what in r.get("noeffect", {}).items():
            entry = found.setdefault(check, {"mods": {}, "count": 0, "why": what, "key": (check, "")})
            entry["mods"].setdefault((mod, name), []).append(obj)
            entry["count"] += 1
    wrong = sorted(c for c, (flagged, tried) in totals.items() if tried >= 4 and flagged * 2 > tried)
    for entry in found.values():
        entry["tried"] = totals.get(entry["key"][0], (0, 0))[1]
    return [found[c] for c in sorted(found) if c not in wrong], wrong


def simple(method):
    return method.rsplit(".", 1)[-1]


def rank(runs):
    """runs: [(name, parsed)]. Returns (unfinished, failures, sure, suspect), each a ranked list of dicts."""
    unfinished = [{"run": name, "why": r["unfinished"]} for name, r in runs if r["unfinished"]]
    failures = {}
    for name, r in runs:
        for (mod, obj, step), (kind, message, rest, count) in r["failures"].items():
            entry = failures.setdefault(cause(kind, rest), {"mods": {}, "count": 0, "example": None})
            entry["mods"].setdefault((mod, name), []).append("%s %s" % (obj, step))
            entry["count"] += count
            entry["example"] = entry["example"] or "%s (%s), at %s" % (kind, message, rest)
    gaps = {"GAP": {}, "suspect": {}}
    for name, r in runs:
        for (mod, method, occasion), (tier, count, why) in r["gaps"].items():
            entry = gaps[tier].setdefault((simple(method), occasion), {"mods": {}, "count": 0, "why": why})
            entry["mods"].setdefault((mod, name), []).append(method)
            entry["count"] += count

    def ordered(found):
        return [dict(e, key=k) for k, e in sorted(found.items(), key=lambda i: (-len({m for m, _ in i[1]["mods"]}), -i[1]["count"], i[0]))]

    return unfinished, ordered(failures), ordered(gaps["GAP"]), ordered(gaps["suspect"])


def version(run):
    key = run.split("drive-", 1)[-1]
    return VERSIONS.get(key, run)


def state_key(entry):
    return "%s|%s" % entry["key"]


def state(ranked, runs, previous=None):
    """{"failures": {cause: [runs that had it]}}; a cause of an earlier report stays as long as one of its runs did not finish or is not here."""
    unfinished, failures = ranked[0], ranked[1]
    finished = {name for name, _ in runs} - {u["run"] for u in unfinished}
    out = {key: names for key, names in (previous or {}).get("failures", {}).items() if not set(names) <= finished}
    for e in failures:
        out[state_key(e)] = sorted({run for _, run in e["mods"]})
    return {"failures": out}


def render(ranked, limit=50, previous=None, silent=((), ())):
    unfinished, failures, sure, suspect = ranked
    out = ["%d runs unfinished, %d causes of failures, %d sure gaps, %d suspects" % (len(unfinished), len(failures), len(sure), len(suspect))]
    for u in unfinished:
        out.append("UNFINISHED %s (%s): %s" % (u["run"], version(u["run"]), u["why"]))

    def section(title, entries, head, detail):
        if not entries:
            return
        out.append("")
        out.append("== %s" % title)
        for n, e in enumerate(entries[:limit], 1):
            mods = sorted({m for m, _ in e["mods"]})
            out.append("%3d. %s: %d mod(s), x%d" % (n, head(e), len(mods), e["count"]))
            for (mod, run), what in sorted(e["mods"].items())[:8]:
                out.append("       %s (%s): %s" % (mod, version(run), detail(what)))
            if len(e["mods"]) > 8:
                out.append("       and %d more" % (len(e["mods"]) - 8))
        if len(entries) > limit:
            out.append("     and %d more entries (--limit)" % (len(entries) - limit))

    def few(what):
        return "; ".join(what[:3]) + ("; and %d more" % (len(what) - 3) if len(what) > 3 else "")

    if previous is not None:
        known = previous.get("failures", {})
        new = [e for e in failures if state_key(e) not in known]
        out.insert(1, "%d failures are new since the last report" % len(new))
        section("new failures since the last report", new, lambda e: e["example"], few)
        failures = [e for e in failures if state_key(e) in known]
    section("failures", failures, lambda e: e["example"], few)
    section("sure gaps", sure, lambda e: "%s not run when %s (%s)" % (e["key"][0], e["key"][1], e["why"]), few)
    section("suspects", suspect, lambda e: "%s not run when %s (%s)" % (e["key"][0], e["key"][1], e["why"]), few)
    entries, wrong = silent
    section("ran without effect (suspects, not failures)", entries, lambda e: "%s, %s (of %d looked at)" % (e["key"][0], e["why"], e["tried"]), few)
    for check in wrong:
        out.append("check '%s' flags most of what it looks at: left out" % check)
    return "\n".join(out)


def log_in(path):
    return [os.path.join(d, f) for f in LOG_NAMES for d in (path, os.path.join(path, "logs")) if os.path.isfile(os.path.join(d, f))]


def expand(spec):
    """A folder of downloaded artifacts stands for the runs in it."""
    if os.path.isdir(spec) and not log_in(spec):
        inner = sorted(os.path.join(spec, d) for d in os.listdir(spec)
                       if "drive-" in d and not d.endswith("-full-log") and os.path.isdir(os.path.join(spec, d)))
        if inner:
            return inner
    return [spec]


def read(spec):
    """(run name, text) of one argument; text None for a folder without a log."""
    name, path = spec.split("=", 1) if "=" in spec and not os.path.exists(spec) else (None, spec)
    if os.path.isdir(path):
        found = log_in(path)
        path = found[0] if found else path
    if not name:
        hits = re.findall(r"drive-[a-z0-9]+", os.path.abspath(path).replace("\\", "/"))
        name = hits[-1] if hits else os.path.basename(path)
    if os.path.isdir(path):
        return name, None
    with open(path, encoding="utf-8", errors="replace") as f:
        return name, f.read()


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("runs", nargs="*")
    parser.add_argument("--limit", type=int, default=50, help="entries per section (50)")
    parser.add_argument("--expect", default="", help="names of runs that must be there, separated by spaces")
    parser.add_argument("--state-in", help="what an earlier report wrote with --state-out; a file that is not there is no earlier report")
    parser.add_argument("--state-out")
    args = parser.parse_args(argv)
    found = [(name, text) for name, text in (read(r) for spec in args.runs for r in expand(spec)) if text is not None]
    runs = [(name, parse(text)) for name, text in found]
    missing = sorted(set(args.expect.split()) - {name for name, _ in runs})
    runs += [(name, {"failures": {}, "gaps": {}, "unfinished": "no log: the run did not start or left nothing"}) for name in missing]
    previous = None
    if args.state_in and os.path.isfile(args.state_in):
        with open(args.state_in, encoding="utf-8") as f:
            previous = json.load(f)
    for name, r in runs:
        if not (r["failures"] or r["gaps"] or r["unfinished"]):
            print("note: %s has no findings (or no DRIVE lines)" % name, file=sys.stderr)
    ranked = rank(runs)
    print(render(ranked, args.limit, previous, no_effect(runs)))
    if args.state_out:
        with open(args.state_out, "w", encoding="utf-8") as f:
            json.dump(state(ranked, runs, previous), f, indent=1, sort_keys=True)


if __name__ == "__main__":
    main()
