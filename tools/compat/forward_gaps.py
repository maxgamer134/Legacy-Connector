#!/usr/bin/env python3
"""What the forward tables still leave open for 1.8.9, 1.9.4, 1.10.2 and 1.11.2 jars, without Gradle and without translating: forward_delta.py with EVERY table
of the version's chain applied, checked against the shim index of a build instead of the shim's sources.

usage: forward_gaps.py <version> <jar-dir>... [--names <folder with methods.csv and fields.csv>] --index <dir with shim-index.txt and shim-liveness.txt> [--top 60] [--min 2] [--tsv out.tsv]

The index is in every build (build/generated/shimIndex/legacyconnector) and in every released jar (META-INF/legacyconnector/runtime/legacyconnector).
MCP names come from the mcp_stable zips Gradle downloaded (~/.gradle/caches). 1.7.10 and 1.12.2 jars are checked against their own shim, without tables; their names
are in loader/build/generated/mappings/legacyconnector/mappings/<version> (--names). Kinds, ranked by the number of jars:
  missing   a call or field access no table forwards and the shim lacks: the layer generates an empty stub for it
  ctor      a constructor the shim lacks: the linker calls another one and drops or defaults the arguments that do not fit
  stub      it exists, but the shim's method is empty, a constant or throws (the liveness index's K lines)
  orphan    a mod method with an SRG id 1.12.2 does not have, and no bridge row: the game never calls it
  shape     a mod method named like a hook of its Minecraft superclass, with other parameters than the hook has, and no bridge row
  uncalled  a mod method that overrides a shim method the layer never calls
A finding is a lead, not a verdict: the loader's passes in code (Forward1102, ChunkProviders189, ...) and the synthesizer's rules are not modelled here.
Jars are read as data only. A jar that names classes or mappings of other versions (multi-version jars) adds noise.
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import argparse, collections, pathlib, re, sys, zipfile
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from forward_delta import load_names, parse_class

ROOT = pathlib.Path(__file__).resolve().parents[2]
FORWARD = ROOT / "loader/src/main/resources/legacyconnector/forward"
CHAINS = {"1.11.2": ["1.11.2"], "1.10.2": ["1.11.2", "1.9-1.10", "1.10.2"], "1.9.4": ["1.11.2", "1.9-1.10", "1.10.2", "1.9.4"],
          "1.8.9": ["1.11.2", "1.10.2", "1.9-1.10", "1.9.4", "1.8.9"], "1.12.2": [], "1.7.10": []}   # LegacyVersion.forwardTableIds()
MCP = {"1.11.2": ["32-1.11"], "1.10.2": ["29-1.10.2", "32-1.11"], "1.9.4": ["26-1.9.4", "29-1.10.2", "32-1.11"], "1.8.9": ["22-1.8.9"]}
OURS = ("net/minecraft/", "net/minecraftforge/", "cpw/mods/fml/")
SHIM = "legacyconnector/v1_12_2/"
NEWER = re.compile(r"^net/minecraft/(class_|network/chat/|core/|resources/|server/level/|world/(level|item|entity/player/Player))|^net/minecraftforge/(eventbus|fml/loading|api/distmarker|fml/ModL|fml/javafmlmod)|^[mf]_\d+_$|^(method|field|comp)_\d+$")
OTHER = re.compile(r"legacyconnector/v\w+?/(?=net/|cpw/|org/)")   # a 1.12.2 shim class may extend another version's: its members count, its classes keep their full name


def rows(version, table, folder=None):
    for v in CHAINS[version]:
        f = (folder or FORWARD) / v / table
        if f.exists():
            for line in f.read_text(encoding="utf-8").splitlines():
                if line and not line.startswith("#") and "\t" in line:
                    yield line.split("\t")


def load_index(folder):
    supers, methods, fields = {}, collections.defaultdict(set), collections.defaultdict(set)
    cur = None
    for line in (folder / "shim-index.txt").read_text(encoding="utf-8").splitlines():
        p = line.split(" ")
        if p[0] == "C":
            cur = p[1].removeprefix(SHIM)
            supers[cur] = [s.removeprefix(SHIM) for s in [p[2]] + ([] if p[3] == "-" else p[3].split(","))]
        elif p[0] == "M":
            methods[cur].add((p[1], OTHER.sub("", p[2])))
        elif len(p) > 2:
            fields[cur].add(p[1])
    live, stub = set(), set()   # live: called by the layer, or by another shim method (S), which is how a default of the shim reaches an old hook
    for line in (folder / "shim-liveness.txt").read_text(encoding="utf-8").splitlines():
        p = line.split(" ")
        if p[0] in ("M", "K"):
            (live if p[0] == "M" and p[1] in ("L", "S") else stub if p[0] == "K" else set()).add(OTHER.sub("", p[2].removeprefix(SHIM)))
    return supers, methods, fields, live, stub


WIDER = {"I": "JFD", "J": "FD", "F": "D", "S": "IJFD", "B": "SIJFD", "C": "IJFD"}


def adapts(old, new):
    """Whether the linker calls new for old by itself: another reference return type, a dropped result, wider numbers (ShimLinker.relinkReturnType, widenedMethod)."""
    split = lambda d: (re.findall(r"\[*(?:L[^;]+;|[A-Z])", d[1:d.index(")")]), d[d.index(")") + 1:])
    (a, ra), (b, rb) = split(old), split(new)
    if len(a) != len(b):
        return False
    if a == b and (ra == "V" or ra[-1] == rb[-1] == ";"):
        return True
    return all(x == y or y in WIDER.get(x, "") for x, y in zip(a, b)) and (ra == rb or {ra, rb} <= set("IFD")) and ra != "V" or a != b and ra == rb == "V" and all(
        x == y or y in WIDER.get(x, "") for x, y in zip(a, b))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("version", choices=list(CHAINS))
    ap.add_argument("jar_dirs", nargs="+")
    ap.add_argument("--index", required=True)
    ap.add_argument("--mcp-dir", default=str(pathlib.Path.home() / ".gradle/caches/modules-2/files-2.1/de.oceanlabs.mcp/mcp_stable"))
    ap.add_argument("--top", type=int, default=60)
    ap.add_argument("--min", type=int, default=2, help="only findings of at least this many jars")
    ap.add_argument("--tsv")
    ap.add_argument("--names", type=pathlib.Path, help="1.7.10 and 1.12.2: the folder of the version's names (methods.csv, fields.csv)")
    ap.add_argument("--tables", type=pathlib.Path, help="another copy of the forward folder (the tables of an older commit, for before and after)")
    a = ap.parse_args()
    global SHIM
    if a.version == "1.7.10":
        SHIM = "legacyconnector/v1_7_10/"
    names, host = {}, {}
    if a.names:
        for f in ("fallback-methods.csv", "fallback-fields.csv", "methods.csv", "fields.csv"):
            if (a.names / f).exists():
                host.update((l.split(",")[0], l.split(",")[1]) for l in (a.names / f).read_text(encoding="utf-8").splitlines()[1:] if l.count(",") > 1)
    zips = {} if a.names else {z: next(pathlib.Path(a.mcp_dir).rglob(f"mcp_stable-{z}.zip")) for z in MCP.get(a.version, []) + ["39-1.12"]}
    for z in MCP.get(a.version, []):
        names.update(load_names(zips[z]))
    host = host or load_names(zips["39-1.12"])
    names.update(host)
    supers, methods, fields, live, stub = load_index(pathlib.Path(a.index))
    renames = {p[0]: p[1] for p in rows(a.version, "class-renames.tsv", a.tables)}
    by_name = collections.defaultdict(set)
    for c, ms in methods.items():
        for n, d in ms:
            by_name[c, n].add(d)
    # what a table row answers for: names per owner (or any owner), the descriptor is not compared (a row for one shape means the member was looked at)
    call_rows, bridges, renamed = collections.defaultdict(set), set(), {}
    for p in rows(a.version, "call-redirects.tsv", a.tables):
        call_rows[p[2]].add(p[1].lstrip("="))
    for t in ("member-manual.tsv", "member-renames.tsv"):
        for p in rows(a.version, t, a.tables):
            if len(p) > 2:
                call_rows[p[2] if p[0] != "C" else "<init>"].add(p[1])
            if p[0] == "M":
                renamed[p[1], p[2], p[3]] = p[4].strip()
    for p in rows(a.version, "bridge-methods.tsv", a.tables):
        bridges.add((p[1], p[2]))
        call_rows[p[1]].add(p[0])

    def cls(c):
        seen = set()
        while c in renames and c not in seen:
            seen.add(c)
            c = renames[c]
        return c

    def desc(d):
        return re.sub(r"L([^;]+);", lambda m: "L" + cls(m.group(1)) + ";", d)

    def chain(c):
        out, todo = [], [c]
        while todo:
            x = todo.pop(0)
            if x not in out:
                out.append(x)
                todo += supers.get(x, [])
        return out

    def own_name(bases, n, e):
        """The name a mod's override has after the member renames of the tables (a rename follows the superclasses)."""
        return next((renamed[h, n, e] for b in bases for h in chain(cls(b)) if (h, n, e) in renamed), n)

    hits = collections.defaultdict(lambda: [set(), set()])
    jars = 0
    seen_names = set()
    for d in a.jar_dirs:
        for jar in sorted(pathlib.Path(d).glob("*.jar")):
            if jar.name in seen_names:
                continue
            seen_names.add(jar.name)
            try:
                with zipfile.ZipFile(jar) as z:
                    parsed = [p for p in (parse_class(z.read(n)) for n in z.namelist() if n.endswith(".class") and not n.startswith("META-INF/")) if p]
            except Exception:
                continue
            jars += 1
            # classes written for other games of a multi-version jar (intermediary, 1.17+ SRG ids, 1.13+ packages) say nothing about this one
            parsed = [p for p in parsed if not any(NEWER.search(o) or NEWER.search(n) for _, o, n, _ in p[3])]
            own = {p[0]: p for p in parsed}
            found = set()
            for this, sup, ifs, refs, declared in parsed:
                for kind, owner, name, dsc in refs:
                    x = owner
                    while x in own and own[x][1]:   # this.method() of a mod class is a call on its Minecraft superclass when no class of the jar declares it
                        if (name, dsc) in {(n, e) for n, e, _ in own[x][4]}:
                            x = None
                            break
                        x = own[x][1]
                    if not x or not x.startswith(OURS):
                        continue
                    c, n, e = cls(x), names.get(name, name), desc(dsc)
                    if owner in own and (kind == "R9" or not name.startswith("func_")):
                        continue   # a field or synthetic name of the mod itself (ForgeGradle gave a mod's own fields SRG ids too, by their name)
                    ch = chain(c)
                    if any(o == "*" or cls(o) in ch for o in call_rows.get(n, ())) or any(o == "*" or cls(o) in ch for o in call_rows.get(name, ())):
                        continue
                    if c not in supers:
                        found.add(("missing", f"class {c}", this))
                        continue
                    if kind == "R9":
                        if not any(n in fields.get(h, ()) or by_name.get((h, "mcc$get$" + n)) for h in ch):   # or a field that exists only as its accessors
                            found.add(("missing", f"{c}.{n} : {e}", this))
                        continue
                    hit = next((h for h in ch if (n, e) in methods.get(h, ())), None)
                    if hit is None:
                        if n == "<init>":
                            if any(m == n for m, _ in methods.get(c, ())):
                                kind = "ctor"   # the linker picks the constructor that takes the most of the arguments (CtorChooser)
                        elif any(m == n and adapts(e, d2) for h in ch for m, d2 in methods.get(h, ())):
                            continue
                        if name.startswith("func_") or n == "<init>" or all(h in supers or h == "java/lang/Object" for h in ch):
                            if (n, e) not in (("getClass", "()Ljava/lang/Class;"),) and n not in ("equals", "hashCode", "toString", "clone", "wait", "notify", "notifyAll"):
                                found.add(("ctor" if kind == "ctor" else "missing", f"{c}.{n}{e}", this))
                    elif f"{hit}.{n}{e}" in stub:
                        found.add(("stub", f"{hit}.{n}{e}", this))
                bases, x, guard = [], this, set()
                while x in own and x not in guard:
                    guard.add(x)
                    bases += [i for i in own[x][2] if i.startswith(OURS)]
                    x = own[x][1]
                if x.startswith(OURS):
                    bases.insert(0, x)
                elif x != "java/lang/Object":
                    continue   # the superclass is another mod's: what it declares is not known
                twins = {n for n, _, acc in declared if acc & 0x1000}   # the compiler's bridge calls it
                for name, dsc, acc in declared:
                    if name.startswith("<") or acc & 0x100A:
                        continue
                    e = desc(dsc)
                    n = own_name(bases, names.get(name, name), e)
                    if (n, e) in bridges or name in twins:
                        continue
                    for b in bases:
                        ch = chain(cls(b))
                        hit = next((h for h in ch if (n, e) in methods.get(h, ())), None)
                        if hit:
                            if f"{hit}.{n}{e}" not in live and not any((n, e) in methods.get(h, ()) and f"{h}.{n}{e}" in live for h in ch):
                                found.add(("uncalled", f"{hit}.{n}{e}", this))
                            break
                    else:
                        if name.startswith("func_") and bases:
                            found.add(("orphan" if name not in host else "shape", f"{cls(bases[0])}.{n}{e}", this))
                        elif bases and any(by_name.get((h, n)) for b in bases for h in chain(cls(b))) and not any(
                                names.get(m, m) == n and any((n, desc(d2)) in methods.get(h, ()) for b in bases for h in chain(cls(b))) for m, d2, _ in declared):
                            found.add(("shape", f"{next(h for b in bases for h in chain(cls(b)) if by_name.get((h, n)))}.{n}{e}", this))
            for kind, member, site in found:
                hits[kind, member][0].add(jar.name)
                hits[kind, member][1].add(site)
    print(f"{a.version}: {jars} jars")
    lines = []
    for kind in ("missing", "ctor", "stub", "orphan", "shape", "uncalled"):
        part = sorted(((len(v[0]), len(v[1]), k[1], v) for k, v in hits.items() if k[0] == kind), key=lambda t: (-t[0], -t[1], t[2]))
        print(f"\n== {kind}: {len(part)} members, {sum(p[0] for p in part)} jar uses ==")
        for n, sites, member, v in part:
            lines.append("\t".join((kind, member, str(n), str(sites), ", ".join(sorted(v[0])[:3]), ", ".join(sorted(v[1])[:3]))))
        for n, sites, member, v in [p for p in part if p[0] >= a.min][:a.top]:
            print(f"{n:4d} {member}   [{sorted(v[1])[0]}]")
    if a.tsv:
        pathlib.Path(a.tsv).write_text("kind\tmember\tjars\tsites\texample jars\texample sites\n" + "\n".join(lines) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
