#!/usr/bin/env python3
"""Renamed methods whose old overrides nothing calls: a mc-calls.tsv (helper "=") or mc-members.tsv row renames a method a mod can override, and no
mc-bridges.tsv or mc-overrides.tsv row carries the override over. Such a row renames the mod's calls only: the override links, loads and is never asked
(1.19.2's Entity.wasKilled, a mod boat's getBoatType).

usage: renamed_overrides.py [--new] [--update] [--jars DIR... --mappings loader.jar]      (offline: the forward tables and their 1.21.1 indexes)

Without --jars every candidate row is listed (most are methods no mod overrides). --new lists those not in renamed-overrides.txt, the reviewed list;
--update writes it. With --jars only the candidates a class of those jars declares are listed, with up to three of them (--mappings: a jar that holds
legacyconnector/mappings/<version>/srg-mojang.tsv, the built loader; the jars' Minecraft version is the folder they lie in).

A listed row needs a bridge when the game calls the method and mods override it. check_forward_tables.py prints the --new rows (a listing, no failure).
"""
import argparse, collections, gzip, io, json, pathlib, re, struct, sys, zipfile

ROOT = pathlib.Path(__file__).resolve().parents[2]
FWD = ROOT / "loader/src/main/resources/legacyconnector/forward"
KNOWN = pathlib.Path(__file__).resolve().parent / "renamed-overrides.txt"
STAGES = ("1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1")


def rows(path):
    if not path.exists():
        return []
    return [l.strip().split("\t") for l in path.read_text(encoding="utf-8").splitlines() if l.strip() and not l.startswith("#")]


def rename_desc(desc, classes):
    return re.sub(r"L([^;]+);", lambda m: "L" + classes.get(m.group(1), m.group(1)) + ";", desc)


class Game:
    """The 1.21.1 classes of the loader's indexes: super types, overridable and declared methods."""

    def __init__(self, supers, methods, closed):
        self.supers, self.methods, self.closed = supers, methods, closed   # {class: [super types]}, {class: {name+desc}}, {(class, name+desc)} no override

    @classmethod
    def load(cls, folder=FWD / "1.20.1"):
        def lines(name):
            p = folder / name
            if not p.exists():
                return []
            with gzip.open(p, "rt", encoding="utf-8") as f:
                return [l.rstrip("\n").split("\t") for l in f]
        supers, methods, closed = {}, collections.defaultdict(set), set()
        for q in lines("mc-hierarchy.tsv.gz"):
            supers[q[0]] = ([q[1]] if len(q) > 1 and q[1] else []) + (q[2].split(",") if len(q) > 2 and q[2] else [])
        for q in lines("mc-members.index.gz"):
            methods[q[0]].update(m for part in q[1:] for m in part.split(" ") if "(" in m)
        for name in ("mc-static.index.gz", "mc-private.index.gz"):
            for q in lines(name):
                closed.update((q[0], m.split("#")[0]) for part in q[1:] for m in part.split(" ") if "(" in m)
        closed.update((q[0], q[1]) for q in lines("mc-final-methods.txt.gz"))
        return cls(supers, methods, closed)

    def chain(self, name):
        """The class and every super type of it, nearest first."""
        out, todo = [], [name]
        while todo:
            c = todo.pop(0)
            if c not in out:
                out.append(c)
                todo += self.supers.get(c, [])
        return out


def tables(fwd=FWD, stages=STAGES):
    """(rename rows [(owner, old, desc or "*", new, "stage/table")], covered {old name: [(owner, desc)]}), owners and descriptors in host names."""
    classes = {}
    for s in stages:
        for f in rows(fwd / s / "mc-classes.tsv"):
            if len(f) > 1:
                classes[f[0]] = f[1]
    for old in list(classes):   # a row of a later stage renames the earlier stage's target again
        seen = {old}
        while classes[old] in classes and classes[old] not in seen:
            seen.add(classes[old])
            classes[old] = classes[classes[old]]
    renames, covered = [], collections.defaultdict(list)
    for s in stages:
        for f in rows(fwd / s / "mc-calls.tsv"):
            # "=" with another name and no other descriptor: the same method under a new name
            if len(f) >= 5 and f[3] == "=" and f[4] not in ("-", f[1]) and f[1][0] not in "<$" and "@" not in f[2] and (len(f) < 6 or f[5] in ("-", f[2])):
                renames.append((classes.get(f[0], f[0]), f[1], rename_desc(f[2], classes), f[4], s + "/mc-calls.tsv"))
        for f in rows(fwd / s / "mc-members.tsv"):
            if len(f) >= 4 and f[1] != f[3] and f[1][0] not in "<$" and (f[2] == "*" or f[2].startswith("(")):
                renames.append((classes.get(f[0], f[0]), f[1], rename_desc(f[2], classes), f[3], s + "/mc-members.tsv"))
        for name in ("mc-bridges.tsv", "mc-overrides.tsv"):
            for f in rows(fwd / s / name):
                if len(f) >= 3:
                    covered[f[1]].append((classes.get(f[0], f[0]), rename_desc(f[2], classes)))
    return renames, covered


def candidates(renames, covered, game):
    """[(owner, old, desc, new, table)] of the renames whose old override would be lost, one per owner, old name and descriptor."""
    out = {}
    for owner, old, desc, new, table in renames:
        chain = game.chain(owner)
        # the declaring class of the new method decides whether a mod can override it
        found = {}
        for c in chain:
            for m in game.methods.get(c, ()):
                if m.startswith(new + "(") and (desc == "*" or m == new + desc):
                    found.setdefault(m[len(new):], c)
        for d, declaring in found.items():
            if (declaring, new + d) in game.closed or any(old + d in game.methods.get(c, ()) for c in chain):
                continue
            if any(o in chain and cd == d for o, cd in covered.get(old, ())):
                continue
            out.setdefault((owner, old, d), (owner, old, d, new, table))
    return [out[k] for k in sorted(out)]


def key(c):
    return "\t".join(c[:4])


def known(path=KNOWN):
    return {l for l in path.read_text(encoding="utf-8").splitlines() if l and not l.startswith("#")} if path.exists() else set()


def parse_class(b):
    """(name, [super types], [(name, desc) of the methods a subclass-style override could be: not static, private or synthetic])."""
    count, p, i = struct.unpack(">H", b[8:10])[0], 10, 1
    pool = [None] * count
    while i < count:
        t = b[p]
        if t == 1:
            n = struct.unpack(">H", b[p + 1:p + 3])[0]
            pool[i] = b[p + 3:p + 3 + n].decode("utf-8", "replace")
            p += 3 + n
        elif t in (5, 6):
            p += 9
            i += 1
        elif t in (7, 8, 16, 19, 20):
            pool[i] = struct.unpack(">H", b[p + 1:p + 3])[0]
            p += 3
        elif t in (3, 4, 9, 10, 11, 12, 17, 18):
            p += 5
        elif t == 15:
            p += 4
        else:
            raise ValueError("unknown constant %d" % t)
        i += 1

    def u2():
        nonlocal p
        p += 2
        return struct.unpack(">H", b[p - 2:p])[0]
    u2()
    this = pool[pool[u2()]]
    sup = u2()
    supers = [pool[pool[sup]]] if sup else []
    supers += [pool[pool[u2()]] for _ in range(u2())]
    methods = []
    for kind in (0, 1):
        for _ in range(u2()):
            access, name, desc, attributes = u2(), u2(), u2(), u2()
            for _ in range(attributes):
                u2()
                p += 4 + struct.unpack(">I", b[p:p + 4])[0]
            if kind and not access & 0x100A and not pool[name].startswith("<"):
                methods.append((pool[name], pool[desc]))
    return this, supers, methods


def srg_names(mappings, version):
    names = {}
    if mappings:
        with zipfile.ZipFile(mappings) as z:
            entry = "legacyconnector/mappings/%s/srg-mojang.tsv" % version
            if entry in z.namelist():
                for line in z.read(entry).decode("utf-8").splitlines():
                    p = line.split("\t")
                    for i, x in enumerate(p[:-1]):
                        if x.startswith(("m_", "func_")):
                            names[x] = p[i + 1]
    return names


def overriding(found, jars, game, mappings, classes_of=tables):
    """{candidate key: ["jar: class", ...]} of the candidates a class of the jars declares below the row's owner."""
    by_name = collections.defaultdict(list)
    for c in found:
        by_name[(c[1], c[2])].append(c)
    out = collections.defaultdict(list)
    for jar in jars:
        version = jar.parent.name if jar.parent.name in STAGES else "1.20.1"
        srg, mod = srg_names(mappings, version), {}

        def walk(z, depth=0):
            for n in z.namelist():
                if n.endswith(".class") and not n.startswith("META-INF/"):
                    try:
                        name, supers, methods = parse_class(z.read(n))
                    except (ValueError, KeyError, IndexError, TypeError, struct.error):
                        continue
                    mod[name] = (supers, methods)
                elif depth < 2 and n.startswith("META-INF/") and n.endswith(".jar"):
                    walk(zipfile.ZipFile(io.BytesIO(z.read(n))), depth + 1)
        with zipfile.ZipFile(jar) as z:
            walk(z)
        for name, (supers, methods) in mod.items():
            game_supers, todo, seen = set(), list(supers), set()
            while todo:
                s = todo.pop()
                if s in seen:
                    continue
                seen.add(s)
                if s in mod:
                    todo += mod[s][0]
                else:
                    game_supers.update(game.chain(s))
            declared = {(srg.get(m, m), d) for m, d in methods}
            for m, d in declared:
                for c in by_name.get((m, d), ()):
                    if c[0] in game_supers and (c[3], d) not in declared:
                        out[key(c)].append("%s: %s" % (jar.name, name.rsplit("/", 1)[-1]))
    return out


def main(argv):
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--new", action="store_true")
    ap.add_argument("--update", action="store_true")
    ap.add_argument("--jars", nargs="+")
    ap.add_argument("--mappings")
    a = ap.parse_args(argv)
    game = Game.load()
    if not game.methods:
        print("renamed_overrides: no 1.21.1 index under %s" % FWD)
        return 1
    found = candidates(*tables(), game)
    if a.update:
        KNOWN.write_text("# Renamed methods without a bridge that were there when this was last reviewed (renamed_overrides.py --update).\n"
                         + "".join(key(c) + "\n" for c in found), encoding="utf-8", newline="\n")
        print("renamed_overrides: %d rows written" % len(found))
        return 0
    if a.new:
        seen = known()
        found = [c for c in found if key(c) not in seen]
    hits = None
    if a.jars:
        jars = sorted(j for d in a.jars for j in pathlib.Path(d).rglob("*.jar"))
        hits = overriding(found, jars, game, a.mappings)
        found = [c for c in found if key(c) in hits]
    for c in found:
        extra = "  | " + "; ".join(hits[key(c)][:3]) if hits else ""
        print("%s %s%s -> %s  (%s)%s" % (c[0], c[1], c[2], c[3], c[4], extra))
    print("%d renamed method(s) without a bridge%s" % (len(found), " not in the reviewed list" if a.new else ""))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
