#!/usr/bin/env python3
"""Offline delta of Forge 1.13.2 jars against Minecraft 1.14.4 with Forge 28, in Mojang's 1.14.4 names (no Gradle, no game): the worklist of forward stage Y0
(docs/wiki/Legacy-1.13.2-Estimate.md). Names come from join_1132.py; the API models from forward_delta_mojang.py.

usage: delta_1132.py <jar-dir> --work <dir> [--top 100] [--out report.txt] [--json out.json]

<work> caches the downloads (client jars, Mojang's 1.14.4 client.txt, both MCPConfig zips, both Forge universal jars, mcp_stable 47-1.13.2 for the plain names of the
GL ids); nothing there is committed. Only real 1.13.2 code jars count (see real_jar). Kinds, ranked by jars:
  class     a Minecraft class without a 1.14.4 counterpart
  gone      a member whose id 1.14.4 does not have (and that has no plain-name counterpart)
  sig       the member exists, with other parameters         ret    ... with another return type
  ctor      a vanilla constructor with these parameters is gone
  override  a method of a mod class that overrides a Minecraft method 1.14.4 lacks (gone) or declares with another descriptor (sig/ret)
  forge     a Forge class (or member of a class both have) that Forge 28 lacks
  twice     two methods of one mod class get the same name and descriptor from the join (the translator moves the mod's own aside)
"""
import argparse, collections, csv, io, json, pathlib, re, struct, sys, zipfile

[_s.reconfigure(encoding="utf-8", errors="replace") for _s in (sys.stdout, sys.stderr) if hasattr(_s, "reconfigure")]
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import forward_delta_mojang as fd  # noqa: E402
import join_1132 as jn  # noqa: E402

fd.UA = {"User-Agent": "Mozilla/5.0"}   # downloads name neither the project nor a person

ROOT = pathlib.Path(__file__).resolve().parents[2]
HAND = ROOT / "loader/src/main/resources/legacyconnector/forward/1.13.2/class-pairs-hand.tsv"
MEMBERS = HAND.with_name("member-names-hand.tsv")
MCP13 = "https://maven.minecraftforge.net/de/oceanlabs/mcp/mcp_config/1.13.2-20190213.203750/mcp_config-1.13.2-20190213.203750.zip"
FORGE13 = "https://maven.minecraftforge.net/net/minecraftforge/forge/1.13.2-25.0.223/forge-1.13.2-25.0.223-universal.jar"
META13 = "https://piston-meta.mojang.com/v1/packages/fa3ddc22146c46bfeb0e9d322c6f83b937e25005/1.13.2.json"
STABLE = "https://maven.minecraftforge.net/de/oceanlabs/mcp/mcp_stable/47-1.13.2/mcp_stable-47-1.13.2.zip"


def real_jar(z):
    """A jar of 1.13.2 code: mods.toml, Java 8 classes, at least three, not a Fabric/Quilt multi-loader wrapper; else the reason it is not."""
    names = z.namelist()
    cl = [n for n in names if n.endswith(".class") and not n.startswith("META-INF/")]
    if "META-INF/mods.toml" not in names:
        return "no mods.toml"
    if "fabric.mod.json" in names or "quilt.mod.json" in names:
        return "multi-loader wrapper"
    if len(cl) < 3:
        return "fewer than 3 classes"
    if max(struct.unpack(">H", z.read(n)[6:8])[0] for n in cl[:50]) > 52:
        return "newer than Java 8"
    if any(b"net/minecraft/world/level/" in d or b"net/minecraft/network/chat/" in d for d in map(z.read, cl)):
        return "classes for several game versions"
    return None


class Names:
    """1.13.2 names -> Mojang 1.14.4 names."""

    def __init__(self, a, b, b_api, stable):
        self.a, self.b = a, b
        self.pairs = jn.pair_classes(a, b, jn.read_pairs(HAND))
        self.classes = {x: b_api["mcp2moj"].get(y, y) for x, (y, _) in self.pairs.items()}
        self.fields, self.methods = dict(b_api["srg_field"]), {k: v[0] for k, v in b_api["srg_method"].items()}
        self.plain = {}
        # ids whose 1.14.4 class carries plain names (com.mojang.blaze3d): the MCP name of the id, when the class has a member of that name
        for c, ms in a.methods.items():
            t = self.classes.get(c)
            if t and t.startswith("com/mojang/blaze3d/"):
                have = {n for n, _ in b_api["methods"][t]}
                for _, d, i in ms:
                    n = stable.get(i)
                    if n in have and i not in self.methods:
                        self.methods[i] = self.plain[i] = n
        # a "!" row: 1.14.4 gave the id to something else, so the row wins over its name (SrgJoin1132)
        self.hand = {k: v.lstrip("!") for k, v in jn.read_pairs(MEMBERS).items() if v.startswith("!") or k not in self.methods and k not in self.fields}
        for i, n in self.hand.items():
            (self.fields if i.startswith("field_") else self.methods)[i] = n

    def cls(self, c):
        if c in self.classes:
            return self.classes[c]
        if "$" in c and c.split("$")[0] in self.classes and c not in self.a.classes:
            return self.classes[c.split("$")[0]] + c[c.index("$"):]
        return c

    def desc(self, d):
        return re.sub(r"L([^;]+);", lambda m: "L" + self.cls(m.group(1)) + ";", d)


def extensions(api):
    """Forge's IForgeX interfaces as interfaces of X (the vanilla client jar lacks Forge's patches)."""
    by = {}
    for c in api["classes"]:
        if c.startswith("net/minecraft/") and "$" not in c:
            by.setdefault(c.rsplit("/", 1)[-1], c)
    moj = {k.rsplit("/", 1)[-1]: v for k, v in api["mcp2moj"].items()}
    n = 0
    for c in list(api["classes"]):
        m = re.match(r"net/minecraftforge/(?:common|client)/extensions/IForge(\w+)$", c)
        if m:
            t = {"Block": "Block", "BlockState": "BlockState"}.get(m.group(1), m.group(1))
            t = moj.get(t) or moj.get(t + "Entity") or by.get(t)
            if t in api["classes"]:
                s = api["classes"][t]
                api["classes"][t] = (s[0], s[1] + [c])
                n += 1
    return n


def load_13(work, names):
    """The 1.13.2 API (vanilla client jar + Forge 25) in the translated names; members without a counterpart keep their id."""
    w = work / "1.13.2"
    meta = json.loads(fd.fetch(META13, w / "meta.json").read_text())
    jar = fd.fetch(meta["downloads"]["client"]["url"], w / "client.jar")
    a = names.a
    look = {}
    for c, ms in a.methods.items():
        for o, d, i in ms:
            look[(c, o, d)] = i
    flook = {(c, o): i for c, fs in a.fields.items() for o, i in fs}
    api = dict(classes={}, methods=collections.defaultdict(set), fields=collections.defaultdict(set), mcp2moj=names.classes)
    ob = lambda d: re.sub(r"L([^;]+);", lambda m: "L" + a.obf2mcp.get(m.group(1), m.group(1)) + ";", d)
    for path, mapped in ((jar, True), (fd.fetch(FORGE13, w / "forge.jar"), False)):
        with zipfile.ZipFile(path) as z:
            for n in z.namelist():
                if not n.endswith(".class") or not mapped and not n.startswith("net/minecraftforge/"):
                    continue
                c, sup, ifs, ms, fs, _, acc = fd.parse_class(z.read(n))
                f = (lambda x: a.obf2mcp.get(x, x)) if mapped else (lambda x: x)
                if mapped and c not in a.obf2mcp:
                    continue
                mc = f(c)
                t = names.cls(mc)
                api["classes"][t] = (names.cls(f(sup)) if sup else None, [names.cls(f(i)) for i in ifs])
                for nm, d, _a in ms:
                    d = ob(d) if mapped else d
                    i = look.get((mc, nm, d), nm)
                    api["methods"][t].add((names.methods.get(i, i), names.desc(d)))
                for nm, d, _a in fs:
                    i = flook.get((mc, nm), nm)
                    api["fields"][t].add(names.fields.get(i, i))
    return api


def find(api, owner, name, desc):
    """'ok', 'ret' (other return type), 'sig' (other parameters) or None."""
    best = None
    for c in fd.hierarchy(api, owner):
        for n2, d2 in api["methods"].get(c, ()):
            if n2 == name:
                if d2 == desc:
                    return "ok"
                if d2.split(")")[0] == desc.split(")")[0]:
                    best = "ret"
                elif best is None:
                    best = "sig"
    return best


def jdk_or_lib(api, owner):
    """True when the hierarchy leaves the model (a JDK, Brigadier, FML class): an unknown member may come from there."""
    return any(c not in api["classes"] and c != "java/lang/Object" for c in fd.hierarchy(api, owner))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("jars")
    ap.add_argument("--work", required=True)
    ap.add_argument("--top", type=int, default=100)
    ap.add_argument("--out")
    ap.add_argument("--json")
    a = ap.parse_args()
    work = pathlib.Path(a.work)
    b_api = fd.load_api(work, "1.14.4")
    ta = jn.Tsrg(fd.fetch(MCP13, work / "1.13.2" / "mcp.zip"))
    tb = jn.Tsrg(work / "1.14.4" / "mcp.zip")
    stable = {r["searge"]: r["name"] for r in csv.DictReader(io.StringIO(zipfile.ZipFile(fd.fetch(STABLE, work / "stable.zip")).read("methods.csv").decode("utf-8")))}
    names = Names(ta, tb, b_api, stable)
    a_api = load_13(work, names)
    extensions(a_api), extensions(b_api)
    lines = ["# classes %d -> %d, paired %s, unpaired %d; ids %d, kept %d, by plain name %d, by hand %d" % (len(ta.classes), len(tb.classes),
             dict(collections.Counter(w for _, w in names.pairs.values())), len(ta.classes) - len(names.pairs), len(ta.id_owners), len(set(ta.id_owners) & set(tb.id_owners)), len(names.plain), len(names.hand))]
    hits, why, jars, clean = collections.defaultdict(set), collections.Counter(), [], []
    for jp in sorted(pathlib.Path(a.jars).glob("*.jar")):
        try:
            z = zipfile.ZipFile(jp)
            no = real_jar(z)
        except Exception as e:
            no = "unreadable"
        if no:
            why[no] += 1
            continue
        parsed = []
        for n in z.namelist():
            if n.endswith(".class") and not n.startswith("META-INF/"):
                try:
                    parsed.append(fd.parse_class(z.read(n)))
                except Exception:
                    pass
        used = {r[1] for p in parsed for r in p[5] if r[1]}
        jars.append(jp.name)
        J = jp.name
        own = {p[0]: p for p in parsed}

        def add(kind, text):
            hits[(kind, text)].add(J)

        def known(d):   # a descriptor that names a class without counterpart is counted under the class
            return all(c in b_api["classes"] or not c.startswith(("net/minecraft/", "com/mojang/blaze3d")) for c in re.findall(r"L([^;]+);", d))

        for this, sup, ifs, ms, fs, refs, acc in parsed:
            for kind, owner, nm, desc in refs:
                if owner is None:
                    continue
                o = owner.lstrip("[")
                if owner.startswith("["):
                    if not o.startswith("L"):
                        continue
                    o = o[1:-1]
                mc = o.startswith("net/minecraft/")
                if not mc and not o.startswith("net/minecraftforge/"):
                    # an inherited member called on the mod's own class: the first Minecraft or Forge class above it
                    seen = set()
                    while o in own and o not in seen:
                        seen.add(o)
                        o = own[o][1] or ""
                    if kind == "C" or nm == "<init>" or not o.startswith("net/minecraft/") or not (nm.startswith(("func_", "field_"))):
                        continue
                    mc = True
                if mc and o not in ta.classes and "$" not in o:
                    continue
                t = names.cls(o)
                if t not in b_api["classes"]:
                    if mc:
                        add("class", o)
                    elif t in a_api["classes"]:
                        add("forge", t)
                    continue
                if kind == "C":
                    continue
                if kind == "F":
                    n2 = names.fields.get(nm, nm)
                    if n2 == nm and nm.startswith("field_"):
                        add("gone", t + "." + nm)
                    elif not any(n2 in b_api["fields"].get(c, ()) for c in fd.hierarchy(b_api, t)) and any(n2 in a_api["fields"].get(c, ()) for c in fd.hierarchy(a_api, t)):
                        add("forge" if not mc else "gone", t + "." + n2)
                    continue
                n2, d2 = names.methods.get(nm, nm), names.desc(desc)
                if n2 == nm and nm.startswith("func_"):
                    add("gone", t + "." + nm + d2)
                    continue
                r = find(b_api, t, n2, d2)
                if r == "ok" or not known(d2):
                    continue
                if nm == "<init>":
                    if (("<init>", d2) in a_api["methods"].get(t, ())) and ("<init>", d2) not in b_api["methods"].get(t, ()):
                        add("ctor", t + d2)
                    continue
                if find(a_api, t, n2, d2) != "ok":
                    continue
                add(("forge" if not mc else r or "gone"), t + "." + n2 + d2 + ("" if mc else " " + str(r)))
            twice = [k for k, n in collections.Counter((names.methods.get(nm, nm), names.desc(ds)) for nm, ds, _ in ms).items() if n > 1]
            if twice:
                add("twice", "%s %s" % (this, twice[0]))   # the renamed method meets one of the mod's own names
            top, seen = sup, set()
            tops = [i for i in ifs]
            while top in own and top not in seen:
                seen.add(top)
                tops += own[top][2]
                top = own[top][1]
            tops = [t for t in [top] + tops if t and t in ta.classes]
            for nm, d, ac in ms:
                if nm.startswith("func_") and tops:
                    n2, d2 = names.methods.get(nm, nm), names.desc(d)
                    # who declares it: the class or interface nearest to the mod class
                    decl = next((c for t in tops for c in fd.hierarchy(a_api, names.cls(t)) if any(m == n2 for m, _ in a_api["methods"].get(c, ()))), None)
                    if decl is None:
                        continue
                    if n2 == nm:
                        add("override", "gone %s.%s%s" % (decl, nm, d2))
                    else:
                        rs = [find(b_api, names.cls(t), n2, d2) for t in tops if names.cls(t) in b_api["classes"]]
                        if rs and "ok" not in rs and known(d2):
                            add("override", "%s %s.%s%s" % (next((r for r in rs if r), "gone"), decl, n2, d2))
        if not any(J in s for s in hits.values()):
            clean.append(J)
    lines.append("# jars counted %d; left out: %s; without any gap after the names: %d" % (len(jars), dict(why), len(clean)))
    kinds = collections.Counter(k for k, _ in hits)
    for k in kinds:
        lines.append("# %-9s %5d symbols, %3d jars" % (k, kinds[k], len(set().union(*[v for (kk, _), v in hits.items() if kk == k]))))
    rows = sorted(hits.items(), key=lambda kv: (-len(kv[1]), kv[0]))
    # coverage: how many jars are free of gaps when the N most used symbols are handled
    left = {j: set() for j in jars}
    for key, js in rows:
        for j in js:
            left[j].add(key)
    done = set()
    cov = []
    for i, (key, js) in enumerate(rows, 1):
        done.add(key)
        if i in (0, 50, 100, 200, 400, 800, 1600, len(rows)):
            cov.append("%d: %d" % (i, sum(1 for j in jars if left[j] <= done)))
    lines.append("# jars without a gap once the N most used symbols are handled: " + ", ".join(cov) + " of %d" % len(jars))
    for (k, t), js in rows[: a.top]:
        lines.append("%4d  %-8s %s%s" % (len(js), k, t, "   [" + stable.get(re.search(r"func_\w+", t).group(0), "?") + "]" if re.search(r"func_\w+", t) else ""))
    print("\n".join(lines))
    if a.out:
        pathlib.Path(a.out).write_text("\n".join(lines), encoding="utf-8")
    if a.json:
        pathlib.Path(a.json).write_text(json.dumps([[k, t, sorted(j)] for (k, t), j in rows]), encoding="utf-8")


if __name__ == "__main__":
    main()
