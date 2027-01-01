#!/usr/bin/env python3
"""Offline delta scan between two Minecraft versions in MOJANG names, for the in-place Forge pipeline (no Gradle, no game).

Which Minecraft and Forge classes, methods and fields do the jars of a corpus (MCP class names + SRG ids, Forge 1.13 to 1.16) reference
that the NEXT stage's version (the one the layer already hosts) does not have. The worklist of a forward stage (docs/wiki/Legacy-1.15.2-Estimate.md).

usage: forward_delta_mojang.py <jar-dir> --work <dir> [--from 1.15.2] [--to 1.16.5] [--top 80] [--out report.txt] [--json out.json]

<work> caches the downloads (Mojang client.jar + client.txt of both versions, MCPConfig joined.tsrg, the Forge universal jars); nothing there is committed.
Pipeline: every jar reference is turned into Mojang names of the jar's own version (MCP class name -> Mojang through joined.tsrg and client.txt, SRG id ->
Mojang member name), then looked up in the target version's API (the vanilla client jar read through its Mojang mappings, plus the Forge universal jar).
Kinds per reference: class (the target lacks the class; paired with a same-simple-name class when there is exactly one), member (owner exists, no member
of that name in its hierarchy), sig (name exists with other parameters), and for the mods' own methods: override (a method with a Minecraft SRG id that
the target's hierarchy no longer has: the bridge-method candidates). Ranking: by the number of jars that hit it.
"""
import argparse, collections, io, json, pathlib, re, struct, sys, urllib.request, zipfile

[_s.reconfigure(encoding="utf-8", errors="replace") for _s in (sys.stdout, sys.stderr) if hasattr(_s, "reconfigure")]

SOURCES = {
    "1.15.2": dict(mcp="https://maven.minecraftforge.net/de/oceanlabs/mcp/mcp_config/1.15.2-20200515.085601/mcp_config-1.15.2-20200515.085601.zip",
                   forge="https://maven.minecraftforge.net/net/minecraftforge/forge/1.15.2-31.2.57/forge-1.15.2-31.2.57-universal.jar",
                   meta="https://piston-meta.mojang.com/v1/packages/e9d0adb8f642abe422909ede50f651b2b58a3573/1.15.2.json"),
    "1.16.5": dict(mcp="https://maven.minecraftforge.net/de/oceanlabs/mcp/mcp_config/1.16.5-20210115.111550/mcp_config-1.16.5-20210115.111550.zip",
                   forge="https://maven.minecraftforge.net/net/minecraftforge/forge/1.16.5-36.2.39/forge-1.16.5-36.2.39-universal.jar",
                   meta="https://piston-meta.mojang.com/v1/packages/fba9f7833e858a1257d810d21a3a9e3c967f9077/1.16.5.json"),
    "1.16.1": dict(mcp="https://maven.minecraftforge.net/de/oceanlabs/mcp/mcp_config/1.16.1-20200625.160719/mcp_config-1.16.1-20200625.160719.zip",
                   forge="https://maven.minecraftforge.net/net/minecraftforge/forge/1.16.1-32.0.108/forge-1.16.1-32.0.108-universal.jar",
                   meta="https://piston-meta.mojang.com/v1/packages/54fa3af57d041d2771e66d390197b2c0288e697c/1.16.1.json"),
    "1.14.4": dict(mcp="https://maven.minecraftforge.net/de/oceanlabs/mcp/mcp_config/1.14.4-20201018.162339/mcp_config-1.14.4-20201018.162339.zip",
                   forge="https://maven.minecraftforge.net/net/minecraftforge/forge/1.14.4-28.2.26/forge-1.14.4-28.2.26-universal.jar",
                   meta="https://piston-meta.mojang.com/v1/packages/be146d5f66a3627ed0a87c234c4d8dde8ab35098/1.14.4.json"),
}
UA = {"User-Agent": "legacy-connector-delta-scan"}


def fetch(url, dest):
    if not dest.exists():
        dest.parent.mkdir(parents=True, exist_ok=True)
        with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=120) as r:
            dest.write_bytes(r.read())
    return dest


# ---- descriptors -------------------------------------------------------------------------------------------------------------------------
PRIM = {"int": "I", "void": "V", "boolean": "Z", "byte": "B", "char": "C", "short": "S", "long": "J", "float": "F", "double": "D"}


def moj_type(t):
    dims = 0
    while t.endswith("[]"):
        dims += 1
        t = t[:-2]
    return "[" * dims + (PRIM[t] if t in PRIM else "L" + t.replace(".", "/") + ";")


def map_desc(desc, cmap):
    """Applies a class-name map to every L...; of a descriptor."""
    return re.sub(r"L([^;]+);", lambda m: "L" + cmap.get(m.group(1), m.group(1)) + ";", desc)


# ---- class files ---------------------------------------------------------------------------------------------------------------------------
def parse_class(data, members=True):
    """(name, super, interfaces, methods[(name,desc,access)], fields[(name,desc,access)], refs) of a class file; refs = (kind, owner, name, desc)."""
    p = 8
    n = struct.unpack_from(">H", data, p)[0]
    p += 2
    cp = [None] * n
    i = 1
    while i < n:
        t = data[p]
        if t == 1:
            ln = struct.unpack_from(">H", data, p + 1)[0]
            cp[i] = ("U", data[p + 3:p + 3 + ln].decode("utf-8", "replace"))
            p += 3 + ln
        elif t in (3, 4):
            p += 5
        elif t in (5, 6):
            p += 9
            i += 1
        elif t in (7, 8, 16, 19, 20):
            cp[i] = ("C" if t == 7 else "X", struct.unpack_from(">H", data, p + 1)[0])
            p += 3
        elif t in (9, 10, 11, 12, 17, 18):
            a, b = struct.unpack_from(">HH", data, p + 1)
            cp[i] = ({9: "F", 10: "M", 11: "I", 12: "N", 17: "X", 18: "X"}[t], a, b)
            p += 5
        elif t == 15:
            p += 4
        else:
            raise ValueError("cp tag %d" % t)
        i += 1

    def utf(k):
        return cp[k][1]

    def cls(k):
        return utf(cp[k][1])

    access, this, sup, ni = struct.unpack_from(">HHHH", data, p)
    p += 8
    ifaces = []
    for _ in range(ni):
        ifaces.append(cls(struct.unpack_from(">H", data, p)[0]))
        p += 2

    def skip_attrs(p):
        na = struct.unpack_from(">H", data, p)[0]
        p += 2
        for _ in range(na):
            ln = struct.unpack_from(">I", data, p + 2)[0]
            p += 6 + ln
        return p

    fields, methods = [], []
    for target in (fields, methods):
        cnt = struct.unpack_from(">H", data, p)[0]
        p += 2
        for _ in range(cnt):
            acc, nm, ds = struct.unpack_from(">HHH", data, p)
            target.append((utf(nm), utf(ds), acc))
            p = skip_attrs(p + 6)
    refs = []
    for e in cp:
        if e and e[0] in ("F", "M", "I"):
            nt = cp[e[2]]
            refs.append((e[0], cls(e[1]) if cp[e[1]][0] == "C" else None, utf(nt[1]), utf(nt[2])))
        elif e and e[0] == "C":
            refs.append(("C", utf(e[1]), None, None))
    return cls(this), (cls(sup) if sup else None), ifaces, methods, fields, refs, access


# ---- Mojang mappings --------------------------------------------------------------------------------------------------------------------
class Mojang:
    def __init__(self, txt):
        self.moj2obf, self.obf2moj = {}, {}
        self.fields = collections.defaultdict(dict)   # moj class -> {moj name: obf name}
        self.methods = collections.defaultdict(dict)  # moj class -> {(obf name, obf-desc?)...} unused
        cur = None
        self.members = collections.defaultdict(list)  # moj class -> [(kind, moj name, mojdesc-or-type, obf name)]
        mre = re.compile(r"^\s+(?:\d+:\d+:)?(\S+) (\S+?)\((.*?)\)(?::\d+:\d+)? -> (\S+)$")
        fre = re.compile(r"^\s+(\S+) (\S+) -> (\S+)$")
        for line in txt.splitlines():
            if not line or line[0] == "#":
                continue
            if line[0] != " ":
                a, b = line.rstrip(":").split(" -> ")
                cur = a.replace(".", "/")
                o = b.replace(".", "/")
                self.moj2obf[cur] = o
                self.obf2moj[o] = cur
                continue
            m = mre.match(line)
            if m:
                args = "".join(moj_type(x) for x in m.group(3).split(",")) if m.group(3) else ""
                self.members[cur].append(("M", m.group(2), "(" + args + ")" + moj_type(m.group(1)), m.group(4)))
                continue
            m = fre.match(line)
            if m:
                self.members[cur].append(("F", m.group(2), moj_type(m.group(1)), m.group(3)))


def load_api(work, ver):
    """Target-API model of one version in Mojang names: classes {name: (super, ifaces)}, methods {owner: set((name,desc))}, fields {owner: set(name)}."""
    src = SOURCES[ver]
    meta = json.loads(fetch(src["meta"], work / ver / "meta.json").read_text())
    txt = fetch(meta["downloads"]["client_mappings"]["url"], work / ver / "client.txt").read_text(encoding="utf-8")
    jar = fetch(meta["downloads"]["client"]["url"], work / ver / "client.jar")
    moj = Mojang(txt)
    mcp = work / ver / "mcp.zip"
    fetch(src["mcp"], mcp)
    tsrg = zipfile.ZipFile(mcp).read("config/joined.tsrg").decode("utf-8")
    forge = fetch(src["forge"], work / ver / "forge.jar")
    # joined.tsrg (tsrg1): obf class -> MCP class; ids
    mcp2moj, srg_field, srg_method = {}, {}, {}
    obf2mcp = {}
    cur = None
    entries = []
    for line in tsrg.splitlines():
        if not line.strip() or line.startswith("tsrg"):
            continue
        if line[0] != "\t":
            a, b = line.split(" ")
            obf2mcp[a] = b
            cur = a
        else:
            entries.append((cur, line.strip().split(" ")))
    for obf, mcpn in obf2mcp.items():
        if obf in moj.obf2moj:
            mcp2moj[mcpn] = moj.obf2moj[obf]
    # obf member -> moj name, per obf class
    obfname = {}
    for mc, items in moj.members.items():
        o = moj.moj2obf[mc]
        for kind, nm, desc, on in items:
            obfname[(o, kind, on, desc if kind == "F" else None)] = nm
    # obf descriptor -> moj descriptor
    def obf_to_moj(d):
        return map_desc(d, moj.obf2moj)
    # method lookup by (obf class, obf name, moj desc)
    mlook = {}
    for mc, items in moj.members.items():
        o = moj.moj2obf[mc]
        for kind, nm, desc, on in items:
            if kind == "M":
                mlook[(o, on, desc)] = nm
            else:
                mlook[(o, on, None)] = nm
    for obf, p in entries:
        if len(p) == 2:  # field: obf srg
            nm = mlook.get((obf, p[0], None))
            if nm:
                srg_field[p[1]] = nm
        else:           # method: obf desc srg
            nm = mlook.get((obf, p[0], obf_to_moj(p[1])))
            if nm:
                srg_method[p[2]] = (nm, obf_to_moj(p[1]))
    # ---- vanilla API from the client jar
    classes, methods, fields = {}, collections.defaultdict(set), collections.defaultdict(set)
    with zipfile.ZipFile(jar) as z:
        for n in z.namelist():
            if not n.endswith(".class"):
                continue
            c, sup, ifs, ms, fs, _, acc = parse_class(z.read(n))
            mc = moj.obf2moj.get(c)
            if mc is None:
                continue
            classes[mc] = (moj.obf2moj.get(sup, sup), [moj.obf2moj.get(i, i) for i in ifs])
            for nm, d, a in ms:
                mn = mlook.get((c, nm, obf_to_moj(d)), nm)
                methods[mc].add((mn, obf_to_moj(d)))
            for nm, d, a in fs:
                fields[mc].add(mlook.get((c, nm, None), nm))
    # ---- forge API: class names MCP -> Mojang, member ids -> Mojang names
    fclasses = {}
    with zipfile.ZipFile(forge) as z:
        for n in z.namelist():
            if not n.endswith(".class") or not n.startswith("net/minecraftforge/"):
                continue
            c, sup, ifs, ms, fs, _, acc = parse_class(z.read(n))
            sc = lambda x: mcp2moj.get(x, x)
            classes[c] = (sc(sup) if sup else None, [sc(i) for i in ifs])
            for nm, d, a in ms:
                nm2 = srg_method.get(nm, (nm,))[0] if nm.startswith("func_") else nm
                methods[c].add((nm2, map_desc(d, mcp2moj)))
            for nm, d, a in fs:
                fields[c].add(srg_field.get(nm, nm) if nm.startswith("field_") else nm)
    ftypes = {(mc, nm): desc for mc, items in moj.members.items() for kind, nm, desc, on in items if kind == "F"}
    return dict(classes=classes, methods=methods, fields=fields, mcp2moj=mcp2moj, srg_field=srg_field, srg_method=srg_method, ftypes=ftypes)


def interfaces(work, ver):
    """The vanilla interfaces of one version, in Mojang names (call after load_api, which fetched the files)."""
    moj = Mojang((work / ver / "client.txt").read_text(encoding="utf-8"))
    out = set()
    with zipfile.ZipFile(work / ver / "client.jar") as z:
        for n in z.namelist():
            if n.endswith(".class"):
                c, _, _, _, _, _, acc = parse_class(z.read(n))
                if acc & 0x0200 and c in moj.obf2moj:
                    out.add(moj.obf2moj[c])
    return out


def hierarchy(api, owner):
    seen, todo, out = set(), [owner], []
    while todo:
        c = todo.pop(0)
        if c in seen:
            continue
        seen.add(c)
        out.append(c)
        s = api["classes"].get(c)
        if s:
            todo.extend([x for x in [s[0]] + s[1] if x])
    return out


def find_member(api, owner, name, desc, field=False):
    """'ok', 'sig' (name there, other parameters), or None."""
    sig = False
    for c in hierarchy(api, owner):
        if field:
            if name in api["fields"].get(c, ()):
                return "ok"
        else:
            for n2, d2 in api["methods"].get(c, ()):
                if n2 == name:
                    if d2.split(")")[0] == desc.split(")")[0]:
                        return "ok"
                    sig = True
    return "sig" if sig else None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("jars")
    ap.add_argument("--work", required=True)
    ap.add_argument("--from", dest="src", default="1.15.2")
    ap.add_argument("--to", dest="dst", default="1.16.5")
    ap.add_argument("--top", type=int, default=80)
    ap.add_argument("--out")
    ap.add_argument("--json")
    ap.add_argument("--pair", action="store_true", help="treat a class the target lacks as moved when exactly one class of the target has its simple name "
                    "(Block$Properties-style inner classes pair by their full inner name): the residual list after the obvious class-rename rows")
    a = ap.parse_args()
    work = pathlib.Path(a.work)
    src, dst = load_api(work, a.src), load_api(work, a.dst)
    print("source api: %d classes; target api: %d classes" % (len(src["classes"]), len(dst["classes"])), file=sys.stderr)
    simple = collections.defaultdict(list)
    for c in dst["classes"]:
        simple[c.rsplit("/", 1)[-1]].append(c)
    moved = {}
    if a.pair:
        for c in src["classes"]:
            if c not in dst["classes"] and (c.startswith("net/minecraft/") or c.startswith("com/mojang/")):
                cand = simple.get(c.rsplit("/", 1)[-1], [])
                if len(cand) == 1:
                    moved[c] = cand[0]
        moved["net/minecraft/world/level/block/Block$Properties"] = "net/minecraft/world/level/block/state/BlockBehaviour$Properties"
        print("paired %d moved classes" % len(moved), file=sys.stderr)
        for c, n in moved.items():  # the same rename inside the source API, so the member lookups see the new owner
            if c in src["classes"]:
                for tbl in ("methods", "fields"):
                    src[tbl][n] = src[tbl].get(n, set()) | src[tbl].get(c, set())
    hits = collections.defaultdict(set)   # (kind, text) -> jars
    totals = collections.Counter()
    njars = 0
    for jp in sorted(pathlib.Path(a.jars).glob("*.jar")):
        try:
            z = zipfile.ZipFile(jp)
        except Exception:
            continue
        njars += 1
        jname = jp.name
        for n in z.namelist():
            if not n.endswith(".class") or n.startswith("META-INF/"):
                continue
            try:
                this, sup, ifs, ms, fs, refs, acc = parse_class(z.read(n))
            except Exception:
                continue
            totals["classes"] += 1
            # the mod's own methods that override Minecraft methods (SRG ids): the target must still have them
            sm = src["srg_method"]
            for nm, d, ac in ms:
                if nm.startswith("func_") and nm in sm:
                    mn, md = sm[nm]
                    owner_ok = False
                    for sc in [sup] + ifs:
                        sc = src["mcp2moj"].get(sc, sc) if sc else None
                        if sc and sc in dst["classes"] and find_member(dst, sc, mn, md):
                            owner_ok = True
                    # only a method of a class whose direct superclass is a Minecraft class (a mod superclass may inherit it)
                    anysup = bool(sup) and src["mcp2moj"].get(sup, sup) in src["classes"]
                    if not owner_ok and anysup:
                        hits[("override", "%s %s" % (mn, md))].add(jname)
            for kind, owner, nm, desc in refs:
                if owner is None:
                    continue
                o = owner
                while o.startswith("["):
                    o = o[1:]
                if o.startswith("L") and o.endswith(";"):
                    o = o[1:-1]
                if not (o.startswith("net/minecraft/") or o.startswith("com/mojang/")):
                    continue
                mo = src["mcp2moj"].get(o, o)
                mo = moved.get(mo, mo)
                if mo.startswith("net/minecraftforge/") and mo not in src["classes"]:
                    continue
                if mo not in dst["classes"]:
                    if mo in src["classes"] or o in src["mcp2moj"]:
                        hits[("class", mo)].add(jname)
                    continue
                if kind == "C":
                    continue
                if nm is None:
                    continue
                if kind == "F":
                    mn = src["srg_field"].get(nm, nm)
                    if find_member(dst, mo, mn, desc, True) is None and find_member(src, mo, mn, desc, True):
                        hits[("member", "%s.%s" % (mo, mn))].add(jname)
                else:
                    if nm in src["srg_method"]:
                        mn, md = src["srg_method"][nm]
                    else:
                        mn, md = nm, map_desc(desc, src["mcp2moj"])
                    if mn == "<init>":
                        md = map_desc(desc, src["mcp2moj"])
                        r = find_member(dst, mo, "<init>", md)
                    else:
                        r = find_member(dst, mo, mn, md)
                    if r == "ok":
                        continue
                    if find_member(src, mo, mn, md) is None:
                        continue  # not even in the source version: not a Minecraft reference we can judge
                    hits[("sig" if r == "sig" else "member", "%s.%s%s" % (mo, mn, md))].add(jname)
    rows = sorted(hits.items(), key=lambda kv: (-len(kv[1]), kv[0]))
    lines = ["# delta %s -> %s over %d jars (%d classes)" % (a.src, a.dst, njars, totals["classes"])]
    kinds = collections.Counter(k for (k, _t) in hits)
    jars_by_kind = {k: len(set().union(*[v for (kk, _t), v in hits.items() if kk == k])) for k in kinds}
    lines.append("# distinct symbols per kind: %s; jars hit per kind: %s" % (dict(kinds), jars_by_kind))
    alljars = set().union(*hits.values()) if hits else set()
    lines.append("# jars with at least one gap: %d of %d" % (len(alljars), njars))
    for (k, t), jars in rows[: a.top]:
        simp = ""
        if k == "class":
            c = simple.get(t.rsplit("/", 1)[-1], [])
            if len(c) == 1:
                simp = "   (same simple name: %s)" % c[0]
        lines.append("%4d  %-8s %s%s" % (len(jars), k, t, simp))
    txt = "\n".join(lines)
    print(txt)
    if a.out:
        pathlib.Path(a.out).write_text(txt, encoding="utf-8")
    if a.json:
        pathlib.Path(a.json).write_text(json.dumps([[k, t, sorted(j)] for (k, t), j in rows]), encoding="utf-8")


if __name__ == "__main__":
    main()
