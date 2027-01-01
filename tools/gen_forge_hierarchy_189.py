#!/usr/bin/env python3
"""Forge 1.8.9's own classes with their supertypes, for loader/src/main/resources/legacyconnector/legacy/1.8.9/hierarchy.txt.

A mod class of an obfuscated 1.8.9 jar can reach the game through a Forge class only (BlockFluidClassic, GuiConfig): NotchNames walks up through these lines.
Each line: <internal name> <super|-> <iface,iface|-> <access flags>, game classes under their MCP names (the C rows of notch.txt). The game's own classes are
in notch.txt with their supertypes already. Only names, supertypes and flags are recorded, never code.

usage: tools/gen_forge_hierarchy_189.py <forge-1.8.9-universal.jar>
"""
import os, struct, sys, zipfile

LEGACY = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "loader", "src", "main", "resources", "legacyconnector", "legacy", "1.8.9")
FIXED = {3: 4, 4: 4, 5: 8, 6: 8, 7: 2, 8: 2, 9: 4, 10: 4, 11: 4, 12: 4, 15: 3, 16: 2, 18: 4}  # size of the constants other than strings


def head(data):
    """(access, name, super, interfaces) of a class file."""
    count, = struct.unpack_from(">H", data, 8)
    pool, at, i = {}, 10, 1
    while i < count:
        tag = data[at]
        if tag == 1:
            size, = struct.unpack_from(">H", data, at + 1)
            pool[i] = data[at + 3:at + 3 + size].decode("utf-8", "replace")
            at += 3 + size
        else:
            if tag == 7:
                pool[i] = struct.unpack_from(">H", data, at + 1)[0]
            at += 1 + FIXED[tag]
        i += 2 if tag in (5, 6) else 1
    access, this, sup, n = struct.unpack_from(">4H", data, at)
    name = lambda index: pool[pool[index]] if index else None
    return access & ~0x20, name(this), name(sup), [name(x) for x in struct.unpack_from(">%dH" % n, data, at + 8)]


mcp = {}
with open(os.path.join(LEGACY, "notch.txt"), encoding="utf-8") as f:
    for line in f:
        p = line.split()
        if p and p[0] == "C":
            mcp[p[1]] = p[2]
rows = []
with zipfile.ZipFile(sys.argv[1]) as jar:
    for entry in jar.namelist():
        if not entry.endswith(".class") or not entry.startswith("net/minecraftforge/"):
            continue
        access, name, sup, ifaces = head(jar.read(entry))
        rows.append("%s %s %s %d" % (name, mcp.get(sup, sup), ",".join(mcp.get(x, x) for x in ifaces) or "-", access))
with open(os.path.join(LEGACY, "hierarchy.txt"), "w", encoding="utf-8", newline="\n") as f:
    f.write("\n".join(sorted(rows)) + "\n")
print(len(rows), "classes")
