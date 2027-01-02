#!/usr/bin/env python3
"""Overrides that nothing calls any more: methods a legacy jar's classes declare below a Minecraft class that 1.21.1 no longer has, and which no bridge row of the version's
forward tables carries on. Such a method links and loads, and is silently ignored (1.14's Block.isSolid, Forge's getShareTag).

usage: dead_overrides.py <version> <jar or jar dir> [...] [--top 80] [--named [MODS]] [--intermediary FILE] [--build DIR] [--deps JARS]     (offline, no Gradle run)

Two kinds are listed:
  vanilla   methods under an SRG id (func_, m_) or, in a Fabric jar, an intermediary name (method_): certainly an override of the game's method of that version
  named     with --named: public methods under a plain name (Forge's and Fabric API's extension methods kept their names). A mod's own method looks the same, so only a
            name and descriptor that at least MODS mods declare is listed (default 3): what many mods write below the same game classes is mostly the platform's.

Overrides reached through another jar of the set, or through a jar given with --deps (a library the mods extend), and default methods of mod
interfaces are followed too.

Give one version's jars at a time. --intermediary: FabricMC's intermediary mappings of the version (the tiny file, or the jar that holds mappings/mappings.tiny, from
maven.fabricmc.net/net/fabricmc/intermediary/<version>/); without it Fabric jars are skipped. --build: a checkout that has loader/build (the name tables of
`./gradlew :loader:genSrgMojang<version>`), when this one (a worktree) has none.

--old-game <client.jar of the version, from Mojang>: lists only what the old game itself called (old_game_callers.py), with the callers as a last
column; methods without a vanilla id (Forge's, a mod's named ones) stay, marked "?". "call row" in the last column: a mc-calls "@virtual" row runs the override
for calls from mod code; whether anything does for the game's own callers (a mixin, a loader pass) is to be looked up, as it is for every row: the tool does
not read Java passes.

A loader pass written in Java, a mixin of the layer or an event may still handle a listed method: read before adding a row.
"""
import argparse, collections, io, json, pathlib, re, struct, sys, zipfile

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1] / "dev"))
import audit_stage_rows as audit  # noqa: E402
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import old_game_callers  # noqa: E402

STATIC, PRIVATE, BRIDGE, SYNTHETIC, PUBLIC, ABSTRACT = 0x0008, 0x0002, 0x0040, 0x1000, 0x0001, 0x0400
OBJECT = {"toString()Ljava/lang/String;", "hashCode()I", "equals(Ljava/lang/Object;)Z", "clone()Ljava/lang/Object;", "finalize()V"}
OLD_ID = re.compile(r"(func_\d+_|m_\d+_$|method_\d+$)")
GAME = ("net/minecraft/", "com/mojang/", "net/neoforged/")


def parse(b):
    """(name, super, interfaces, [(access, name, desc)]) of a class file."""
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
            p += 4
        else:
            p += 5
        i += 1

    def u2():
        nonlocal p
        p += 2
        return struct.unpack(">H", b[p - 2:p])[0]

    u2()
    name, sup = pool[pool[u2()]], u2()
    interfaces = [pool[pool[u2()]] for _ in range(u2())]
    found = []
    for kind in range(2):
        for _ in range(u2()):
            access, n, d = u2(), pool[u2()], pool[u2()]
            for _ in range(u2()):
                u2()
                p += 4 + struct.unpack(">I", b[p:p + 4])[0]
            if kind:
                found.append((access, n, d))
    return name, pool[pool[sup]] if sup else None, interfaces, found


def tiny_text(mappings):
    """The text of --intermediary: the tiny file, or the jar that holds mappings/mappings.tiny."""
    path = pathlib.Path(mappings)
    if path.suffix == ".jar":
        with zipfile.ZipFile(path) as z:
            return z.read("mappings/mappings.tiny").decode("utf-8")
    return path.read_text(encoding="utf-8")


def intermediary(tiny, client):
    """(class names, method names): intermediary -> Mojang, joined over the obfuscated names of a tiny v1 or v2 file ("official intermediary") and Mojang's client.txt."""
    obf_classes, members = {}, {}
    primitives = audit.PRIMITIVES
    lines = [line for line in client.splitlines() if line and not line.startswith("#")]
    for line in lines:
        if not line.startswith(" "):
            left, right = line.split(" -> ")
            obf_classes[left.replace(".", "/")] = right.rstrip(":").replace(".", "/")

    def desc(java):
        dims, java = java.count("[]"), java.replace("[]", "")
        internal = java.replace(".", "/")
        return "[" * dims + (primitives.get(java) or "L" + obf_classes.get(internal, internal) + ";")

    owner = None
    for line in lines:
        if not line.startswith(" "):
            owner = obf_classes[line.split(" -> ")[0].replace(".", "/")]
            continue
        left, short = line.strip().split(" -> ")
        kind, name, args = re.match(r"(?:\d+:\d+:)?(\S+) ([^\s(]+)(?:\((.*)\))?", left).groups()
        if args is not None:
            members[owner, short, "(" + "".join(desc(x) for x in args.split(",") if x) + ")" + desc(kind)] = name
    mojang = {o: m for m, o in obf_classes.items()}
    classes, methods, current = {}, {}, None
    for line in tiny.splitlines():
        f = line.strip("\t").split("\t")
        if f[0] in ("c", "CLASS") and (f[0] == "CLASS" or not line.startswith("\t")):
            current = f[1]
            if len(f) > 2:
                classes[f[2]] = mojang.get(f[1], f[2])
        elif f[0] == "METHOD" and len(f) > 4:   # v1: owner, desc, names
            if (f[1], f[3], f[2]) in members:
                methods[f[4]] = members[f[1], f[3], f[2]]
        elif f[0] == "m" and line.startswith("\t") and len(f) > 3:   # v2: desc, names
            if (current, f[2], f[1]) in members:
                methods[f[3]] = members[current, f[2], f[1]]
    return classes, methods


class Game:
    """What the scan asks about: the class names of the old version as the layer gives them, the old member names, and whether 1.21.1 still calls a method."""

    def __init__(self, final, names, up, alive):
        self.final, self.names, self.up, self.alive = final, names, up, alive

    def cls(self, c):
        if c in self.final:
            return self.final[c]
        if c.startswith("net/minecraftforge/"):
            n = "net/neoforged/neoforge/" + c[len("net/minecraftforge/"):].replace("/IForge", "/I")
            for candidate in (n, re.sub(r"/extensions/I(\w+)$", r"/extensions/I\1Extension", n)):
                if candidate in self.up:
                    return candidate
        return c

    def desc(self, d):
        return re.sub(r"L([^;]+);", lambda x: "L" + self.cls(x[1]) + ";", d)


def arguments(d):
    """The argument types of a method descriptor."""
    return re.findall(r"\[*(?:L[^;]+;|[ZBCSIJFD])", d[1:d.index(")")])


def shape(d):
    """A descriptor with every class and array type as one letter: what a generic method and its bridge have in common."""
    return "".join("L" if a[0] in "L[" else a for a in arguments(d)) + ("L" if d[d.index(")") + 1] in "L[" else d[-1])


def dead(jars, game, named=0, libraries=()):
    """{(name, desc, old name): {(mod, class, root)}} of the methods nothing calls. jars: [(mod, {class name: parse() result})]. named: the mods a plain name needs, 0: none.
    A super class or interface of another jar is followed into it (libraries: more {class name: parse() result} that are only followed, not listed), and a
    default method of a mod's interface counts for the game classes its implementers are below."""
    out = collections.defaultdict(set)
    plain, seen_classes = set(), set()
    others = {}
    for classes in [c for _, c in jars] + list(libraries):
        for n, c in classes.items():
            others.setdefault(n, c)
    for mod, classes in jars:
        for name, sup, interfaces, methods in classes.values():
            if "/mixin" in name.lower() or name in seen_classes:   # a library many jars bundle counts once
                continue
            seen_classes.add(name)
            roots, todo, seen, unknown, defaults = set(), [sup] + interfaces, set(), False, []
            ifaces = set(interfaces)
            while todo:
                c = todo.pop()
                if c is None or c in seen:
                    continue
                seen.add(c)
                found = classes.get(c) or others.get(c)
                if found:
                    todo += [found[1]] + found[2]
                    if c in ifaces:
                        ifaces.update(found[2])
                        defaults.append(found)
                    continue
                r = game.cls(c)
                if r.startswith(GAME) and (c in game.final or r in game.up):
                    roots.add(r)
                elif not c.startswith("java/"):
                    unknown = True   # a Forge class or another mod's: the method may override one of its own super classes
            roots = {r for r in roots if not r.startswith("net/minecraft/data/")}   # data generators do not run in a game
            if not roots or unknown:
                continue
            # the class's own methods, then the default methods it gets from the mod interfaces it names (a method it declares itself wins)
            declared = {m + d for _, m, d in methods}
            for holder, listed in [(name, methods)] + [(f[0], [x for x in f[3] if not x[0] & ABSTRACT and x[1] + x[2] not in declared]) for f in defaults]:
                bridges = collections.defaultdict(list)   # a generic or covariant override is reached through the compiler's bridge of the same name
                for access, m, d in listed:
                    if access & BRIDGE:
                        bridges[m].append(d)
                        bridges[None, shape(d)].append((m, d))
                for access, m, d in listed:
                    old = bool(OLD_ID.match(m))
                    if access & (STATIC | PRIVATE | SYNTHETIC) or m.startswith("<") or not old and (not named or not access & PUBLIC or m + d in OBJECT):
                        continue
                    own = [(m, d)] + [(m, b) for b in bridges.get(m, []) if len(arguments(b)) == len(arguments(d))]
                    if any(arguments(b) and set(arguments(b)) == {"Ljava/lang/Object;"} for n, b in own[1:]):
                        continue   # a generic JDK interface (Predicate, Comparable): the JDK calls the bridge
                    if not old:   # a method a mod's build left under its Mojang name, with the bridge under the obfuscated one
                        own += bridges.get((None, shape(d)), [])
                    d = game.desc(d)
                    moj = game.names.get(m, m)
                    if not any(game.alive((r, game.names.get(n, n), game.desc(x))) for r in roots for n, x in own):
                        key = (moj, d, m)
                        out[key].add((mod, holder.rsplit("/", 1)[-1], min(roots, key=len)))
                        if not old:
                            plain.add(key)
    return {k: v for k, v in out.items() if k not in plain or len({w[0] for w in v}) >= named}


def mod_name(file_name):
    """The mod of a jar's file name, without loader and versions, so that two builds of one mod count once."""
    return re.sub(r"[-_+ .](forge|fabric|neoforge|mc)?v?[0-9].*|\.jar$", "", file_name.lower()) or file_name.lower()


def classes_of(data, depth=0):
    """({class name: parse() result}, whether it is a Fabric jar) of a jar's bytes, nested jars included."""
    classes, fabric = {}, False
    with zipfile.ZipFile(io.BytesIO(data)) as z:
        for n in z.namelist():
            if n == "fabric.mod.json":
                fabric = True
            elif n.endswith(".class") and not n.startswith("META-INF/"):
                try:
                    c = parse(z.read(n))
                    classes[c[0]] = c
                except (IndexError, struct.error, TypeError):
                    pass
            elif n.endswith(".jar") and n.startswith("META-INF/") and depth < 2 and "fabric-api" not in n:
                try:
                    classes.update(classes_of(z.read(n), depth + 1)[0])
                except zipfile.BadZipFile:
                    pass
    return classes, fabric


def carried(key, chain, up):
    """Whether a row makes 1.21.1 call the override. A mc-members.tsv row does not: it renames calls, the mod's own method keeps its name."""
    owners = audit.ancestry(key[0], up)
    return any(r[0] in owners and r[1:3] == list(key[1:3]) for s in chain
               for t, width in (("mc-bridges.tsv", 5), ("lib-bridges.tsv", 5), ("mc-overrides.tsv", 4)) for r in audit.rows_cached(s, t) if len(r) >= width)


def build_game(version, renames, names, final):
    now, up = audit.host(), audit.supers()
    chain = audit.STAGES[audit.STAGES.index(version):]
    for s in chain:   # Forge's types that are NeoForge's under another name (ToolAction is ItemAbility)
        for table in ("forge-curated-renames.tsv", "forge-event-renames.tsv", "forge-fml-renames.tsv"):
            final.update({r[0]: r[1] for r in audit.rows_cached(s, table) if len(r) > 1})
    verdicts = {}

    def alive(key):
        if key not in verdicts:
            seeded = key[:2] + (key[2].replace("Ljava/util/Random;", "Lnet/minecraft/util/RandomSource;"),)   # Random1182Pass
            verdicts[key] = audit.inherits(key, now, up) or audit.inherits(seeded, now, up) or carried(key, chain, up) or carried(seeded, chain, up)
        return verdicts[key]

    return Game(final, names, up, alive)


def virtual_rows(rows):
    """{(name, descriptor)} of the mc-calls rows that run a mod's own override for calls ("@virtual", "@special")."""
    return {(r[1], r[2].split("@")[0]) for r in rows if len(r) > 2 and r[2].endswith(("@virtual", "@special"))}


def forge_game(v):
    renames, names = audit.class_renames(v), audit.chain_names(v)
    mojang = {}
    for line in (audit.MAPPINGS / f"{v}-client.txt").read_text(encoding="utf-8").splitlines():
        if line and line[0] not in " #":
            left, right = line.split(" -> ")
            mojang[right.rstrip(":").replace(".", "/")] = left.replace(".", "/")
    final = dict(renames)   # Forge has Mojang's class names at run time since 1.17
    for line in (audit.ROOT / f"loader/build/tmp/mcpconfig{v.replace('.', '')}/joined.tsrg").read_text(encoding="utf-8").splitlines():
        if not line.startswith("\t"):
            f = line.split()
            m = mojang.get(f[0], f[1])
            final[f[1]] = renames.get(m, m)   # the MCP name
            final[m] = renames.get(m, m)
    return build_game(v, renames, names, final)


def fabric_game(v, mappings):
    tiny = tiny_text(mappings)
    renames = audit.class_renames(v)
    classes, methods = intermediary(tiny, (audit.MAPPINGS / f"{v}-client.txt").read_text(encoding="utf-8"))
    final = {i: renames.get(m, m) for i, m in classes.items()}
    return build_game(v, renames, methods, final)


def report(found, top, old_game=None, virtual=()):
    merged = collections.defaultdict(set)
    for (m, d, old), where in found.items():
        merged[m, d, old].update(where)
    printed = 0
    for (m, d, old), where in sorted(merged.items(), key=lambda e: (-len({w[0] for w in e[1]}), e[0])):
        column = ""
        if old_game:
            callers = old_game.callers(old)
            if callers == []:
                continue
            column = "\t" + ("?" if callers is None else f"{len(callers)}: {','.join(callers[:6])}")
        printed += 1
        if printed > top:
            break
        if (m, d) in virtual:   # calls from mod code reach it; whether the game's own callers do is a mixin or a pass to look for
            column += "\tcall row"
        roots = collections.Counter(w[2].rsplit("/", 1)[-1] for w in where).most_common(3)
        kind = old if OLD_ID.match(old) else "named"
        print(f"{len({w[0] for w in where})}\t{len(where)}\t{m}{re.sub(r'L[^;]*/', '', d)}\t{kind}\t{','.join(r for r, _ in roots)}\t{min(where)[0][:24]} {min(where)[1]}{column}")


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("version")
    ap.add_argument("jars", nargs="+")
    ap.add_argument("--top", type=int, default=80)
    ap.add_argument("--named", type=int, nargs="?", const=3, default=0)
    ap.add_argument("--intermediary")
    ap.add_argument("--build")
    ap.add_argument("--old-game", help="the version's client.jar: list only what the old game called")
    ap.add_argument("--deps", action="append", default=[], help="a jar or jar dir the scanned jars extend classes of (followed, not listed)")
    a = ap.parse_args()
    if a.build:
        audit.ROOT = pathlib.Path(a.build).resolve()
        audit.MAPPINGS = audit.ROOT / "loader/build/mojang-mappings"
    if a.version not in audit.STAGES:
        audit.STAGES.insert(0, a.version)
    paths = [p for arg in a.jars for p in (sorted(pathlib.Path(arg).glob("*.jar")) if pathlib.Path(arg).is_dir() else [pathlib.Path(arg)])]
    forge, fabric, seen, skipped = [], [], set(), 0
    for jar in paths:
        if jar.name in seen:
            continue
        seen.add(jar.name)
        try:
            classes, is_fabric = classes_of(jar.read_bytes())
        except (zipfile.BadZipFile, OSError):
            continue
        (fabric if is_fabric else forge).append((mod_name(jar.name), classes))
    libraries = []
    for arg in a.deps:
        for jar in sorted(pathlib.Path(arg).glob("*.jar")) if pathlib.Path(arg).is_dir() else [pathlib.Path(arg)]:
            try:
                libraries.append(classes_of(jar.read_bytes())[0])
            except (zipfile.BadZipFile, OSError):
                pass
    found = {}
    if forge:
        found = dead(forge, forge_game(a.version), a.named, libraries)
    if fabric and a.intermediary:
        for key, where in dead(fabric, fabric_game(a.version, a.intermediary), a.named, libraries).items():
            found.setdefault(key, set()).update(where)
    elif fabric:
        skipped = len(fabric)
    print(f"{len(forge)} Forge jars, {len(fabric)} Fabric jars" + (f" ({skipped} skipped: no --intermediary)" if skipped else ""), file=sys.stderr)
    old_game = None
    if a.old_game:
        tsrg = audit.ROOT / f"loader/build/tmp/mcpconfig{a.version.replace('.', '')}/joined.tsrg"
        old_game = old_game_callers.load(a.old_game, tsrg.read_text(encoding="utf-8"), (audit.MAPPINGS / f"{a.version}-client.txt").read_text(encoding="utf-8"),
                                        tiny_text(a.intermediary) if a.intermediary else None)
    chain = audit.STAGES[audit.STAGES.index(a.version):]
    report(found, a.top, old_game, virtual_rows(r for s in chain for r in audit.rows_cached(s, "mc-calls.tsv")))


if __name__ == "__main__":
    main()
