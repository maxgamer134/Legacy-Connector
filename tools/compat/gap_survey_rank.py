#!/usr/bin/env python3
"""Ranks the unresolved symbols of one or more translated gap surveys (`./gradlew gap1165|gap1182|gap1192|gap1201 -Pgap.translate=true`, the
`<report>.detail.tsv` beside the report: jar TAB kind TAB symbol). Needs no corpus index (gap1201_rank.py does, for 1.20.1 corpus runs).

Each sample is one detail file, given as LABEL=path (or a path; the label is then the file name). Several samples give one jar column each, so one
table answers "ATM 6 / Modrinth" at once, as on docs/wiki/Legacy-1.16.5-Estimate.md.

Prints markdown:
- summary per sample: distinct unresolved Minecraft/Forge/layer symbols (jar x symbol), jars blocked by them, of which the missing symbols sit in one,
  at most 3 and at most 10 owner classes; Fabric intermediary references left out (multi-loader jars, see link_rate_1192.py);
- areas (rendering and client, Forge API, world generation, level and server, other Minecraft, the layer's own stand-ins): jars and distinct symbols;
- top owner classes by jars (a missing class, or any missing member of it);
- top symbols by jars;
- the owner classes that alone block jars (every missing symbol of the jar is in that class): fixing that one class makes the jar link.

usage: gap_survey_rank.py [--top 40] [--exclude FILE] [--json] [LABEL=]detail.tsv ...
  --exclude FILE  jar names (one per line, '#' comments) left out, e.g. jars no stage can take (Scorge-based)"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import argparse
import collections
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import link_rate_1192 as lr

AREAS = [
    ("Layer stand-ins and facades", ("legacyconnector/", "org/kylebeep/")),
    ("Rendering and client", ("net/minecraft/client/", "com/mojang/blaze3d/", "com/mojang/math/", "com/mojang/realmsclient/",
                              "net/neoforged/neoforge/client/", "net/minecraftforge/client/")),
    ("World generation", ("net/minecraft/world/level/levelgen/", "net/minecraft/world/level/biome/", "net/minecraft/data/worldgen/",
                          "net/minecraft/world/level/chunk/ChunkGenerator", "net/minecraft/world/level/newbiome/", "net/minecraft/world/level/dimension/")),
    ("Forge API", ("net/minecraftforge/", "net/neoforged/", "cpw/mods/")),
    ("Level, chunk and server", ("net/minecraft/world/level/", "net/minecraft/server/")),
    ("Other Minecraft", ("net/minecraft/", "com/mojang/", "org/spongepowered/")),
]
AREA_ORDER = [a for a, _ in AREAS]


def area(owner):
    for name, prefixes in AREAS:
        if owner.startswith(prefixes):
            return name
    return None


def load(path, exclude=frozenset()):
    """jar -> set of (kind, symbol) that block linking (Minecraft/Forge/layer), plus the intermediary count and all jars with code."""
    blocking = collections.defaultdict(set)
    jars = set()
    inter = collections.defaultdict(set)
    with open(path, encoding="utf-8") as f:
        for l in f:
            l = l.rstrip("\n")
            if not l:
                continue
            jar, kind, sym = l.split("\t", 2)
            if jar in exclude:
                continue
            jars.add(jar)
            if kind == "refs":
                continue
            c = lr.classify(sym)
            if c == "intermediary":
                inter[jar].add(sym)
            elif c in ("mc", "layer"):
                blocking[jar].add((kind, sym))
    return jars, blocking, inter


def owner_of(kind, sym):
    return sym.lstrip("L[").rstrip(";") if kind == "class" else lr.owner(sym)


def analyse(jars, blocking, inter):
    sym_jars = collections.defaultdict(set)
    own_jars = collections.defaultdict(set)
    area_jars = collections.defaultdict(set)
    area_syms = collections.defaultdict(set)
    owners_per_jar = {}
    for jar, syms in blocking.items():
        owners = set()
        for kind, sym in syms:
            o = owner_of(kind, sym)
            owners.add(o)
            sym_jars[(kind, sym)].add(jar)
            own_jars[o].add(jar)
            a = area(o) or "Other Minecraft"
            area_jars[a].add(jar)
            area_syms[a].add(sym)
        owners_per_jar[jar] = owners
    blocked = [j for j in owners_per_jar if owners_per_jar[j]]
    sole = collections.defaultdict(set)
    for j in blocked:
        if len(owners_per_jar[j]) == 1:
            sole[next(iter(owners_per_jar[j]))].add(j)
    return {
        "jars": len(jars),
        "distinct": len(sym_jars),
        "occurrences": sum(len(v) for v in blocking.values()),
        "blocked": len(blocked),
        "owners1": sum(1 for j in blocked if len(owners_per_jar[j]) <= 1),
        "owners3": sum(1 for j in blocked if len(owners_per_jar[j]) <= 3),
        "owners10": sum(1 for j in blocked if len(owners_per_jar[j]) <= 10),
        "intermediaryJars": len(inter),
        "intermediarySymbols": len(set().union(*inter.values())) if inter else 0,
        "symJars": sym_jars, "ownJars": own_jars, "areaJars": area_jars, "areaSyms": area_syms, "sole": sole,
    }


def label_path(arg):
    if "=" in arg and not os.path.exists(arg):
        lab, p = arg.split("=", 1)
        return lab, p
    return os.path.basename(arg), arg


def render(samples, top):
    labels = [lab for lab, _ in samples]
    res = [r for _, r in samples]
    cols = " / ".join(labels)
    out = []
    w = out.append
    w("## Summary\n")
    w("| | " + " | ".join(labels) + " |")
    w("|---|" + "---|" * len(labels))
    rows = [("Jars with code", "jars"), ("Distinct unresolved Minecraft/Forge/layer symbols", "distinct"), ("Jar x symbol", "occurrences"),
            ("Jars blocked by them", "blocked"), ("... missing symbols in one owner class", "owners1"), ("... in at most 3 owner classes", "owners3"),
            ("... in at most 10 owner classes", "owners10"), ("Jars with Fabric intermediary references (left out)", "intermediaryJars"),
            ("Fabric intermediary symbols (left out)", "intermediarySymbols")]
    for title, key in rows:
        w(f"| {title} | " + " | ".join(str(r[key]) for r in res) + " |")
    w("")
    w(f"## Areas (jars / distinct symbols; columns {cols})\n")
    w("| Area | Jars | Distinct symbols |\n|---|---|---|")
    for a in AREA_ORDER:
        if not any(r["areaJars"].get(a) for r in res):
            continue
        w(f"| {a} | " + " / ".join(str(len(r["areaJars"].get(a, ()))) for r in res) + " | "
          + " / ".join(str(len(r["areaSyms"].get(a, ()))) for r in res) + " |")
    w("")

    def ranked(key):
        merged = collections.Counter()
        for r in res:
            for k, js in r[key].items():
                merged[k] += len(js)
        return sorted(merged, key=lambda k: (-merged[k], str(k)))

    w(f"## Top {top} owner classes (jars that miss the class or a member of it; {cols})\n")
    w("| Jars | Owner class | Area |\n|---|---|---|")
    for o in ranked("ownJars")[:top]:
        w(f"| " + " / ".join(str(len(r["ownJars"].get(o, ()))) for r in res) + f" | `{o}` | {area(o) or 'Other Minecraft'} |")
    w("")
    w(f"## Top {top} symbols ({cols})\n")
    w("| Jars | Kind | Symbol |\n|---|---|---|")
    for k in ranked("symJars")[:top]:
        w(f"| " + " / ".join(str(len(r["symJars"].get(k, ()))) for r in res) + f" | {k[0]} | `{k[1]}` |")
    w("")
    w(f"## Owner classes that alone block jars (fixing the class makes the jar link; {cols})\n")
    w("| Jars | Owner class | Jars (first sample that has any) |\n|---|---|---|")
    for o in ranked("sole")[:top]:
        names = next((sorted(r["sole"][o]) for r in res if r["sole"].get(o)), [])
        shown = ", ".join(names[:6]) + (", ..." if len(names) > 6 else "")
        w(f"| " + " / ".join(str(len(r["sole"].get(o, ()))) for r in res) + f" | `{o}` | {shown} |")
    w("")
    return "\n".join(out)


def to_json(samples, top):
    out = {}
    for lab, r in samples:
        out[lab] = {k: v for k, v in r.items() if not isinstance(v, dict)}
        out[lab]["areas"] = {a: {"jars": len(r["areaJars"].get(a, ())), "symbols": len(r["areaSyms"].get(a, ()))} for a in AREA_ORDER}
        out[lab]["topOwners"] = [[o, len(js)] for o, js in sorted(r["ownJars"].items(), key=lambda kv: (-len(kv[1]), kv[0]))[:top]]
        out[lab]["soleOwners"] = [[o, sorted(js)] for o, js in sorted(r["sole"].items(), key=lambda kv: (-len(kv[1]), kv[0]))[:top]]
    return json.dumps(out, indent=1)


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("detail", nargs="+", help="[LABEL=]path/to/report.txt.detail.tsv")
    ap.add_argument("--top", type=int, default=40)
    ap.add_argument("--exclude", help="file of jar names to leave out")
    ap.add_argument("--json", action="store_true")
    a = ap.parse_args(argv)
    exclude = set()
    if a.exclude:
        with open(a.exclude, encoding="utf-8") as f:
            exclude = {l.strip() for l in f if l.strip() and not l.startswith("#")}
    samples = []
    for arg in a.detail:
        lab, p = label_path(arg)
        samples.append((lab, analyse(*load(p, exclude))))
    print(to_json(samples, a.top) if a.json else render(samples, a.top))


if __name__ == "__main__":
    sys.exit(main())
