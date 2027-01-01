#!/usr/bin/env python3
"""Layer injectors into game methods that a legacy mod's mixin overwrites.

Mixin refuses an injection into a method another mixin merged (an @Overwrite) when the merging mixin's priority is the same or higher
("cannot inject into ... merged by ... with priority N"), and that stops the game when the target class loads. The layer's own mixins
mostly run at the default priority (1000), as do mods' mixins, so a layer injector into a vanilla method that a legacy mod overwrites crashes
the game with that mod. This lists every such pair: the layer's mixins (src/main/resources/legacyconnector*.mixins.json, compiled classes
from build/classes/java/main; run ./gradlew compileJava first: of a mixin whose source is newer than its class only the priority is
read from the source, and a note says so) against the @Overwrite methods of the translated legacy jars given (the
translation cache of a pack run: <run dir>/.legacyconnector/cache, or single jars). A layer injector clears a hit with a priority above the
mod's; where the mod's body leaves nothing to inject into, the injector must not be required (require = 0).

Without arguments (what `./gradlew check` runs) it reads the overwrites recorded in tools/dev/legacy-overwrites.tsv, so it needs no jars;
--snapshot adds the overwrites of the given caches to that file (a fresh pack run's cache: rows are only added, never dropped).

At run time ReplacedTargets (mixinplugin) keeps such a pair from stopping the game, but the hook may then find no place in the mod's body: a pair is still an error here.

It also refuses a layer mixin below priority 1000 with a hook inside a method body that has no line in tools/dev/low-priority-injectors.tsv: mixin class, kind, and
for `hook-point` the method the mixin adds for mods' mixins (it must be there and in a forward table), for `order` the reason. A low number loses against every overwrite.

Run: py -3 tools/dev/check_layer_priority.py [--report] [--snapshot] [<cache dir or translated jar> ...]   (exit 1 when a pair is found)
"""
import glob, io, json, os, re, sys, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from host_symbol_diff import parse  # noqa: E402

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..")
MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;"
OVERWRITE = "Lorg/spongepowered/asm/mixin/Overwrite;"
KEPT_APART = {
    "Lorg/spongepowered/asm/mixin/Shadow;", "Lorg/spongepowered/asm/mixin/Unique;", "Lorg/spongepowered/asm/mixin/gen/Accessor;", "Lorg/spongepowered/asm/mixin/gen/Invoker;",
}
INJECTORS = {
    "Lorg/spongepowered/asm/mixin/injection/Inject;", "Lorg/spongepowered/asm/mixin/injection/Redirect;",
    "Lorg/spongepowered/asm/mixin/injection/ModifyArg;", "Lorg/spongepowered/asm/mixin/injection/ModifyArgs;",
    "Lorg/spongepowered/asm/mixin/injection/ModifyVariable;", "Lorg/spongepowered/asm/mixin/injection/ModifyConstant;",
    "Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;", "Lcom/llamalad7/mixinextras/injector/wrapmethod/WrapMethod;",
    "Lcom/llamalad7/mixinextras/injector/ModifyExpressionValue;", "Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;",
    "Lcom/llamalad7/mixinextras/injector/WrapWithCondition;", "Lcom/llamalad7/mixinextras/injector/v2/WrapWithCondition;",
    "Lcom/llamalad7/mixinextras/injector/ModifyReceiver;",
}


def annots(info, key=None):
    if key is None:
        return info["annots"]
    return info["mannots"].get(key, [])


def mixin_targets(info):
    """(targets, priority or None) of a mixin class, or None when it is not one."""
    for a in annots(info):
        if a["type"] != MIXIN:
            continue
        v = a["v"]
        out = []
        for c in v.get("value", []) or []:
            if isinstance(c, str) and c.startswith("class:L"):
                out.append(c[7:-1])
        for t in v.get("targets", []) or []:
            out.append(t.replace(".", "/"))
        pr = v.get("priority")
        return out, (pr if isinstance(pr, int) else None)
    return None


def selector(sel):
    """(name, desc or None) of a method selector such as 'name', 'name(I)V' or 'Lowner;name(I)V'."""
    s = sel
    if s.startswith("L") and ";" in s:
        s = s[s.index(";") + 1:]
    if "(" in s:
        return s[:s.index("(")], s[s.index("("):]
    return s, None


def configs(names):
    """(package, default priority, class names) of the mixin configs in a jar or folder."""
    out = []
    for name, data in names:
        try:
            j = json.loads(data)
        except Exception:
            continue
        if not isinstance(j, dict) or "package" not in j:
            continue
        pkg = j["package"].replace(".", "/")
        classes = []
        for k in ("mixins", "client", "server"):
            classes += [c.replace(".", "/") for c in (j.get(k) or []) if isinstance(c, str)]
        out.append((pkg, int(j.get("mixinPriority", 1000)), classes))  # "priority" is the order of the configs
    return out


def source_priority(text, default):
    """The priority of the @Mixin in a mixin's source, `default` without one, None when it is not a plain number."""
    text = re.sub(r"/\*.*?\*/|//[^\n]*", "", text, flags=re.S)
    m = re.search(r"@Mixin\s*\(((?:[^()]|\([^()]*\))*)\)", text)
    if not m:
        return None
    p = re.search(r"\bpriority\s*=\s*([^,)\s]+)", m.group(1))
    return default if not p else int(p.group(1)) if p.group(1).isdigit() else None


def layer_injectors(outdated=None):
    """The layer's injectors; `outdated` gets the mixins whose source is newer than their class, or that have none."""
    base = os.path.join(ROOT, "build", "classes", "java", "main")
    files = [(f, open(f, encoding="utf-8").read()) for f in sorted(glob.glob(os.path.join(ROOT, "src/main/resources/legacyconnector*.mixins.json")))]
    out = []
    for pkg, prio, classes in configs(files):
        for c in classes:
            path = os.path.join(base, pkg, c + ".class")
            source = os.path.join(ROOT, "src", "main", "java", pkg, c + ".java")
            newer = os.path.exists(source) and (not os.path.exists(path) or os.path.getmtime(source) > os.path.getmtime(path))
            if newer and outdated is not None:
                outdated.append(c)
            if not os.path.exists(path):
                continue
            info = parse(open(path, "rb").read(), with_refs=False, with_annots=True)
            mt = mixin_targets(info)
            if not mt:
                continue
            targets, own = mt
            p = own if own is not None else prio
            if newer:
                with open(source, encoding="utf-8") as f:
                    written = source_priority(f.read(), prio)
                p = written if written is not None else p
            for key, al in info["mannots"].items():
                if key[0] != "m":
                    continue
                for a in al:
                    if a["type"] not in INJECTORS or not inside_body(a["type"], a["v"]):
                        continue
                    for sel in a["v"].get("method", []) or []:
                        name, desc = selector(sel)
                        for t in targets:
                            out.append((t, name, desc, p, pkg + "/" + c, key[1], a["type"].rsplit("/", 1)[-1][:-1]))
    return out


def jar_entries(path):
    """(name, ZipFile) of the jars in a folder and the folders below it, or of one jar, each with the jars nested in it."""
    def nested(name, z):
        yield name, z
        for n in z.namelist():
            if n.endswith(".jar"):
                try:
                    inner = zipfile.ZipFile(io.BytesIO(z.read(n)))
                except zipfile.BadZipFile:
                    continue
                yield from nested(name + "!" + n.rsplit("/", 1)[-1], inner)
    jars = sorted(glob.glob(os.path.join(glob.escape(path), "**", "*.jar"), recursive=True)) if os.path.isdir(path) else [path]
    for jar in jars:
        try:
            z = zipfile.ZipFile(jar)
        except Exception as ex:
            print("skip", jar, ex, file=sys.stderr)
            continue
        yield from nested(os.path.basename(jar), z)


def inside_body(kind, values):
    """Whether the injector looks for a place in the body. Mixin lets one at the head or a return, and a @WrapMethod, into any body at any priority."""
    if kind.endswith("/WrapMethod;"):
        return False
    at = values.get("at")
    if at is None:
        return True
    return any(not isinstance(p, dict) or p.get("v", {}).get("value") not in ("HEAD", "RETURN", "TAIL") for p in (at if isinstance(at, list) else [at]))


def replaced(info, targets, hooked):
    """The methods of a mixin that Mixin puts over one of the target: each @Overwrite, and each plain method that bears the name of a method the layer hooks."""
    for (name, desc), access in info["methods"].items():
        annotations = annots(info, ("m", name, desc))
        if any(a["type"] == OVERWRITE for a in annotations):
            yield name, desc
        elif not (name.startswith("<") or access & 0x1400 or any(a["type"] in KEPT_APART or "method" in a["v"] or "original" in a["v"] for a in annotations)):
            if any((t, name) in hooked for t in targets):
                yield name, desc


def overwrites(paths, hooked=frozenset()):
    """(target class, name, desc) -> [(priority, mixin class, jar)] over the jars; `hooked`: (class, method name) of the layer's hooks."""
    out = {}
    for p in paths:
        for jar, z in jar_entries(p):
            names = z.namelist()
            cfgs = configs((n, z.read(n)) for n in names if n.endswith(".json") and "/" not in n.strip("/") or n.endswith("mixins.json"))
            for pkg, prio, classes in cfgs:
                for c in classes:
                    entry = pkg + "/" + c + ".class"
                    if entry not in names:
                        continue
                    try:
                        info = parse(z.read(entry), with_refs=False, with_annots=True)
                    except Exception as ex:
                        print("bad", jar, entry, ex, file=sys.stderr)
                        continue
                    mt = mixin_targets(info)
                    if not mt:
                        continue
                    targets, own = mt
                    pr = own if own is not None else prio
                    for name, desc in replaced(info, targets, hooked):
                        for t in targets:
                            out.setdefault((t, name, desc), []).append((pr, pkg + "/" + c, jar))
    return out


SNAPSHOT = os.path.join(ROOT, "tools", "dev", "legacy-overwrites.tsv")


def read_snapshot():
    out = {}
    if os.path.exists(SNAPSHOT):
        for line in open(SNAPSHOT, encoding="utf-8"):
            if not line.strip() or line.startswith("#"):
                continue
            t, n, d, pr, mixin, jar = line.rstrip("\n").split("\t")
            out.setdefault((t, n, d), []).append((int(pr), mixin, jar))
    return out


def write_snapshot(over):
    rows = set()
    for (t, n, d), v in read_snapshot().items():
        rows.update((t, n, d, str(pr), m, j) for pr, m, j in v)
    for (t, n, d), v in over.items():
        # the jar name without the cache's hash suffix
        rows.update((t, n, d, str(pr), m, j.rsplit("-", 1)[0] if j.endswith(".jar") and len(j.rsplit("-", 1)[-1]) == 20 else j) for pr, m, j in v)
    with open(SNAPSHOT, "w", encoding="utf-8", newline="\n") as f:
        f.write("# game methods translated legacy mods overwrite (check_layer_priority.py --snapshot <translation cache>): target, name, desc, priority, mixin, jar\n")
        for r in sorted(rows):
            f.write("\t".join(r) + "\n")
    return len(rows)


LOW = os.path.join(ROOT, "tools", "dev", "low-priority-injectors.tsv")


def low_priority_problems(low, text, added, hooked, unknown=()):
    """low: {mixin class: priority}; text: the reasons file; added(mixin) -> the names of its methods; hooked: the names in the forward tables;
    unknown: mixins changed since the last compile, which are not judged."""
    rows, out = {}, []
    for n, line in enumerate(text.splitlines(), 1):
        if not line.strip() or line.startswith("#"):
            continue
        c = [x.strip() for x in line.split("\t")]
        if len(c) != 3 or not all(c) or c[1] not in ("hook-point", "order"):
            out.append("low-priority-injectors.tsv:%d: needs mixin class, hook-point or order, and the method or reason, tab-separated" % n)
        elif c[0] in rows:
            out.append("low-priority-injectors.tsv:%d: %s is listed twice" % (n, c[0]))
        else:
            rows[c[0]] = c
    for mixin, priority in sorted(low.items()):
        if mixin in unknown:
            continue
        if mixin not in rows:
            out.append("%s has priority %d and hooks inside a method: any mod that overwrites the method is above it. Leave the priority out, or give the reason in "
                       "tools/dev/low-priority-injectors.tsv" % (mixin, priority))
        elif rows[mixin][1] == "hook-point" and (rows[mixin][2] not in added(mixin) or rows[mixin][2] not in hooked):
            out.append("low-priority-injectors.tsv: %s adds no method %s that a forward table names" % (mixin, rows[mixin][2]))
    return out + ["low-priority-injectors.tsv: %s has no such hook any more: remove the line" % m for m in rows if m not in low and m not in unknown]


def low_priority(hooks, outdated):
    low = {h[4]: h[3] for h in hooks if h[3] < 1000}
    names = {c.rsplit("/", 1)[-1]: c for c in low}

    def added(mixin):
        path = os.path.join(ROOT, "build", "classes", "java", "main", names[mixin] + ".class")
        info = parse(open(path, "rb").read(), with_refs=False, with_annots=True)
        return {n for (n, d) in info["methods"] if not any("method" in a["v"] for a in annots(info, ("m", n, d)))}
    hooked = set()
    for table in glob.glob(os.path.join(ROOT, "loader/src/main/resources/legacyconnector/forward/*/mixin-*.tsv")):
        with open(table, encoding="utf-8") as f:
            hooked.update(re.findall(r"[\w$]+", f.read()))
    with open(LOW, encoding="utf-8") as f:
        return low_priority_problems({c.rsplit("/", 1)[-1]: p for c, p in low.items()}, f.read(), added, hooked, {c.rsplit("/", 1)[-1] for c in outdated})


def main():
    args = sys.argv[1:]
    report = "--report" in args
    snapshot = "--snapshot" in args
    args = [a for a in args if a not in ("--report", "--snapshot")]
    if snapshot and not args:
        sys.exit("--snapshot needs a translation cache or translated jar")
    hits, outdated = [], []
    hooks = layer_injectors(outdated)
    over = overwrites(args, {(t, name) for t, name, *_ in hooks}) if args else read_snapshot()
    if snapshot:
        print("check_layer_priority: %d overwritten method(s) recorded in %s" % (write_snapshot(over), os.path.relpath(SNAPSHOT, ROOT)), file=sys.stderr)
        over = read_snapshot()
    by_name = {}
    for (t, n, d), v in over.items():
        by_name.setdefault((t, n), []).append((d, v))
    for t, name, desc, prio, layer, handler, kind in hooks:
        for d, mods in by_name.get((t, name), []):
            if desc is not None and desc != d:
                continue
            for mp, mod_mixin, jar in mods:
                if mp >= prio:
                    hits.append((t, name + d, layer, prio, kind, handler, mod_mixin, mp, jar))
    for h in sorted(set(hits)):
        print("\t".join(str(x) for x in h))
    if outdated:
        print("check_layer_priority: note: %d mixin(s) changed since the last compile (%s%s): only their priority is read from the source; compile to check the rest"
              % (len(outdated), ", ".join(outdated[:5]), ", ..." if len(outdated) > 5 else ""), file=sys.stderr)
    print("check_layer_priority: %d layer injector(s) into methods a mod overwrites at the same or a higher priority (%d overwritten methods seen)"
          % (len(set(hits)), len(over)), file=sys.stderr)
    problems = [] if args else low_priority(hooks, outdated)
    for p in problems:
        print(p)
    if not args:
        print("check_layer_priority: %d problem(s) with the reasons of low priorities" % len(problems), file=sys.stderr)
    return 0 if report or not (hits or problems) else 1


if __name__ == "__main__":
    sys.exit(main())
