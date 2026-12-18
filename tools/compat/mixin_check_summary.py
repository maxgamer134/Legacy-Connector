#!/usr/bin/env python3
"""Summary of one or more `./gradlew mixinCheck` reports (Mixin1201Triage over translated jars): the machine-readable @JAR / @MISS lines at the end.

Per sample (LABEL=report or a report path): jars with mixins, mixin classes, member checks, unresolved names (injections, accessors, invokers, shadows,
@At targets, missing target classes), how many of them the jar's refmap would resolve, the transformer's own drops, and the jars with at least one
unresolved name. Then the most frequent unresolved owners/members and the jars with the most unresolved names.

usage: mixin_check_summary.py [--top 25] [--json] [LABEL=]report.txt ..."""
import argparse
import collections
import json
import os
import sys


def load(path):
    jars, misses = {}, []
    with open(path, encoding="utf-8") as f:
        for l in f:
            p = l.rstrip("\n").split("\t")
            if p[0] == "@JAR" and len(p) >= 10:
                jars[p[1]] = dict(zip(("mixins", "checks", "unresolved", "refmap", "classesMissing", "droppedInjections", "droppedAt", "droppedClasses"),
                                      map(int, p[2:10])))
            elif p[0] == "@MISS" and len(p) >= 5:
                misses.append((p[1], p[2], p[3], p[4] == "true", p[5] if len(p) > 5 else ""))
    return jars, misses


def summarise(jars, misses):
    tot = collections.Counter()
    for j in jars.values():
        tot.update(j)
    with_mixins = [n for n, j in jars.items() if j["mixins"] > 0]
    kinds = collections.Counter(m[1] for m in misses)
    owners = collections.Counter()
    owner_jars = collections.defaultdict(set)
    for jar, kind, key, *_ in misses:
        owners[(kind, key)] += 1
        owner_jars[(kind, key)].add(jar)
    unresolved_jars = [n for n in with_mixins if jars[n]["unresolved"] + jars[n]["classesMissing"] > 0]
    only_refmap = [n for n in unresolved_jars
                   if all(m[3] for m in misses if m[0] == n) and jars[n]["classesMissing"] == 0]
    mcp_jars = {m[0] for m in misses if m[4] == "resolves"}
    return {
        "jars": len(jars), "jarsWithMixins": len(with_mixins), "mixinClasses": tot["mixins"], "checks": tot["checks"],
        "unresolved": sum(1 for _ in misses), "refmapResolvable": sum(1 for m in misses if m[3]),
        "droppedInjections": tot["droppedInjections"], "droppedAt": tot["droppedAt"], "droppedClasses": tot["droppedClasses"],
        "jarsWithDrops": sum(1 for j in jars.values() if j["droppedInjections"] + j["droppedAt"] + j["droppedClasses"] > 0),
        "mcpResolves": sum(1 for m in misses if m[4] == "resolves"), "mcpLeft": sum(1 for m in misses if m[4] == "left"),
        "mcpJars": len(mcp_jars),
        "jarsOnlyMcp": sum(1 for n in unresolved_jars if all(m[4] == "resolves" for m in misses if m[0] == n)),
        "jarsUnresolved": len(unresolved_jars), "jarsOnlyRefmap": len(only_refmap), "jarsClean": len(with_mixins) - len(unresolved_jars),
        "byKind": dict(kinds.most_common()),
        "_owners": owner_jars, "_jars": jars,
    }


def label_path(arg):
    if "=" in arg and not os.path.exists(arg):
        return tuple(arg.split("=", 1))
    return os.path.basename(arg), arg


def render(samples, top):
    labels = [l for l, _ in samples]
    out = ["## Mixin target check (translated jars)\n", "| | " + " | ".join(labels) + " |", "|---|" + "---|" * len(labels)]
    for title, key in [("Jars with mixin configs or transformer drops", "jars"), ("Jars with mixin configs", "jarsWithMixins"), ("Mixin classes checked (left after the transformer)", "mixinClasses"),
                       ("Names checked (injections, accessors, invokers, shadows, @At)", "checks"), ("Unresolved in 1.21.1", "unresolved"),
                       ("... of which the jar's refmap would resolve", "refmapResolvable"),
                       ("... MCP class names the translation left, resolved by the 1.16.5 name step", "mcpResolves"),
                       ("... MCP class names left that stay unresolved after the name step", "mcpLeft"), ("Jars with every mixin name resolved", "jarsClean"),
                       ("Jars with an unresolved name", "jarsUnresolved"), ("... only names the refmap would resolve", "jarsOnlyRefmap"),
                       ("... only MCP class names the name step would resolve", "jarsOnlyMcp"),
                       ("Dropped by the transformer: injections", "droppedInjections"), ("... injection points", "droppedAt"),
                       ("... mixin classes", "droppedClasses"), ("Jars with drops", "jarsWithDrops")]:
        out.append(f"| {title} | " + " | ".join(str(r[key]) for _, r in samples) + " |")
    out.append("")
    for lab, r in samples:
        out.append(f"### {lab}: unresolved by kind\n")
        out.append(", ".join(f"{k} {v}" for k, v in r["byKind"].items()) or "none")
        out.append("")
        out.append(f"Top {top} unresolved names (jars):\n\n| Jars | Kind | Name |\n|---|---|---|")
        for (kind, key), js in sorted(r["_owners"].items(), key=lambda kv: (-len(kv[1]), kv[0]))[:top]:
            out.append(f"| {len(js)} | {kind} | `{key}` |")
        out.append("")
        worst = sorted(r["_jars"].items(), key=lambda kv: -(kv[1]["unresolved"] + kv[1]["classesMissing"]))[:top]
        out.append(f"Jars with the most unresolved names:\n\n| Jar | Mixins | Checked | Unresolved | Refmap would resolve | Dropped (inj / @At / class) |\n|---|---|---|---|---|---|")
        for n, j in worst:
            if j["unresolved"] + j["classesMissing"] == 0:
                break
            out.append(f"| {n} | {j['mixins']} | {j['checks']} | {j['unresolved'] + j['classesMissing']} | {j['refmap']} | "
                       f"{j['droppedInjections']} / {j['droppedAt']} / {j['droppedClasses']} |")
        out.append("")
    return "\n".join(out)


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("report", nargs="+")
    ap.add_argument("--top", type=int, default=25)
    ap.add_argument("--json", action="store_true")
    a = ap.parse_args(argv)
    samples = [(lab, summarise(*load(p))) for lab, p in map(label_path, a.report)]
    if a.json:
        print(json.dumps({lab: {k: v for k, v in r.items() if not k.startswith("_")} for lab, r in samples}, indent=1))
    else:
        print(render(samples, a.top))


if __name__ == "__main__":
    sys.exit(main())
