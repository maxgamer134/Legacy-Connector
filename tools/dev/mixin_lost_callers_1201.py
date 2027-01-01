#!/usr/bin/env python3
"""Mixin hooks that still apply but run less often: 1.21.1 kept the hooked method and stopped calling it from some of the classes that called it in 1.20.1.

The target proof (Mixin1201Survey, mixin_census_1201.py) calls such a hook exact. This looks at the callers instead: it reads the hooked methods from the
refmaps of Forge mods, and compares which classes name each method in the constant pools of the 1.20.1 and the 1.21.1 game. Offline, plain Python.

usage: mixin_lost_callers_1201.py --old <1.20.1 client in SRG names> [--old <Forge's patched classes>] --new <NeoForge 1.21.1 merged jar>
                                  --names <srg-mojang.tsv> [--min N] [--tsv out.tsv] <mod jar or folder> ...
A line is a lead, not a defect: the caller may have gone for good, or the layer may already ask the method again (E rows, put-backs). With the plain
client as --old, methods Forge's patches had already bypassed in 1.20.1 show up too. "row" marks what an "uncalled" row of mixin-targets.tsv moves.
"""
import argparse
import collections
import io
import json
import pathlib
import re
import struct
import zipfile


def pool_of(data):
    """(this class, super class, interfaces, {(owner, name, desc)} of the methods named in the constant pool, {(name, desc)} declared)"""
    n = struct.unpack_from(">H", data, 8)[0]
    at, i, utf, ref, cls, nat = 10, 1, {}, [], {}, {}
    while i < n:
        t = data[at]
        if t == 1:
            ln = struct.unpack_from(">H", data, at + 1)[0]
            utf[i] = data[at + 3:at + 3 + ln].decode("utf-8", "replace")
            at += 3 + ln
        elif t in (3, 4, 9, 10, 11, 12, 17, 18):
            a, b = struct.unpack_from(">HH", data, at + 1)
            if t in (10, 11):
                ref.append((a, b))
            elif t == 12:
                nat[i] = (a, b)
            at += 5
        elif t in (5, 6):
            at += 9
            i += 1
        elif t in (7, 8, 16, 19, 20):
            if t == 7:
                cls[i] = struct.unpack_from(">H", data, at + 1)[0]
            at += 3
        elif t == 15:
            at += 4
        else:
            raise ValueError(t)
        i += 1
    _, this, sup, k = struct.unpack_from(">HHHH", data, at)
    name = lambda c: utf.get(cls.get(c, 0), "")
    itf = [name(struct.unpack_from(">H", data, at + 8 + 2 * j)[0]) for j in range(k)]
    at += 8 + 2 * k
    declared = set()
    for kind in "fields", "methods":
        count = struct.unpack_from(">H", data, at)[0]
        at += 2
        for _ in range(count):
            _, nm, ds, attrs = struct.unpack_from(">HHHH", data, at)
            at += 8
            if kind == "methods":
                declared.add((utf[nm], utf[ds]))
            for _ in range(attrs):
                at += 6 + struct.unpack_from(">I", data, at + 2)[0]
    return name(this), name(sup), itf, {(name(a), utf[nat[b][0]], utf[nat[b][1]]) for a, b in ref if b in nat}, declared


def game(paths):
    supers, users, declared = {}, collections.defaultdict(set), {}  # users: (name, desc) -> {(owner, using class)}
    for p in paths:
        with zipfile.ZipFile(p) as z:
            for e in z.namelist():
                if not e.endswith(".class") or not e.startswith(("net/minecraft/", "com/mojang/", "net/neoforged/", "net/minecraftforge/")):
                    continue
                this, sup, itf, refs, declared[this] = pool_of(z.read(e))
                supers[this] = [s for s in [sup, *itf] if s]
                for o, n, d in refs:
                    users[n, d].add((o, this))
    return supers, users, declared


ABOVE = {}


def above(supers, c):
    if (id(supers), c) in ABOVE:
        return ABOVE[id(supers), c]
    seen, todo = set(), [c]
    while todo:
        x = todo.pop()
        if x not in seen:
            seen.add(x)
            todo += supers.get(x, [])
    ABOVE[id(supers), c] = seen
    return seen


def hooks(jar):
    """SRG selectors (owner, name, desc) of the mixins' method targets in the refmaps of a jar and of the jars inside it."""
    out = set()
    with zipfile.ZipFile(jar) as z:
        for e in z.namelist():
            if e.endswith(".jar"):
                try:
                    out |= hooks(io.BytesIO(z.read(e)))
                except zipfile.BadZipFile:
                    pass
            elif e.endswith(".json") and "refmap" in e.lower():
                try:
                    maps = json.loads(z.read(e).decode("utf-8", "replace")).get("mappings", {})
                except (ValueError, AttributeError):
                    continue
                for m in maps.values():
                    for key, val in m.items():
                        if key.startswith("L") and ";" in key:
                            continue  # an @At target
                        g = re.fullmatch(r"L([^;]+);(m_\d+_)(\(.*)", val)
                        if g:
                            out.add(g.groups())
    return out


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--old", action="append", required=True)
    ap.add_argument("--new", action="append", required=True)
    ap.add_argument("--names", required=True)
    ap.add_argument("--min", type=int, default=2)
    ap.add_argument("--tsv")
    ap.add_argument("jars", nargs="+")
    a = ap.parse_args()
    table = pathlib.Path(__file__).resolve().parents[2] / "loader/src/main/resources/legacyconnector/forward/1.20.1/mixin-targets.tsv"
    moved = {(c[1], c[2] + c[3]) for c in (x.rstrip("\r\n").split("\t") for x in open(table, encoding="utf-8"))
             if c[0] == "M" and len(c) > 7 and "uncalled" in c[7].split(",")}
    moj = {}
    for line in open(a.names, encoding="utf-8"):
        for f in line.rstrip("\n").split("\t"):
            if re.fullmatch(r"m_\d+_", f):
                rest = [x for x in line.rstrip("\n").split("\t") if x != f and re.fullmatch(r"[\w$]+", x)]
                if rest:
                    moj[f] = rest[-1]
    old_supers, old, _ = game(a.old)
    new_supers, new, new_methods = game(a.new)
    mods = collections.defaultdict(set)
    files = [q for p in map(pathlib.Path, a.jars) for q in (sorted(p.rglob("*.jar")) if p.is_dir() else [p])]
    for f in files:
        try:
            for h in hooks(f):
                mods[h].add(re.split(r"[-_]?(?:mc)?\d", f.name.lower())[0].replace("forge", "").strip("-_+") or f.name)
        except (zipfile.BadZipFile, OSError):
            print("not read:", f.name)
    rows = []
    for (owner, srg, desc), who in mods.items():
        name = moj.get(srg)
        if not name or len(who) < a.min or owner not in new_supers:
            continue
        if (name, desc) not in new_methods.get(owner, ()):
            continue  # gone or another signature: the target proof reports it
        # calls that name the class or one below it (a call through a class above it may mean any other subclass)
        was = {u for o, u in old.get((srg, desc), ()) if owner in above(old_supers, o)}
        now = {u for o, u in new.get((name, desc), ()) if owner in above(new_supers, o)}
        lost = {u for u in was if u in new_supers} - now
        if lost:
            rows.append((len(who), owner, name + desc, len(was), len(now), sorted(lost), sorted(who)))
    rows.sort(key=lambda r: (-r[0], r[1], r[2]))
    lines = ["mods\ttarget\tcallers 1.20.1\tcallers 1.21.1\tcallers lost\trow\tmods hooking it"]
    lines += ["%d\t%s.%s\t%d\t%d\t%s\t%s\t%s" % (n, o, m, w, k, " ".join(x.rsplit("/", 1)[-1] for x in lost), "row" if (o, m) in moved else "", " ".join(who))
              for n, o, m, w, k, lost, who in rows]
    if a.tsv:
        pathlib.Path(a.tsv).write_text("\n".join(lines) + "\n", encoding="utf-8", newline="\n")
    print("%d jars, %d hooked methods, %d of at least %d mods lost a caller" % (len(files), len(mods), len(rows), a.min))
    if not a.tsv:
        print("\n".join(lines))


if __name__ == "__main__":
    main()
