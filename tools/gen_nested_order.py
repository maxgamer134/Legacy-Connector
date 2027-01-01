#!/usr/bin/env python3
"""Writes src/main/resources/legacyconnector/v<version>/nested-order.txt: the nested classes of Forge's own classes in the order
Class.getDeclaredClasses() answered there (the class file's InnerClasses attribute, entries whose outer class is the class itself).
The layer's classes declare fewer, in another order, and mods take one by its position (Fusion: ModelLoader's ninth, the private
wrapper of plain models). One line per class with more than one: `net/minecraftforge/Class Nested0 Nested1 ...`.
Names and their order only, nothing of Forge's code.

usage: tools/gen_nested_order.py 1.12.2|1.7.10 <forge-...-universal.jar>   (loader ForgeJar names the build)"""
import os, struct, sys, zipfile


def nested(data):
    """(class name, its nested classes' simple names in the order of the InnerClasses attribute)"""
    u2 = lambda p: struct.unpack(">H", data[p:p + 2])[0]
    u4 = lambda p: struct.unpack(">I", data[p:p + 4])[0]
    pool, pos, i = [None] * u2(8), 10, 1
    while i < len(pool):
        tag = data[pos]
        if tag == 1:
            pool[i] = data[pos + 3:pos + 3 + u2(pos + 1)].decode("utf-8", "replace")
            pos += 3 + u2(pos + 1)
        else:
            pool[i] = u2(pos + 1) if tag == 7 else None
            pos += {3: 5, 4: 5, 5: 9, 6: 9, 7: 3, 8: 3, 9: 5, 10: 5, 11: 5, 12: 5, 15: 4, 16: 3, 18: 5}[tag]
            i += tag in (5, 6)
        i += 1
    this = pool[pool[u2(pos + 2)]]
    pos += 6
    pos += 2 + 2 * u2(pos)  # interfaces

    def attributes(pos, visit=None):
        count, pos = u2(pos), pos + 2
        for _ in range(count):
            if visit:
                visit(pool[u2(pos)], pos + 6)
            pos += 6 + u4(pos + 2)
        return pos
    for _ in range(2):  # fields, methods
        count, pos = u2(pos), pos + 2
        for _ in range(count):
            pos = attributes(pos + 6)
    out = []

    def read(name, p):
        if name == "InnerClasses":
            for k in range(u2(p)):
                _, outer, simple, _ = struct.unpack(">HHHH", data[p + 2 + 8 * k:p + 10 + 8 * k])
                if outer and simple and pool[pool[outer]] == this:
                    out.append(pool[simple])
    attributes(pos, read)
    return this, out


if __name__ == "__main__":
    version, jar = sys.argv[1:3]
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    lines = []
    with zipfile.ZipFile(jar) as z:
        for entry in z.namelist():
            if entry.endswith(".class") and entry.startswith(("net/minecraftforge/", "cpw/mods/fml/")):
                name, classes = nested(z.read(entry))
                if len(classes) > 1:
                    lines.append(" ".join([name] + classes))
    out = os.path.join(root, "src", "main", "resources", "legacyconnector", "v" + version.replace(".", "_"), "nested-order.txt")
    with open(out, "w", newline="\n") as f:
        f.write("\n".join(sorted(lines)) + "\n")
    print(len(lines), "classes ->", out)
