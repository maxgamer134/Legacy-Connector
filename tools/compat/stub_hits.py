#!/usr/bin/env python3
"""Ranks the legacy API stubs that really ran, from the logs of game and server runs.

usage: stub_hits.py <latest.log | legacyconnector-degraded.txt | folder>... [--top 100]

Two kinds of file count: a game log (Synth.stub writes "Legacy API X is not implemented yet" at the first call of each stub) and
logs/legacyconnector-degraded.txt (heading "call reached a stub or default return of the legacy API", with the calling mod and the number of
calls). A folder is searched for *.log and *degraded*.txt. The offline worklists (worklist.py) say what mods refer to; this says what they reach.
Ranked by the number of runs that reached the stub, then by calls. Output: runs, calls (0 = only known from a log), API, mods or files.
"""
import argparse, collections, pathlib, re, sys

LINE = re.compile(r"Legacy API (\S.*?) is not implemented yet; using a default")
HEADING = "call reached a stub or default return of the legacy API"
ENTRY = re.compile(r"^ {6}(\S.*?) x(\d+)(?:: .*)?$")


def read_log(text):
    """{api: (calls, mods)} of a game log: the line comes once per stub and names no mod."""
    return {m.group(1): (0, set()) for m in LINE.finditer(text)}


def read_ledger(text):
    """{api: (calls, mods)} of a legacyconnector-degraded.txt: mod at two spaces, heading at four, entries at six, stacks deeper."""
    out, mod, inside = {}, "?", False
    for line in text.splitlines():
        depth = len(line) - len(line.lstrip(" "))
        if depth == 2:
            mod, inside = line.strip(), False
        elif depth == 4:
            inside = line.strip().startswith(HEADING)
        elif depth == 6 and inside:
            m = ENTRY.match(line)
            if m:
                calls, mods = out.get(m.group(1), (0, set()))
                out[m.group(1)] = (calls + int(m.group(2)), mods | {mod})
    return out


def files(paths):
    for p in map(pathlib.Path, paths):
        if p.is_dir():
            yield from sorted(q for q in p.rglob("*") if q.is_file() and (q.suffix == ".log" or "degraded" in q.name and q.suffix == ".txt"))
        else:
            yield p


def rank(texts):
    """texts: (name, text) pairs -> [(runs, calls, api, sorted mods or file names)], most runs first."""
    runs, calls, who = collections.defaultdict(set), collections.Counter(), collections.defaultdict(set)
    for name, text in texts:
        for api, (n, mods) in (read_ledger(text) if text.startswith("Degraded behaviour") else read_log(text)).items():
            runs[api].add(name)
            calls[api] += n
            who[api] |= mods or {name}
    return sorted(((len(runs[a]), calls[a], a, sorted(who[a])) for a in runs), key=lambda r: (-r[0], -r[1], r[2]))


def main():
    for s in (sys.stdout, sys.stderr):
        if hasattr(s, "reconfigure"):
            s.reconfigure(encoding="utf-8", errors="replace")
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("paths", nargs="+")
    ap.add_argument("--top", type=int, default=100)
    a = ap.parse_args()
    found = list(files(a.paths))
    rows = rank((f.stem if "latest" not in f.name and "degraded" not in f.name else f.parent.name, f.read_text(encoding="utf-8", errors="replace")) for f in found)
    print(f"{len(rows)} stubs reached in {len(found)} file(s)")
    for n, c, api, who in rows[:a.top]:
        print(f"{n:4d} {c:8d}  {api}  | {', '.join(who[:4])}{' ...' if len(who) > 4 else ''}")


if __name__ == "__main__":
    main()
