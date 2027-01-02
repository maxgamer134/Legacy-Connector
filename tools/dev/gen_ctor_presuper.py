#!/usr/bin/env python3
"""Lists what the constructors of the 1.21.1 game call or read in the arguments of their this()/super() call. A 1.20.1 mixin injecting there needs a static
handler (loader transform/mixin1201/ConstructorPreSuper). Regenerate when the NeoForge build changes:

    python tools/dev/gen_ctor_presuper.py build/moddev/artifacts/neoforge-<ver>-merged.jar
"""
import struct, sys, zipfile
from pathlib import Path

OUT = Path(__file__).resolve().parents[2] / "loader/src/main/resources/legacyconnector/mixin/ctor-presuper.tsv"


def pool(data):
    count = struct.unpack_from(">H", data, 8)[0]
    cp, i, n = [None] * count, 10, 1
    while n < count:
        tag = data[i]
        i += 1
        if tag == 1:
            length = struct.unpack_from(">H", data, i)[0]
            cp[n] = (1, data[i + 2:i + 2 + length].decode("utf-8", "replace"))
            i += 2 + length
        elif tag in (7, 8, 16, 19, 20):
            cp[n] = (tag, struct.unpack_from(">H", data, i)[0])
            i += 2
        elif tag == 15:
            cp[n] = (tag, data[i])
            i += 3
        elif tag in (3, 4):
            cp[n] = (tag, struct.unpack_from(">i" if tag == 3 else ">f", data, i)[0])
            i += 4
        elif tag in (5, 6):
            cp[n] = (tag, struct.unpack_from(">q" if tag == 5 else ">d", data, i)[0])
            i += 8
            n += 1
        else:
            cp[n] = (tag, struct.unpack_from(">HH", data, i))
            i += 4
        n += 1
    return cp, i


def member(cp, index):
    owner, nat = cp[index][1]
    name, desc = cp[nat][1]
    return cp[cp[owner][1]][1], cp[name][1], cp[desc][1]


def length(code, pc):
    """Bytes of the instruction at pc."""
    op = code[pc]
    if op == 170:  # tableswitch
        base = (pc + 4) & ~3
        low, high = struct.unpack_from(">ii", code, base + 4)
        return base + 12 + 4 * (high - low + 1) - pc
    if op == 171:  # lookupswitch
        base = (pc + 4) & ~3
        return base + 8 + 8 * struct.unpack_from(">i", code, base + 4)[0] - pc
    if op == 196:  # wide
        return 6 if code[pc + 1] == 132 else 4
    if op in (16, 18, 188) or 21 <= op <= 25 or 54 <= op <= 58 or op == 169:
        return 2
    if op in (17, 19, 20, 132, 187, 189, 192, 193) or 153 <= op <= 168 or 178 <= op <= 184 or op in (198, 199):
        return 3
    if op == 197:
        return 4
    if op in (185, 186, 200, 201):
        return 5
    return 1


def presuper(code, cp, this, parent):
    """(delegate owner and descriptor, what comes before it) of one constructor."""
    refs, news, pc = [], 0, 0
    while pc < len(code):
        op = code[pc]
        if op == 187:
            news += 1
            refs.append("n " + cp[cp[struct.unpack_from(">H", code, pc + 1)[0]][1]][1])
        elif 178 <= op <= 181:
            o, name, _ = member(cp, struct.unpack_from(">H", code, pc + 1)[0])
            refs.append("f %s.%s" % (o, name))
        elif 182 <= op <= 185:
            o, name, desc = member(cp, struct.unpack_from(">H", code, pc + 1)[0])
            if op == 183 and name == "<init>":
                if news:
                    news -= 1
                elif o in (this, parent):
                    return (o, desc), refs
            refs.append("m %s.%s%s" % (o, name, desc))
        elif op in (18, 19, 20):
            entry = cp[code[pc + 1] if op == 18 else struct.unpack_from(">H", code, pc + 1)[0]]
            if entry[0] in (3, 4, 5, 6):
                refs.append("c %s" % entry[1])
            elif entry[0] == 8:
                refs.append("c %s" % cp[entry[1]][1].replace("\t", " ").replace("\n", " ").replace("\r", " "))
        pc += length(code, pc)
    return None, []


def constructors(data):
    cp, i = pool(data)
    this, parent = struct.unpack_from(">HH", data, i + 2)
    this, parent = cp[cp[this][1]][1], cp[cp[parent][1]][1] if parent else None
    i += 6
    interfaces = struct.unpack_from(">H", data, i)[0]
    i += 2 + 2 * interfaces

    def attributes(i):
        count = struct.unpack_from(">H", data, i)[0]
        i += 2
        out = []
        for _ in range(count):
            name, size = struct.unpack_from(">HI", data, i)
            out.append((cp[name][1], i + 6, size))
            i += 6 + size
        return out, i

    for section in (0, 1):
        count = struct.unpack_from(">H", data, i)[0]
        i += 2
        for _ in range(count):
            _, name, desc = struct.unpack_from(">HHH", data, i)
            attrs, i = attributes(i + 6)
            if section == 1 and cp[name][1] == "<init>":
                for kind, at, _ in attrs:
                    if kind == "Code":
                        size = struct.unpack_from(">I", data, at + 4)[0]
                        yield this, cp[desc][1], presuper(data[at + 8:at + 8 + size], cp, this, parent)


def main(jar):
    rows = []
    with zipfile.ZipFile(jar) as z:
        for entry in sorted(z.namelist()):
            if not entry.endswith(".class") or not entry.startswith(("net/minecraft/", "com/mojang/blaze3d/")):
                continue
            for owner, desc, (delegate, refs) in constructors(z.read(entry)):
                # a plain super(a, b) passes nothing an injector can stand at
                if delegate and refs:
                    rows.append("\t".join([owner, desc, delegate[0] + " " + delegate[1]] + sorted(set(refs))))
    OUT.parent.mkdir(parents=True, exist_ok=True)
    head = "# generated by tools/dev/gen_ctor_presuper.py: constructor <TAB> descriptor <TAB> delegate <TAB> what stands before this()/super()...\n"
    OUT.write_text(head + "\n".join(rows) + "\n", encoding="utf-8", newline="\n")
    print(len(rows), "constructors,", OUT.stat().st_size, "bytes")


if __name__ == "__main__":
    main(sys.argv[1])
