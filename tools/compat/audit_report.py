#!/usr/bin/env python3
"""Ranks the translation-time audit findings of a probe run into a worklist (docs/wiki/Diagnostics.md).

usage: audit_report.py <probe-records.json>... [--mc 1.12.2] [--top 200] [--tsv out.tsv] [--md out.md] [--kind KIND ...]

Input: the raw records `probe.py --json out.json` (or `./gradlew checkLegacyMod -PcheckJson=out.json`) keeps; each has an "audit" object
({"kinds": {kind: [{"member", "sites", "examples"}]}}) written by the loader's TranslationAudit. A finding is a place where a mod and the
layer do not meet (a hook the layer never calls, a field nobody updates, a call into a stub); it is a lead, not a verdict.
Rows are counted per distinct MOD (the same mod from two sources counts once), ranked by mods, then sites. Columns: kind, member, mods,
sites, example mods, example sites. The same member in several kinds stays separate: the kind says what to do about it.
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import argparse, collections, json, pathlib, re, sys
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import leave_out  # noqa: E402

ALLOWLIST = pathlib.Path(__file__).resolve().parents[2] / "loader/src/main/resources/legacyconnector/audit-allowlist.tsv"


def load_allowlist(path=ALLOWLIST):
    """The loader's allowlist (kind, pattern with *, reason): lets a worklist be re-filtered with newer entries without translating again."""
    out = []
    if path and pathlib.Path(path).exists():
        for line in pathlib.Path(path).read_text(encoding="utf-8").splitlines():
            p = line.split("\t", 2)
            if len(p) == 3 and p[2].strip() and not line.startswith("#"):
                out.append((p[0], re.compile(".*".join(re.escape(x) for x in p[1].split("*")), re.S)))
    return out

KIND_ORDER = ["override-removed-method", "soft-link-hot", "mixin-dropped", "event-never-posted", "facade-stub", "soft-link", "mixin-neutralised", "data-not-converted",
              "override-never-called", "field-read-never-updated", "vfield-read-never-updated", "vfield-read-constant", "vfield-write-dropped",
              "field-write-never-read", "call-to-stub", "reflection-unresolved", "reflection-phantom-field", "override-era-uncalled", "call-to-constant-stub", "override-shim-only", "field-write-self-read"]


def select(records, mc=""):
    """One record with an audit per mod and version: [(mod name, record)]."""
    seen, mods = set(), []
    for r in records:
        if "audit" not in r or not r.get("mods"):
            continue
        if mc and r.get("mc") != mc:
            continue
        m = r["mods"][0]
        key = ((m.get("name") or m["id"]).strip().lower(), (m.get("version") or "").strip(), r.get("mc"))
        if key in seen:
            continue
        seen.add(key)
        mods.append((m.get("name") or m["id"], r))
    return mods


def load(paths, mc=""):
    return select([r for p in paths for r in json.loads(pathlib.Path(p).read_text(encoding="utf-8"))], mc)


def write_worklist(records, mc, directory, top=150):
    """Writes <directory>/audit-worklist-<mc>.tsv from a probe's records; returns (path, mods), or None when no record was audited."""
    listed = leave_out.load()
    mods = [(n, r) for n, r in select(records, mc) if not leave_out.is_out(n, listed=listed)]
    if not mods:
        return None
    path = pathlib.Path(directory) / f"audit-worklist-{mc.replace(' ', '-')}.tsv"
    write_tsv(rank(mods), path, top)
    return path, len(mods)


def rank(mods, kinds=None):
    """-> [(kind, member, [mod names], sites, [example sites])] sorted by mods, sites."""
    agg = collections.defaultdict(lambda: [set(), 0, []])
    allow = load_allowlist()
    for name, r in mods:
        for kind, items in r["audit"].get("kinds", {}).items():
            if kinds and kind not in kinds:
                continue
            for it in items:
                base = re.sub(r"  \[.*$", "", it["member"])
                if any(k == kind and rx.fullmatch(base) for k, rx in allow):
                    continue
                a = agg[(kind, it["member"])]
                a[0].add(name)
                a[1] += it["sites"]
                if len(a[2]) < 2:
                    a[2].extend(it.get("examples", [])[:1])
    rows = [(k, m, sorted(v[0]), v[1], v[2]) for (k, m), v in agg.items()]
    rows.sort(key=lambda x: (KIND_ORDER.index(x[0]) if x[0] in KIND_ORDER else 99, -len(x[2]), -x[3], x[1]))
    return rows


def per_mod(mods):
    out = []
    for name, r in mods:
        counts = {k: len(v) for k, v in r["audit"].get("kinds", {}).items()}
        out.append((name, r.get("classes", r["audit"].get("classes", 0)), counts))
    return out


def write_tsv(rows, path, top):
    lines = ["kind\tmember\tmods\tsites\texample mods\texample sites"]
    bykind = collections.defaultdict(int)
    for k, m, names, sites, ex in rows:
        if bykind[k] >= top:
            continue
        bykind[k] += 1
        lines.append("\t".join([k, m, str(len(names)), str(sites), ", ".join(names[:3]), ", ".join(ex)]))
    pathlib.Path(path).write_text("\n".join(lines) + "\n", encoding="utf-8")


def markdown(rows, mods, top):
    out = [f"# Translation audit worklist\n", f"{len(mods)} mods audited. Rows are leads from bytecode, not verdicts; see docs/wiki/Diagnostics.md.\n"]
    for kind in KIND_ORDER:
        sel = [r for r in rows if r[0] == kind][:top]
        if not sel:
            continue
        out += [f"## {kind} ({len([r for r in rows if r[0] == kind])} members)\n", "| Member | Mods | Sites | Example mods |", "|---|---:|---:|---|"]
        out += [f"| `{m}` | {len(n)} | {s} | {', '.join(n[:3])} |" for _, m, n, s, _ in sel]
        out.append("")
    return "\n".join(out)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("records", nargs="+")
    ap.add_argument("--mc", default="")
    ap.add_argument("--top", type=int, default=200, help="rows per kind")
    ap.add_argument("--tsv")
    ap.add_argument("--md")
    ap.add_argument("--kind", nargs="*")
    a = ap.parse_args()
    mods = load(a.records, a.mc)
    if not mods:
        sys.exit("no records with an audit (run the probe with a build that has the audit)")
    rows = rank(mods, set(a.kind or []))
    if a.tsv:
        write_tsv(rows, a.tsv, a.top)
        print(f"wrote {a.tsv} ({len(rows)} members)")
    if a.md:
        pathlib.Path(a.md).write_text(markdown(rows, mods, a.top), encoding="utf-8")
        print(f"wrote {a.md}")
    if not a.tsv and not a.md:
        print(markdown(rows, mods, min(a.top, 30)))


if __name__ == "__main__":
    main()
