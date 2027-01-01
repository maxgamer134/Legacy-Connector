#!/usr/bin/env python3
"""Joins Minecraft 1.13.2's MCP names to Mojang's 1.14.4 names. Mojang published no mappings before 1.14.4, so 1.13.2 is named through 1.14.4:
a member whose SRG id 1.14.4 kept takes that member's Mojang name; a class is paired by the evidence below. This is the reference implementation the
measuring tool uses (delta_1132.py); the build does the same in loader/.../mapping/SrgJoin1132.java (test: SrgJoin1132Test).

Class evidence, strongest first (a pair is one to one; hand rows win):
  id     the ids of the class's members, most of them in one 1.14.4 class
  name   the MCP class name is the same in both versions (after the ids: 1.13's potion.Potion is 1.14's potion.Effect, and 1.14's Potion was PotionType)
  desc   the class sits where that class sits in the descriptors of methods both versions have (same id, same number of arguments)
  enum   an enum with the same constants (MCPConfig keeps constant names), at least two, unique in both versions
  style  the 1.14 naming style of the 1.13 name (EntityCow -> CowEntity), when exactly one unpaired 1.14 class has it
  inner  the inner class of a paired class with the same inner name
  merged the ids say so, but another class has that place already: 1.14 made one class of two (not one to one)
  hand   forward/1.13.2/class-pairs-hand.tsv
"""
import collections, re, zipfile

TYPES = re.compile(r"\[*(?:L[^;]+;|[BCDFIJSZV])")


def types(desc):
    a, r = desc[1:].split(")")
    return TYPES.findall(a) + [r]


# the affixes 1.14's names moved from the front to the back of a class name, per kind of class: (1.13 prefix, 1.14 suffix)
AFFIXES = [("TileEntity", "TileEntity"), ("Entity", "Entity"), ("Item", "Item"), ("Block", "Block"), ("Model", "Model"), ("Render", "Renderer"), ("Gui", "Screen"),
           ("Gui", "Gui"), ("Layer", "Layer"), ("GenLayer", "Layer"), ("Container", "Container"), ("Particle", "Particle"), ("EntityAI", "Goal"), ("NBTTag", "NBT")]


def restyled(simple):
    """The 1.14-style names of a 1.13 class's simple name (EntityCow -> CowEntity, SPacketChat -> SChatPacket)."""
    head, _, tail = simple.partition("$")
    tail = "$" + tail if tail else ""
    out = [head[len(p):] + s + tail for p, s in AFFIXES if head.startswith(p) and len(head) > len(p)]
    out += [head[0] + head[7:] + "Packet" + tail for _ in (0,) if head.startswith(("SPacket", "CPacket")) and len(head) > 7]
    return out


class Tsrg:
    """config/joined.tsrg of an MCPConfig zip (tsrg1), in MCP class names."""

    def __init__(self, zip_path):
        self.obf2mcp, raw, cur = {}, [], None
        for line in zipfile.ZipFile(zip_path).read("config/joined.tsrg").decode("utf-8").splitlines():
            if not line.strip():
                continue
            if line[0] != "\t":
                cur, name = line.split(" ")
                self.obf2mcp[cur] = name
            else:
                raw.append((cur, line.strip().split(" ")))
        self.classes = set(self.obf2mcp.values())
        self.fields = collections.defaultdict(list)    # class -> [(obf, id or plain name)]
        self.methods = collections.defaultdict(list)   # class -> [(obf, descriptor in MCP names, id or plain name)]
        self.id_desc, self.id_owners = {}, collections.defaultdict(set)
        for obf, p in raw:
            c = self.obf2mcp[obf]
            if len(p) == 2:
                self.fields[c].append((p[0], p[1]))
                if p[1].startswith("field_"):
                    self.id_owners[p[1]].add(c)
            else:
                d = re.sub(r"L([^;]+);", lambda m: "L" + self.obf2mcp.get(m.group(1), m.group(1)) + ";", p[1])
                self.methods[c].append((p[0], d, p[2]))
                if p[2].startswith("func_"):
                    self.id_desc.setdefault(p[2], d)
                    self.id_owners[p[2]].add(c)

    def constants(self, c):
        return frozenset(n for _, n in self.fields[c] if not n.startswith("field_") and n != "$VALUES" and n.isupper())


def pair_classes(a, b, hand=None):
    """{MCP 1.13.2 class: (MCP 1.14.4 class, evidence)}; hand rows are {1.13.2 class: 1.14.4 class}."""
    pairs, taken = {}, {}

    def put(x, y, why):
        if x not in pairs and y not in taken:
            pairs[x] = (y, why)
            taken[y] = x

    for x, y in (hand or {}).items():
        if x in a.classes and y in b.classes:
            pairs[x] = (y, "hand")                         # two rows may name one class (1.14 merged them)
            if y not in a.classes:                         # else 1.13's class of that name keeps its own place
                taken.setdefault(y, x)
    votes = collections.defaultdict(collections.Counter)
    for i, owners in a.id_owners.items():
        for x in owners:
            if len(owners) == 1 and len(b.id_owners.get(i, ())) == 1:
                votes[x][next(iter(b.id_owners[i]))] += 1
    ranked = sorted(((n, sum(v.values()), x, y) for x, v in votes.items() for y, n in v.items()), key=lambda r: (-r[0], r[2], r[3]))
    for n, total, x, y in ranked:
        if n * 2 > total:
            put(x, y, "id")
    for x in sorted(a.classes & b.classes):
        put(x, x, "name")
    dv = collections.defaultdict(collections.Counter)
    for i, d in a.id_desc.items():
        e = b.id_desc.get(i)
        if not e:
            continue
        s, t = types(d), types(e)
        if len(s) == len(t):
            for u, v in zip(s, t):
                if u.endswith(";") and v.endswith(";") and u.count("[") == v.count("["):
                    x, y = u.lstrip("[")[1:-1], v.lstrip("[")[1:-1]
                    if x in a.classes and y in b.classes:
                        dv[x][y] += 1
    ranked = sorted(((n, sum(v.values()), x, y) for x, v in dv.items() for y, n in v.items()), key=lambda r: (-r[0], r[2], r[3]))
    for n, total, x, y in ranked:
        if n * 2 > total:
            put(x, y, "desc")
    ea, eb = collections.defaultdict(list), collections.defaultdict(list)
    for x in a.classes - set(pairs):
        ea[a.constants(x)].append(x)
    for y in b.classes - set(taken):
        eb[b.constants(y)].append(y)
    for k, xs in ea.items():
        if len(k) >= 2 and len(xs) == 1 and len(eb.get(k, ())) == 1:
            put(xs[0], eb[k][0], "enum")
    bysimple = collections.defaultdict(list)
    for y in b.classes - set(taken):
        bysimple[y.rsplit("/", 1)[-1]].append(y)
    for x in sorted(a.classes - set(pairs)):
        cand = {y for s in restyled(x.rsplit("/", 1)[-1]) for y in bysimple.get(s, ())}
        if len(cand) == 1:
            put(x, next(iter(cand)), "style")
    for x in sorted(a.classes - set(pairs), key=lambda c: c.count("$")):
        if "$" in x:
            outer, inner = x.rsplit("$", 1)
            y = pairs.get(outer, (None,))[0]
            if y and not inner.isdigit() and y + "$" + inner in b.classes:
                put(x, y + "$" + inner, "inner")
    for x in sorted(a.classes - set(pairs)):               # two classes 1.14 made one (IWorldReaderBase and IWorldReader)
        v = votes[x].most_common(1)
        if v and v[0][1] * 2 > sum(votes[x].values()):
            pairs[x] = (v[0][0], "merged")
    return pairs


def read_pairs(path):
    out = {}
    if path.exists():
        for line in path.read_text(encoding="utf-8").splitlines():
            if line and not line.startswith("#"):
                p = line.split("\t")
                out[p[0]] = p[1]
    return out
