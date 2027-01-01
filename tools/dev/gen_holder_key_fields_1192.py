#!/usr/bin/env python3
"""Rows for forward/1.19.2/mc-fields.tsv: static Holder constants of Minecraft 1.19.2 (Carvers.CAVE, CavePlacements.X, ...) that 1.19.3 turned into
ResourceKeys (the objects became data). The mod reads the key and gets a reference by key (BuiltinRegistries1192.reference), bound when the world's
registries load. Only fields whose name is the same in 1.19.2 and in the 1.21.1 jar, Holder there and ResourceKey here, are written.

usage: gen_holder_key_fields_1192.py <1.19.2-client mojang mappings> <merged NeoForge 1.21.1 jar>   (prints the rows)
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import re
import struct
import sys
import zipfile

HELPER = "org/kylebeep/legacyconnector/v1_19_2/migrate/BuiltinRegistries1192.reference"


def holder_fields(mappings):
    out = {}  # internal class name -> set of field names
    cls = None
    for line in open(mappings, encoding="utf-8"):
        if line.startswith("#"):
            continue
        if not line.startswith(" "):
            m = re.match(r"(\S+) -> \S+:", line)
            cls = m.group(1).replace(".", "/") if m else None
            continue
        m = re.match(r"\s+net\.minecraft\.core\.Holder (\w+) -> ", line)
        if cls and m and "(" not in line:
            out.setdefault(cls, set()).add(m.group(1))
    return out


def static_fields(data):
    """(name, descriptor) of the static fields of a class file."""
    pos = 10
    count = struct.unpack(">H", data[8:10])[0]
    utf = {}
    i = 1
    while i < count:
        tag = data[pos]
        if tag == 1:
            n = struct.unpack(">H", data[pos + 1:pos + 3])[0]
            utf[i] = data[pos + 3:pos + 3 + n].decode("utf-8", "replace")
            pos += 3 + n
        elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
            pos += 5
        elif tag in (5, 6):
            pos += 9
            i += 1
        elif tag in (7, 8, 16, 19, 20):
            pos += 3
        elif tag == 15:
            pos += 4
        else:
            raise ValueError("constant tag %d" % tag)
        i += 1
    pos += 6
    ifaces = struct.unpack(">H", data[pos:pos + 2])[0]
    pos += 2 + 2 * ifaces
    nfields = struct.unpack(">H", data[pos:pos + 2])[0]
    pos += 2
    out = []
    for _ in range(nfields):
        acc, ni, di, na = struct.unpack(">HHHH", data[pos:pos + 8])
        pos += 8
        for _ in range(na):
            ln = struct.unpack(">I", data[pos + 2:pos + 6])[0]
            pos += 6 + ln
        if acc & 0x0008:
            out.append((utf[ni], utf[di]))
    return out


def main():
    old = holder_fields(sys.argv[1])
    rows = []
    with zipfile.ZipFile(sys.argv[2]) as jar:
        names = set(jar.namelist())
        for cls in sorted(old):
            entry = cls + ".class"
            if entry not in names:
                continue
            fields = dict(static_fields(jar.read(entry)))
            for f in sorted(old[cls]):
                if fields.get(f) == "Lnet/minecraft/resources/ResourceKey;":
                    rows.append("\t".join([cls, f, "Lnet/minecraft/core/Holder;", "-", "Lnet/minecraft/resources/ResourceKey;", HELPER]))
    print("\n".join(rows))


if __name__ == "__main__":
    main()
