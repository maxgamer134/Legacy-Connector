#!/usr/bin/env python3
"""The public and protected members NeoForge 20.2, 20.4 and 20.6 had on the classes a hosted mod now reaches as a stand-in of legacyconnector/v1_20_1
(Forge 1.20.1's shape, which NeoForge changed in places: NetworkEvent.getSource() answers the Context there, a Supplier of it in Forge).

usage: gen_neo20_standin_members.py <jar directory>   (the directory of gen_neo202_classes.py: 20.2/ 20.4/ 20.6/ host/)

Writes loader/src/test/resources/neoforge20-standin-members.txt, which StandInMembers120xTest compares with the stand-ins. Run after gen_neo202_classes.py;
the descriptors carry that script's and the tables' class names. (CheckJar reports what a jar actually calls, on its own, from the shim index.)"""
import pathlib
import struct
import sys
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
FORWARD = ROOT / "loader" / "src" / "main" / "resources" / "legacyconnector" / "forward"
OUT = ROOT / "loader" / "src" / "test" / "resources" / "neoforge20-standin-members.txt"
TABLES = {"20.2": ("1.20.1", "changed-1.21", "changed-1.20.5", "changed-1.20.3"), "20.4": ("1.20.1", "changed-1.21", "changed-1.20.5"), "20.6": ("1.20.1", "changed-1.21")}
STAND_IN = "legacyconnector/v1_20_1/"
PUBLIC, PRIVATE, PROTECTED, STATIC, BRIDGE, SYNTHETIC = 0x1, 0x2, 0x4, 0x8, 0x40, 0x1000


def read_class(data):
    """(access, [(is method, access, name, descriptor)]) of a class file."""
    count, = struct.unpack_from(">H", data, 8)
    pool, i, n = [None] * count, 10, 1
    while n < count:
        tag = data[i]
        i += 1
        if tag == 1:
            length, = struct.unpack_from(">H", data, i)
            pool[n] = data[i + 2:i + 2 + length].decode("utf-8", "replace")
            i += 2 + length
        elif tag in (5, 6):
            i += 8
            n += 1
        elif tag in (7, 8, 16, 19, 20):
            i += 2
        elif tag == 15:
            i += 3
        else:
            i += 4
        n += 1
    access, _, _, interfaces = struct.unpack_from(">HHHH", data, i)
    i += 8 + 2 * interfaces
    members = []
    for method in (False, True):
        total, = struct.unpack_from(">H", data, i)
        i += 2
        for _ in range(total):
            flags, name, desc, attributes = struct.unpack_from(">HHHH", data, i)
            i += 8
            for _ in range(attributes):
                length, = struct.unpack_from(">I", data, i + 2)
                i += 6 + length
            members.append((method, flags, pool[name], pool[desc]))
    return access, members


def rows(version):
    out = {}
    for table in TABLES[version]:
        for line in (FORWARD / table / "mc-classes.tsv").read_text(encoding="utf-8").splitlines():
            a = line.split("\t")
            if len(a) == 2 and a[0].startswith("net/neoforged/"):
                out[a[0]] = a[1]
    return out


def mapped(desc, table):
    import re
    return re.sub(r"L([^;]+);", lambda m: "L" + table.get(m.group(1), m.group(1)) + ";", desc)


def main():
    base = pathlib.Path(sys.argv[1])
    found = {}
    for version in TABLES:
        table = rows(version)
        jars = [zipfile.ZipFile(j) for j in sorted((base / version).glob("*.jar"))]
        names = {n: z for z in jars for n in z.namelist()}
        for neo, target in table.items():
            if not target.startswith(STAND_IN) or neo + ".class" not in names:
                continue
            _, members = read_class(names[neo + ".class"].read(neo + ".class"))
            for method, flags, name, desc in members:
                if not flags & (PUBLIC | PROTECTED) or flags & (BRIDGE | SYNTHETIC) or name == "<clinit>":
                    continue
                key = (target, "method" if method else "field", name, mapped(desc, table), "static" if flags & STATIC else "instance")
                found.setdefault(key, set()).add(version)
    OUT.write_text("# members NeoForge 20.x had on classes that are read as stand-ins (generated: tools/gen_neo20_standin_members.py)\n"
                   + "".join("\t".join(key) + "\t" + ",".join(sorted(v)) + "\n" for key, v in sorted(found.items())), encoding="utf-8", newline="\n")
    print(len(found), "members")


if __name__ == "__main__":
    main()
