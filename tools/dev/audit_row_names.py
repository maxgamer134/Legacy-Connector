#!/usr/bin/env python3
"""Finds forward-table rows that name nothing: no member of that owner, name and descriptor existed in the version the row is for, so no jar's call, field read or
override ever meets it. 1.15.2's Properties.copy took a Block; its row was written with 1.16's BlockBehaviour and stood there unread.

usage: audit_row_names.py --originals DIR [--build DIR] [--forge DIR] [--check] [--update]

--build      a checkout whose loader/build has the name tables (./gradlew :loader:genSrgMojang1201 and the others); default: this one
--originals  a folder with <version>-client.jar and -client.txt of every version in CHAINS, and libraries/ with Mojang's own libraries of each
             (versions.json: version -> paths), as Mojang serves them; nothing of it belongs into the repository
--forge      a folder with forge-<mc>-<forge>-universal.jar and -userdev.jar: what Forge added to the game. Without it such rows are listed too
--check      only the rows that are not in tools/dev/row-names-reviewed.txt; exit 1 when there are any
--update     writes that list. Read every new line first: it says that somebody found the row right

A jar is renamed to the final names in one pass before a row is looked up (Mc1201Tables.loadChain), so a member counts under the names of every stage it passes,
and a row is good when ANY version whose chain reads its table had the member (1.18.2's enum constants are answered by 1.19.2's rows).
"""
import argparse, collections, pathlib, re, struct, sys, zipfile

ROOT = pathlib.Path(__file__).resolve().parents[2]
sys.path[:0] = [str(ROOT / "tools/dev"), str(ROOT / "tools/compat")]
import audit_stage_rows as base  # noqa: E402

# version a jar is of -> the table folders it passes (ForwardStage.chainFrom)
LAST = ["1.17.1", "1.18.2", "1.19.2", "1.20.1"]
CHAINS = {
    "1.20.1": LAST[3:], "1.19.4": ["1.19.2", "1.19.4", "1.20.1"], "1.19.3": ["1.19.2", "1.19.4", "1.20.1"], "1.19.2": LAST[2:], "1.18.2": LAST[1:],
    "1.18.1": ["1.18.1", *LAST[1:]], "1.17.1": LAST, "1.16.5": ["1.16.5", *LAST], "1.16.1": ["1.16.1", "1.16.5", *LAST], "1.15.2": ["1.15.2", "1.16.5", *LAST],
    "1.14.4": ["1.14.4", "1.15.2", "1.16.5", *LAST], "1.13.2": ["1.13.2", "1.14.4", "1.15.2", "1.16.5", *LAST],
}
FOLDERS = ["1.13.2", "1.14.4", "1.15.2", "1.16.1", "1.16.5", "1.17.1", "1.18.1", "1.18.2", "1.19.2", "1.19.4", "1.20.1"]
base.STAGES = ["1.13.2"] + [s for s in base.STAGES if s != "1.13.2"]
REVIEWED = ROOT / "tools/dev/row-names-reviewed.txt"
GAME = ("net/minecraft/", "com/mojang/")
TABLES = {"mc-calls.tsv": 5, "mc-members.tsv": 4, "mc-fields.tsv": 6, "mc-bridges.tsv": 8, "mc-overrides.tsv": 4, "coremod-targets.tsv": 6}


def header(data):
    """name, super type and interfaces, fields and methods [(access, name, desc)] of a class file."""
    count, p, i = struct.unpack(">H", data[8:10])[0], 10, 1
    pool = [None] * count
    while i < count:
        t = data[p]
        if t == 1:
            n = struct.unpack(">H", data[p + 1:p + 3])[0]
            pool[i] = data[p + 3:p + 3 + n].decode("utf-8", "replace")
            p += 3 + n
        elif t in (5, 6):
            p, i = p + 9, i + 1
        elif t in (7, 8, 16, 19, 20):
            pool[i] = struct.unpack(">H", data[p + 1:p + 3])[0]
            p += 3
        else:
            p += 4 if t == 15 else 5
        i += 1

    def u2():
        nonlocal p
        p += 2
        return struct.unpack(">H", data[p - 2:p])[0]

    def members():
        nonlocal p
        out = []
        for _ in range(u2()):
            access, name, desc = u2(), pool[u2()], pool[u2()]
            out.append((access, name, desc))
            for _ in range(u2()):
                u2()
                p += 4 + struct.unpack(">I", data[p:p + 4])[0]
        return out

    u2()
    name, sup = pool[pool[u2()]], u2()
    up = [pool[pool[sup]]] if sup else []
    up += [pool[pool[u2()]] for _ in range(u2())]
    return name, up, members(), members()


def rename(desc, table):
    return re.sub(r"L([^;]+);", lambda m: "L" + table.get(m.group(1), m.group(1)) + ";", desc)


class Version:
    """What one version declares: {class: {(name, desc)}} in its own names (fields: desc ':T'), and its super types."""

    def __init__(self, stage, originals):
        self.declared, self.up = collections.defaultdict(set), {}
        jar = originals / f"{stage}-client.jar" if originals else None
        if stage == "1.13.2":
            self.from_jar(stage, jar)
            return
        obf, owner = {}, None
        lines = [l for l in (originals / f"{stage}-client.txt").read_text(encoding="utf-8").splitlines() if not l.startswith("#")]

        def desc(java):
            dims, java = java.count("[]"), java.replace("[]", "")
            return "[" * dims + (base.PRIMITIVES.get(java) or "L" + java.replace(".", "/") + ";")
        srg = stage in base.STAGES
        names, ids, shorts = base.chain_names(stage) if srg else {}, base.srg_ids(stage) if srg else {}, {}
        for l in lines:
            if not l.startswith(" "):
                left, right = l.split(" -> ")
                shorts[left.replace(".", "/")] = right.rstrip(":").replace(".", "/")
        for l in lines:
            if not l.startswith(" "):
                owner = l.split(" -> ")[0].replace(".", "/")
                self.declared[owner]
                continue
            left, short = l.strip().split(" -> ")
            kind, name, args = re.match(r"(?:\d+:\d+:)?(\S+) ([^\s(]+)(?:\((.*)\))?", left).groups()
            if args is None:
                key, d = (shorts[owner], short, None), ":" + desc(kind)
            else:
                d = "(" + "".join(desc(x) for x in args.split(",") if x) + ")" + desc(kind)
                key = (shorts[owner], short, rename(d, shorts))
            # its own name, and the one the loader gives the SRG id in a jar that enters here
            self.declared[owner] |= {(name, d), (names.get(ids.get(key), name), d)}
        if jar:
            back = {v: k for k, v in shorts.items()}
            with zipfile.ZipFile(jar) as z:
                for n in z.namelist():
                    if n.endswith(".class"):
                        name, up, _, _ = header(z.read(n))
                        self.up[back.get(name, name)] = [back.get(u, u) for u in up]

    def libraries(self, stage, originals):
        import json
        folder = originals / "libraries"
        for path in json.loads((folder / "versions.json").read_text(encoding="utf-8"))[stage]:
            with zipfile.ZipFile(folder / path) as z:
                for n in z.namelist():
                    if n.endswith(".class") and not n.startswith("META-INF"):
                        name, up, fields, methods = header(z.read(n))
                        self.up[name] = up
                        self.declared[name] |= {(m, d) for _, m, d in methods} | {(f, ":" + d) for _, f, d in fields}

    def from_jar(self, stage, jar):
        """1.13.2 has no Mojang names: MCPConfig's ids, named by the loader's joined tables."""
        if not jar or not jar.exists():
            return
        tsrg = (base.ROOT / "loader/build/tmp/mcpconfig1132/joined.tsrg").read_text(encoding="utf-8").splitlines()
        classes = dict(l.split()[:2] for l in tsrg if l and not l.startswith("\t"))
        folder = base.ROOT / "loader/build/generated/srg-mojang-1132/legacyconnector/mappings/1.13.2"
        mojang = dict(l.split("\t")[:2] for l in (folder / "mc-classes.tsv").read_text(encoding="utf-8").splitlines() if "\t" in l)
        ids, owner = {}, None
        for l in tsrg:
            f = l.split()
            if not l.startswith("\t"):
                owner = f[0] if f else None
            elif len(f) == 3:
                ids[owner, f[0], f[1]] = f[2]
            elif len(f) == 2:
                ids[owner, f[0], None] = f[1]
        names, own = base.chain_names(stage), base.srg_names(stage)[0]

        def named(c):   # a nested class without a pair keeps its own name in its outer class (Mcp1165Names)
            return mojang[c] if c in mojang else named(c.rsplit("$", 1)[0]) + "$" + c.rsplit("$", 1)[1] if "$" in c else c
        table = {k: named(v) for k, v in classes.items()}
        with zipfile.ZipFile(jar) as z:
            for n in z.namelist():
                if not n.endswith(".class"):
                    continue
                name, up, fields, methods = header(z.read(n))
                owner = table.get(name, name)
                self.up[owner] = [table.get(u, u) for u in up]
                for _, m, d in methods:
                    i = ids.get((name, m, d), m)
                    self.declared[owner] |= {(x, rename(d, table)) for x in (i, own.get(i, i), names.get(i, i))}
                for _, m, d in fields:
                    i = ids.get((name, m, None), m)
                    self.declared[owner] |= {(x, ":" + rename(d, table)) for x in (i, own.get(i, i), names.get(i, i))}


class Names:
    """Every name a member of the version has on its way to 1.21.1: owner, name and descriptor after each stage's renames, inherited members under each subclass."""

    def __init__(self, stage, version, up):
        self.up, self.supers, chain = up, {}, CHAINS[stage]
        tables = [{r[0]: r[1] for t in ("mc-classes.tsv", "lib-classes.tsv") for r in base.rows(s, t) if len(r) > 1} for s in chain]
        steps, now = [{}], {}
        every = set(version.declared)
        for t in tables:
            now = {c: t.get(now.get(c, c), now.get(c, c)) for c in every}
            steps.append({c: n for c, n in now.items() if n != c})
        self.final = steps[-1]
        moves = collections.defaultdict(list)
        for s in chain:
            for r in base.rows(s, "mc-members.tsv"):
                if len(r) > 3:
                    moves[r[1]].append((r[0], r[2], r[3]))
        self.at = collections.defaultdict(set)      # (name, desc) -> owners that have it
        self.byname = collections.defaultdict(set)  # name -> (owner, desc)
        family = {}

        def ancestors(c):
            if c not in family:
                family[c] = [c]
                for u in version.up.get(c, []):
                    family[c] = list(dict.fromkeys(family[c] + ancestors(u)))
            return family[c]
        self.owners = {n for s in steps for n in s.values()} | every
        self.names = {c: {c} | {s.get(c, c) for s in steps} for c in every}
        for c in every:
            for a in ancestors(c):
                for name, desc in version.declared.get(a, ()):
                    if name == "<init>" and a != c:
                        continue
                    descs = {rename(desc, s) for s in (steps[0], steps[-1])}
                    called = {name}
                    for _ in chain:
                        for x in list(called):
                            for owner, d, new in moves.get(x, ()):
                                if d in ("*", ":*") and d.startswith(":") == desc.startswith(":") or d in descs:
                                    if any(owner in self.names.get(q, (q,)) for q in ancestors(c)):
                                        called.add(new)
                    for x in called:
                        for o in self.names[c]:
                            for d in descs:
                                self.at[x, d].add(o)
                            self.byname[x].add((o, max(descs, key=lambda q: q == rename(desc, steps[-1]))))

    def has(self, owner, name, desc):
        """A row is asked for the call's owner and then for the owner's super types as 1.21.1 has them (Mc1201Migration.redirect)."""
        if desc in ("*", ":*"):
            owners = {o for o, d in self.byname.get(name, ()) if d.startswith(":") == (desc == ":*")}
        else:
            owners = self.at.get((name, desc), ())
        return owner in owners or name != "<init>" and any(owner in self.above(o) for o in owners)

    def above(self, owner):
        if owner not in self.supers:
            self.supers[owner] = set(base.ancestry(owner, self.up))
        return self.supers[owner]


def judged(stage):
    """(table, line, owner, name, desc) of the rows of a stage that name a member of the game."""
    for table, width in TABLES.items():
        path = base.TABLES / stage / table
        if not path.exists():
            continue
        for line in path.read_text(encoding="utf-8").splitlines():
            r = line.split("\t")
            if not line.strip() or line.startswith("#") or len(r) < width or not r[0].startswith(GAME):
                continue
            name, desc = r[1], r[2].split("@")[0]
            if name.startswith(("$get$", "$set$", "$put$")):
                desc = ":" + (desc[desc.index(")") + 1:] if name.startswith("$get$") else re.findall(r"\[*(?:L[^;]+;|[A-Z])", desc[1:desc.index(")")])[-1])
                name = name[5:]
            elif table == "mc-fields.tsv":
                desc = ":" + desc
            yield table, r, r[0], name, desc


def answered(table, r, owner, name, desc, chain, host, up):
    """Whether what the version really had under the row's name works: 1.21.1 has it, or another row of the chain takes it."""
    if desc.startswith(":"):
        if r[1].startswith("$set$"):
            key = (owner, "$set$" + name, "(" + desc[1:] + ")V")
        else:
            key = (owner, "$get$" + name, "()" + desc[1:])
    else:
        key = (owner, name, desc)
    if base.inherits(key, host, up) or base.covered(key, chain, up) or table != "mc-calls.tsv" and base.bridged(key, chain, up):
        return True
    late = desc.replace("Ljava/util/Random;", "Lnet/minecraft/util/RandomSource;")   # Random1182Pass
    return late != desc and "1.18.2" in chain and base.inherits((owner, name, late), host, up)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--originals", type=pathlib.Path, required=True)
    ap.add_argument("--build", type=pathlib.Path)
    ap.add_argument("--forge", type=pathlib.Path)
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--update", action="store_true")
    a = ap.parse_args()
    if a.build:
        base.ROOT, base.MAPPINGS = a.build, a.build / "loader/build/mojang-mappings"
    reviewed = set()
    if a.check and REVIEWED.exists():
        reviewed = {l.split("\t| ")[0] for l in REVIEWED.read_text(encoding="utf-8").splitlines() if l and not l.startswith("#")}
    todo = [(folder, *row) for folder in FOLDERS for row in judged(folder)]
    total, why = len(todo), {}
    host, up = base.host(), base.supers()
    for stage, chain in CHAINS.items():
        if not any(row[0] in chain for row in todo):
            continue
        version = Version(stage, a.originals)
        version.libraries(stage, a.originals)
        names, forge = Names(stage, version, up), None
        if a.forge and list(a.forge.glob(f"forge-{stage}-*-userdev.jar")):
            import audit_forge_rows as fr
            curated = {r[0]: r[1] for r in base.rows("1.20.1", "forge-curated-renames.tsv") + base.rows("1.20.1", "forge-event-renames.tsv") if len(r) > 1}
            forge = ForgeNames(fr, a.forge, stage, curated, names, version)
        left = []
        for row in todo:
            folder, table, r, owner, name, desc = row
            if folder in chain:
                old = desc
                if "1.18.2" in chain and table == "mc-calls.tsv" and not desc.startswith(":"):
                    source = desc.replace("Lnet/minecraft/util/RandomSource;", "Ljava/util/Random;")
                    new = desc.replace("Ljava/util/Random;", "Lnet/minecraft/util/RandomSource;")
                    if source != desc and base.inherits((owner, name, desc), host, up):
                        old = source
                    elif new != desc and base.inherits((owner, name, new), host, up) and names.has(owner, name, desc):
                        why[id(r)] = "Random1182Pass makes it a RandomSource before the row is asked"
                        left.append(row)
                        continue
                if names.has(owner, name, old) or forge and forge.has(owner, name, old):
                    continue
                if folder == stage or id(r) not in why:
                    near = sorted({d for o, d in names.byname.get(name, ()) if o == owner})
                    lost = [d for d in near if not answered(table, r, owner, name, d, chain, host, up)]
                    why[id(r)] = "NOT ANSWERED: " + " ".join(lost) if lost else "other descriptor, answered: " + " ".join(near[:4]) if near else "no such name" if owner in names.owners else "no such class"
            left.append(row)
        todo = left
        print(stage, len(todo), file=sys.stderr, flush=True)
    found = ["\t".join([folder, table, r[0], r[1], r[2]]) + "\t| " + why.get(id(r), "") for folder, table, r, *_ in todo]
    found = [l for l in found if l.split("\t| ")[0] not in reviewed]
    print("\n".join(found))
    print(f"{len(found)} of {total} rows name nothing", file=sys.stderr)
    if a.update:
        REVIEWED.write_text("\n".join(sorted(found)) + "\n", encoding="utf-8", newline="\n")
    if a.check and found:
        sys.exit(1)


def last(name):
    return re.split(r"[/$.]", name)[-1]


def loose(desc):
    """The descriptor's types by the last part of their names: a patch text says AbstractBlock.Properties or Properties."""
    return re.sub(r"L([^;]+);", lambda m: "L" + last(m.group(1)) + ";", desc)


class ForgeNames:
    """The members Forge patched into the game's classes or gave them through its extension interfaces, types by simple name."""

    def __init__(self, fr, folder, stage, curated, names, version):
        self.names, self.below = names, {}
        self.fr, self.members, self.loose = fr, collections.defaultdict(set), collections.defaultdict(set)
        mcp = {}
        path = base.ROOT / f"loader/build/generated/srg-mojang-{stage.replace('.', '')}/legacyconnector/mappings/{stage}/mc-classes.tsv"
        if path.exists():
            mcp = dict(l.split("\t")[:2] for l in path.read_text(encoding="utf-8").splitlines() if "\t" in l)
        later = fr.renamer(stage, curated)

        def rename_class(name):
            return later(mcp.get(name, name))
        forge = fr.Forge(folder, stage, rename_class)
        # a patch text names a class as its imports do: by the last part
        short = collections.defaultdict(set)
        for c in list(mcp) + list(forge.classes) + ([] if mcp else list(version.declared)):
            short[last(c)].add(last(rename_class(c)))
        self.short = {k: next(iter(v)) if len(v) == 1 else "*" for k, v in short.items()}
        family = {}

        def ancestors(c):
            if c not in family:
                family[c] = [c]
                for u in version.up.get(c, []):
                    family[c] = list(dict.fromkeys(family[c] + ancestors(u)))
            return family[c]
        own = collections.defaultdict(set)
        for owner, found in forge.members.items():
            own[mcp.get(owner, owner)] |= found
        srg, self.texts = base.chain_names(stage), collections.defaultdict(set)
        with zipfile.ZipFile(next(folder.glob(f"forge-{stage}-*-userdev.jar"))) as z:
            for n in z.namelist():
                if n.endswith(".java.patch"):
                    file = n[n.index("net/minecraft/") if "net/minecraft/" in n else n.index("com/mojang/"):-len(".java.patch")]
                    for m, d in self.added(z.read(n).decode("utf-8")):
                        self.texts[mcp.get(file, file)].add((srg.get(m, m), d))
        # a patch is of a file: what it adds may be in a nested class
        for c in list(version.declared):
            if "$" in c:
                own[c] |= own.get(c.split("$")[0], set())
                self.texts[c] |= self.texts.get(c.split("$")[0], set())
        for c in names.names:
            have = set().union(*(own.get(x, set()) for x in ancestors(c)))
            texts = set().union(*(self.texts.get(x, set()) for x in ancestors(c)))
            for n in names.names[c]:
                self.members[n] |= have
                self.loose[n] |= texts

    def kind(self, declaration):
        """"final AbstractBlock.Properties[] x" -> "[LProperties;" with the final name's last part; "L*;" when the text leaves it open."""
        words = [w for w in declaration.replace("...", "[] ").split() if w not in ("final", "static", "default", "abstract")]
        kind, dims = words[0].replace("[]", ""), words[0].count("[]") + words[1].count("[]") if len(words) > 1 else words[0].count("[]")
        if kind in base.PRIMITIVES:
            return "[" * dims + base.PRIMITIVES[kind]
        name = "*" if re.fullmatch("[A-Z]", kind) else self.short.get(last(kind), last(kind))
        return "[" * dims + "L" + name + ";"

    def added(self, patch):
        """Methods, constructors and fields the added lines of a patch declare, whatever their modifiers (interfaces have none)."""
        text = self.fr.plain("\n".join(l[1:] for l in patch.splitlines() if l.startswith("+") and not l.startswith("+++")))
        words = r"(?:(?:public|protected|private|static|final|default|abstract|synchronized|volatile|transient)\s+)*"
        out, no = set(), ("return", "new", "else", "throw", "package", "import")
        for m in re.finditer(r"^\s*" + words + r"([\w.]+(?:\s*\[\])*)\s+(\w+)\s*\(([^()]*)\)\s*(?:throws [\w., ]+)?[{;]", text, re.M):
            if m.group(1) not in no:
                out.add((m.group(2), "(" + "".join(self.kind(x) for x in m.group(3).split(",") if x.strip()) + ")" + self.kind(m.group(1))))
        for m in re.finditer(r"^\s*(?:(?:public|protected|private)\s+)?(\w+)\s*\(([^()]*)\)\s*(?:throws [\w., ]+)?\{", text, re.M):
            if m.group(1)[0].isupper():
                out.add(("<init>", "(" + "".join(self.kind(x) for x in m.group(2).split(",") if x.strip()) + ")V"))
        for m in re.finditer(r"^\s*" + words + r"([\w.]+(?:\s*\[\])*)\s+(\w+)\s*[=;]", text, re.M):
            if m.group(1) not in no:
                out.add((m.group(2), self.kind(m.group(1))))
        return out

    def has(self, owner, name, desc):
        have, texts = self.members.get(owner, set()), self.loose.get(owner, ())
        if name != "<init>":
            if owner not in self.below:
                self.below[owner] = [o for o in self.loose if owner in self.names.above(o)]
            have = have.union(*(self.members.get(o, set()) for o in self.below[owner]))
            texts = set(texts).union(*(self.loose[o] for o in self.below[owner]))
        if desc in ("*", ":*"):
            return any(m == name for m, _ in have)
        if self.fr.has(have, name, desc.lstrip(":")):
            return True
        want = loose(desc.lstrip(":"))
        return any(m == name and re.fullmatch(re.escape(d).replace(r"L\*;", r"\[*(?:L[^;]+;|[A-Z])"), want) for m, d in texts)


if __name__ == "__main__":
    main()
