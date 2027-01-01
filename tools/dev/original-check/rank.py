#!/usr/bin/env python3
"""Which members of the old game do mods use most, and which of them has the check "original against ours" not compared yet?

usage: rank.py <version> <mappings folder with methods.csv, fields.csv> <report of the check> <folder with mod jars ...> [--top N] [--by-class]

A member counts once per jar (by file name). Reads only the constant pools of the jars; prints names and numbers.
"""
import argparse, collections, csv, io, pathlib, re, struct, sys, zipfile

ROOT = pathlib.Path(__file__).resolve().parents[3]
SRG = re.compile(rb"(?:func|field)_\d+_[A-Za-z0-9_$]+")


def refs(data):
    """The old game's member names a class file refers to (not those it declares only)."""
    n = struct.unpack(">H", data[8:10])[0]
    at, i, text, pairs = 10, 1, {}, []
    used = []
    while i < n:
        t = data[at]
        if t == 1:
            size = struct.unpack(">H", data[at + 1:at + 3])[0]
            text[i] = data[at + 3:at + 3 + size]
            at += 3 + size
        elif t in (5, 6):
            at += 9
            i += 1
        elif t in (9, 10, 11):
            used.append(struct.unpack(">H", data[at + 3:at + 5])[0])
            at += 5
        elif t == 12:
            pairs.append((i, struct.unpack(">H", data[at + 1:at + 3])[0]))
            at += 5
        elif t in (3, 4, 17, 18):
            at += 5
        elif t == 15:
            at += 4
        else:
            at += 3
        i += 1
    names = dict(pairs)
    return {text[names[u]] for u in used if u in names and SRG.fullmatch(text.get(names[u], b""))}


def main():
    p = argparse.ArgumentParser()
    p.add_argument("version")
    p.add_argument("mappings")
    p.add_argument("report")
    p.add_argument("jars", nargs="+")
    p.add_argument("--top", type=int, default=100)
    p.add_argument("--by-class", action="store_true")
    a = p.parse_args()
    mcp = {}
    for f in ("methods.csv", "fields.csv"):
        for row in csv.reader(open(pathlib.Path(a.mappings) / f, encoding="utf-8")):
            if len(row) > 1:
                mcp[row[0]] = row[1]
    owner = {}
    names = {}
    for line in (ROOT / f"loader/src/main/resources/legacyconnector/legacy/{a.version}/notch.txt").read_text(encoding="utf-8").splitlines():
        q = line.split(" ")
        if q[0] == "C":
            names[q[1]] = q[2]
        elif q[0] == "F":
            owner.setdefault(q[3], names.get(q[1], q[1]))
        elif q[0] == "M":
            owner.setdefault(q[4], names.get(q[1], q[1]))
    compared = {}
    for line in pathlib.Path(a.report).read_text(encoding="utf-8").splitlines():
        q = line.split("\t")
        if len(q) > 2:
            compared[q[1].split("(")[0]] = q[0]
    count, seen = collections.Counter(), set()
    for folder in a.jars:
        for jar in pathlib.Path(folder).rglob("*.jar"):
            if jar.name in seen:
                continue
            seen.add(jar.name)
            used = set()
            try:
                with zipfile.ZipFile(jar) as z:
                    for e in z.infolist():
                        if e.filename.endswith(".class") and e.file_size < 1 << 20:
                            try:
                                used |= refs(z.read(e))
                            except (struct.error, IndexError):
                                pass
            except (zipfile.BadZipFile, OSError):
                continue
            count.update(used)
    print(f"{len(seen)} jars, {len(count)} members used")
    rows = []
    for srg, n in count.items():
        s = srg.decode()
        o = owner.get(s)
        if o is None:
            continue
        key = o.replace("/", ".") + "." + mcp.get(s, s)
        rows.append((n, key, compared.get(key, "")))
    rows.sort(key=lambda r: (-r[0], r[1]))
    if a.by_class:
        by = collections.defaultdict(lambda: [0, 0, 0])
        for n, key, state in rows:
            c = by[key.rsplit(".", 1)[0]]
            c[0] += n
            c[1 if state in ("SAME", "KNOWN") else 2] += n
        for c, (n, done, left) in sorted(by.items(), key=lambda e: -e[1][2])[:a.top]:
            print(f"{left:6} uses not compared, {done:6} compared  {c}")
        return
    print("uses of compared members: %d of %d" % (sum(r[0] for r in rows if r[2] in ("SAME", "KNOWN")), sum(r[0] for r in rows)))
    for n, key, state in [r for r in rows if r[2] not in ("SAME", "KNOWN")][:a.top]:
        print(f"{n:5}  {key}  {state}")


if __name__ == "__main__":
    main()
