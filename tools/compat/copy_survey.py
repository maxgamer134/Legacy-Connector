#!/usr/bin/env python3
"""How many empty stubs could the old game's own code fill? (offline measurement, nothing is copied)

usage: copy_survey.py --mc 1.7.10 <probe-records.json>... --client client-1.7.10.jar [--forge forge-universal.jar] [--limit 40] [--out report.md] [--tsv verdicts.tsv]
       copy_survey.py --mc 1.7.10 <probe-records.json>... --verdicts verdicts.tsv [--out report.md]      (report again without running the judge)
       copy_survey.py --mc 1.7.10 <probe-records.json>... --members members.txt                          (only write the judge's input)
       ... --stubs build/generated/shimIndex/legacyconnector/shim-liveness.txt      (judge the hand-written stubs mods call instead: the audit's
       call-to-stub and call-to-constant-stub findings of the same records, methods of Minecraft's classes the layer itself never calls)

Input: the raw records of `probe.py --json` / `./gradlew checkLegacyMod -PcheckJson` (their "stubbed" lists). `./gradlew copySurvey` (loader tools, CopyRules)
judges every stubbed member of Minecraft against the player's own old client jar: copyable, stub already right, answered at run time, or refused with a reason.
The report holds names and counts only. Never commit a Minecraft, Forge or mod jar.
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import argparse, collections, csv, json, pathlib, subprocess, sys, tempfile

ROOT = pathlib.Path(__file__).resolve().parents[2]
FINE = ("STUB_RIGHT", "ANSWERED", "NO_BODY")   # nothing is lost by the stub
LIMITS = (1, 3, 5, 10, 20, 40, 80, 1500)


def load(paths, mc):
    """mod name -> stubbed members; member -> True when every jar that has it only calls it as super.x()."""
    mods, only = collections.defaultdict(set), {}
    for p in paths:
        for r in json.loads(pathlib.Path(p).read_text(encoding="utf-8")):
            if r.get("stubbed") is None or not r.get("mods") or (mc and r.get("mc") != mc):
                continue
            m = r["mods"][0]
            name = (m.get("name") or m["id"]).strip().lower()
            supers = set(r.get("stubbedSuperOnly", []))
            mods[name] |= set(r["stubbed"])
            for s in r["stubbed"]:
                only[s] = only.get(s, True) and s in supers
    return mods, only


def stub_keys(liveness, mc):
    """{the audit's name of a hand-written stub: its key in the liveness file}, for the methods of Minecraft's classes in the shim of mc."""
    shim, keys = "legacyconnector/v" + mc.replace(".", "_") + "/", {}
    for line in pathlib.Path(liveness).read_text(encoding="utf-8").splitlines():
        p = line.split(" ", 2)
        if p[0] == "K" and (p[1] in ("E", "T") or p[1].startswith("C:")) and p[2].startswith(shim + "net/minecraft/") and "mcc$" not in p[2]:
            # TranslationAudit.display
            keys["v" + mc.replace(".", "_") + ":" + p[2].replace(shim, "")] = p[2]
    return keys


def load_stubs(paths, mc, liveness):
    """As load(), for the hand-written stubs: the members carry the judge's mark "=", and mods without one count with an empty set."""
    keys, mods, only = stub_keys(liveness, mc), collections.defaultdict(set), {}
    for p in paths:
        for r in json.loads(pathlib.Path(p).read_text(encoding="utf-8")):
            if r.get("stubbed") is None or not r.get("mods") or (mc and r.get("mc") != mc):
                continue
            m = r["mods"][0]
            found = mods[(m.get("name") or m["id"]).strip().lower()]
            kinds = (r.get("audit") or {}).get("kinds", {})
            for kind in ("call-to-stub", "call-to-constant-stub"):
                for e in kinds.get(kind, []):
                    key = keys.get(e["member"].split("  [")[0])
                    if key:
                        found.add(key)
                        only["=" + key] = False
    return mods, only


def judge(a, only, tsv):
    with tempfile.TemporaryDirectory() as d:
        members = pathlib.Path(d) / "members.txt"
        write_members(members, only)
        gradle = str(ROOT / ("gradlew.bat" if sys.platform == "win32" else "gradlew"))
        subprocess.run([gradle, "-q", "copySurvey", f"-PsurveyMc={a.mc}", f"-PsurveyClient={pathlib.Path(a.client).resolve()}",
                        f"-PsurveyForge={pathlib.Path(a.forge).resolve() if a.forge else '-'}", f"-PsurveyMembers={members}",
                        f"-PsurveyOut={pathlib.Path(tsv).resolve()}", f"-PsurveyLimit={a.limit}"], cwd=ROOT, check=True)


def write_members(path, only):
    pathlib.Path(path).write_text("".join(("~" if only[s] else "") + s + "\n" for s in sorted(only)), encoding="utf-8")


def short(member):
    head = member.split("(")[0].split(":")[0]
    owner, name = head.replace("/", ".").rsplit(".", 1)
    return owner.rsplit(".", 1)[-1] + "." + name


def report(mods, verdicts, mc, limit):
    users = collections.defaultdict(set)
    for name, members in mods.items():
        for s in members:
            users[s].add(name)
    out = [f"# Copy survey, Minecraft {mc}", "", f"{len(mods)} mods, {len(users)} distinct stubbed members.", "", "| Class | Members | Mods |", "|---|---:|---:|"]
    groups = collections.defaultdict(set)
    for s, v in verdicts.items():
        groups[(v["outcome"], v["reason"])].add(s)
    for (o, r), ms in sorted(groups.items(), key=lambda kv: (kv[0][0], -len(kv[1]))):
        out.append(f"| {o}{' ' + r if r else ''} | {len(ms)} | {len(set().union(*(users[s] for s in ms)))} |")
    copy = [s for s, v in verdicts.items() if v["outcome"] == "COPYABLE"]
    sized = {s: int(v["methods"]) for s, v in verdicts.items() if v["outcome"] == "COPYABLE" or v["reason"] == "TOO_LARGE" and int(v["methods"])}
    out += ["", f"Closure limit used: {limit} methods. Copyable at a limit of: " + ", ".join(f"{n}: {sum(1 for m in sized.values() if m <= n)}" for n in LIMITS) + ".",
            f"Copyable members whose code Forge had changed: {sum(1 for s in copy if verdicts[s]['forge'])}."]

    if any(v.get("needs") for v in verdicts.values()):
        needs = collections.defaultdict(set)
        for s, v in verdicts.items():
            if v["outcome"] == "REFUSED":
                needs[v["needs"]].add(s)
        out += ["", "Refused members by the rules that would have to go before they were copyable (STUB or TOO_LARGE at the end: not even then; a copy made that way would not be right):", "",
                "| Rules | Members | Mods |", "|---|---:|---:|"]
        out += [f"| {k} | {len(ms)} | {len(set().union(*(users[s] for s in ms)))} |" for k, ms in sorted(needs.items(), key=lambda kv: -len(kv[1]))]

    def bad(members, fixed):
        return [s for s in members if verdicts[s]["outcome"] not in fixed]
    now = {n for n, ms in mods.items() if not bad(ms, FINE)}
    then = {n for n, ms in mods.items() if not bad(ms, FINE + ("COPYABLE",))}
    out += ["", f"Mods without any stub: {sum(1 for ms in mods.values() if not ms)}. Without a stub that loses something: {len(now)} now, {len(then)} with the copies"
            + (f" (gained: {', '.join(sorted(then - now))})" if then - now else "") + "."]
    out += ["", "## Copyable, by mods", "", "| Member | Mods | Methods | Instructions | Forge |", "|---|---:|---:|---:|---|"]
    for s in sorted(copy, key=lambda s: (-len(users[s]), int(verdicts[s]["methods"]), s))[:40]:
        v = verdicts[s]
        out.append(f"| `{short(s)}` | {len(users[s])} | {v['methods']} | {v['instructions']} | {v['forge']} |")
    out += ["", "## Refused, by mods", "", "| Member | Mods | Reason | Detail |", "|---|---:|---|---|"]
    for s in sorted((s for s, v in verdicts.items() if v["outcome"] == "REFUSED"), key=lambda s: (-len(users[s]), s))[:40]:
        out.append(f"| `{short(s)}` | {len(users[s])} | {verdicts[s]['reason']} | {verdicts[s]['detail'].split('(')[0].strip()} |")
    return "\n".join(out) + "\n"


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("records", nargs="+")
    ap.add_argument("--mc", required=True)
    ap.add_argument("--client")
    ap.add_argument("--forge")
    ap.add_argument("--limit", type=int, default=40)
    ap.add_argument("--members")
    ap.add_argument("--stubs", metavar="shim-liveness.txt", help="judge the hand-written stubs mods call, not the missing members")
    ap.add_argument("--verdicts")
    ap.add_argument("--tsv")
    ap.add_argument("--out")
    a = ap.parse_args()
    mods, only = load_stubs(a.records, a.mc, a.stubs) if a.stubs else load(a.records, a.mc)
    if a.members:
        write_members(a.members, only)
        return
    tsv = a.verdicts or a.tsv or f"copy-survey-{a.mc}.tsv"
    if not a.verdicts:
        if not a.client:
            sys.exit("--client <old client jar> or --verdicts <tsv> is needed")
        judge(a, only, tsv)
    with open(tsv, encoding="utf-8", newline="") as f:
        verdicts = {r["member"]: r for r in csv.DictReader(f, delimiter="\t", quoting=csv.QUOTE_NONE)}
    text = report(mods, verdicts, a.mc, a.limit)
    if a.out:
        pathlib.Path(a.out).write_text(text, encoding="utf-8")
    else:
        print(text)


if __name__ == "__main__":
    main()
