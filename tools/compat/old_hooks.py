#!/usr/bin/env python3
"""Methods of Block, Item, TileEntity and Entity subclasses that older mods override with a shape the 1.12.2 shim does not have
and no forward bridge (forward/<version>/bridge-methods.tsv) gives them: they are never called. No game; needs compiled classes.

usage: old_hooks.py <mc: 1.8.9|1.9.4|1.10.2|1.11.2> <jar-dir> [--gradle-cache ~/.gradle] [--top 80]

A method is listed when the name has an SRG id or another shape in the shim (a vanilla method that changed), or when at least
three jars declare it directly on such a class (a removed Forge hook; fewer is usually a mod's own method). Counts: classes, jars.
"""
import argparse, collections, csv, io, pathlib, re, sys, zipfile
import forward_delta as fd

ROOT = pathlib.Path(__file__).resolve().parents[2]
FORWARD = ROOT / "loader/src/main/resources/legacyconnector/forward"
PREFIX = "legacyconnector/v1_12_2/"
ROOTS = ("net/minecraft/block/Block", "net/minecraft/item/Item", "net/minecraft/tileentity/TileEntity", "net/minecraft/entity/Entity")
# LegacyVersion.forwardTableIds of each version
TABLES = {"1.11.2": ["1.11.2"], "1.10.2": ["1.11.2", "1.9-1.10", "1.10.2"], "1.9.4": ["1.11.2", "1.9-1.10", "1.10.2", "1.9.4"],
          "1.8.9": ["1.11.2", "1.10.2", "1.9-1.10", "1.9.4", "1.8.9"]}
MCP = {"1.8.9": "22-1.8.9", "1.9.4": "26-1.9.4", "1.10.2": "29-1.10.2", "1.11.2": "32-1.11"}


def rows(table, name):
    f = FORWARD / table / name
    if f.exists():
        for line in f.read_text(encoding="utf-8").splitlines():
            if line and not line.startswith("#"):
                yield line.split("\t")


def unshim(s):
    return s.replace(PREFIX, "")


def load_shim():
    supers, methods = {}, collections.defaultdict(set)
    for line in (fd.SHIM / "hierarchy.txt").read_text(encoding="utf-8").splitlines():
        p = line.split()
        if len(p) >= 2:
            supers[p[0]] = [p[1]] + ([] if len(p) < 4 or p[2] == "-" else p[2].split(","))
    classes = ROOT / "build/classes/java/widened"
    files = list((classes / PREFIX).rglob("*.class"))
    if not files:
        sys.exit("compile first (no classes under " + str(classes) + ")")
    for f in files:
        this, sup, ifs, _, declared = fd.parse_class(f.read_bytes())
        this = unshim(this)
        supers[this] = [unshim(sup)] + [unshim(i) for i in ifs]
        for name, desc, acc in declared:
            if not acc & 0x0008:
                methods[this].add((name, unshim(desc)))
    return supers, methods


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("mc", choices=sorted(TABLES))
    ap.add_argument("jar_dir")
    ap.add_argument("--gradle-cache", default=str(pathlib.Path.home() / ".gradle"))
    ap.add_argument("--top", type=int, default=80)
    a = ap.parse_args()

    def mcp(ver):
        found = list(pathlib.Path(a.gradle_cache).glob(f"legacyconnector-downloads/*/mcp_stable-{ver}.zip"))
        if not found:
            sys.exit("no mcp_stable " + ver + " stored (./gradlew :loader:fetchPinnedDownloads)")
        return fd.load_names(found[0])

    names = mcp(MCP[a.mc])
    names.update(mcp("39-1.12"))
    supers, smethods = load_shim()
    classes, renamed, bridged = {}, {}, set()
    for t in TABLES[a.mc]:
        for r in rows(t, "class-renames.tsv"):
            classes[r[0]] = r[1]
        for name in ("member-renames.tsv", "member-manual.tsv"):
            for r in rows(t, name):
                if r[0] == "M" and len(r) >= 5:
                    renamed[(r[1], r[2], r[3])] = r[4]
        for r in rows(t, "bridge-methods.tsv"):
            bridged.add((r[0], r[1], r[2]))

    def cls(c):
        return classes.get(c, c)

    def desc(d):
        return re.sub(r"L([^;]+);", lambda m: "L" + cls(m.group(1)) + ";", d)

    def chain(c):
        out, todo, seen = [], [c], set()
        while todo:
            x = todo.pop(0)
            if x not in seen:
                seen.add(x)
                out.append(x)
                todo.extend(supers.get(x, []))
        return out

    mod, jar_of = {}, {}
    jars = sorted(pathlib.Path(a.jar_dir).glob("*.jar"))
    for jar in jars:
        try:
            z = zipfile.ZipFile(jar)
            entries = [n for n in z.namelist() if n.endswith(".class") and not n.startswith("META-INF/")]
        except Exception:
            continue
        for n in entries:
            try:
                p = fd.parse_class(z.read(n))
            except Exception:
                p = None
            if p and p[0] not in mod and not p[0].startswith(fd.PREFIXES):
                mod[p[0]] = p
                jar_of[p[0]] = jar.name

    hits = collections.defaultdict(lambda: (set(), set(), set()))  # key -> classes, jars, kinds
    def faces(c, out):
        """Methods the interfaces of c demand, the mods' own and the shim's: declaring those is not an override of a lost hook."""
        if c in mod:
            _, _, ifs, _, declared = mod[c]
            for i in ifs:
                if i in mod:
                    out.update((names.get(n, n), desc(d)) for n, d, _ in mod[i][4])
                    faces(i, out)
                else:
                    for x in chain(cls(i)):
                        out.update(smethods.get(x, set()))

    for this, (_, sup, _, _, declared) in mod.items():
        own = set()
        faces(this, own)
        seen = set()
        while sup in mod and sup not in seen:
            seen.add(sup)
            faces(sup, own)
            sup = mod[sup][1]
        up = chain(cls(sup))
        root = next((r for r in ROOTS if r in up), None)
        if root is None:
            continue
        have = set().union(*(smethods.get(c, set()) for c in up))
        shim_names = {n for n, _ in have}
        def reached(name, d):
            new, nd = names.get(name, name), desc(d)
            for c in up:
                new = renamed.get((c, new, nd), new)
            return (new, nd) in have or (new, nd) in own or any((c, new, nd) in bridged or (c, name, nd) in bridged for c in up)

        # a covariant override: the compiler's bridge method carries the parent's return type, and that one is reached
        covariant = {(n, d.split(")")[0]) for n, d, acc in declared if acc & 0x0040 and reached(n, d)}
        for name, d, acc in declared:
            if (name, d.split(")")[0]) in covariant or acc & (0x0008 | 0x0002 | 0x0040 | 0x1000) or name.startswith("<"):
                continue
            if reached(name, d):
                continue
            new, nd = names.get(name, name), desc(d)
            for c in up:
                new = renamed.get((c, new, nd), new)
            h = hits[(root, new, nd)]
            h[0].add(this)
            h[1].add(jar_of[this])
            h[2].add("srg" if name.startswith("func_") else "shape" if new in shim_names else "name")

    ranked = sorted((k for k, v in hits.items() if v[2] != {"name"} or len(v[1]) >= 3), key=lambda k: (-len(hits[k][0]), k))
    print(f"# {a.mc}: {len(jars)} jars, {len(mod)} classes, {len(ranked)} unbridged methods")
    for k in ranked[:a.top]:
        v = hits[k]
        short = re.sub(r"L(?:[^;/]+/)*([^;/]+);", r"\1,", k[2])
        print(f"{len(v[0])}\t{len(v[1])}\t{'/'.join(sorted(v[2]))}\t{k[0].rsplit('/', 1)[1]}.{k[1]}{short}\t{k[2]}")


if __name__ == "__main__":
    main()
