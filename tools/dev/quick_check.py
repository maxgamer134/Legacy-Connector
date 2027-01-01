#!/usr/bin/env python3
"""Says in seconds what the gate would say in minutes, for the mistakes a plain javac of the changed files does not show. No Gradle, no game; it
reads the sources and tables of the worktree it lies in (committed, uncommitted and new files). Run it before a hand-back.

  python tools/dev/quick_check.py [base]      files changed since base (default: where the branch left origin/master)
  python tools/dev/quick_check.py --all       every source file (minutes)

Exit code 1 and one line per problem. Checks (the test or task that would fail):
  phantom   code reads or writes a shim field that exists only through its mcc$get$/mcc$set$ accessors (generateShimIndex)
  clinit    a helper class of the forward tables touches a Minecraft class in its static initialiser (HelperStaticInitTest)
  standin   a 1.20.1 class rename's stand-in is missing in Mc1201Hierarchy.STAND_IN_SUPERS (StandInSupers1201Test)
  targets   a stand-in's members and its rows in forward/1.20.1/stand-in-mixin-targets.tsv differ (StandInMixinTargets1201Test); it prints the rows
  implements a stand-in declares a method an mc-defaults.tsv row adds, and forward/1.20.1/stand-in-implements.tsv has no row for it (StandInImplements1201Test)
  helper    a forward table row gives a helper that does not exist, public and static, with that descriptor; a stage 3 row of forward/1.19.2 gives no
            descriptor (Client1192HelpersTest)
  switches  docs/wiki/Diagnostic-Switches.md does not match the switch registries, or a property is read outside them (SwitchRegistryTest)
  members   a test's getDeclaredField/getDeclaredMethod names a member its class does not have
  access    a test class overrides a shim method with weaker access than public: the build widens the shim
  removed   a member of the hand-written shim that tools/dev/shim-members.txt.gz lists is gone, or has other types (check_shim_members.py)
  duplicate the same method twice in a class (merges)
  unknown   a method uses a plain lower-case name that neither it nor its class declares, as after a parameter was renamed (javac)
  boot      a test starts the game's registries without a list of mods: it fails when it is the first of a run, and the later ones with it
  lambda    a lambda or method reference for an interface of ours that had one abstract method and now has none or several (javac of a file nobody changed)
and the scripts of ./gradlew check that need no build. It reads sources (javasource.py): a type it cannot tell is skipped, so "ok" is not the gate.
It also lists the unchanged tests that use a class whose declarations changed (a member gone or with other types or modifiers, a new abstract method):
compile those together with the changed files.
"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import collections, functools, glob, json, os, re, shutil, subprocess, sys, time
from concurrent.futures import ThreadPoolExecutor
from check_forward_tables import OWN_PACKAGES, STAGE_PACKAGES
from check_shim_members import read_snapshot
from javasource import IDENT, KEYWORDS, OPEN, PRIMITIVES, ROOT, ROOTS, Repo, Source, Type, Walker

FORWARD = "loader/src/main/resources/legacyconnector/forward"
LAYER = "org/kylebeep/legacyconnector/"
MIGRATE = LAYER + "v1_20_1/migrate/"
FLAGS = ["src/main/java/" + LAYER + "core/flags/Flags.java", "src/main/java/" + LAYER + "compat/CompatFlags.java", "loader/src/main/java/" + LAYER + "loader/LoaderFlags.java"]
SWITCH_PAGE = "docs/wiki/Diagnostic-Switches.md"
SCRIPTS = ["check_forward_tables.py", "check_mod_specific.py", "check_mixin_wrap_types.py", "check_exclusive_injectors.py", "check_layer_priority.py", "check_name_lists.py", "check_former_enums.py",
           "check_runtime_resources.py --before-build", "gen_block_hosts.py --check", "gen_projectile_host.py --check", "check_mixin_targets.py --any"]
ALWAYS_EARLY = {"net/minecraft/resources/ResourceLocation", "net/minecraft/resources/ResourceKey", "net/minecraft/core/registries/Registries"}
repo = Repo()
problems = []


def git(*args): return subprocess.run(["git", "-C", ROOT, *args], capture_output=True, text=True, encoding="utf-8", check=True).stdout


def read(path):
    with open(os.path.join(ROOT, path), encoding="utf-8") as f: return f.read()


@functools.lru_cache(None)
def base_reader(): return subprocess.Popen(["git", "-C", ROOT, "cat-file", "--batch"], stdin=subprocess.PIPE, stdout=subprocess.PIPE)


def base_text(name):
    """The text of <commit>:<path>, or None; one git process answers for all files (one per changed file was hundreds of program starts)."""
    p = base_reader()
    p.stdin.write((name + "\n").encode("utf-8"))
    p.stdin.flush()
    head = p.stdout.readline().split()
    if len(head) != 3 or not head[2].isdigit(): return None  # "<name> missing"
    data = p.stdout.read(int(head[2]))
    p.stdout.read(1)  # the line end behind it
    return data.decode("utf-8").replace("\r\n", "\n")


@functools.lru_cache(None)
def at_base(path, base):
    """The source file as it was in the base commit, or None."""
    old = base_text(f"{base}:{path}")
    return None if old is None else Source(path, repo, old)


def report(check, path, line, text): problems.append(f"{check}: {path}{':%d' % line if line else ''}: {text}")


def simple(name): return re.split(r"[/$]", name)[-1]


def constant(f): return f.init and {"static", "final"} <= f.mods and (f.type[0][0] in ("int", "long", "short", "byte", "char", "boolean", "float", "double", "String")) and not f.type[1]


# --- phantom fields (ShimIndexGenerator.checkPhantomFieldAccess)
def is_phantom(owner, name):
    for ty in repo.chain(owner):
        if any(m.name == "mcc$get$" + name for m in ty.methods): return not (name in ty.fields and constant(ty.fields[name]))
        if name in ty.fields and ty.name != owner: return False
    return False


def phantom(path):
    src = repo.source(path)
    if "mcc$" not in src.text and "legacyconnector.v" not in src.text and "/legacyconnector/v" not in path: return
    for ty in src.all:
        def on(kind, owner, member, i, where=None):
            if kind == "get" and is_phantom(owner, member):
                report("phantom", path, src.line(i), f"{simple(owner)}.{member} exists only as an accessor: use mcc$get${member} / mcc$set${member}")
        for m in ty.methods:
            if m.body and not m.name.startswith(("mcc$get$", "mcc$set$")): Walker(ty, on).walk(*m.body, m.params)
        for static, a, b in ty.blocks:  # the declaring class may set the value its phantom field shows to reflection
            def own(kind, owner, member, i): on(kind, owner, member, i) if not (static and owner == ty.name and src.tok[i + 1] == "=") else None
            Walker(ty, own).walk(a, b)
        for name, f in ty.fields.items():
            if not f.init: continue
            Walker(ty, on).walk(*f.init)
            if "static" not in f.mods and is_phantom(ty.name, name): report("phantom", path, src.line(f.init[0]), f"{ty.name}.{name} has an initialiser, but exists only as an accessor")


# --- static initialisers of table helpers (HelperStaticInitTest)
def helpers():
    out = set()
    for p in glob.glob(os.path.join(ROOT, FORWARD, "**", "*.tsv"), recursive=True):
        for line in read(p).splitlines():
            if line.startswith("#"): continue
            for f in line.split("\t")[1:]:
                out.update(re.findall(r"org/kylebeep/legacyconnector/[A-Za-z0-9_/$]+", f))
                out.update(MIGRATE + s for s in re.findall(r"(?<![A-Za-z0-9_/$.])([A-Z][A-Za-z0-9_$]*)(?=[.\t@]|$)", f))
    return out


def minecraft(name): return name.startswith("net/minecraft/")


def static_touch(ty):
    """The first Minecraft class the static initialiser touches: (token, text) or None."""
    if any(minecraft(s) or s.startswith("com/mojang/blaze3d/") for s in repo.all_supers(ty.name)): return None
    hits = []
    def on(kind, name, member, i):
        if minecraft(name) and name not in ALWAYS_EARLY and not (member and re.fullmatch(r"[A-Z0-9_]*(FLAGS?|UPDATE|MAX|MIN|SIZE)[A-Z0-9_]*", member)): hits.append((i, f"{kind} {simple(name)}{'.' + member if member else ''}"))
        elif kind == "new" and repo.load(name):
            sup = next((s for s in repo.load(name).supers() if minecraft(s)), None)
            if sup: hits.append((i, f"new {simple(name)} (a {simple(sup)})"))
    for f in ty.fields.values():
        if f.init and "static" in f.mods and not constant(f):
            if ty.src.tok[f.init[0]] == "{" and f.type[1]: on("array", ty.src.resolve(f.type, ty) or "", None, f.init[0])
            a, b = f.init; tok = ty.src.tok
            if ty.kind == "enum" and f.type == ([simple(ty.name)], 0):  # a constant's own class body runs later
                k = ty.src.match[a] + 1 if tok[a] == "(" else a
                if tok[k] == "{": b = k
            Walker(ty, on, False).walk(a, b)
    for static, a, b in ty.blocks:
        if static: Walker(ty, on, False).walk(a, b)
    return min(hits) if hits else None


def clinit(paths):
    known = {l.strip() for l in read("src/test/resources/legacyconnector/helper-clinit-baseline.txt").splitlines() if l.strip() and not l.startswith("#")}
    for name in sorted(helpers()):
        if repo.path(name) not in paths or not repo.load(name): continue
        ty = repo.load(name); hit = static_touch(ty)
        if hit and name not in known: report("clinit", ty.src.path, ty.src.line(hit[0]), f"{simple(name)} touches a Minecraft class in its static initialiser ({hit[1]}): build it on first use")


# --- stand-in classes (StandInSupers1201Test)
def standins():
    path = "loader/src/main/java/" + LAYER + "loader/transform/Mc1201Hierarchy.java"
    table = set(re.findall(r'Map\.entry\(\s*MIG \+ "([^"]+)"', read(path)))
    for t in ("mc-classes.tsv", "lib-classes.tsv"):
        for line in read(FORWARD + "/1.20.1/" + t).splitlines():
            p = line.split("\t")
            ty = repo.load(p[1]) if len(p) > 1 and p[1].startswith(MIGRATE) else None
            if ty and ty.kind == "class" and ty.extends and ty.extends[0][-1] != "Object" and p[1][len(MIGRATE):] not in table:
                table.add(p[1][len(MIGRATE):]); report("standin", path, 0, f"STAND_IN_SUPERS has no entry for {p[1][len(MIGRATE):]} (extends {'.'.join(ty.extends[0])})")


# --- members of the stand-ins a mixin may apply to (StandInMixinTargets1201Test)
JAVA_LANG = {"Object", "String", "Class", "Enum", "Iterable", "Runnable", "Throwable", "Exception", "RuntimeException", "Comparable", "CharSequence", "Number", "Integer", "Long", "Short",
             "Byte", "Character", "Boolean", "Float", "Double", "Void", "Record", "ClassLoader", "Thread", "StringBuilder", "Error"}


def descriptor(ty, t):
    """The descriptor of a source type; a type parameter gives Object, its usual erasure."""
    words, dims = t
    code = next((c for c, w in CODES.items() if words == [w]), None)
    name = ty.src.resolve(words, ty) or ("java/lang/" + words[0] if words[0] in JAVA_LANG else "java/lang/Object")
    return "[" * dims + (code or f"L{name};")


def compiled_members(ty):
    """(row text, name, simple types, erased) of what the compiler writes for a type's declared members, synthetic ones left out."""
    outer = [([simple(ty.outer.name)], 0)] if ty.outer and "static" not in ty.mods else []
    fields = [(n, f.type) for n, f in ty.fields.items()]
    methods = [(m.name, [p for p, _ in m.params], m.type or (["void"], 0), m.generic) for m in ty.methods]
    has = lambda name, n: any(m[0] == name and len(m[1]) == n for m in methods)
    if ty.kind == "record":
        canonical = [f.type for f in ty.fields.values() if "static" not in f.mods]
        if not any(m[0] == "<init>" and (not m[1] or [str(p) for p in m[1]] == [str(p) for p in canonical]) for m in methods): methods.append(("<init>", canonical, (["void"], 0), set()))
        else: methods = [(n, canonical if n == "<init>" and not p and canonical else p, r, g) for n, p, r, g in methods]  # a compact constructor
        # an accessor written out is declared once
        methods = [m for i, m in enumerate(methods) if m[1] or m[0] not in [x[0] for x in methods[i + 1:] if not x[1]]]
        for n, ps, r in (("toString", [], "String"), ("hashCode", [], "int"), ("equals", [(["Object"], 0)], "boolean")):
            if not has(n, len(ps)): methods.append((n, ps, ([r], 0), set()))
    elif ty.kind != "interface" and not any(m[0] == "<init>" for m in methods): methods.append(("<init>", [], (["void"], 0), set()))
    if ty.kind == "enum":
        methods = [(n, [(["String"], 0), (["int"], 0)] + p if n == "<init>" else p, r, g) for n, p, r, g in methods]
        methods += [("values", [], ([simple(ty.name)], 1), set()), ("valueOf", [(["String"], 0)], ([simple(ty.name)], 0), set())]
    generic, o = set(), ty
    while o: generic |= o.params; o = o.outer
    for n, t in fields: yield f"{n}:{descriptor(ty, t)}", n + ":", [t], generic
    for n, ps, r, g in methods:
        ps = outer + ps if n == "<init>" else ps
        yield f"{n}({''.join(descriptor(ty, p) for p in ps)}){descriptor(ty, r)}", n + "(", ps + [r], generic | set(g)


def mixin_targets():
    path = FORWARD + "/1.20.1/stand-in-mixin-targets.tsv"
    rows = collections.defaultdict(dict)
    for i, line in enumerate(read(path).splitlines(), 1):
        if line.strip() and not line.startswith("#"): c = line.split("\t"); rows[c[0]][c[1]] = i
    for name, listed in rows.items():
        ty, left = repo.load(name), dict(listed)
        outer = None if ty else repo.load(re.sub(r"\$\d+$", "", name))
        if outer and outer.kind == "enum": continue  # the body of an enum constant: only the compiled class has the name, the test reads that
        if not ty: report("targets", path, min(listed.values()), f"no class {name}"); continue
        for text, key, types, generic in compiled_members(ty):
            hit = next((r for r in left if r.startswith(key) and len(types_of(r[len(key) - 1:])) == len(types)
                        and all(h[1] == w[1] and (simple(h[0][-1]) == w[0] or h[0][-1] in generic) for h, w in zip(types, types_of(r[len(key) - 1:])))), None)
            if hit: del left[hit]
            else: report("targets", path, 0, f"add the row  {name}\t{text}")
        for r, line in left.items(): report("targets", path, line, f"{simple(name)} does not declare {r}: remove the row")


# --- methods of mc-defaults.tsv rows that a stand-in has itself (StandInImplements1201Test)
def implements():
    path = FORWARD + "/1.20.1/stand-in-implements.tsv"
    data = lambda p: [(i, l.split("\t")) for i, l in enumerate(read(p).splitlines(), 1) if l.strip() and not l.startswith("#")]
    tables = lambda name: sorted(os.path.relpath(p, ROOT).replace(os.sep, "/") for p in glob.glob(os.path.join(ROOT, FORWARD, "1.*", name)))
    added = collections.defaultdict(set)
    for t in tables("mc-defaults.tsv"):
        for _, c in data(t):
            for key in [c[1] + c[2]] + ([c[4]] if len(c) > 4 and c[4] != "-" else []): added[key.split("(")[0]].add(key)
    hierarchy = read("loader/src/main/java/" + LAYER + "loader/transform/Mc1201Hierarchy.java")
    names = {MIGRATE + n for n in re.findall(r'Map\.entry\(\s*MIG \+ "([^"]+)"', hierarchy)} | {c[0] for t in tables("stand-in-supers.tsv") for _, c in data(t)}
    rows = {(c[0], c[1]): i for i, c in data(path)}
    for name in sorted(names):
        ty = repo.load(name)
        for m in ty.methods if ty else ():
            if is_abstract(ty, m): continue
            key = f"{m.name}({''.join(descriptor(ty, p) for p, _ in m.params)}){descriptor(ty, m.type)}" if m.type else None
            if key in added.get(m.name, ()) and (name, key) not in rows: report("implements", path, 0, f"add the row  {name}\t{key}")
    for (name, key), line in rows.items():
        ty, method = repo.load(name), key.split("(")[0]
        # a method of the same name may have the row's descriptor as its bridge: only a compiled class tells
        if name not in names or key not in added[method] or not ty or not any(m.name == method for m in ty.methods): report("implements", path, line, f"{simple(name)} does not declare {key}, or no mc-defaults row adds it: remove the row")


# --- helpers the forward tables name with a descriptor (Client1192HelpersTest)
def table_helpers():
    """(table, line, helper class, method, descriptor or None, whether stage 3 of 1.19.2) for the rows that say which descriptor is called."""
    arguments = lambda desc: ["".join(x) for x in re.findall(r"(\[*)(L[^;]+;|[IJSBCZFD])", desc[1:desc.index(")")])]
    for p in sorted(glob.glob(os.path.join(ROOT, FORWARD, "*", "mc-*.tsv"))):
        path, table = os.path.relpath(p, ROOT).replace("\\", "/"), os.path.basename(p)
        if table not in ("mc-calls.tsv", "mc-bridges.tsv", "mc-fields.tsv"): continue
        version, client = path.split("/")[-2], False
        # a class without a package: the calls of the stages from 1.15.2 on have a helper package of their own, the rest means the 1.20.1 one
        own = STAGE_PACKAGES.get(version) if table == "mc-calls.tsv" else None
        package = OWN_PACKAGES.get(version) if table == "mc-calls.tsv" else None
        full = lambda h: h if "/" in h else package + h if package else f"{LAYER}{own}/migrate/{h}" if own else MIGRATE + h
        for i, line in enumerate(read(path).splitlines(), 1):
            if "/1.19.2/" in path and re.match(r"# stage [34]:", line): client = line.startswith("# stage 3:")
            if not line.strip() or line.startswith("#"): continue
            f = line.split("\t")
            if table == "mc-fields.tsv":
                if len(f) > 5 and f[4] == "none": yield (path, i, *full(f[5]).rsplit(".", 1), "()" + f[2], client)
            elif table == "mc-bridges.tsv":
                if not client or f[5] == "-": continue
                old, now = arguments(f[2]), arguments(f[4])
                for k, token in enumerate(f[5].split(",")):
                    if "@" in token and k < len(old):
                        h, _, a = token.partition("@")
                        yield (path, i, *full(h).rsplit(".", 1), f"({'Ljava/lang/Object;' if a == 'this' else now[int(a)]}){old[k]}", client)
            elif len(f) > 4 and f[3].startswith("=args"):
                if not client: continue
                old, now = arguments(f[2]), arguments(f[5])
                for k, token in enumerate(f[4].split(",")):
                    if "@" in token and k < len(now):
                        h, _, a = token.partition("@")
                        yield (path, i, *full(h).rsplit(".", 1), f"({''.join(old[int(x)] for x in a.split('+') if x)}){now[k]}", client)
            elif len(f) > 4 and not f[3].startswith("="):
                desc = f[5] if len(f) > 5 and f[5].startswith("(") else None
                if desc or client: yield path, i, full(f[3]), f[4].split("@")[0], desc, client


def helper_rows():
    for path, line, owner, name, desc, client in table_helpers():
        if not owner.startswith((LAYER, "legacyconnector/")): continue  # a call on the game or a library
        ty = repo.load(owner)
        if not ty: report("helper", path, line, f"no class {owner}"); continue
        found = [m for m in ty.methods if m.name == name]
        if desc is None:
            # an instance helper of the row takes the receiver first: print what the class declares, the author picks the overload
            report("helper", path, line, f"a stage 3 row gives the helper descriptor: {' or '.join(sorted(r for r, k, _, _ in compiled_members(ty) if k == name + '(')) or 'and there is no method ' + name}")
        else:
            mods = declares(ty, ("M", name, desc, True))
            if mods is None: report("helper", path, line, f"{simple(owner)} has no static {name}{desc}" + (f" (it has {', '.join(sorted(r for r, k, _, _ in compiled_members(ty) if k == name + '('))})" if found else ""))
            elif "public" not in mods and ty.kind != "interface": report("helper", path, line, f"{simple(owner)}.{name}{desc} is not public")


# --- the switch page (SwitchRegistryTest)
def switches(changed):
    rows = {}
    for path in FLAGS:
        src, side = repo.source(path), "loader" if path.endswith("LoaderFlags.java") else "runtime"
        for name, f in next(iter(src.types.values())).fields.items():
            if not f.init or src.tok[f.init[0]] != "(" or src.tok[f.init[0] + 1][:1] != '"': continue
            args, cur = [], []
            for t in src.tok[f.init[0] + 1:f.init[1] - 1] + [","]:
                if t == ",": args.append(cur); cur = []
                else: cur.append(t)
            args = ["".join(json.loads(t.replace("\\'", "'")) for t in a if t[0] == '"') if a and a[0][0] == '"' else a[-1] for a in args if a]
            key, kind, default, category, text = args[:5]
            sides = rows[key][5] if key in rows else []
            if side not in sides: rows[key] = (key, kind, default, category, text, sides + [side])
    md = [f'{len(rows)} switches. "Read by" says which half of the layer reads (or, for internal ones, sets) the property.']
    for c in ("DEBUG", "TEST", "PERF", "COMPAT", "WORKAROUND", "TOOL", "INTERNAL"):
        these = sorted((r for r in rows.values() if r[3] == c), key=lambda r: r[0])
        if these: md += ["", f"### {c.capitalize()} ({len(these)})", "", "| Switch | Type | Default | Read by | What it does |", "|---|---|---|---|---|"]
        bar = lambda s: s.replace("|", "\\|")
        md += [f"| `{bar(k)}` | {kind.lower()} | {'`' + bar(d) + '`' if d else 'empty'} | {'both' if len(s) > 1 else s[0]} | {bar(text).replace('<', '&lt;').replace('>', '&gt;')} |"
               for k, kind, d, _, text, s in these]
    page = read(SWITCH_PAGE).split("\n")
    at = next(i for i, l in enumerate(page) if l.startswith("<!-- switches:begin")) + 2
    have = page[at:next(i for i, l in enumerate(page) if l.startswith("<!-- switches:end")) - 1]
    for n, (a, b) in enumerate(zip(md + [None] * len(have), have + [None] * len(md))):
        if a != b: report("switches", SWITCH_PAGE, at + n + 1, f"should be: {a or '(no further line)'}"[:220])
        if a != b and len(md) != len(have): break  # every later line is moved
    raw = re.compile(r'(System\.(?:getProperty|setProperty|clearProperty)|Boolean\.getBoolean|Integer\.getInteger|Long\.getLong)\(\s*"legacyconnector[.\-][^"]*"')
    for path in changed:
        if not path.endswith("SwitchRegistryTest.java"):
            for m in raw.finditer(repo.source(path).text): report("switches", path, repo.source(path).text.count("\n", 0, m.start()) + 1, m.group() + ": read it through Flags or LoaderFlags")


# --- members tests reach by name
def class_named(src, end, depth=0):
    """The repository type a Class expression ending before token `end` means, or None: X.class, name("..."), a variable assigned one of these."""
    t = src.tok
    if t[end - 1] == "class" and t[end - 2] == ".":
        i = end - 3
        while t[i - 1] == ".": i -= 2
        return repo.load(src.resolve([w for w in t[i:end - 2] if w != "."], src.all[0]))
    if t[end - 1] == ")":
        i = src.match[end - 1]
        if t[i + 1][:1] != '"' or t[i + 2] not in (")", ",") or not IDENT.match(t[i - 1]): return None
        prefixes = [""] + [t[f.init[0]][1:-1] for ty in src.all for f in ty.fields.values() if f.init and t[f.init[0]][:1] == '"']
        return next((ty for ty in (repo.load((p + t[i + 1][1:-1]).replace(".", "/")) for p in prefixes) if ty), None)
    if IDENT.match(t[end - 1]) and t[end - 2] != "." and depth < 3:
        i = next((k for k in range(end - 2, 0, -1) if t[k] == t[end - 1] and t[k + 1] in ("=", ",", ")", ":") and t[k - 1] not in (".", "(", ",") and not (t[k + 1] == "=" and t[k + 2] == "=")), None)
        return class_named(src, src.until(i, (";",)), depth + 1) if i and t[i + 1] == "=" else None
    return None


def members(src):
    for i, t in enumerate(src.tok):
        if t not in ("getDeclaredField", "getDeclaredMethod") or src.tok[i + 1] != "(" or src.tok[i + 2][:1] != '"' or src.tok[i + 3] not in (")", ","): continue
        ty, name = class_named(src, i - 1), src.tok[i + 2][1:-1]
        # the widener and mixins add members of their own; valueOf, values: every enum
        if not ty or "$" in name or name in ("values", "valueOf"): continue
        if not (name in ty.fields if t == "getDeclaredField" else any(m.name == name for m in ty.methods)):
            report("members", src.path, src.line(i), f"{simple(ty.name)} declares no {'field' if t == 'getDeclaredField' else 'method'} {name}")


# --- overrides in tests against the widened shim (ShimAccessWidener)
def access(src):
    types = list(src.all)
    for i, t in enumerate(src.tok):  # anonymous and local classes
        if t == "new":
            n, j = src.name_at(i + 1)
            if n and src.tok[j] == "(" and src.tok[src.match[j] + 1] == "{": types.append(anonymous(src, n, src.match[j] + 1, i))
    for ty in types:
        if ty.kind == "interface": continue
        for m in ty.methods:
            if m.name == "<init>" or m.mods & {"public", "private", "static"}: continue
            for up in repo.chain(ty.super()):
                if up.name.startswith("legacyconnector/") and any(o.name == m.name and "private" not in o.mods and shape(o) == shape(m) for o in up.methods):
                    report("access", src.path, src.line(m.pos), f"{m.name} must be public: the build widens {simple(up.name)}"); break


def shape(m): return [(p[0][-1], p[1]) for p, _ in m.params]


def anonymous(src, base, brace, pos):
    ty = Type(src, src.all[0].name + "$" + str(pos), "class", src.all[0]); ty.extends = base
    kept = list(src.all); src.parse_body(ty, brace); src.all[:] = kept
    return ty


# --- members mods link against (check_shim_members.py), compared by the simple names of their types
CODES = dict(zip("IJSBCZFDV", ("int", "long", "short", "byte", "char", "boolean", "float", "double", "void")))


def types_of(desc):
    return [(simple(c) if c else CODES[p], len(d)) for d, c, p in re.findall(r"(\[*)(?:L([^;]+);|([IJSBCZFDV]))", desc)]


def declares(ty, member):
    """The modifiers of the declaration of a snapshot member (kind, name, descriptor, static) in a source type, or None."""
    kind, name, desc, static = member
    want, constants = types_of(desc), ty.kind == "interface"
    outer_params, o = set(), ty
    while o: outer_params |= o.params; o = o.outer
    same = lambda have, wanted, generic: len(have) == len(wanted) and all(h[1] == w[1] and (simple(h[0][-1]) == w[0] or h[0][-1] in generic) for h, w in zip(have, wanted))
    if kind == "F":
        f = ty.fields.get(name)
        return f.mods if f and same([f.type], want, outer_params) and static == ("static" in f.mods) else None
    if ty.kind == "enum" and (name == "values" and len(want) == 1 or name == "valueOf" and len(want) == 2): return {"public"}
    own = ty.methods
    if name == "<init>":
        want = want[:-1]
        if ty.outer and "static" not in ty.mods and want: want = want[1:]
        if not any(m.name == name for m in own): return {"public"} if not want and not constants else None
        return next((m.mods for m in own if m.name == name and same([p for p, _ in m.params], want, outer_params | m.generic)), None)
    return next((m.mods for m in own if m.name == name and ("static" in m.mods) == static and same([p for p, _ in m.params] + [m.type], want, outer_params | m.generic)), None)


def removed(paths, base):
    """What the base's sources declared and the snapshot lists, but no source type nor its supers declare now. The widened classes hold members
    of their own (missing legacy fields, bridges); those were in no source and are not looked at."""
    paths = [p for p in paths if p.startswith("src/main/java/legacyconnector/") and p.endswith(".java")]
    if not paths: return
    snapshot, by_file = read_snapshot(os.path.join(ROOT, "tools/dev/shim-members.txt.gz")), collections.defaultdict(list)
    for name in snapshot: by_file[name.split("$")[0]].append(name)
    for path in sorted(paths):
        old = at_base(path, base)
        if not old: continue  # a new file
        before = {t.name: t for t in old.all}
        for name in sorted(by_file[path[len("src/main/java/"):-5]]):
            if name not in before: continue
            now = repo.load(name)
            if now is None: report("removed", path, 0, f"class {name}, which mods can link against"); continue
            for m in sorted(snapshot[name]):
                was = declares(before[name], m)
                if was is None: continue
                around = [now] + [t for t in map(repo.load, repo.all_supers(name)) if t and t.name.startswith("legacyconnector/")]
                found = [mods for mods in (declares(t, m) for t in around) if mods is not None]
                if not any("private" not in mods or "private" in was for mods in found):
                    report("removed", path, 0, f"{simple(name)}.{m[1]} {m[2]}{' (static)' if m[3] else ''}: restore it, or accept it with check_shim_members.py --update")


# --- tests that start the game
def boots(path):
    text = read(path)
    at = text.find("Bootstrap.bootStrap()")
    if at >= 0 and "LoadingModList.of(" not in text: report("boot", path, text.count("\n", 0, at) + 1, "Bootstrap.bootStrap() without LoadingModList.of(...): call GameForTests.boot()")


# --- the same method twice
def duplicates(src):
    for ty in src.all:
        seen = {}
        for m in ty.methods:
            if ty.kind == "record" and m.pos == ty.methods[0].pos and m.body is None: continue
            key = (m.name, str([(src.resolve(p, ty) or ".".join(p[0]), p[1]) for p, _ in m.params]))
            if key in seen: report("duplicate", src.path, src.line(m.pos), f"{m.name} is declared again (first in line {src.line(seen[key])})")
            seen[key] = m.pos


# --- users of a changed class in files nobody changed
# --- names nothing declares (a parameter renamed, its uses not)
PLAIN = {"java/lang/Object", "java/lang/Record", "java/lang/Enum", "java/lang/Exception", "java/lang/RuntimeException", "java/lang/Throwable", "java/lang/Error", "java/lang/Thread"}
CONTEXTUAL = {"record", "sealed", "permits", "when", "var", "yield", "non", "with", "to"}


def inherited(ty):
    """Names of the fields a type sees through itself and its super classes, or None when one of those has no source here."""
    names, seen = set(), set()
    for s in {ty.name} | repo.all_supers(ty.name):
        x = repo.load(s) or (ty if s == ty.name else None)
        if x: names |= set(x.fields) | {m.name[8:] for m in x.methods if m.name.startswith("mcc$get$")}
    while ty and ty.name not in seen:
        seen.add(ty.name)
        if not ty.extends: return names
        up = ty.super() or (("java/lang/" + ty.extends[0][0]) if len(ty.extends[0]) == 1 else None)
        if up in PLAIN: return names
        ty = repo.load(up) if up else None
    return None


def declared_in(src, a, b):
    """Every name tokens a to b may declare, wherever in them: locals, patterns, parameters of lambdas and local classes, labels."""
    t, out, around = src.tok, set(), ["{"]
    for i in range(a, b):
        x, p, n = t[i], t[i - 1], t[i + 1]
        if x in OPEN: around.append("for" if t[i - 1] == "for" else x)
        elif x in (")", "]", "}") and len(around) > 1: around.pop()
        if not IDENT.match(x) or x in KEYWORDS: continue
        if n == "->" or n == ":" and p in (";", "{", "}", ")"): out.add(x)
        elif p == "," and (n == "=" or n in (",", ";", "[") and around[-1] in ("{", "for")): out.add(x)  # int a, b = 1;
        elif p == "." and t[i - 2] == "." or p == "]" and t[i - 2] == "[" or p in PRIMITIVES or IDENT.match(p) and p not in KEYWORDS: out.add(x)
        elif p == ">":
            k, depth = i - 1, 0
            while k > a:
                depth += (t[k] == ">") - (t[k] == "<")
                if not depth or not (t[k] in ("<", ">", ",", ".", "?", "&", "[", "]", "extends", "super", "@") or t[k] in PRIMITIVES or IDENT.match(t[k]) and t[k] not in KEYWORDS): break
                k -= 1
            if t[k] == "<" and IDENT.match(t[k - 1]): out.add(x)
        elif p in ("(", ",") and n in (")", ","):  # (a, b) ->
            k = i
            while t[k] == "," or IDENT.match(t[k]): k += 1
            if t[k] == ")" and t[k + 1] == "->": out.add(x)
    return out


def unknowns(src):
    """(token, name) of each plain lower-case name in a method that nothing declares. What an unseen super class may declare is left out."""
    t, out = src.tok, []
    statics = set(re.findall(r"(?m)^import\s+static\s+[\w.]+\.(\w+|\*)\s*;", src.text))
    if "*" in statics: return out
    for ty in src.all:
        fields, o = set(statics), ty
        while o and fields is not None:
            f = inherited(o); fields = None if f is None else fields | f; o = o.outer
        for m in ty.methods if fields is not None else ():
            if not m.body: continue
            known, unseen = {n for _, n in m.params} | fields | declared_in(src, *m.body), []
            for i in range(*m.body):  # an anonymous class sees the fields of its super class
                if t[i] != "new": continue
                base, j = src.name_at(i + 1)
                if not base or t[j] != "(" or t[src.match[j] + 1] != "{": continue
                up = repo.load(src.resolve(base, ty) or "")
                f = inherited(up) if up else None
                if f is None: unseen.append((src.match[j] + 1, src.match[src.match[j] + 1]))
                else: known |= f
            i = m.body[0]
            while i < m.body[1]:
                x, p, n = t[i], t[i - 1], t[i + 1]
                if x == "@" and n != "interface": i = src.annotation(i); continue
                if IDENT.match(x) and x[0].islower() and x not in known and x not in KEYWORDS and x not in PRIMITIVES and x not in CONTEXTUAL and n != "(" \
                        and not (p in (".", "break", "continue", "case", "new") or p == "::" or p == ":" and t[i - 2] == ":") and not any(a < i < b for a, b in unseen) and not src.resolve([x], ty):
                    j = i
                    while t[j + 1] == "." and IDENT.match(t[j + 2]) and t[j + 2][0].islower(): j += 2
                    if not (n == "." and t[j + 1] == "." and t[j + 2][:1].isupper()): out.append((i, x))  # a.b.C: a package
                i += 1
    return out


def unknown(src):
    for i, x in unknowns(src): report("unknown", src.path, src.line(i), f"nothing declares {x}")


def is_abstract(ty, m): return "abstract" in m.mods or ty.kind == "interface" and m.body is None and not m.mods & {"static", "private", "default"}


def declarations(ty):
    sig = lambda t: (t[0][-1], t[1]) if t else None
    out = {("type", ty.kind, sig(ty.extends), tuple(map(sig, ty.implements)), frozenset(ty.mods & {"final", "abstract", "static", "private"}))}
    out |= {("field", n, sig(f.type), frozenset(f.mods - {"volatile", "transient"})) for n, f in ty.fields.items()}
    return out | {("method", m.name, sig(m.type), tuple(sig(p) for p, _ in m.params), frozenset(m.mods - {"synchronized", "native", "default", "abstract"}), is_abstract(ty, m)) for m in ty.methods}


def redeclared(diff, base):
    """The top-level classes of changed main sources that lost or changed a declaration, or have a new abstract method: internal name -> path."""
    out = {}
    for path in diff:
        if not path.endswith(".java") or "/test/" in path or not path.startswith(tuple(ROOTS)): continue
        old = at_base(path, base)
        if not old: continue
        now = {t.name: declarations(t) for t in repo.source(path).all} if os.path.isfile(os.path.join(ROOT, path)) else {}
        was = {t.name: declarations(t) for t in old.all}
        if any(was[n] - now.get(n, set()) or any(d[0] == "method" and d[-1] for d in now[n] - was[n]) for n in was): out[path.split("/java/", 1)[1][:-5]] = path
    return out


def users(tests, names):
    """The test files that can mean one of these top-level classes: they say its simple name and import it, share its package or write it out."""
    by_simple = collections.defaultdict(list)
    for n in names: by_simple[simple(n)].append(n)
    out = {}
    for p in tests:
        text = read(p); words = set(re.findall(r"\w+", text))
        package = re.search(r"^package\s+([\w.]+)", text, re.M)
        used = [n for s in words & by_simple.keys() for n in by_simple[s] for dotted, pack in [(n.replace("/", "."), n.rpartition("/")[0].replace("/", "."))]
                if package and package.group(1) == pack or dotted in text or f"import {pack}.*;" in text]
        if used: out[p] = sorted(map(simple, used))
    return out


def abstract_methods(ty, types):
    """The abstract methods an interface leaves to a lambda, or None when a super type has no source; types(name) gives a type."""
    left, bodies, todo, seen = set(), set(), [ty], set()
    while todo:
        t = todo.pop(0)
        if t.name in seen: continue
        seen.add(t.name)
        if len(t.supers()) != len(t.implements): return None
        for m in t.methods:
            key = (m.name, len(m.params))
            if is_abstract(t, m): left |= {key} - bodies
            elif "static" not in m.mods: bodies.add(key)
        for s in t.supers():
            up = types(s)
            if up is None: return None
            todo.append(up)
    return left - {("equals", 1), ("hashCode", 0), ("toString", 0)}


def no_longer_functional(java, diff, base):
    """Interfaces, changed or below a changed one, that a lambda could be before and cannot be now."""
    def before(name):
        path = repo.path(name)
        old = at_base(path, base) if path in diff else None
        return next((t for t in old.all if t.name == name), None) if old else repo.load(name)
    touched = set()
    for path in diff:
        if not path.endswith(".java") or "/test/" in path or not path.startswith(tuple(ROOTS)) or not os.path.isfile(os.path.join(ROOT, path)): continue
        for ty in repo.source(path).all:
            was = before(ty.name) if ty.kind == "interface" else None
            if was and {d for d in declarations(was) if d[0] == "type" or d[-1] is True} != {d for d in declarations(ty) if d[0] == "type" or d[-1] is True}: touched.add(ty.name)
    if not touched: return set()
    names = re.compile(r"\binterface\s+\w+[^{]*\b(%s)\b" % "|".join(sorted({simple(n) for n in touched})))
    below = {ty.name for p in java if names.search(read(p)) for ty in repo.source(p).all if ty.kind == "interface" and touched & repo.all_supers(ty.name)}
    lost = set()
    for n in touched | below:
        was, now = before(n), abstract_methods(repo.load(n), repo.load)
        had = abstract_methods(was, before) if was else None
        if had is not None and now is not None and len(had) == 1 and len(now) != 1: lost.add(n)
    return lost


def lambdas(src, lost):
    """Lambdas and method references whose target is one of these interfaces: a declared variable, a cast, a returned value, an argument."""
    t, sites = src.tok, []
    for i, x in enumerate(t):
        if x == "->": sites.append((src.match.get(i - 1, i - 1) if t[i - 1] == ")" else i - 1, i))
        elif x == ":" and t[i + 1] == ":" or x == "::":
            k = i
            while t[k - 1] in (".", ")", "]", "new", "this", "super") or IDENT.match(t[k - 1]) and t[k - 1] not in KEYWORDS: k = src.match[k - 1] if t[k - 1] in (")", "]") else k - 1
            sites.append((k, i))
    if not sites: return
    calls = {}
    for ty in src.all:
        def on(kind, owner, member, i): calls[i] = owner if kind in ("call", "new") else calls.get(i)
        for m in ty.methods:
            if m.body: Walker(ty, on).walk(*m.body, m.params)
        for f in ty.fields.values():
            if f.init: Walker(ty, on).walk(*f.init)
        for _, a, b in ty.blocks: Walker(ty, on).walk(a, b)
    openers = sorted(k for k, v in src.match.items() if k < v)
    for s, at in sites:
        around = [k for k in openers if k < s <= src.match[k]]
        ty = next((x for x in reversed(src.all) if any(m.body and m.body[0] <= s < m.body[1] for m in x.methods) or any(f.init and f.init[0] <= s < f.init[1] for f in x.fields.values())), src.all[0])
        prev, target = t[s - 1], None
        if prev == "=" and IDENT.match(t[s - 2]):
            k = s - 2
            if t[k - 1] == ">":
                depth, k = 1, k - 2
                while depth and k > 0: depth += (t[k] == ">") - (t[k] == "<"); k -= 1
                k += 1
            while t[k - 1] == "." or IDENT.match(t[k - 1]) and t[k - 1] not in KEYWORDS: k -= 1
            n, j = src.name_at(k)
            if n and j == s - 2 and not n[1]: target = src.resolve(n, ty)
            elif k == s - 2 or t[k - 1] == "this":
                f = repo.field(ty.name, t[s - 2]); target = f and f[0].src.resolve(f[1].type, f[0])
        elif prev == ")" and (n := src.name_at(src.match[s - 1] + 1))[0] and n[1] == s - 1: target = src.resolve(n[0], ty)
        elif prev == "return":
            m = min((m for x in src.all for m in x.methods if m.body and m.body[0] <= s < m.body[1]), key=lambda m: m.body[1] - m.body[0], default=None)
            inner = [k for k in around if m and k >= m.body[0]]
            if m and m.type and not m.type[1] and not any(t[k] == "{" and (t[k - 1] == "->" or t[k - 1] == ")" and t[src.match[k - 1] - 1] not in ("if", "while", "for", "switch", "catch", "synchronized", "try")) for k in inner): target = src.resolve(m.type, ty)
        elif prev in ("(", ",") and around and t[around[-1]] == "(" and IDENT.match(t[around[-1] - 1]):
            p, index, k = around[-1], 0, around[-1] + 1
            while k < s:
                k = src.initialiser_end_or_close(k) + 1; index += k <= s
            made = next((k for k in range(p - 1, max(p - 12, 0), -1) if t[k] == "new" or not (t[k] == "." or IDENT.match(t[k]))), 0)
            name, owner = ("<init>", calls.get(made)) if t[made] == "new" else (t[p - 1], calls.get(p - 1) if t[p - 2] == "." else None)
            argc = Walker(ty, None).count(p)
            owners = [owner] if owner else [] if t[p - 2] == "." or name == "<init>" else [x.name for x in src.all if x is ty or ty.name.startswith(x.name + "$")]
            for o in owners:
                found = {(x.src.resolve(m.params[index][0], x), m.params[index][0][1]) for x in filter(None, [repo.load(o)] + ([] if name == "<init>" else [repo.load(u) for u in repo.all_supers(o)]))
                         for m in x.methods if m.name == name and len(m.params) == argc and index < argc}
                if found: target = next(iter(found))[0] if len(found) == 1 and not next(iter(found))[1] else None; break
        if target in lost:
            left = abstract_methods(repo.load(target), repo.load)
            report("lambda", src.path, src.line(at), f"{simple(target)} is no functional interface any more ({'no abstract method' if not left else 'abstract: ' + ', '.join(sorted(n for n, _ in left))}): write a class")


def game_jar():
    """The game jar check_mixin_targets.py reads: this worktree's, else the main checkout's."""
    main = os.path.dirname(os.path.abspath(os.path.join(ROOT, git("rev-parse", "--git-common-dir").strip())))
    version = re.search(r"^neo_version=(\S+)", read("gradle.properties"), re.M)
    for root in (ROOT, main):
        for suffix in ("-merged", ""):
            p = os.path.join(root, "build/moddev/artifacts", f"neoforge-{version.group(1) if version else ''}{suffix}.jar")
            if os.path.isfile(p): return p
    return None


def jdk():
    homes = [os.environ.get("JAVA_HOME_21"), os.environ.get("JAVA_HOME")] + glob.glob("C:/Program Files/*/jdk-21*") + glob.glob("/usr/lib/jvm/*21*")
    return next((h for h in homes if h and glob.glob(os.path.join(h, "bin", "javap*"))), None)


def script(cmd):
    name, *args = cmd.split()
    env = dict(os.environ)
    if name == "check_runtime_resources.py" and not os.path.isdir(os.path.join(ROOT, "build/resources/main")): return cmd, None, "nothing built yet (build/resources/main)"
    if name == "check_mixin_targets.py":
        jar, home = game_jar(), jdk()
        if not jar or not (home or shutil.which("javap")): return cmd, None, "no game jar (build/moddev/artifacts) or no JDK 21"
        args = ["--jar", jar] + args
        if home: env["JAVA_HOME"] = home
    r = subprocess.run([sys.executable, os.path.join(ROOT, "tools/dev", name), *args], cwd=ROOT, env=env, capture_output=True, text=True, encoding="utf-8", errors="replace")
    return cmd, r.returncode, (r.stdout + r.stderr).strip()


def default_base():
    """Where the branch left origin/master; without origin/master or a common commit (a shallow clone) the commit before, else HEAD itself."""
    for args in (("merge-base", "HEAD", "origin/master"), ("rev-parse", "-q", "--verify", "HEAD^1"), ("rev-parse", "HEAD")):
        r = subprocess.run(["git", "-C", ROOT, *args], capture_output=True, text=True)
        if r.returncode == 0: return r.stdout.strip()
    sys.exit("quick_check: not a git checkout")


def main():
    started = time.time()
    everything = "--all" in sys.argv
    base = next((a for a in sys.argv[1:] if not a.startswith("-")), None) or default_base()
    java = [p for p in git("ls-files", "-co", "--exclude-standard", "--", *ROOTS).splitlines() if p.endswith(".java") and os.path.isfile(os.path.join(ROOT, p))]
    java = list(dict.fromkeys(java))
    diff = set(git("diff", "--name-only", "--no-renames", base, "--").splitlines()) | set(git("ls-files", "-o", "--exclude-standard").splitlines())
    changed = java if everything else [p for p in java if p in diff]
    readers = []
    main_changed = [p for p in changed if "/test/" not in p]
    tests = [p for p in java if "/test/" in p]
    if not everything:
        # a class that moved, or lost or widened a member, breaks tests nobody touched
        stems = {os.path.basename(p)[:-5] for p in diff if p.endswith(".java") and "/test/" not in p}
        tests = [p for p in tests if p in diff or not stems.isdisjoint(re.findall(r"\w+", read(p)))]
        # a field that became an accessor breaks every reader of it
        new = set()
        for p in main_changed:
            if "mcc$get$" in repo.source(p).text and p.startswith("src/main/java/legacyconnector/") and at_base(p, base):
                before = {t.name: t for t in at_base(p, base).all}
                for ty in repo.source(p).all:
                    was = before.get(ty.name)
                    if was: new |= {m.name[8:] for m in ty.methods if m.name.startswith("mcc$get$") and m.name[8:] in was.fields} - {m.name[8:] for m in was.methods}
        if new: readers = [p for p in java if p.startswith("src/main/") and p not in diff and not new.isdisjoint(re.findall(r"\.(\w+)\b(?!\()", read(p)))]
    with ThreadPoolExecutor(len(SCRIPTS)) as pool:
        runs = [pool.submit(script, s) for s in SCRIPTS]
        for p in main_changed + readers:
            if p.startswith("src/main/"): phantom(p)
        removed(diff, base); clinit(set(main_changed)); standins(); mixin_targets(); implements(); helper_rows(); switches(changed)
        for p in tests: members(repo.source(p)); access(repo.source(p)); boots(p)
        for p in changed: duplicates(repo.source(p)); unknown(repo.source(p))
        compile_too = {}
        if not everything:
            compile_too = users([p for p in java if "/test/" in p and p not in diff], redeclared(diff, base))
            lost = no_longer_functional(java, diff, base)
            word = re.compile(r"\b(%s)\b" % "|".join(sorted(map(simple, lost)))) if lost else None
            for p in java if lost else ():
                if word.search(read(p)): lambdas(repo.source(p), lost)
        for r in runs:
            cmd, code, out = r.result()
            if code is None: print(f"skipped: {cmd}: {out}")
            elif code: problems.append(f"{cmd}: exit {code}\n    " + "\n    ".join(out.splitlines()[-12:]))
    if compile_too:
        print(f"compile too: {len(compile_too)} unchanged test file(s) use a class whose declarations changed")
        for p, names in sorted(compile_too.items()): print(f"  {p}  ({', '.join(names)})")
    for p in problems: print(p)
    print(f"quick_check: {'%d problem(s)' % len(problems) if problems else 'ok'} ({len(changed)} changed Java files since {base[:10]}, {len(tests)} tests read, {time.time() - started:.0f} s)")
    return 1 if problems else 0


if __name__ == "__main__": sys.exit(main())
