#!/usr/bin/env python3
"""Ranks what CoremodMissReport found (loader/.../tools/CoremodMissReport.java): by Minecraft class (and method) and by mod.

    rank_misses.py <result.tsv>... [--top N] [--out docs/data/coremod-misses.tsv]

Versions of one mod count once in the first number (the file name up to its first version number), the jars are the second. A line says that a coremod names a class and did not change it: a transformer that only
compares names, or that leaves a class alone when another mod is absent, is listed too, so read the coremod before calling a line a defect.
"""
import argparse, collections, re, sys


def mod(name):
    name = re.sub(r"\.jar$", "", name, flags=re.I)
    name = re.sub(r"^[\[(]?(mc|forge)?[-_ ]?1\.\d+(\.\d+)?[\])]?[-_ ]*", "", name.lstrip("!+ "), flags=re.I) or name
    cut = re.split(r"[-_ \[(]*(?:mc|v|r|forge[-_ ]?)?\d+(?:\.\d+|\.x)+|[-_ ]v?\d", name, maxsplit=1, flags=re.I)[0]
    return (re.sub(r"[-_ ](forge|mc|universal|client|all)$", "", cut, flags=re.I).strip("-_ ") or name).lower()


def main():
    p = argparse.ArgumentParser()
    p.add_argument("results", nargs="+")
    p.add_argument("--top", type=int, default=25)
    p.add_argument("--out")
    a = p.parse_args()
    rows, jars, done = collections.defaultdict(set), collections.defaultdict(set), {}
    said = collections.defaultdict(set)
    for path in a.results:
        lines = [l.rstrip("\n").split("\t") for l in open(path, encoding="utf8")]
        version = {l[1]: l[2] for l in lines if l[0] == "jar"}
        for l in lines:
            mc = version.get(l[1], "?")
            jars[mc, mod(l[1])].add(l[1])
            if l[0] == "jar":
                done[l[1]] = (int(l[3]), int(l[4]))
            elif l[0] == "load":
                rows[mc, "load", re.sub(r"\S+\.jar\S*", "<jar>", l[2])[:160], ""].add(l[1])
            elif l[0] == "miss":
                rows[mc, "miss", l[2], ""].add(l[1])
            elif l[0] == "part":
                rows[mc, "part", l[2], l[3]].add(l[1])
            elif l[0] == "throw":
                rows[mc, "throw", l[2], l[3][:160]].add(l[1])
            elif l[0] == "log":
                said[mc, l[1], re.sub(re.escape(l[2].rsplit("/", 1)[-1]) + r"|\b\d+\b", "*", l[3])[:160]].add(l[2])
    for (mc, who, line), classes in said.items():
        rows[mc, "log", min(classes) + (" and %d more" % (len(classes) - 1) if len(classes) > 1 else ""), line].add(who)
    ranked = [(k, sorted({mod(j) for j in files}), len(files)) for k, files in rows.items()]
    ranked.sort(key=lambda e: (e[0][0], e[0][1], -len(e[1]), -e[2], e[0]))
    if a.out:
        with open(a.out, "w", encoding="utf8", newline="\n") as f:
            f.write("# mc\tkind\tclass or transformer\tmethod or reason\tmods\tjars\twhich (tools/dev/coremod-hooks/rank_misses.py)\n")
            for k, mods, files in ranked:
                f.write("\t".join(k) + "\t%d\t%d\t%s\n" % (len(mods), files, ", ".join(mods)))
    for mc in sorted({k[0] for k in jars}):
        with_transformers = [j for m, names in jars.items() if m[0] == mc for j in names if done.get(j, (0, 0))[0]]
        print("== %s: %d jars, %d mods, %d jars with transformers, %d of those change a class" % (mc, sum(len(n) for m, n in jars.items() if m[0] == mc),
              sum(1 for m in jars if m[0] == mc), len(with_transformers), sum(1 for j in with_transformers if done[j][1])))
        for kind in ("load", "throw", "miss", "part", "log"):
            of = [(k, m, n) for k, m, n in ranked if k[0] == mc and k[1] == kind]
            print("-- %s: %d" % (kind, len(of)))
            for k, mods, files in of[:a.top]:
                print("%4d mods %3d jars  %s %s  [%s]" % (len(mods), files, k[2], k[3], ", ".join(mods[:6])))


if __name__ == "__main__":
    sys.exit(main())
