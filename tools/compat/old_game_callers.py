#!/usr/bin/env python3
"""Who calls a method in the old game itself: the second half of dead_overrides.py (--old-game).

A mod's override that the old game never called is no gap after the move to 1.21.1, however many mods declare it. Reads the obfuscated client jar of the
version (the caller's own download from Mojang; never committed) and joins it with MCPConfig's joined.tsrg (SRG ids), FabricMC's intermediary tiny
file (Fabric's method_ ids) and Mojang's client.txt (the names printed). A call from a method of the same name and descriptor (a super or delegating call) is no caller. Calls through reflection and Forge's patches
are not seen: a method Forge added has no SRG id here and is answered "unknown".
"""
import io, struct, zipfile

INVOKES = (0xB6, 0xB7, 0xB8, 0xB9)
# operand bytes of every opcode that is not a switch or wide
LENGTHS = [0] * 256
for _ops, _n in (((0x10, 0x12, 0x15, 0x16, 0x17, 0x18, 0x19, 0x36, 0x37, 0x38, 0x39, 0x3A, 0xA9, 0xBC), 1),
                 ((0x11, 0x13, 0x14, 0x84, 0xB2, 0xB3, 0xB4, 0xB5, 0xB6, 0xB7, 0xB8, 0xBB, 0xBD, 0xC0, 0xC1, 0xC6, 0xC7, *range(0x99, 0xA9)), 2),
                 ((0xC5,), 3), ((0xB9, 0xBA, 0xC8, 0xC9), 4)):
    for _op in _ops:
        LENGTHS[_op] = _n


def read(b):
    """(name, [super types], [((name, desc), [(owner, name, desc) it invokes or takes a handle of])])."""
    count, p, i = struct.unpack(">H", b[8:10])[0], 10, 1
    pool = [None] * count
    while i < count:
        t = b[p]
        if t == 1:
            n = struct.unpack(">H", b[p + 1:p + 3])[0]
            pool[i] = b[p + 3:p + 3 + n].decode("utf-8", "replace")
            p += 3 + n
        elif t in (5, 6):
            p += 9
            i += 1
        elif t in (7, 8, 16, 19, 20):
            pool[i] = struct.unpack(">H", b[p + 1:p + 3])[0]
            p += 3
        elif t == 15:
            pool[i] = ("handle", struct.unpack(">H", b[p + 2:p + 4])[0])
            p += 4
        elif t in (3, 4, 9, 10, 11, 12, 17, 18):
            pool[i] = struct.unpack(">HH", b[p + 1:p + 5])
            p += 5
        else:
            raise ValueError("unknown constant %d" % t)
        i += 1

    def ref(index):
        owner, nat = pool[index]
        name, desc = pool[nat]
        return pool[pool[owner]], pool[name], pool[desc]

    def u2():
        nonlocal p
        p += 2
        return struct.unpack(">H", b[p - 2:p])[0]
    u2()
    this = pool[pool[u2()]]
    sup = u2()
    supers = [pool[pool[sup]]] if sup else []
    supers += [pool[pool[u2()]] for _ in range(u2())]
    methods = []
    for kind in (0, 1):
        for _ in range(u2()):
            u2()
            name, desc = pool[u2()], pool[u2()]
            calls = []
            for _ in range(u2()):
                attribute = pool[u2()]
                length = struct.unpack(">I", b[p:p + 4])[0]
                p += 4
                if kind and attribute == "Code":
                    code = b[p + 8:p + 8 + struct.unpack(">I", b[p + 4:p + 8])[0]]
                    at = 0
                    while at < len(code):
                        op = code[at]
                        if op in INVOKES:
                            calls.append(ref(struct.unpack(">H", code[at + 1:at + 3])[0]))
                        if op == 0xAA:  # tableswitch
                            q = (at + 4) & ~3
                            low, high = struct.unpack(">ii", code[q + 4:q + 12])
                            at = q + 12 + 4 * (high - low + 1)
                        elif op == 0xAB:  # lookupswitch
                            q = (at + 4) & ~3
                            at = q + 8 + 8 * struct.unpack(">i", code[q + 4:q + 8])[0]
                        elif op == 0xC4:  # wide
                            at += 6 if code[at + 1] == 0x84 else 4
                        else:
                            at += 1 + LENGTHS[op]
                p += length
            if kind:
                methods.append(((name, desc), calls))
    # a method reference (this::tick) is a call as well
    handles = [ref(e[1]) for e in pool if isinstance(e, tuple) and len(e) == 2 and e[0] == "handle" and isinstance(pool[e[1]], tuple)]
    handles = [h for h in handles if h[2].startswith("(")]
    if handles:
        methods.append((("<ref>", ""), handles))
    return this, supers, methods


def srg_methods(tsrg):
    """{SRG id: {(obfuscated class, obfuscated name, obfuscated descriptor)}} of a joined.tsrg (either format)."""
    out, owner = {}, None
    for line in tsrg.splitlines():
        if line.startswith("tsrg2 "):
            continue
        f = line.strip().split(" ")
        if not line.startswith("\t"):
            owner = f[0]
        elif not line.startswith("\t\t") and len(f) >= 3 and f[1].startswith("("):
            out.setdefault(f[2], set()).add((owner, f[0], f[1]))
    return out


def intermediary_methods(tiny):
    """{method_ id: {(obfuscated class, obfuscated name, obfuscated descriptor)}} of an "official intermediary" tiny file, v1 or v2."""
    out, owner = {}, None
    for line in tiny.splitlines():
        f = line.strip("\t").split("\t")
        if f[0] == "c" and not line.startswith("\t"):
            owner = f[1]
        elif f[0] == "m" and line.startswith("\t") and len(f) > 3:
            out.setdefault(f[3], set()).add((owner, f[2], f[1]))
        elif f[0] == "METHOD" and len(f) > 4:
            out.setdefault(f[4], set()).add((f[1], f[3], f[2]))
    return out


class OldGame:
    def __init__(self, classes, ids, names):
        """classes: read() results of the old game; ids: srg_methods(); names: {obfuscated class: Mojang's name}."""
        self.supers = {c[0]: c[1] for c in classes}
        self.ids, self.names = ids, names
        self.calls = {}
        for name, _, methods in classes:
            for (method, desc), invoked in methods:
                for owner, n, d in invoked:
                    self.calls.setdefault((n, d), set()).add((owner, name, method, desc))
        self.seen = {}

    def ancestry(self, c):
        if c not in self.seen:
            self.seen[c] = {c}
            for s in self.supers.get(c, ()):
                self.seen[c] |= self.ancestry(s)
        return self.seen[c]

    def callers(self, srg):
        """The sorted "Class.method" that call the method of this SRG id in the old game, or None when the id is not a vanilla method."""
        if srg not in self.ids:
            return None
        found = set()
        for declaring, name, desc in self.ids[srg]:
            for owner, cls, method, caller_desc in self.calls.get((name, desc), ()):
                if (method, caller_desc) == (name, desc):
                    continue
                if declaring in self.ancestry(owner) or owner in self.ancestry(declaring):
                    found.add(self.names.get(cls, cls).rsplit("/", 1)[-1] + ("" if method == "<ref>" else "." + method))
        return sorted(found)


def load(jar, tsrg, client_txt, tiny=None):
    names = {}
    for line in client_txt.splitlines():
        if line and line[0] not in " #":
            left, right = line.split(" -> ")
            names[right.rstrip(":").replace(".", "/")] = left.replace(".", "/")
    classes = []
    with zipfile.ZipFile(jar) as z:
        for n in z.namelist():
            if n.endswith(".class"):
                classes.append(read(z.read(n)))
    ids = srg_methods(tsrg)
    if tiny:
        ids.update(intermediary_methods(tiny))
    return OldGame(classes, ids, names)
