#!/usr/bin/env python3
"""Which abstract methods of the 1.21.1 game does a class of an older mod lack? (offline: no Gradle, no game)

A mod's class that implements a game interface (or extends an abstract game class) wrote the abstract methods of its own version. Each one the game added,
reshaped or stopped implementing since ends in an AbstractMethodError the first time the game calls it, unless a stage's mc-bridges.tsv makes it from the
old method or mc-defaults.tsv gives it a body. This compares the game's class files with those of the older versions and lists what neither table covers.

usage: abstract_gaps.py --jars <dir with 1.14.4.jar ... (Mojang client jars)> --host <neoforge-...-merged.jar> [--mappings loader/build/mojang-mappings]
                        [--versions 1.14.4,1.15.2,...] [--match <regex on the 1.21.1 class>] [--mods <version>=<jar dir>]... [--all]

Output per version: owner, method, why (new: the old class had no such method; concrete: it had one with a body; row-unused: a bridge row makes the method
from an old method this version did not have). Without --all only classes a jar of --mods extends or implements are listed, when --mods is given.
"""
import argparse
import collections
import pathlib
import re
import sys
import zipfile

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from forward_delta_mojang import Mojang, map_desc, parse_class  # noqa: E402

STAGES = ["1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1"]
ROOT = pathlib.Path(__file__).resolve().parents[2]
FORWARD = ROOT / "loader/src/main/resources/legacyconnector/forward"
GENERATED = ROOT / "loader/build/generated"
ABSTRACT, INTERFACE, FINAL, STATIC, PRIVATE = 0x400, 0x200, 0x10, 0x8, 0x2


def rows(stage, name, width):
    path = FORWARD / stage / name
    if not path.is_file():
        return []
    out = [l.split("\t") for l in path.read_text(encoding="utf-8").splitlines() if l and l[0] != "#"]
    return [r for r in out if len(r) >= width]


def read_game(jar, mapping=None):
    """{class: (super, interfaces, access, {(name, desc): access})} in Mojang names."""
    moj = Mojang(mapping.read_text(encoding="utf-8")) if mapping else None
    names = {}
    for cls, items in moj.members.items() if moj else ():
        for kind, name, desc, obf in items:
            if kind == "M":
                names[(cls, obf, desc)] = name
    cm = moj.obf2moj if moj else {}
    out = {}
    with zipfile.ZipFile(jar) as z:
        for n in z.namelist():
            if not n.endswith(".class") or n.startswith("META-INF"):
                continue
            c, sup, ifs, ms, _, _, acc = parse_class(z.read(n))
            c = cm.get(c, c)
            methods = {}
            for name, desc, a in ms:
                desc = map_desc(desc, cm)
                methods[(names.get((c, name, desc), name), desc)] = a
            out[c] = (cm.get(sup, sup), [cm.get(i, i) for i in ifs], acc, methods)
    return out


def ancestors(game, cls):
    """The class, its super classes from the nearest up, then every interface of theirs."""
    seen, itfs, c = [], [], cls
    while c in game:
        seen.append(c)
        itfs += game[c][1]
        c = game[c][0]
    while itfs:
        c = itfs.pop(0)
        if c in game and c not in seen:
            seen.append(c)
            itfs += game[c][1]
    return seen


def declare(out, key, is_abstract, in_class):
    """What a subclass inherits: the nearest class's declaration; among interfaces a default wins."""
    if key not in out:
        out[key] = (is_abstract, in_class)
    elif not out[key][1] and not in_class:
        out[key] = (out[key][0] and is_abstract, False)


def class_chain(stages):
    maps = [{r[0]: r[1] for r in rows(s, "mc-classes.tsv", 2)} for s in stages]

    def final(name):
        for m in maps:
            name = m.get(name, name)
        return name
    return final


def norm(desc):
    """The random source took java.util.Random's place in every signature (Random1182Pass)."""
    return desc.replace("Ljava/util/Random;", "Lnet/minecraft/util/RandomSource;")


def old_methods(game, cls, final, override_rows):
    """{(host name, host desc): abstract?} of everything a subclass of the old class could override, under the name the mod's own method ends up with:
    mc-overrides.tsv renames it, a mc-members.tsv row only the calls (a model's getTextures stayed, resolveParents was missing)."""
    out = {}
    chain = ancestors(game, cls)
    hosts = {final(c) for c in chain}
    for c in chain:
        for (name, desc), a in game[c][3].items():
            if a & (STATIC | PRIVATE) or name.startswith("<"):
                continue
            desc = norm(re.sub(r"L([^;]+);", lambda m: "L" + final(m.group(1)) + ";", desc))
            for owner, old, want, new in override_rows:
                if old == name and owner in hosts and want == desc and new != "-":
                    name = new
            declare(out, (name, desc), bool(a & ABSTRACT), not game[c][2] & INTERFACE)
    return {key: ab for key, (ab, _) in out.items()}


def gaps(host, game, version, match):
    stages = STAGES[STAGES.index(version):]
    final = class_chain(stages)
    overrides = [(r[0], r[1], norm(r[2]), r[3]) for s in stages for r in rows(s, "mc-overrides.tsv", 4)]
    bridges = [(r[0], (r[1], norm(r[2])), (r[3], norm(r[4]))) for s in stages for r in rows(s, "mc-bridges.tsv", 5)]
    defaults = {(r[0], r[1], norm(r[2])) for s in stages for r in rows(s, "mc-defaults.tsv", 4)}
    for old in sorted(game):
        cls = final(old)
        if cls not in host or not match.search(cls) or not cls.startswith(("net/minecraft/", "com/mojang/")):
            continue
        acc = host[cls][2]
        if acc & FINAL or not acc & (ABSTRACT | INTERFACE) or game[old][2] & FINAL:
            continue
        chain = ancestors(host, cls)
        want, where = {}, {}
        for c in chain:
            for (name, desc), a in host[c][3].items():
                if not a & (STATIC | PRIVATE):
                    declare(want, (name, norm(desc)), bool(a & ABSTRACT), not host[c][2] & INTERFACE)
                    where.setdefault((name, norm(desc)), c)
        have = old_methods(game, old, final, overrides)
        made, grew = dict(have), True
        while grew:
            grew = False
            for owner, a, b in bridges:
                if owner in chain and a in made and b not in made:
                    made[b], grew = made[a], True
        for key, (lacking, _) in sorted(want.items()):
            if not lacking or made.get(key) or any((c, key[0], key[1]) in defaults for c in chain):
                continue
            why = "concrete" if key in made else "row-unused" if any(o in chain and b == key for o, _, b in bridges) else "new"
            yield cls, where[key], key, why


def used_by_mods(folder, version, final):
    """{host class: jars} of the game classes a mod class extends or implements."""
    names = {}
    table = {"1.13.2": "srg-mojang-1132/legacyconnector/mappings/1.13.2", "1.14.4": "srg-mojang-1144/legacyconnector/mappings/1.14.4"}.get(version)
    paths = [GENERATED / table / "mc-classes.tsv"] if table else list(GENERATED.glob("**/mappings/%s/mc-classes.tsv" % version))
    for p in paths:
        if p.is_file():
            names.update(r[:2] for r in (l.split("\t") for l in p.read_text(encoding="utf-8").splitlines() if l and l[0] != "#") if len(r) >= 2)
    out = collections.defaultdict(set)
    for jar in sorted(pathlib.Path(folder).glob("*.jar")):
        try:
            with zipfile.ZipFile(jar) as z:
                for n in z.namelist():
                    if n.endswith(".class") and not n.startswith("META-INF"):
                        try:
                            _, sup, ifs, *_ = parse_class(z.read(n))
                        except Exception:
                            continue
                        for c in [sup] + ifs:
                            if c:
                                out[final(names.get(c, c))].add(jar.name)
        except (OSError, zipfile.BadZipFile):
            continue
    return out


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--jars", required=True, type=pathlib.Path)
    ap.add_argument("--host", required=True, type=pathlib.Path)
    ap.add_argument("--mappings", type=pathlib.Path, default=ROOT / "loader/build/mojang-mappings")
    ap.add_argument("--versions", default=",".join(STAGES[1:]))
    ap.add_argument("--match", type=re.compile, default=re.compile(""))
    ap.add_argument("--mods", action="append", default=[])
    ap.add_argument("--all", action="store_true")
    args = ap.parse_args()
    host, mods = read_game(args.host), dict(m.split("=", 1) for m in args.mods)
    for v in args.versions.split(","):
        jar, txt = args.jars / (v + ".jar"), args.mappings / (v + "-client.txt")
        if not jar.is_file() or not txt.is_file():
            print("%s: no client jar or mappings" % v)
            continue
        found = collections.defaultdict(list)
        for cls, owner, key, why in gaps(host, read_game(jar, txt), v, args.match):
            found[(owner, key, why)].append(cls)
        used = used_by_mods(mods[v], v, class_chain(STAGES[STAGES.index(v):])) if v in mods else None
        lines = []
        for (owner, key, why), classes in found.items():
            jars = set().union(*(used.get(c, set()) for c in classes)) if used is not None else set()
            if used is None or args.all or jars:
                lines.append((-len(jars), owner, key, why, classes, jars))
        print("%s: %d method(s)" % (v, len(lines)))
        for n, owner, key, why, classes, jars in sorted(lines, key=lambda l: l[:4]):
            print("  %4d  %s.%s%s  %s  [%s]%s" % (-n, owner, key[0], key[1], why, ", ".join(c.rsplit("/", 1)[-1] for c in classes[:6]),
                                                   "  " + ", ".join(sorted(jars)[:3]) if jars else ""))


if __name__ == "__main__":
    main()
