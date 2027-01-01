#!/usr/bin/env python3
"""Do the rows of the 1.8.9 to 1.11.2 tables (forward/<version>/) name members those versions had? The sister of audit_row_names.py for the versions
hosted as 1.12.2.

usage: audit_old_row_names.py --originals DIR

A row is read by every version whose chain holds its table, and is good when one of them had the member: owner, name and descriptor, in Minecraft's own
jar or in what Forge added (its patches and sources). DIR holds, never in the repository:
  mojang/<v>-client.jar         names/<v>/joined.srg, methods.csv, fields.csv (MCP; also 1.12.2's csv files)
  forge/patches-old/<v>/        Forge's patches, and its own sources under forge/
Prints one line per row that names nothing: table, row, and what the version has under that name. Forge's members are compared by name and
number of parameters, as its sources give no descriptors.
"""
import argparse
import collections
import csv
import pathlib
import re
import struct
import sys
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[2]
FORWARD = ROOT / "loader/src/main/resources/legacyconnector/forward"
# LegacyVersion.forwardTableIds(): the tables each version reads
CHAINS = {"1.11.2": ["1.11.2"], "1.10.2": ["1.11.2", "1.9-1.10", "1.10.2"], "1.9.4": ["1.11.2", "1.10.2", "1.9-1.10", "1.9.4"],
          "1.8.9": ["1.11.2", "1.10.2", "1.9-1.10", "1.9.4", "1.8.9"]}
ORDER = ["1.12.2", "1.11.2", "1.10.2", "1.9.4", "1.8.9"]
PRIMITIVES = {"V": "void", "Z": "boolean", "B": "byte", "C": "char", "S": "short", "I": "int", "J": "long", "F": "float", "D": "double"}


def rename(desc, names):
    return re.sub(r"L([^;]+);", lambda m: "L" + names.get(m.group(1), m.group(1)) + ";", desc)


def simple(desc):
    """The parameters' simple class names, as a source writes them."""
    out = []
    for dims, t in re.findall(r"(\[*)([VZBCSIJFD]|L[^;]+;)", desc[1:desc.index(")")]):
        out.append((PRIMITIVES.get(t) or re.split(r"[/$]", t[1:-1])[-1]) + "[]" * len(dims))
    return tuple(out)


def header(b):
    """super, interfaces, fields and methods of a class file."""
    n, i, k, cp = struct.unpack(">H", b[8:10])[0], 10, 1, {}
    while k < n:
        t = b[i]
        if t == 1:
            size = struct.unpack(">H", b[i + 1:i + 3])[0]
            cp[k] = b[i + 3:i + 3 + size].decode("utf-8", "replace")
            i += 3 + size
        elif t in (7, 8, 16):
            cp[k] = struct.unpack(">H", b[i + 1:i + 3])[0]
            i += 3
        elif t in (5, 6):
            i += 9
            k += 1
        elif t == 15:
            i += 4
        else:
            i += 5
        k += 1
    u = lambda at: struct.unpack(">H", b[at:at + 2])[0]
    this, up = cp[cp[u(i + 2)]], [cp[cp[u(i + 4)]]] if u(i + 4) else []
    count = u(i + 6)
    up += [cp[cp[u(i + 8 + 2 * x)]] for x in range(count)]
    i += 8 + 2 * count
    members = []
    for _ in range(2):
        found, count = [], u(i)
        i += 2
        for _ in range(count):
            found.append((cp[u(i + 2)], cp[u(i + 4)]))
            attributes = u(i + 6)
            i += 8
            for _ in range(attributes):
                i += 6 + struct.unpack(">I", b[i + 2:i + 6])[0]
        members.append(found)
    return this, up, members[0], members[1]


def table(name, file):
    path = FORWARD / name / file
    return [l.split("\t") for l in path.read_text(encoding="utf-8").splitlines() if l.strip() and not l.startswith("#")] if path.exists() else []


class Version:
    def __init__(self, v, originals, names):
        self.up, self.declared, self.by_name, self.forge = {}, collections.defaultdict(set), collections.defaultdict(set), collections.defaultdict(set)
        renames = {}
        for t in CHAINS[v]:
            renames.update({f[0]: f[1] for f in table(t, "class-renames.tsv") if len(f) > 1})
        classes, ids = {}, {}
        for l in (originals / "names" / v / "joined.srg").read_text(encoding="utf-8").splitlines():
            f = l.split()
            if f[0] == "CL:":
                classes[f[1]] = f[2]
            elif f[0] == "FD:":
                ids[f[1]] = f[2].rsplit("/", 1)[1]
            elif f[0] == "MD:":
                ids[f[1], f[2]] = f[3].rsplit("/", 1)[1]
        final = {o: renames.get(c, c) for o, c in classes.items()}
        # every name an id has from this version to the host's
        called = lambda i: {i} | {names[x][i] for x in ORDER[:ORDER.index(v) + 1] if i in names[x]}
        self.classes = set(classes.values()) | set(final.values())
        with zipfile.ZipFile(originals / "mojang" / (v + "-client.jar")) as z:
            for n in z.namelist():
                if not n.endswith(".class"):
                    continue
                this, up, fields, methods = header(z.read(n))
                if this not in classes:
                    continue
                for here in (classes, final):
                    owner = here[this]
                    self.up[owner] = [here.get(x, x) for x in up]
                    for name, desc in methods:
                        for x in called(ids.get((this + "/" + name, desc), name)):
                            for d in (rename(desc, classes), rename(desc, final)):
                                self.declared[owner].add((x, d))
                                self.by_name[x].add(d)
                    for name, desc in fields:
                        for x in called(ids.get(this + "/" + name, name)):
                            for d in (rename(desc, classes), rename(desc, final)):
                                self.declared[owner].add((x, ":" + d))
                                self.by_name[x].add(":" + d)
        method = re.compile(r"(?:public|protected|private|static|abstract|default|final|synchronized|\s)*(?:<[^(]*?>\s*)?[\w.<>\[\], ?]*?\b(\w+)\s*\(([^()]*)\)\s*(?:throws [\w., ]+)?\s*[{;]")
        for p in (originals / "forge/patches-old" / v).rglob("*"):
            if p.suffix not in (".patch", ".java"):
                continue
            text = p.read_text(encoding="utf-8", errors="replace")
            if p.suffix == ".patch":
                text = "\n".join(l[1:] for l in text.splitlines() if l.startswith("+") and not l.startswith("+++"))
            text = re.sub(r"//[^\n]*|/\*.*?\*/", "", text, flags=re.S if p.suffix == ".java" else 0)
            for m in method.finditer(text):
                args = tuple(re.sub(r"<.*>|\bfinal\b|@\w+", "", a).split()[0].split(".")[-1] for a in re.sub(r"<[^()]*?>", "", m.group(2)).split(",") if a.strip())
                self.forge[m.group(1)].add(args)
            for m in re.finditer(r"\b(\w+)\s*(?:=[^=]|;)", text):
                self.forge[m.group(1)].add(None)

    def line(self, owner):
        seen, todo = [], [owner]
        while todo:
            c = todo.pop(0)
            if c not in seen:
                seen.append(c)
                todo += self.up.get(c, [])
        return seen

    def has(self, owner, name, desc):
        if owner == "*":
            if desc in self.by_name.get(name, ()):
                return True
        elif any((name, desc) in self.declared.get(c, ()) for c in self.line(owner)):
            return True
        # a constructor is written under its class's name
        written = re.split(r"[/$]", owner)[-1] if name == "<init>" else name
        # a source writes a type parameter for the type (register(K)), and a type under the name it had then: the number of parameters decides
        return None in self.forge.get(written, ()) if desc.startswith(":") else len(simple(desc)) in {len(x) for x in self.forge.get(written, ()) if x is not None}

    def others(self, owner, name):
        found = self.by_name.get(name, ()) if owner == "*" else {d for c in self.line(owner) for n, d in self.declared.get(c, ()) if n == name}
        return sorted(found) + ["Forge(" + ",".join(a) + ")" for a in sorted(x for x in self.forge.get(name, ()) if x is not None)]


def rows(stage):
    for f in table(stage, "call-redirects.tsv"):
        yield "call-redirects", f, f[1].lstrip("="), f[2], f[3].replace("{S}", "")
    for f in table(stage, "bridge-methods.tsv"):
        yield "bridge-methods", f, f[0], f[1], f[2]
    for file in ("member-manual.tsv", "member-renames.tsv"):
        for f in table(stage, file):
            if f[0] in ("G", "S"):
                yield file[:-4], f, f[1], f[2], ":" + f[3]
            elif f[0] == "C":
                yield file[:-4], f, f[1], "<init>", f[2]
            elif len(f) > 3 and f[3].startswith("("):
                yield file[:-4], f, f[1], f[2], f[3]
            else:
                yield file[:-4], f, None, None, None


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--originals", required=True, type=pathlib.Path)
    a = ap.parse_args()
    names = {}
    for v in ORDER:
        names[v] = {}
        for file in ("methods.csv", "fields.csv"):
            with open(a.originals / "names" / v / file, encoding="utf-8", newline="") as f:
                names[v].update({r[0]: r[1] for r in csv.reader(f) if r[0] != "searge"})
    versions = {v: Version(v, a.originals, names) for v in CHAINS}
    total = bad = 0
    for stage in ("1.11.2", "1.10.2", "1.9-1.10", "1.9.4", "1.8.9"):
        entering = [versions[v] for v in CHAINS if stage in CHAINS[v]]
        for file, f, owner, name, desc in rows(stage):
            total += 1
            if owner is None:
                print(stage, file, "NOT READ", "\t".join(f), sep="\t")
                continue
            if any(v.has(owner, name, desc) for v in entering):
                continue
            bad += 1
            found = [d for v in entering for d in v.others(owner, name)]
            why = "no such class" if owner != "*" and not any(owner in v.classes for v in entering) else "other descriptor: " + " ".join(dict.fromkeys(found)) if found else "no such name"
            print(stage, file, owner + "." + name + desc, why, sep="\t")
    print("%d of %d rows name nothing" % (bad, total), file=sys.stderr)


if __name__ == "__main__":
    main()
