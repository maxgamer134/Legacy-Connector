#!/usr/bin/env python3
"""What the 1.20.1 Fabric mods of a folder need on 1.21.1: Fabric API, loader API, other libraries, Minecraft members, mixin targets (offline, no Gradle).

usage: fabric_needs.py <jar-dir> --work <dir> [--out report.txt] [--json out.json] [--top 60]

<dir> holds (downloaded by hand, never committed): inter.jar (net.fabricmc:intermediary:1.20.1:v2), client.jar + client.txt (Mojang, 1.20.1),
fabric-api.jar (Fabric API for 1.20.1), ffapi.jar (Forgified Fabric API for 1.21.1).

Reads class files only and runs nothing. Every name goes intermediary -> Mojang 1.20.1 -> the class renames of forward/1.20.1/mc-classes.tsv, then:
- a Fabric API or loader reference is looked up in the Forgified jar (class, then member with its descriptor along the hierarchy); a gone one that
  forward/fabric-1.20.1 has a row for is "covered";
- a Minecraft reference is looked up in the 1.21.1 member index of the tables, then in the rows of mc-calls/mc-fields/mc-members/... ("covered" = a row
  of that name, or a bridge row for a super call, whose owner lies on the class's 1.20.1 hierarchy; whether the row's helper does the right thing is not checked);
- overrides: a mod method with an intermediary name whose Minecraft method 1.21.1 lacks, unless mc-bridges/mc-overrides/... name it;
- mixins: the target classes, and the methods that injectors, @Shadow, @Accessor and @Invoker name.
Limits: reflection and strings are not seen; a mod's own subclass of a Minecraft class is followed only inside its jar; the code of nested libraries is
listed, not scanned, except with --nested. Counts are jars, not call sites.
"""
import argparse, collections, gzip, io, json, pathlib, re, struct, sys, zipfile

sys.path.insert(0, str(pathlib.Path(__file__).parent))
from forward_delta_mojang import Mojang, map_desc, parse_class  # noqa: E402

[_s.reconfigure(encoding="utf-8", errors="replace") for _s in (sys.stdout, sys.stderr) if hasattr(_s, "reconfigure")]
TABLES = pathlib.Path(__file__).resolve().parents[2] / "loader/src/main/resources/legacyconnector/forward/1.20.1"
ID = re.compile(r"^(?:method|field|comp)_\d+$")
STAGE = TABLES.parent / "fabric-1.20.1"       # the rows for Fabric API itself
MC = ("net/minecraft/", "com/mojang/blaze3d/", "com/mojang/math/", "com/mojang/realmsclient/")


# ---- annotations -----------------------------------------------------------------------------------------------------------------------------
def annotations(data):
    """(class annotations, [(kind, name, desc, annotations)]) with annotations = [(type, {element: value})]."""
    n = struct.unpack_from(">H", data, 8)[0]
    p, i, cp = 10, 1, [None] * n
    while i < n:
        t = data[p]
        if t == 1:
            ln = struct.unpack_from(">H", data, p + 1)[0]
            cp[i] = data[p + 3:p + 3 + ln].decode("utf-8", "replace")
            p += 3 + ln
        else:
            if t in (3, 4):
                cp[i] = struct.unpack_from(">i" if t == 3 else ">f", data, p + 1)[0]
            p += {3: 5, 4: 5, 5: 9, 6: 9, 7: 3, 8: 3, 15: 4, 16: 3, 19: 3, 20: 3}.get(t, 5)
            i += t in (5, 6)
        i += 1
    u2 = lambda q: struct.unpack_from(">H", data, q)[0]

    def value(q):
        tag = chr(data[q])
        if tag == "e":
            return cp[u2(q + 3)], q + 5
        if tag == "@":
            return annotation(q + 1)
        if tag == "[":
            cnt, q, out = u2(q + 1), q + 3, []
            for _ in range(cnt):
                v, q = value(q)
                out.append(v)
            return out, q
        return cp[u2(q + 1)], q + 3

    def annotation(q):
        typ, cnt, q, out = cp[u2(q)], u2(q + 2), q + 4, {}
        for _ in range(cnt):
            name = cp[u2(q)]
            out[name], q = value(q + 2)
        return (typ, out), q

    def attributes(q):
        found = []
        cnt, q = u2(q), q + 2
        for _ in range(cnt):
            name, ln = cp[u2(q)], struct.unpack_from(">I", data, q + 2)[0]
            if name in ("RuntimeVisibleAnnotations", "RuntimeInvisibleAnnotations"):
                r = q + 8
                for _ in range(u2(q + 6)):
                    a, r = annotation(r)
                    found.append(a)
            q += 6 + ln
        return found, q

    p += 6
    p += 2 + 2 * u2(p)
    members = []
    for kind in "FM":
        cnt, p = u2(p), p + 2
        for _ in range(cnt):
            nm, ds = cp[u2(p + 2)], cp[u2(p + 4)]
            a, p = attributes(p + 6)
            members.append((kind, nm, ds, a))
    return attributes(p)[0], members


def lambdas(data):
    """(interface, method name, erased method descriptor) of every lambda and method reference the class makes."""
    if b"LambdaMetafactory" not in data:
        return []
    n = struct.unpack_from(">H", data, 8)[0]
    p, i, cp = 10, 1, [None] * n
    while i < n:
        t = data[p]
        if t == 1:
            ln = struct.unpack_from(">H", data, p + 1)[0]
            cp[i] = data[p + 3:p + 3 + ln].decode("utf-8", "replace")
            p += 3 + ln
        else:
            if t == 16:
                cp[i] = ("T", struct.unpack_from(">H", data, p + 1)[0])
            elif t in (12, 18):
                cp[i] = (t,) + struct.unpack_from(">HH", data, p + 1)
            p += {3: 5, 4: 5, 5: 9, 6: 9, 7: 3, 8: 3, 15: 4, 16: 3, 19: 3, 20: 3}.get(t, 5)
            i += t in (5, 6)
        i += 1
    u2 = lambda q: struct.unpack_from(">H", data, q)[0]
    p += 6
    p += 2 + 2 * u2(p)

    def attributes(q):
        cnt, q, out = u2(q), q + 2, []
        for _ in range(cnt):
            ln = struct.unpack_from(">I", data, q + 2)[0]
            out.append((cp[u2(q)], q + 6))
            q += 6 + ln
        return out, q

    for _ in range(2):
        cnt, p = u2(p), p + 2
        for _ in range(cnt):
            _, p = attributes(p + 6)
    boot = []
    for name, q in attributes(p)[0]:
        if name == "BootstrapMethods":
            cnt, q = u2(q), q + 2
            for _ in range(cnt):
                na = u2(q + 2)
                boot.append([u2(q + 4 + 2 * k) for k in range(na)])
                q += 4 + 2 * na
    out = []
    for e in cp:
        if isinstance(e, tuple) and e[0] == 18 and e[1] < len(boot) and boot[e[1]]:
            first = cp[boot[e[1]][0]]
            nt = cp[e[2]]
            ret = cp[nt[2]].split(")")[1]
            if isinstance(first, tuple) and first[0] == "T" and ret.startswith("L"):
                out.append((ret[1:-1], cp[nt[1]], cp[first[1]]))
    return out


# ---- names and APIs --------------------------------------------------------------------------------------------------------------------------
class Api:
    """classes {name: (super, [interfaces])}, methods {owner: {(name, desc)}}, fields {owner: {(name, desc)}}."""

    def __init__(self):
        self.classes, self.methods, self.fields = {}, collections.defaultdict(set), collections.defaultdict(set)

    def up(self, owner):
        seen, todo = [], [owner]
        while todo:
            c = todo.pop(0)
            if c and c not in seen:
                seen.append(c)
                s = self.classes.get(c)
                if s:
                    todo += [s[0]] + list(s[1])
        return seen

    def find(self, owner, name, desc, field):
        """'ok', 'shape' (the name exists with another descriptor) or None."""
        shape = None
        for c in self.up(owner):
            for n, d in (self.fields if field else self.methods).get(c, ()):
                if n == name:
                    if d == desc:
                        return "ok"
                    shape = "shape"
        return shape


class Names:
    """Intermediary 1.20.1 -> Mojang 1.20.1 names."""

    def __init__(self, work):
        moj = Mojang((work / "client.txt").read_text(encoding="utf-8"))
        look = {}
        for mc, items in moj.members.items():
            for kind, nm, desc, obf in items:
                look[moj.moj2obf[mc], obf, desc if kind == "M" else None] = nm
        self.cls, self.id, self.moj, self.look = {}, {}, moj, look
        tiny = zipfile.ZipFile(work / "inter.jar").read("mappings/mappings.tiny").decode("utf-8").splitlines()
        cur = None
        for line in tiny[1:]:
            q = line.split("\t")
            if q[0] == "c":
                cur = q[1]
                self.cls[q[2]] = moj.obf2moj.get(cur, cur)
            elif len(q) > 4 and q[1] in "fm":
                d = map_desc(q[2], moj.obf2moj) if q[1] == "m" else None
                nm = look.get((cur, q[3], d))
                if nm:
                    self.id[q[4]] = nm

    def desc(self, d):
        return map_desc(d, self.cls)


def rename(names, new):
    """Class renames also for the inner classes of a renamed class."""
    if names in new:
        return new[names]
    cut = names.rfind("$")
    return rename(names[:cut], new) + names[cut:] if cut > 0 else names


def rows(name, folder=None):
    p = (folder or TABLES) / name
    if not p.exists():
        return []
    return [l.split("\t") for l in p.read_text(encoding="utf-8-sig").splitlines() if l and l[0] != "#"]


def jars_in(z, wanted=lambda n: True):
    return [(n, zipfile.ZipFile(io.BytesIO(z.read(n)))) for n in z.namelist() if n.endswith(".jar") and wanted(n)]


def add_classes(api, z, cls, member, new, prefix=None):
    for n in z.namelist():
        if not n.endswith(".class") or (prefix and not n.startswith(prefix)) or n.startswith("META-INF/"):
            continue
        c, sup, ifs, ms, fs, _, _ = parse_class(z.read(n))
        c, sup, ifs = new(cls(c)), new(cls(sup)) if sup else None, [new(cls(i)) for i in ifs]
        d = lambda t: re.sub(r"L([^;]+);", lambda m: "L" + new(cls(m.group(1))) + ";", t)
        api.classes[c] = (sup, ifs)
        api.methods[c] |= {(member(m[0]), d(m[1])) for m in ms}
        api.fields[c] |= {(member(f[0]), d(f[1])) for f in fs}


def read_all(nested, z, depth=0):
    """Mod ids of a jar's nested jars, all levels."""
    out = {}
    for n, j in jars_in(z):
        try:
            meta = json.loads(j.read("fabric.mod.json").decode("utf-8", "replace"), strict=False)
            out[meta["id"]] = (meta.get("version", ""), j)
        except Exception:
            out[re.sub(r"[-_]\d.*", "", n.rsplit("/", 1)[-1])] = ("", j)
        if depth < 3:
            out.update(read_all(nested, j, depth + 1))
    return out


def as_list(v):
    return v if isinstance(v, list) else [] if v is None else [v]


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("jars")
    ap.add_argument("--work", required=True)
    ap.add_argument("--out")
    ap.add_argument("--json")
    ap.add_argument("--top", type=int, default=60)
    ap.add_argument("--nested", action="store_true", help="also scan the nested jars that are not Fabric API (counted for the outer jar)")
    a = ap.parse_args()
    work = pathlib.Path(a.work)
    names = Names(work)
    classmap = {q[0]: q[1] for q in rows("mc-classes.tsv") if len(q) > 1}
    new = lambda c: rename(c, classmap)
    cls = lambda c: names.cls.get(c, c)
    member = lambda n: names.id.get(n, n)
    conv = lambda c: new(cls(c))
    dconv = lambda t: re.sub(r"L([^;]+);", lambda m: "L" + conv(m.group(1)) + ";", t)

    # Minecraft 1.20.1 (Mojang names, class renames applied) and 1.21.1 (the tables' index, NeoForge's additions included)
    old, target = Api(), Api()
    with zipfile.ZipFile(work / "client.jar") as z:
        o2m = names.moj.obf2moj
        for n in z.namelist():
            if n.endswith(".class"):
                c, sup, ifs, ms, fs, _, _ = parse_class(z.read(n))
                if c not in o2m:
                    continue
                k = new(o2m[c])
                od = lambda t: re.sub(r"L([^;]+);", lambda m: "L" + new(o2m.get(m.group(1), m.group(1))) + ";", t)
                old.classes[k] = (new(o2m.get(sup, sup)), [new(o2m.get(i, i)) for i in ifs])
                old.methods[k] |= {(names.look.get((c, m[0], map_desc(m[1], o2m)), m[0]), od(m[1])) for m in ms}
                old.fields[k] |= {(names.look.get((c, f[0], None), f[0]), od(f[1])) for f in fs}
    for l in gzip.open(TABLES / "mc-hierarchy.tsv.gz", "rt", encoding="utf-8"):
        q = l.rstrip("\n").split("\t")
        target.classes[q[0]] = (q[1], q[2].split(",") if len(q) > 2 and q[2] else [])
    for idx in ("mc-members.index.gz", "mc-private.index.gz"):
        for l in gzip.open(TABLES / idx, "rt", encoding="utf-8"):
            q = l.rstrip("\n").split("\t")
            target.classes.setdefault(q[0], (None, []))
            for part in q[1:]:
                for m in part.split(" "):
                    if "(" in m:
                        k = m.index("(")
                        target.methods[q[0]].add((m[:k], m[k:]))
                    elif ":" in m:
                        k = m.index(":")
                        target.fields[q[0]].add((m[:k], m[k + 1:]))
                    elif m:
                        target.fields[q[0]].add((m, ""))
    typed = any(d for s in target.fields.values() for _, d in s)

    api_classes = {q[0]: q[1] for q in rows("mc-classes.tsv", STAGE)}
    api_rows = {(q[0], q[1], q[2].split("@")[0]) for f in ("mc-calls.tsv", "mc-fields.tsv", "mc-bridges.tsv", "lib-lambdas.tsv", "mc-members.tsv") for q in rows(f, STAGE)}
    api_owners = {owner for owner, _, _ in api_rows}   # a class that is gone, but whose members have rows: they are counted one by one

    def api_covered(owner, name, desc):
        """A row of the Fabric stage for a gone member of the API (or the stand-in of its whole class)."""
        final = re.sub(r"L([^;]+);", lambda m: "L" + api_classes.get(m.group(1), m.group(1)) + ";", desc)
        return owner in api_classes or (owner, name, final) in api_rows or (owner, name, "*") in api_rows

    covered = collections.defaultdict(set)     # member name -> owners with a row
    for f in ("mc-calls.tsv", "mc-fields.tsv", "mc-members.tsv"):
        for q in rows(f):
            covered[re.sub(r"^\$[gs]et\$", "", q[1])].add(q[0])
    for q in rows("mc-bridges.tsv"):               # super.load(tag) and the like: the bridge rows carry the call too
        covered[q[1]].add(q[0])
    literals = set()                               # members a pass of the loader handles in code (recipe serializers, ...)
    for f in (TABLES.parents[3] / "java/org/kylebeep/legacyconnector/loader/transform").glob("*.java"):
        literals |= set(re.findall(r'"([a-z]\w{3,})"', f.read_text(encoding="utf-8")))
    bridged = collections.defaultdict(set)
    for f in ("mc-bridges.tsv", "mc-overrides.tsv", "mc-members.tsv"):
        for q in rows(f):
            bridged[q[1]].add(q[0])
    mixrows = collections.defaultdict(set)
    for f in ("mixin-targets.tsv", "stand-in-mixin-targets.tsv"):
        for q in rows(f):
            if len(q) > 2:
                (mixrows[q[2]] if len(q[0]) < 3 else mixrows[q[1]]).add(q[1] if len(q[0]) < 3 else q[0])

    # Fabric API of both sides
    fold, fnew = Api(), Api()
    with zipfile.ZipFile(work / "fabric-api.jar") as z:
        for _, j in jars_in(z):
            add_classes(fold, j, cls, member, new, "net/fabricmc/")
    with zipfile.ZipFile(work / "ffapi.jar") as z:
        stack = [z]
        while stack:
            y = stack.pop()
            add_classes(fnew, y, lambda c: c, lambda n: n, lambda c: c, "net/fabricmc/")
            stack += [j for _, j in jars_in(y)]
    for api, mc in ((fold, old), (fnew, target)):      # a Fabric class that extends a Minecraft one inherits its members
        for k, v in mc.classes.items():
            api.classes.setdefault(k, v)
        for k in mc.methods:
            api.methods[k] |= mc.methods[k]
        for k in mc.fields:
            api.fields[k] |= mc.fields[k]

    T = collections.defaultdict(lambda: collections.defaultdict(set))   # table -> key -> jars
    info, count = {}, collections.Counter()
    library_code = collections.Counter()

    def scan(z, jar, own):
        raw = {}
        for n in z.namelist():
            if n.endswith(".class") and not n.startswith("META-INF/"):
                try:
                    raw[n[:-6]] = z.read(n)
                except Exception:
                    count["unreadable"] += 1
        parsed = {}
        for n, data in raw.items():
            try:
                parsed[n] = parse_class(data)
            except Exception:
                count["unreadable"] += 1
        local = {c[0]: (conv(c[1]) if c[1] else None, [conv(i) for i in c[2]]) for c in parsed.values()}

        def supers(c):
            """The Minecraft and Fabric classes the jar's class c reaches first, and the jar's own classes on the way."""
            out, mine, todo = [], [], [c]
            while todo:
                x = todo.pop(0)
                if x in local:
                    if x not in mine:
                        mine.append(x)
                        todo += [y for y in [local[x][0]] + local[x][1] if y]
                elif x not in out:
                    out.append(x)
            return out, mine

        for c, sup, ifs, ms, fs, refs, acc in parsed.values():
            for kind, owner, name, desc in refs:
                if owner is None:
                    continue
                if kind == "C":
                    owner = owner.lstrip("[")
                    if owner.startswith("L"):
                        owner = owner[1:].rstrip(";")
                    if len(owner) < 2 or owner in local:
                        continue
                    o = conv(owner)
                    if o.startswith("net/fabricmc/loader/") or o.startswith("net/fabricmc/api/"):
                        T["loader-class" if o in fnew.classes else "loader-class-gone"][o].add(jar)
                    elif o.startswith("net/fabricmc/fabric/"):
                        T["api-class"][o].add(jar)
                        if o not in fnew.classes:
                            T["api-class-covered" if o in api_classes or o in api_owners else "api-class-gone"][o].add(jar)
                    elif o.startswith(MC):
                        if o not in target.classes and not o.startswith("org/kylebeep/"):
                            T["mc-class-gone"][o].add(jar)
                    elif not o.startswith(("java/", "javax/", "org/spongepowered/", "org/objectweb/", "org/slf4j", "com/google/", "org/joml/", "it/unimi/", "org/lwjgl",
                                           "com/mojang/", "org/apache/", "io/netty/", "org/jetbrains/", "org/intellij/", "com/llamalad7/", "org/kylebeep/")):
                        T["other"]["/".join(o.split("/")[:3 if o.startswith(("com/", "net/", "dev/", "io/", "org/", "me/", "eu/", "team/")) else 2])].add(jar)
                    continue
                field = kind == "F"
                nm, d = member(name), dconv(desc)
                starts = [conv(owner)]
                if owner in local:
                    outs, mine = supers(owner)
                    if any((name, desc) in [(m[0], m[1]) for m in (parsed[x][4] if field else parsed[x][3])] for x in mine if x in parsed):
                        continue
                    starts = outs
                fab = [s for s in starts if s.startswith("net/fabricmc/")]
                mcs = [s for s in starts if s.startswith(MC) or s.startswith("org/kylebeep/")]
                if fab and (owner not in local or any(fold.find(s, nm, d, field) for s in fab)):
                    s = fab[0]
                    key = f"{s}.{nm}{':' if field else ''}{d}"
                    if nm in ("equals", "hashCode", "toString", "getClass", "ordinal", "name") or any(
                            x.startswith("java/") and x != "java/lang/Object" for x in fold.up(s)) and fold.find(s, nm, d, field) is None:
                        continue
                    if s.startswith("net/fabricmc/loader/") or s.startswith("net/fabricmc/api/"):
                        T["loader-member"][key].add(jar)
                        if s in fnew.classes and fnew.find(s, nm, d, field) != "ok":
                            T["loader-member-gone"][key].add(jar)
                        continue
                    T["api-member"][key].add(jar)
                    r = fnew.find(s, nm, d, field) if s in fnew.classes else "class"
                    if r != "ok":
                        T["api-member-covered" if api_covered(s, nm, d) else "api-member-gone"][key + ("" if r is None else "  [class gone]" if r == "class" else "  [other shape]")].add(jar)
                    continue
                if not mcs:
                    continue
                if not (ID.match(name) or name == "<init>" or owner not in local):
                    continue
                verdicts = [old.find(s, nm, d, field) for s in mcs]
                s = mcs[0] if "ok" not in verdicts else mcs[verdicts.index("ok")]
                if s not in target.classes:
                    continue                       # counted as a missing class, or a stand-in of the layer
                r = target.find(s, nm, d if (not field or typed) else "", field)
                if r == "ok":
                    continue
                key = f"{s}.{nm}{':' if field else ''}{d}"
                if covered[nm] & set(old.up(s) + target.up(s) + [s]):
                    T["mc-member-covered"][key].add(jar)
                elif verdicts and "ok" not in verdicts and fold.find(s, nm, d, field) != "ok" and not ID.match(name) and nm != "<init>":
                    # inherited from the JDK (Enum.ordinal, List.add) or
                    if not any(x.startswith("java/") and x != "java/lang/Object" for x in old.up(s)) and nm not in ("equals", "hashCode", "toString", "getClass"):
                        T["mc-member-injected"][key].add(jar)       # not a member of 1.20.1 either: an interface Fabric API or a mixin adds
                elif nm in literals:
                    T["mc-member-in-code"][key].add(jar)
                else:
                    T["mc-member-gone"][key + ("  [other shape]" if r else "")].add(jar)
            # overrides
            outs = [s for s in supers(c)[0] if s.startswith(MC) or s.startswith("net/fabricmc/")]
            for m in ms:
                fabric = [s for s in outs if s.startswith("net/fabricmc/fabric/") and not s.startswith(MC)]
                nm, d = member(m[0]), dconv(m[1])
                if fabric and m[0][0] != "<" and not ID.match(m[0]):
                    for s in fabric:
                        if (nm, d) in {x for k in fold.up(s) if k.startswith("net/fabricmc/") for x in fold.methods.get(k, ())} \
                                and (s not in fnew.classes or fnew.find(s, nm, d, False) != "ok"):
                            T["api-override-covered" if api_covered(s, nm, d) else "api-override-gone"][f"{s}.{nm}{d}"].add(jar)
                if not ID.match(m[0]) or m[0] not in names.id:
                    continue
                for s in outs:
                    if old.find(s, nm, d, False) == "ok" and s in target.classes and target.find(s, nm, d, False) != "ok":
                        own_ = next((k for k in reversed(old.up(s)) if (nm, d) in old.methods.get(k, ())), s)
                        key = f"{own_}.{nm}{d}"
                        T["override-covered" if bridged[nm] & set(old.up(s) + target.up(s)) else "override-in-code" if nm in literals else "override-gone"][key].add(jar)
                        break
        # lambdas and method references of an interface whose method changed
        for data in raw.values():
            try:
                found = lambdas(data)
            except Exception:
                count["unreadable"] += 1
                continue
            for iface, name, desc in found:
                if iface in local:
                    continue
                s, nm, d = conv(iface), member(name), dconv(desc)
                if s.startswith("net/fabricmc/fabric/"):
                    if s not in fnew.classes or fnew.find(s, nm, d, False) != "ok":
                        T["api-lambda-covered" if api_covered(s, nm, d) else "api-lambda-gone"][f"{s}.{nm}{d}" + ("" if s in fnew.classes else "  [class gone]")].add(jar)
                elif s.startswith(MC) and s in target.classes and target.find(s, nm, d, False) != "ok" and old.find(s, nm, d, False) == "ok":
                    up = set(old.up(s) + target.up(s))
                    T["lambda-covered" if (bridged[nm] | covered[nm]) & up else "lambda-gone"][f"{s}.{nm}{d}"].add(jar)
        # mixins
        refmap = {}
        for n in z.namelist():
            if n.endswith("refmap.json"):
                try:
                    refmap.update({k: v for k, v in json.loads(z.read(n)).get("mappings", {}).items()})
                except Exception:
                    pass
        for n, data in raw.items():
            if b"Lorg/spongepowered/asm/mixin/Mixin;" not in data:
                continue
            try:
                ca, members = annotations(data)
            except Exception:
                count["unreadable"] += 1
                continue
            mix = [v for t, v in ca if t == "Lorg/spongepowered/asm/mixin/Mixin;"]
            if not mix:
                continue
            count["mixins"] += 1
            info[jar]["mixins"] += 1
            targets = [t[1:-1] if t.startswith("L") else t for t in as_list(mix[0].get("value"))]
            targets += [refmap.get(n, {}).get(t, t).replace(".", "/") for t in as_list(mix[0].get("targets"))]
            targets = [conv(t) for t in targets]
            mcs = [t for t in targets if t.startswith(MC) or t.startswith("org/kylebeep/")]
            for t in targets:
                if t.startswith(MC):
                    T["mixin-target"][t].add(jar)
                    if t not in target.classes:
                        T["mixin-target-gone"][t].add(jar)
                elif not t.startswith("org/kylebeep/"):
                    T["mixin-target-other"]["/".join(t.split("/")[:4])].add(jar)
            live = [t for t in mcs if t in target.classes]
            if not live:
                continue
            for kind, nm, ds, anns in members:
                for typ, v in anns:
                    simple = typ.rsplit("/", 1)[-1].rstrip(";")
                    if simple == "Shadow" and ID.match(nm):
                        wanted = [(nm, ds, kind == "F")]
                    elif simple == "Overwrite" and ID.match(nm):
                        wanted = [(nm, ds, False)]
                    elif simple in ("Accessor", "Invoker") and v.get("value"):
                        s = refmap.get(n, {}).get(v["value"], v["value"])
                        wanted = [("INIT", s, None)] if s == "<init>" else [(s, None, simple == "Accessor")]
                    elif "method" in v:
                        wanted = [(refmap.get(n, {}).get(x, x), None, False) for x in as_list(v["method"]) if isinstance(x, str)]
                    else:
                        continue
                    for w, d, field in wanted:
                        if w == "INIT":
                            continue
                        if d is None:
                            w = re.sub(r"^L[^;]+;", "", w)
                            cut = min([i for i in (w.find("("), w.find(":")) if i >= 0] or [len(w)])
                            w, d = w[:cut], w[cut:].lstrip(":") or None
                        w, d = member(w), dconv(d) if d else None
                        if "*" in w or not w or w.startswith("lambda$") or w.startswith("method_"):
                            count["mixin members not resolved"] += 1
                            continue
                        count["mixin members"] += 1
                        t = live[0]
                        have = target.fields if field else target.methods
                        same = [x for x in have.get(t, ()) if x[0] == w]
                        ok = bool(same) if d is None or (field and not typed) else (w, d) in same
                        if ok or w == "<clinit>":
                            continue
                        in_old = any(x[0] == w and (d is None or x[1] == d) for x in (old.fields if field else old.methods).get(t, ()))
                        key = f"{t}.{w}{':' if field else ''}{d or ''}  @{simple}"
                        if t in mixrows[w] or t in covered[w]:
                            T["mixin-member-covered"][key].add(jar)
                            count["mixin members covered"] += 1
                        else:
                            T["mixin-member-gone" if in_old else "mixin-member-odd"][key].add(jar)
                            count["mixin members gone" if in_old else "mixin members odd"] += 1

    jars = sorted(pathlib.Path(a.jars).glob("*.jar"))
    provided = {}
    for jp in jars:
        try:
            z = zipfile.ZipFile(jp)
            meta = json.loads(z.read("fabric.mod.json").decode("utf-8", "replace"), strict=False)
        except Exception as e:
            print("not a Fabric mod jar:", jp.name, e, file=sys.stderr)
            continue
        info[jp.name] = i = dict(id=meta["id"], version=meta.get("version", ""), depends=sorted(meta.get("depends", {})), mixins=0,
                                 entrypoints=sorted(meta.get("entrypoints", {})), widener=bool(meta.get("accessWidener")),
                                 language=sorted({e.get("adapter", "") for v in meta.get("entrypoints", {}).values() for e in as_list(v) if isinstance(e, dict)} - {""}))
        nested = read_all({}, z)
        i["nested"] = sorted(k for k in nested if not (k.startswith("fabric-") and k not in ("fabric-language-kotlin", "fabric-permissions-api-v0")))
        provided[meta["id"]] = jp.name
        for d in i["depends"]:
            T["depends"][d].add(jp.name)
        for d in i["nested"]:
            T["nested"][d].add(jp.name)
        for e in i["entrypoints"]:
            T["entrypoint"][e].add(jp.name)
        for la in i["language"]:
            T["language"][la].add(jp.name)
        if i["widener"]:
            T["widener"]["access widener"].add(jp.name)
        scan(z, jp.name, True)
        if a.nested:
            for k, (_, j) in nested.items():
                if k in i["nested"]:
                    scan(j, jp.name, False)

    out = [f"{len(info)} Fabric mod jars; " + ", ".join(f"{v} {k}" for k, v in sorted(count.items()))]
    clean = lambda tabs: sum(1 for j in info if not any(j in js for t in tabs for js in T[t].values()))
    bad = ("api-class-gone", "api-member-gone", "api-override-gone", "api-lambda-gone")
    mcbad = ("mc-class-gone", "mc-member-gone", "override-gone", "lambda-gone")
    mixbad = ("mixin-target-gone", "mixin-member-gone")
    out.append(f"jars without an open Fabric API gap {clean(bad)}, without an open Minecraft gap {clean(mcbad)}, without an open mixin gap {clean(mixbad)}, "
               f"without any {clean(bad + mcbad + mixbad)}")
    out.append("jars with mixins %d; with an access widener %d" % (sum(1 for i in info.values() if i["mixins"]), len(T["widener"]["access widener"])))
    for t in ("depends", "nested", "entrypoint", "language", "other", "loader-class", "loader-class-gone", "loader-member", "loader-member-gone", "api-class", "api-class-gone", "api-member-gone",
              "api-override-gone", "api-lambda-gone", "lambda-gone", "lambda-covered", "api-member", "mc-class-gone", "mc-member-gone", "mc-member-in-code", "mc-member-injected", "override-gone", "override-in-code", "mixin-target-gone", "mixin-member-gone",
              "mixin-target-other", "mixin-member-odd", "mc-member-covered", "override-covered", "mixin-member-covered", "mixin-target"):
        d = T[t]
        out.append(f"\n== {t}: {len(d)} different, {len(set().union(*d.values()) if d else ())} jars")
        for k, js in sorted(d.items(), key=lambda e: (-len(e[1]), e[0]))[:a.top]:
            out.append(f"{len(js):4d}  {k}" + (f"   ({', '.join(sorted(info[j]['id'] for j in js))})" if len(js) <= 2 else ""))
    text = "\n".join(out)
    if a.out:
        pathlib.Path(a.out).write_text(text + "\n", encoding="utf-8")
    else:
        print(text)
    if a.json:
        pathlib.Path(a.json).write_text(json.dumps(dict(info=info, tables={t: {k: sorted(v) for k, v in d.items()} for t, d in T.items()}), indent=0), encoding="utf-8")


if __name__ == "__main__":
    main()
