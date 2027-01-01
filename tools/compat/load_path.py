#!/usr/bin/env python3
"""Method-level reachability: which unresolved references of a (translated) jar sit on the LOAD path.

A reference that is unresolved is a stand-in that throws only when executed (SoftLink1201).  `soft_links.py` decides at class level whether anything that
runs holds it.  This tool goes one step finer for the hard ones: it builds a call graph over the methods of the jar and asks whether the holder method is
reachable from the load roots, i.e. code that runs while the game starts and so kills loading when it throws:

  roots   <clinit> and <init> of @Mod classes and service providers, and every @SubscribeEvent method whose event is a lifecycle / registry /
          setup / config / reload-listener / command-registration event (REGISTRY_EVENT below)
  edges   every invoke (owner and its supers/subclasses/implementors inside the jar), every invokedynamic method handle (lambdas, method refs: the
          supplier of DeferredRegister.register, addListener(this::setup)), the static initializer of every class that is `new`ed, read through
          getstatic/putstatic or has a static method called

  python tools/compat/load_path.py <translated-or-original.jar> <symbols.tsv|->   (symbols.tsv: kind TAB symbol per line, as in a gap detail file's last two columns)

`analyse_load_path(jar_path, symbols)` is the API: returns {(kind, symbol): "load" | "runtime" | "dead" | "unknown"} plus {(kind, symbol): [holder methods]}.
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import collections, re, struct, sys, zipfile
import fabric_probe

REGISTRY_EVENT = re.compile(r"(Register|Setup|InterMod|Config|ReloadListener|Registry|CreativeModeTab|EntityAttribute|ParticleFactory|"
                            r"ModelEvent|TextureStitch|ColorHandler|Lifecycle|DataPack|CommandsEvent|ServerStarting|ServerAboutToStart|LoadComplete|"
                            r"AddPackFinders|AddReloadListener|CreateAttributes|SpawnPlacement|ModifyDefaults|BuildContents|EntityRenderers|Layer)", re.I)

# JVM opcode operand sizes (bytes after the opcode); -1 = variable (tableswitch, lookupswitch, wide)
_OPLEN = {}
for _op in range(0x00, 0x10): _OPLEN[_op] = 0
_OPLEN.update({0x10: 1, 0x11: 2, 0x12: 1, 0x13: 2, 0x14: 2})
for _op in range(0x15, 0x1a): _OPLEN[_op] = 1
for _op in range(0x1a, 0x36): _OPLEN[_op] = 0
for _op in range(0x36, 0x3b): _OPLEN[_op] = 1
for _op in range(0x3b, 0x84): _OPLEN[_op] = 0
_OPLEN[0x84] = 2
for _op in range(0x85, 0x99): _OPLEN[_op] = 0
for _op in range(0x99, 0xa9): _OPLEN[_op] = 2
_OPLEN.update({0xa9: 1, 0xaa: -1, 0xab: -1})
for _op in range(0xac, 0xb2): _OPLEN[_op] = 0
for _op in range(0xb2, 0xb9): _OPLEN[_op] = 2
_OPLEN.update({0xb9: 4, 0xba: 4, 0xbb: 2, 0xbc: 1, 0xbd: 2, 0xbe: 0, 0xbf: 0, 0xc0: 2, 0xc1: 2, 0xc2: 0, 0xc3: 0, 0xc4: -1, 0xc5: 3, 0xc6: 2, 0xc7: 2, 0xc8: 4, 0xc9: 4})

# The layer's SoftLink1201 replaces a reference 1.21.1 cannot link by a call to its runtime with the symbol as a string constant ("owner.name(desc)ret @ holder",
# "owner.name:desc @ holder", or the bare symbol): in a translated jar that string is all that is left of the reference.
_MARKER = re.compile(r"^([A-Za-z_$][\w$/]*)\.([^.(:\s]+)(\(.*|:.*)$")


def marker_ref(s):
    """(kind, owner, name, desc) of a soft-link marker string, or None."""
    m = _MARKER.match(s.split(" @ ", 1)[0])
    if not m or "/" not in m.group(1):
        return None
    owner, name, rest = m.groups()
    return ("method", owner, name, rest) if rest.startswith("(") else ("field", owner, name, rest[1:])


def parse_class(b):
    if b[:4] != b"\xca\xfe\xba\xbe":
        return None
    n = struct.unpack(">H", b[8:10])[0]
    cp, i, p = [None] * n, 1, 10
    while i < n:
        t = b[p]
        if t == 1:
            ln = struct.unpack(">H", b[p + 1:p + 3])[0]
            cp[i] = (1, b[p + 3:p + 3 + ln].decode("utf-8", "replace"))
            p += 3 + ln
        elif t in (3, 4):
            p += 5
        elif t in (5, 6):
            p += 9
            i += 1
        elif t in (7, 8, 16, 19, 20):
            cp[i] = (t, struct.unpack(">H", b[p + 1:p + 3])[0])
            p += 3
        elif t in (9, 10, 11, 12, 17, 18):
            cp[i] = (t, struct.unpack(">HH", b[p + 1:p + 5]))
            p += 5
        elif t == 15:
            cp[i] = (15, (b[p + 1], struct.unpack(">H", b[p + 2:p + 4])[0]))
            p += 4
        else:
            return None
        i += 1
    u16 = lambda q: struct.unpack(">H", b[q:q + 2])[0]
    u32 = lambda q: struct.unpack(">I", b[q:q + 4])[0]
    utf = lambda k: cp[k][1]
    cls = lambda k: utf(cp[k][1]) if k and cp[k] and cp[k][0] == 7 else None

    def nat(k):
        e = cp[k]
        return utf(e[1][0]), utf(e[1][1])

    def member(k):
        e = cp[k]
        nm, ds = nat(e[1][1])
        return cls(e[1][0]), nm, ds

    def attrs(q):
        cnt, q = u16(q), q + 2
        out = []
        for _ in range(cnt):
            nm, ln = utf(u16(q)), u32(q + 2)
            out.append((nm, q + 6, ln))
            q += 6 + ln
        return out, q
    p += 2
    this, sup = cls(u16(p)), cls(u16(p + 2))
    ni = u16(p + 4)
    ifs = [cls(u16(p + 6 + 2 * k)) for k in range(ni)]
    p += 6 + 2 * ni
    nf = u16(p)
    p += 2
    fdescs = []
    for _ in range(nf):              # fields
        fdescs.append(utf(u16(p + 4)))
        _, p = attrs(p + 6)
    nmeth = u16(p)
    p += 2
    raw = []
    for _ in range(nmeth):           # methods
        acc, nm, ds = u16(p), utf(u16(p + 2)), utf(u16(p + 4))
        al, p2 = attrs(p + 6)
        raw.append((nm, ds, al, acc))
        p = p2
    cattrs, p = attrs(p)
    bootstrap = []
    mod = False
    for an, st, ln in cattrs:
        if an == "BootstrapMethods":
            q = st + 2
            for _ in range(u16(st)):
                nargs = u16(q + 2)
                bootstrap.append([u16(q + 4 + 2 * k) for k in range(nargs)])
                q += 4 + 2 * nargs
    for e in cp:
        if e and e[0] == 1 and (e[1] in ("Lnet/minecraftforge/fml/common/Mod;", "Lnet/neoforged/fml/common/Mod;") or e[1].endswith("Mod$EventBusSubscriber;")):
            mod = True

    methods = {}
    for nm, ds, al, acc in raw:
        m = {"refs": set(), "handles": set(), "news": set(), "classes": set(), "events": [], "subscribe": False, "access": acc}
        methods[(nm, ds)] = m
        for an, st, ln in al:
            if an in ("RuntimeVisibleAnnotations", "RuntimeInvisibleAnnotations"):
                q = st + 2
                for _ in range(u16(st)):
                    tname = utf(u16(q))
                    if tname.endswith("/SubscribeEvent;"):
                        m["subscribe"] = True
                    # skip the annotation body conservatively: only the type matters, so stop after the first (elements are rare on SubscribeEvent)
                    break
            if an != "Code":
                continue
            clen = u32(st + 4)
            c0, c1 = st + 8, st + 8 + clen
            q = c0
            while q < c1:
                op = b[q]
                ol = _OPLEN.get(op, 0)
                if op in (0xb2, 0xb3, 0xb4, 0xb5, 0xb6, 0xb7, 0xb8, 0xb9):
                    o, mn, md = member(u16(q + 1))
                    kind = "field" if op <= 0xb5 else "method"
                    m["refs"].add((kind, o, mn, md))
                    m["classes"].add(o)
                    if op in (0xb2, 0xb3, 0xb8):
                        m["news"].add(o)
                elif op == 0xba:
                    bi = u16(q + 1)   # InvokeDynamic -> bootstrap index
                    e = cp[bi]
                    if e and e[0] == 18 and e[1][0] < len(bootstrap):
                        for arg in bootstrap[e[1][0]]:
                            a = cp[arg]
                            if a and a[0] == 15:
                                r = cp[a[1][1]]
                                if r and r[0] in (9, 10, 11):
                                    o, mn, md = member(a[1][1])
                                    m["handles"].add((o, mn, md))
                                    m["news"].add(o)
                elif op == 0xbb:
                    m["news"].add(cls(u16(q + 1)))
                    m["classes"].add(cls(u16(q + 1)))
                elif op in (0xbd, 0xc0, 0xc1, 0xc5):   # anewarray, checkcast, instanceof, multianewarray: the class the code uses
                    c = cls(u16(q + 1))
                    if c:
                        m["classes"].add(re.sub(r"^\[+L(.+);$", r"\1", c))
                elif op in (0x12, 0x13):   # ldc / ldc_w of a soft-link marker: the reference the layer stood in for
                    k = b[q + 1] if op == 0x12 else u16(q + 1)
                    e = cp[k] if k < len(cp) else None
                    if e and e[0] == 8:
                        r = marker_ref(utf(e[1]))
                        if r:
                            m["refs"].add(r)
                            m["classes"].add(r[1])
                    elif e and e[0] == 7:
                        m["classes"].add(cls(k))
                if ol == -1:
                    if op == 0xaa:
                        q0 = q + 1
                        q0 += (-(q0 - c0)) % 4
                        lo, hi = struct.unpack(">ii", b[q0 + 4:q0 + 12])
                        q = q0 + 12 + 4 * (hi - lo + 1)
                    elif op == 0xab:
                        q0 = q + 1
                        q0 += (-(q0 - c0)) % 4
                        npairs = struct.unpack(">i", b[q0 + 4:q0 + 8])[0]
                        q = q0 + 8 + 8 * npairs
                    else:   # wide
                        q += 6 if b[q + 1] == 0x84 else 4
                else:
                    q += 1 + ol
        if m["subscribe"]:
            pars = re.findall(r"L([^;]+);", ds.split(")")[0])
            m["events"] = pars
    strings = {utf(e[1]) for e in cp if e and e[0] == 8}
    return {"name": this, "sup": sup, "ifs": [x for x in ifs if x], "mod": mod, "methods": methods, "fdescs": fdescs, "strings": strings}


def load_jar(path, fabric=False):
    if fabric:   # a translated Fabric jar: its classes and those of the jars in it; "starts" holds the entry methods fabric.mod.json names
        out = {}
        with zipfile.ZipFile(path) as z:
            starts = fabric_probe.entries(z)[0]
            for _, data in fabric_probe.class_files(z):
                try:
                    r = parse_class(data)
                except Exception:
                    r = None
                if r and r["name"] not in out:
                    r["mod"], r["starts"] = r["name"] in starts, starts.get(r["name"], set())
                    out[r["name"]] = r
        return out
    out, services = {}, set()
    with zipfile.ZipFile(path) as z:
        for n in z.namelist():
            if n.endswith(".class") and not n.startswith("META-INF/"):
                try:
                    r = parse_class(z.read(n))
                except Exception:
                    r = None
                if r:
                    out[r["name"]] = r
        for n in z.namelist():
            if n.startswith("META-INF/services/") and not n.endswith("/"):
                for line in z.read(n).decode("utf-8", "replace").splitlines():
                    services.add(line.split("#", 1)[0].strip().replace(".", "/"))
    for s in services:
        if s in out:
            out[s]["mod"] = True
    return out


def alt(o):
    return {o, o.replace("net/neoforged/neoforge/", "net/minecraftforge/"), o.replace("net/neoforged/", "net/minecraftforge/")}


def analyse_load_path(jar_path, symbols, fabric=False):
    """symbols: iterable of (kind, symbol) with symbol `owner.name(desc)ret`, `owner.name:desc` or a class name. Returns (verdicts, holders).
    fabric: the roots are the entry points of fabric.mod.json, and a lambda or method reference is not followed: a Fabric mod hands Fabric API's events
    their listeners in its entry point, and those run in the game, not while it loads."""
    cl = load_jar(jar_path, fabric)
    supers = {}

    def sup_closure(c, seen=None):
        seen = seen if seen is not None else set()
        d = cl.get(c)
        if d:
            for s in ([d["sup"]] if d["sup"] else []) + d["ifs"]:
                if s not in seen:
                    seen.add(s)
                    sup_closure(s, seen)
        return seen
    subs = collections.defaultdict(set)   # class -> own classes that extend/implement it (transitively)
    for c in cl:
        for s in sup_closure(c):
            subs[s].add(c)
    by_name = collections.defaultdict(list)
    for c, d in cl.items():
        for (nm, ds) in d["methods"]:
            by_name[(nm, ds)].append(c)

    def targets(o, nm, ds):
        fam = {o} | sup_closure(o) | subs.get(o, set())
        return [(c, nm, ds) for c in by_name.get((nm, ds), ()) if c in fam]

    roots = []
    for c, d in cl.items():
        for (nm, ds), m in d["methods"].items():
            if d["mod"] and (nm in ("<clinit>", "<init>") or nm in d.get("starts", ()) or None in d.get("starts", ()) and nm.startswith("on")):
                roots.append((c, nm, ds))
            elif m["subscribe"] and any(REGISTRY_EVENT.search(e.rsplit("/", 1)[-1]) for e in m["events"]):
                roots.append((c, nm, ds))
    reach, stack = set(roots), list(roots)
    while stack:
        c, nm, ds = stack.pop()
        m = cl[c]["methods"].get((nm, ds))
        if not m:
            continue
        nxt = []
        for kind, o, mn, md in m["refs"]:
            if kind == "method":
                nxt += targets(o, mn, md)
        for o, mn, md in m["handles"] if not fabric else ():
            nxt += targets(o, mn, md)
        for o in m["news"]:
            if o in cl and ("<clinit>", "()V") in cl[o]["methods"]:
                nxt.append((o, "<clinit>", "()V"))
        for t in nxt:
            if t not in reach and t[0] in cl:
                reach.add(t)
                stack.append(t)
    # class-level reachability for the "runtime" verdict (classes referenced by any method of a reachable method's class is too loose: use methods of classes new'ed anywhere)
    holders = collections.defaultdict(list)
    for kind, sym in symbols:
        if kind == "class":
            names = alt(sym)
            for c, d in cl.items():
                for key, m in d["methods"].items():
                    if any(o in names for _, o, _, _ in m["refs"]) or any(o in names for o in m["news"]):
                        holders[(kind, sym)].append((c, key[0], key[1]))
        else:
            owner, rest = sym.split(".", 1)
            for o in alt(owner):
                for c, d in cl.items():
                    for key, m in d["methods"].items():
                        for k2, o2, mn, md in m["refs"]:
                            if o2 == o and ((k2 == "method" and rest == mn + md) or (k2 == "field" and rest.split(":", 1)[0] == mn)):
                                holders[(kind, sym)].append((c, key[0], key[1]))
    verdict = {}
    for ks in set(symbols):
        hs = holders.get(ks, [])
        if not hs:
            verdict[ks] = "unknown"
        elif any(h in reach for h in hs):
            verdict[ks] = "load"
        else:
            verdict[ks] = "runtime"
    return verdict, holders


ACC_STATIC = 0x0008


def dead_symbols(jar_path, symbols, cl=None):
    """The symbols that sit only in dead code: every method of the jar holding one is a static method (not a class initializer) that no method of the jar
    calls or references (invoke, method handle). Nothing in the jar can run it; another jar or reflection still could, so this is a structural verdict
    like the rest of the rating. A method that takes the data generator's event is dead too. A symbol no method holds is not in the result."""
    cl = cl if cl is not None else load_jar(jar_path)
    subs = collections.defaultdict(set)
    for c, d in cl.items():
        for s in [d["sup"]] + d["ifs"]:
            if s:
                subs[s].add(c)
    called = set()   # (owner, name, desc) of every method reference in the jar
    for d in cl.values():
        for m in d["methods"].values():
            called.update((o, mn, md) for k, o, mn, md in m["refs"] if k == "method")
            called.update(m["handles"])

    def referenced(c, nm, ds):
        todo, seen = [c], set()
        while todo:   # a static method is called through its class or a subclass of it
            x = todo.pop()
            if x in seen:
                continue
            seen.add(x)
            if (x, nm, ds) in called:
                return True
            todo.extend(subs.get(x, ()))
        return False

    def dead(c, nm, ds):
        m = cl[c]["methods"].get((nm, ds))
        if m is not None and "GatherDataEvent;" in ds:   # a handler of the data generator's event, which no game posts
            return True
        return m is not None and m["access"] & ACC_STATIC and nm != "<clinit>" and nm not in cl[c].get("starts", ()) and not referenced(c, nm, ds)
    out = set()
    for kind, sym in symbols:
        if kind == "class":
            continue
        owner, rest = sym.split(".", 1)
        hs = []
        for o in alt(owner):
            for c, d in cl.items():
                for key, m in d["methods"].items():
                    for k2, o2, mn, md in m["refs"]:
                        if o2 == o and ((k2 == "method" and rest == mn + md) or (k2 == "field" and rest.split(":", 1)[0] == mn)):
                            hs.append((c, key[0], key[1]))
        if hs and all(dead(*h) for h in hs):
            out.add((kind, sym))
    return out


ACC_PRIVATE = 0x0002


def private_dead_symbols(jar_path, symbols, cl=None):
    """The symbols (classes too) whose only holders are private methods that nothing in the jar can reach: no invoke, no method handle (lambdas, method
    references, other bootstrap arguments), and no string constant naming the method anywhere in the jar (reflection by name). A class symbol counts only
    when no field type and no descriptor of a method outside those dead methods names it either. An annotation for the site, not a rating: reflection
    built from parts of names or another jar could still reach such a method."""
    cl = cl if cl is not None else load_jar(jar_path)
    called, strings = set(), set()
    for d in cl.values():
        strings |= d.get("strings", set())
        for m in d["methods"].values():
            called.update((o, mn, md) for k, o, mn, md in m["refs"] if k == "method")
            called.update(m["handles"])

    def dead(c, nm, ds):
        m = cl[c]["methods"].get((nm, ds))
        return (m is not None and m["access"] & ACC_PRIVATE and nm not in ("<init>", "<clinit>") and (c, nm, ds) not in called
                and nm not in strings)
    out = set()
    for kind, sym in symbols:
        holders, other = [], False
        if kind == "class":
            names = alt(sym)
            pat = re.compile("L(" + "|".join(re.escape(x) for x in names) + ");")
            for c, d in cl.items():
                if any(pat.search(fd) for fd in d.get("fdescs", ())):
                    other = True
                for (nm, ds), m in d["methods"].items():
                    if names & m["classes"]:
                        holders.append((c, nm, ds))
                    elif pat.search(ds):
                        other = True   # a descriptor of a method that does not use the class in its code still names it
        else:
            owner, rest = sym.split(".", 1)
            for o in alt(owner):
                for c, d in cl.items():
                    for key, m in d["methods"].items():
                        for k2, o2, mn, md in m["refs"]:
                            if o2 == o and ((k2 == "method" and rest == mn + md) or (k2 == "field" and rest.split(":", 1)[0] == mn)):
                                holders.append((c, key[0], key[1]))
        if holders and not other and all(dead(*h) for h in holders):
            out.add((kind, sym))
    return out


def main():
    jar, symfile = sys.argv[1], sys.argv[2]
    syms = []
    for line in (sys.stdin if symfile == "-" else open(symfile, encoding="utf-8")):
        p = line.rstrip("\n").split("\t")
        if len(p) >= 2 and p[-2] in ("class", "method", "field"):
            syms.append((p[-2], p[-1]))
    verdict, holders = analyse_load_path(jar, syms)
    cnt = collections.Counter(verdict.values())
    print(dict(cnt))
    for ks, v in sorted(verdict.items(), key=lambda kv: kv[1]):
        if v == "load":
            print("load", ks[1], "<-", holders[ks][0])


if __name__ == "__main__":
    main()
