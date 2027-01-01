#!/usr/bin/env python3
"""Writes loader/src/main/resources/legacyconnector/legacy/<ver>/forge-fields.txt: every field Forge's and FML's own classes declare, private ones
included, in declaration order. fields.txt covers Minecraft's classes only. A synthesized FML class otherwise has only the members mods reference in
bytecode, so a field a mod reads by name (ReflectionHelper on RelaunchLibraryManager.deobfuscatedEnvironment) would not exist.
One line per field: `owner name descriptor static(0/1) [constant]` (constant: percent-encoded value of a static final compile-time constant).
usage: tools/extract_forge_fields.py [version ...]   (needs tools/fetch_devtools.sh data: build/devtools/mcp/forge<V>-universal.*)"""
import os, re, struct, sys, urllib.parse, zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MCP = os.path.join(ROOT, "build", "devtools", "mcp")
LEGACY = os.path.join(ROOT, "loader", "src", "main", "resources", "legacyconnector", "legacy")
JARS = {"1.4.7": "forge147-universal.zip", "1.5.2": "forge152-universal.zip", "1.6.4": "forge164-universal.jar",
        "1.7.10": "forge1710-universal.jar", "1.12.2": "forge1122-universal.jar"}
ACC_STATIC, ACC_SYNTHETIC = 0x0008, 0x1000


def fields(data):
    """(class name, [(name, descriptor, access, constant or None)]) of a class file."""
    count = struct.unpack_from(">H", data, 8)[0]
    pos, cp, i = 10, [None] * count, 1
    while i < count:
        tag = data[pos]
        pos += 1
        if tag == 1:
            n = struct.unpack_from(">H", data, pos)[0]
            cp[i] = data[pos + 2:pos + 2 + n].decode("utf-8", "replace")
            pos += 2 + n
        elif tag in (3, 4):
            cp[i] = struct.unpack_from(">i" if tag == 3 else ">f", data, pos)[0]
            pos += 4
        elif tag in (5, 6):
            cp[i] = struct.unpack_from(">q" if tag == 5 else ">d", data, pos)[0]
            pos += 8
            i += 1
        elif tag in (7, 8, 16, 19, 20):
            cp[i] = ("ref", struct.unpack_from(">H", data, pos)[0])
            pos += 2
        elif tag in (9, 10, 11, 12, 17, 18):
            pos += 4
        elif tag == 15:
            pos += 3
        else:
            raise ValueError("bad constant pool tag %d" % tag)
        i += 1

    def value(index):
        v = cp[index]
        return cp[v[1]] if isinstance(v, tuple) else v

    this, _, interfaces = struct.unpack_from(">HHH", data, pos + 2)
    pos += 8 + 2 * interfaces
    n = struct.unpack_from(">H", data, pos)[0]
    pos += 2
    out = []
    for _ in range(n):
        access, name, desc, attributes = struct.unpack_from(">HHHH", data, pos)
        pos += 8
        constant = None
        for _ in range(attributes):
            attribute, length = struct.unpack_from(">HI", data, pos)
            if cp[attribute] == "ConstantValue":
                constant = value(struct.unpack_from(">H", data, pos + 6)[0])
            pos += 6 + length
        out.append((cp[name], cp[desc], access, constant))
    return value(this), out


def generate(ver):
    classes = {}
    with open(os.path.join(LEGACY, ver, "notch.txt"), encoding="utf-8") as f:
        for line in f:
            p = line.split()
            if p[0] == "C":
                classes[p[1]] = p[2]
    rows = []
    with zipfile.ZipFile(os.path.join(MCP, JARS[ver])) as z:
        for entry in sorted(z.namelist()):
            if not entry.endswith(".class") or not entry.startswith(("cpw/mods/fml/", "net/minecraftforge/")):
                continue
            owner, declared = fields(z.read(entry))
            for name, desc, access, constant in declared:
                if access & ACC_SYNTHETIC or "$" in name:
                    continue
                desc = re.sub(r"L([^;]+);", lambda m: "L" + classes.get(m.group(1), m.group(1)) + ";", desc)
                static = access & ACC_STATIC
                row = "%s %s %s %d" % (owner, name, desc, 1 if static else 0)
                if static and constant is not None:
                    # an empty string still needs a token: '=' marks the value
                    row += " =" + urllib.parse.quote(str(constant), safe="")
                rows.append(row)
    with open(os.path.join(LEGACY, ver, "forge-fields.txt"), "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(rows) + "\n")
    print("%s: %d fields" % (ver, len(rows)))


for version in sys.argv[1:] or JARS:
    generate(version)
