#!/usr/bin/env python3
"""Which overridable methods 1.21.1's game classes have that an old version's did not, neither the game's own nor Forge's.

A mod's method of that name and descriptor was the mod's own in the old game; today it would override the new one by accident (a settings list of 1.20.1
with a setHeight(int) of its own, which 1.21.1's list calls). The layer keeps the two apart (loader transform/SelfCallCollisions).

    python tools/dev/gen_new_game_methods.py <folder> <folder with loader/build/generated/srg-mojang*> <joined.tsrg of MCPConfig 1.13.2>

<folder> holds, for every version of VERSIONS and for 1.21.1: jars/<version>.jar and jars/<version>.txt (the client jar and Mojang's mappings, from the
version manifest; 1.13.2 has no mappings), forge/<version>.jar (Forge's universal jar) and patches/<version>.zip (Forge's sources, for patches/minecraft).

Writes loader/src/main/resources/legacyconnector/forward/new-game-methods.tsv.gz: a class, the versions it lacked them in and the methods, tab separated.
A subclass inherits the row of its superclasses; "-name(desc)" takes one back (the old subclass had it). Abstract, final, static and private ones are left out.
Forge's additions to the game's classes are compared by name alone.
"""
import collections
import concurrent.futures
import gzip
import re
import sys
import zipfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from gen_forge_own_names import read_class  # noqa: E402

VERSIONS = ["1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1"]
HOST = "1.21.1"
OUT = Path(__file__).resolve().parents[2] / "loader/src/main/resources/legacyconnector/forward/new-game-methods.tsv.gz"
PRIMITIVES = dict(void="V", int="I", boolean="Z", float="F", double="D", long="J", byte="B", short="S", char="C")
OBJECT = {"toString", "hashCode", "equals", "clone", "finalize"}


def remap(desc, classes):
    return re.sub(r"L([^;]+);", lambda m: "L" + classes.get(m[1], m[1]) + ";", desc)


def names_of(folder, version, generated, tsrg):
    """obfuscated class -> name, (obfuscated class, obfuscated method, obfuscated descriptor) -> name."""
    classes, methods = {}, {}
    if version == "1.13.2":
        table = generated / "srg-mojang-1132/legacyconnector/mappings/1.13.2"
        mojang = dict(l.split("\t")[:2] for l in (table / "mc-classes.tsv").read_text("utf-8").splitlines() if "\t" in l)
        ids = dict(l.split("\t")[:2] for l in (table / "srg-mojang.tsv").read_text("utf-8").splitlines() if "\t" in l)
        for l in Path(tsrg).read_text("utf-8").splitlines():
            p = l.split()
            if not l.startswith("\t"):
                obf = p[0]
                classes[obf] = mojang.get(p[1], p[1])
            elif len(p) == 3:
                methods[obf, p[0], p[1]] = ids.get(p[2], p[2])
        return classes, methods
    obf, pending = None, []
    for l in (folder / f"jars/{version}.txt").read_text("utf-8").splitlines():
        if l.startswith("#"):
            continue
        if not l.startswith(" "):
            name, o = l.rstrip(":").split(" -> ")
            obf = o.replace(".", "/")
            classes[obf] = name.replace(".", "/")
        elif "(" in l:
            left, o = l.split(" -> ")
            left = re.sub(r"^\s*(\d+:\d+:)?", "", left)
            ret, rest = left.split(" ", 1)
            name, params = rest.rstrip(")").split("(")
            pending.append((obf, o, ret, name, params))
    back = {v: k for k, v in classes.items()}

    def desc(t):
        dims = t.count("[]")
        t = t.replace("[]", "")
        return "[" * dims + (PRIMITIVES.get(t) or "L" + back.get(t.replace(".", "/"), t.replace(".", "/")) + ";")
    for obf, o, ret, name, params in pending:
        methods[obf, o, "(" + "".join(desc(p) for p in params.split(",") if p) + ")" + desc(ret)] = name
    return classes, methods


def load(jar):
    with zipfile.ZipFile(jar) as z:
        return [read_class(z.read(e)) for e in z.namelist() if e.endswith(".class")]


def game(folder, version, generated, tsrg):
    """class -> (supers, access, {name+descriptor: access}), in Mojang's names."""
    classes, methods = names_of(folder, version, generated, tsrg)
    out = {}
    for name, sup, itf, access, ms in load(folder / f"jars/{version}.jar"):
        if name not in classes:
            continue
        out[classes[name]] = ([classes.get(s, s) for s in [sup, *itf] if s], access,
                              {methods.get((name, m, d), m) + remap(d, classes): a for m, d, a in ms})
    return out


METHOD = re.compile(r"^\+\s+(?:@\S+\s+)*(?:(?:public|protected|default|final|synchronized|abstract)\s+)*(?:<[^>]+>\s+)?[\w.<>\[\]?, ]+\s(\w+)\s*\(")


def forge(folder, version, generated):
    """class (Mojang's name, the outer one) -> the method names Forge gave it: in its patch, or through an interface of its own."""
    types = {c[0]: c for c in load(folder / f"forge/{version}.jar")}
    simple = collections.defaultdict(list)
    for t in types:
        simple[re.split(r"[/$]", t)[-1]].append(t)
    renames = {}
    table = generated / f"srg-mojang-{version.replace('.', '')}/legacyconnector/mappings/{version}/mc-classes.tsv"
    if table.exists():
        renames = dict(l.split("\t")[:2] for l in table.read_text("utf-8").splitlines() if "\t" in l)
    out = collections.defaultdict(set)
    with zipfile.ZipFile(folder / f"patches/{version}.zip") as z:
        for e in z.namelist():
            m = re.search(r"/patches/minecraft/((?:net|com)/.*)\.java\.patch$", e)
            if not m:
                continue
            names, todo, seen = out[renames.get(m[1], m[1])], [], set()
            for l in z.read(e).decode("utf-8", "replace").splitlines():
                if not l.startswith("+"):
                    continue
                k = METHOD.match(l)
                if k:
                    names.add(k[1])
                if re.search(r"\b(class|interface|implements|extends)\b", l):
                    todo += [t for w in re.findall(r"\w+", l) for t in simple.get(w, ())]
            while todo:
                t = todo.pop()
                if t in types and t not in seen:
                    seen.add(t)
                    todo += [types[t][1], *types[t][2]]
                    names.update(m[0] for m in types[t][4])
    return out


def one(args):
    """class -> what 1.21.1's has and this version's did not, as the difference to what the rows of its superclasses say."""
    folder, version, generated, tsrg = args
    old, host, added = game(folder, version, generated, tsrg), game(folder, HOST, generated, tsrg), forge(folder, version, generated)

    def lineage(types, c):
        out, todo = [], [c]
        while todo:
            t = todo.pop()
            if t in types and t not in out:
                out.append(t)
                todo += types[t][0]
        return out
    new = {}
    for c, (supers, access, _) in host.items():
        if access & 0x10 or c not in old:
            continue
        before, forges = set(), set()
        for t in lineage(old, c):
            before |= old[t][2].keys()
            forges |= added.get(t.split("$")[0], set())
        today, closed = {}, set()
        for t in lineage(host, c):
            for m, a in host[t][2].items():
                if a & 0x10:
                    closed.add(m)
                today.setdefault(m, a)
        # static, private, final, abstract, synthetic (a bridge follows the method it calls)
        new[c] = {m for m, a in today.items() if not a & 0x141A and m not in closed and m not in before
                  and m.split("(")[0] not in forges and m.split("(")[0] not in OBJECT and not m.startswith(("<", "lambda$"))}
    rows = {}
    for c, mine in new.items():
        above = set()
        for t in lineage(host, c)[1:]:
            above |= new.get(t, set())
        rows[c] = sorted(mine - above) + sorted("-" + m for m in above - mine)
    return version, rows


def main(argv):
    folder, generated = Path(argv[0]), Path(argv[1]) / "loader/build/generated"
    where = collections.defaultdict(list)
    with concurrent.futures.ProcessPoolExecutor(4) as pool:
        for version, rows in pool.map(one, [(folder, v, generated, argv[2]) for v in VERSIONS]):
            print(version, sum(map(bool, rows.values())), "classes,", sum(map(len, rows.values())), "methods")
            for c, ms in rows.items():
                for m in ms:
                    where[c, m].append(version)
    lines = collections.defaultdict(list)
    for (c, m), versions in where.items():
        lines[c, ",".join(versions)].append(m)
    text = "\n".join("\t".join([c, v, " ".join(sorted(ms))]) for (c, v), ms in sorted(lines.items())) + "\n"
    OUT.write_bytes(gzip.compress(text.encode("utf-8"), 9, mtime=0))
    print(len(lines), "rows,", len(text), "bytes,", OUT.stat().st_size, "compressed")


if __name__ == "__main__":
    main(sys.argv[1:])
