#!/usr/bin/env python3
"""Which readable method names Forge's own types share with the game's SRG-named methods, and with those it got later.

A mod's method that has the readable name of a game method with an SRG id was the mod's own on Forge, and the layer keeps the two apart
(loader transform/SelfCallCollisions). Forge's additions have no id: a mod implements NonNullSupplier.get() by name on purpose, although a game class has a
"get" with the same descriptor. This lists those names per Forge type (inherited ones too), and the game classes a Forge type extends, so that a mod class
below it is known to be below them.

    python tools/dev/gen_forge_own_names.py <folder with loader/build/generated/srg-methods and srg-mojang*> <version>=<forge universal jar> ...

Writes loader/src/main/resources/legacyconnector/forward/forge-own-names.tsv: type TAB name+descriptor, or type TAB ^ TAB game class,...
"""
import collections
import gzip
import re
import struct
import sys
import zipfile
from pathlib import Path

ID = re.compile(r"(m_\d+_|func_\d+_\w+)$")
OUT = Path(__file__).resolve().parents[2] / "loader/src/main/resources/legacyconnector/forward/forge-own-names.tsv"
NEW = OUT.with_name("new-game-methods.tsv.gz")


def read_class(b):
    """(name, super, interfaces, access, [(method name, descriptor, access)]) of a class file."""
    count = struct.unpack(">H", b[8:10])[0]
    pool, p, i = [None] * count, 10, 1
    while i < count:
        tag = b[p]
        if tag == 1:
            n = struct.unpack(">H", b[p + 1:p + 3])[0]
            pool[i] = b[p + 3:p + 3 + n].decode("utf-8", "replace")
            p += 3 + n
        elif tag in (7, 8, 16, 19, 20):
            pool[i] = struct.unpack(">H", b[p + 1:p + 3])[0]
            p += 3
        elif tag == 15:
            p += 4
        else:
            p += 9 if tag in (5, 6) else 5
            i += tag in (5, 6)
        i += 1
    u = lambda q: struct.unpack(">H", b[q:q + 2])[0]
    cls = lambda k: pool[pool[k]] if k else None
    access, name, sup, n = u(p), cls(u(p + 2)), cls(u(p + 4)), u(p + 6)
    interfaces = [cls(u(p + 8 + 2 * k)) for k in range(n)]
    p += 8 + 2 * n
    methods = []
    for kind in range(2):
        members = u(p)
        p += 2
        for _ in range(members):
            if kind:
                methods.append((pool[u(p + 2)], pool[u(p + 4)], u(p)))
            attributes = u(p + 6)
            p += 8
            for _ in range(attributes):
                p += 6 + struct.unpack(">I", b[p + 2:p + 6])[0]
    return name, sup, interfaces, access, methods


def game_methods(generated, version):
    """name+descriptor of the version's game methods with an SRG id, in the class names its jars use."""
    short = version.replace(".", "")
    table = f"legacyconnector/mappings/{version}/"
    folder = generated / ("srg-mojang" if version == "1.20.1" else f"srg-mojang-{short}")
    names = dict(l.split("\t") for l in (folder / table / "srg-mojang.tsv").read_text("utf-8").splitlines())
    classes, rows = (generated / "srg-methods" / table / "srg-methods.tsv").read_text("utf-8").split("\n\n")
    classes, out = classes.split("\n"), set()
    for row in rows.splitlines():
        ident, desc, _ = row.split("\t")
        if ident in names:
            out.add(names[ident] + re.sub(r"L(\d+);", lambda m: "L" + classes[int(m[1])] + ";", desc))
    # and the methods that came later (gen_new_game_methods.py), whose rows name the classes as Mojang does
    renames = folder / table / "mc-classes.tsv"
    jars = dict(reversed(l.split("\t")[:2]) for l in renames.read_text("utf-8").splitlines() if "\t" in l) if renames.exists() else {}
    for row in gzip.decompress(NEW.read_bytes()).decode("utf-8").splitlines():
        _, versions, methods = row.split("\t")
        if version in versions.split(","):
            out.update(re.sub(r"L([^;]+);", lambda m: "L" + jars.get(m[1], m[1]) + ";", m) for m in methods.split(" ") if m[0] != "-")
    return out


def main(argv):
    generated = Path(argv[0]) / "loader/build/generated"
    own, supers = collections.defaultdict(set), collections.defaultdict(set)
    for arg in argv[1:]:
        version, jar = arg.split("=", 1)
        keys, types = game_methods(generated, version), {}
        with zipfile.ZipFile(jar) as z:
            for entry in z.namelist():
                if entry.endswith(".class"):
                    c = read_class(z.read(entry))
                    types[c[0]] = c
        for name, c in types.items():
            if c[3] & 0x10:  # final: no mod class is below it
                continue
            todo, seen = [name], set()
            while todo:
                t = todo.pop()
                if t in seen or t is None:
                    continue
                seen.add(t)
                if t not in types:
                    if t.startswith(("net/minecraft/", "com/mojang/")):
                        supers[name].add(t)
                    continue
                todo += [types[t][1], *types[t][2]]
                for m, desc, access in types[t][4]:
                    # private and static methods are no part of what a subclass overrides
                    if not access & 0xA and not m.startswith(("<", "lambda$")) and not ID.match(m) and m + desc in keys:
                        own[name].add(m + desc)
    named, extending = len(own), len(supers)
    lines = ["# made by tools/dev/gen_forge_own_names.py; do not edit"]
    for t in sorted(own.keys() | supers.keys()):
        if supers[t]:
            lines.append(f"{t}\t^\t{','.join(sorted(supers[t]))}")
        lines += [f"{t}\t{m}" for m in sorted(own[t])]
    OUT.write_text("\n".join(lines) + "\n", "utf-8", newline="\n")
    print(named, "types share a name,", extending, "extend a game class,", len(lines) - 1, "rows")


if __name__ == "__main__":
    main(sys.argv[1:])
