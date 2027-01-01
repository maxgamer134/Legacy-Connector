#!/usr/bin/env python3
"""What the public Fabric API of an old version has that the Forgified Fabric API for 1.21.1 lacks, and which of it the tables answer (offline).

usage: fabric_api_delta.py --work <dir> [--shapes] [--open] [--mc 1.20.1]

<dir>: as for fabric_needs.py (inter.jar, client.jar, client.txt, fabric-api.jar, ffapi.jar). One line per class or member under net/fabricmc/fabric/api:
"class", "shape" (an abstract method of an interface: mods implement it, mostly as a lambda) or "member"; a "+" in front: a forward/fabric-* folder has a
row for it. --mc: the version the files of <dir> are of; the class names then go through every stage from there (1.19.2: fabric-1.19.2, 1.19.2, fabric-1.20.1, 1.20.1).
--shapes: only shapes; --open: only what has no row. Whether the row's helper is right is not checked. The whole API, not only what some mod uses.
"""
import argparse, pathlib, re, struct, sys, zipfile

sys.path.insert(0, str(pathlib.Path(__file__).parent))
import fabric_needs as needs  # noqa: E402

API = "net/fabricmc/fabric/api/"
CHAIN = ["1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1"]    # as loader ForwardStage: the Fabric rows of a version in front of its Minecraft rows (1.17.1: only those)


def abstract_methods(z, cls, member, conv):
    out = set()
    for n in z.namelist():
        if not n.startswith(API) or not n.endswith(".class"):
            continue
        d = z.read(n)
        c, _, _, ms, _, _, _ = needs.parse_class(d)
        # access flags of the methods: parse_class drops them, so the method table is read again here
        for name, desc, acc in method_flags(d):
            if acc & 0x0400:
                out.add((conv(c), member(name), desc))
    return out


def method_flags(d):
    n = struct.unpack_from(">H", d, 8)[0]
    p, i, cp = 10, 1, [None] * n
    while i < n:
        t = d[p]
        if t == 1:
            ln = struct.unpack_from(">H", d, p + 1)[0]
            cp[i] = d[p + 3:p + 3 + ln].decode("utf-8", "replace")
            p += 3 + ln
        else:
            p += {3: 5, 4: 5, 5: 9, 6: 9, 7: 3, 8: 3, 15: 4, 16: 3, 19: 3, 20: 3}.get(t, 5)
            i += t in (5, 6)
        i += 1
    u2 = lambda q: struct.unpack_from(">H", d, q)[0]
    p += 8 + 2 * u2(p + 6)
    for methods in (False, True):
        count, p = u2(p), p + 2
        for _ in range(count):
            if methods:
                yield cp[u2(p + 2)], cp[u2(p + 4)], u2(p)
            attrs, p = u2(p + 6), p + 8
            for _ in range(attrs):
                p += 6 + struct.unpack_from(">I", d, p + 2)[0]


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--work", required=True)
    ap.add_argument("--mc", default="1.20.1", choices=[v for v in CHAIN if v != "1.17.1"])
    ap.add_argument("--shapes", action="store_true")
    ap.add_argument("--open", action="store_true")
    a = ap.parse_args()
    work = pathlib.Path(a.work)
    names = needs.Names(work)
    forward = needs.TABLES.parent
    chain = CHAIN[CHAIN.index(a.mc):]
    fabric = [forward / f"fabric-{v}" for v in chain]

    def rows(folder, name):
        p = folder / name
        return [l.split("\t") for l in p.read_text(encoding="utf-8-sig").splitlines() if l and l[0] != "#"] if p.exists() else []

    def classes(folders):
        """The class renames of consecutive stages as one map (ForwardStage.composeRenames)."""
        out = {}
        for f in folders:
            hand = [q for q in rows(f, "mc-classes.tsv") if len(q) > 1 and q[2:3] != ["gen"]]
            one = {q[0]: q[1] for q in rows(f, "mc-classes.tsv") + hand if len(q) > 1}
            out = {k: one.get(v, v) for k, v in out.items()}
            for k, v in one.items():
                out.setdefault(k, v)
        return out

    classmap = classes([forward / v for v in chain])
    stand_ins = classes(fabric)
    new = lambda c: needs.rename(c, classmap)
    cls = lambda c: names.cls.get(c, c)
    member = lambda n: names.id.get(n, n)
    conv = lambda c: new(cls(c))
    final = lambda t: re.sub(r"L([^;]+);", lambda m: "L" + stand_ins.get(m.group(1), m.group(1)) + ";", t)
    old, now = needs.Api(), needs.Api()
    abstract = set()
    with zipfile.ZipFile(work / "fabric-api.jar") as z:
        for _, j in needs.jars_in(z):
            needs.add_classes(old, j, cls, member, new, API)
            abstract |= {(c, n, re.sub(r"L([^;]+);", lambda m: "L" + conv(m.group(1)) + ";", d)) for c, n, d in abstract_methods(j, cls, member, conv)}
    with zipfile.ZipFile(work / "ffapi.jar") as z:
        for _, j in needs.jars_in(z):
            needs.add_classes(now, j, lambda c: c, lambda n: n, lambda c: c, "net/")
    covered = {(q[0], q[1], q[2].split("@")[0]) for f in ("mc-calls.tsv", "mc-bridges.tsv", "lib-lambdas.tsv", "mc-members.tsv") for d in fabric for q in rows(d, f)}

    def inherited(c, m, seen=()):
        if m in now.methods.get(c, ()):
            return True
        sup, ifs = now.classes.get(c, (None, []))
        return any(inherited(s, m) for s in ([sup] if sup else []) + list(ifs) if s in now.classes)

    lines = []
    for c in sorted(old.classes):
        if c not in now.classes:
            lines.append((c in stand_ins, "class", c))
            continue
        for n, d in sorted(old.methods[c]):
            if n == "<clinit>" or n.startswith(("lambda$", "$")) or inherited(c, (n, d)):
                continue
            kind = "shape" if (c, n, d) in abstract else "member"
            lines.append(((c, n, final(d)) in covered or (c, n, "*") in covered, kind, f"{c}.{n}{d}"))
        for n, d in sorted(old.fields[c]):
            if (n, d) not in now.fields[c] and not n.startswith("$"):
                lines.append((any(q[0] == c and q[1] == n for f in fabric for q in rows(f, "mc-fields.tsv")), "member", f"{c}.{n}:{d}"))
    for has, kind, what in lines:
        if (a.shapes and kind != "shape") or (a.open and has):
            continue
        print("+" if has else " ", kind, what)
    print(f"{len(lines)} gone, {sum(h for h, _, _ in lines)} with a row", file=sys.stderr)


if __name__ == "__main__":
    main()
