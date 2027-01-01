#!/usr/bin/env python3
"""Finds rows for what FORGE added (classes, members of its extension interfaces, members it patched into Minecraft classes) that sit in a too old forward
stage: a LATER Forge still had the class or member, so a jar of that version never gets the row. The sister of audit_stage_rows.py, whose Mojang member lists do
not know Forge's additions.

usage: audit_forge_rows.py <dir with forge-<mc>-<forge>-universal.jar and -userdev.jar of 1.17.1, 1.18.2, 1.19.2, 1.20.1> [--check | --apply <mc>]

The jars are downloaded at development time (maven.minecraftforge.net) into a gitignored folder and never committed; only class files and patch texts are read.
Members of Forge's class files are compared with their descriptor (types by simple name after the renames), patched ones with the types the patch text names. A finding is
a candidate to read (element types and meaning may have changed); --apply copies the findings of one version into its tables, to be reviewed in the diff.
"""
import argparse, collections, pathlib, re, sys, zipfile

ROOT = pathlib.Path(__file__).resolve().parents[2]
sys.path[:0] = [str(ROOT / "tools/dev"), str(ROOT / "tools/compat")]
import audit_stage_rows as base  # noqa: E402
from forge_api_index import read_class  # noqa: E402

STAGES, TABLES = base.STAGES, base.TABLES
LATER = ["1.17.1", "1.18.2", "1.19.2", "1.20.1"]


def simple(desc, rename):
    """The descriptor with every class renamed to its final name and cut to its simple name (Forge classes live in several packages by now)."""
    return re.sub(r"L([^;]+);", lambda m: "L" + rename(m.group(1)).rsplit("/", 1)[-1] + ";", desc)


def renamer(stage, curated):
    tables = base.class_renames(stage)

    def rename(name):
        for s in STAGES[STAGES.index(stage):]:
            name = class_rows(s).get(name, name)
        return curated.get(name, tables.get(name, name))
    return rename


def has(members, name, desc):
    """Whether the set declares the member; a type variable in a patch text ("*") stands for any type."""
    want = simple(desc, lambda c: c)
    return any(m == name and (d == want or "*" in d and re.fullmatch(re.escape(d).replace(r"\*", r"\[*(?:L[^;]+;|[A-Z])"), want)) for m, d in members)


def plain(text):
    """Java source without type arguments, annotations and comments."""
    text = re.sub(r"/\*.*?\*/|@[\w.]+(?:\([^)]*\))?", "", text)
    while "<" in text and (cut := re.sub(r"<[^<>]*>", "", text)) != text:
        text = cut
    return text


def java_type(declaration, rename):
    """"final net.a.Foo[] name" -> "[LFoo;" (the final class's simple name); a type variable -> "*"."""
    kind = [w for w in declaration.replace("...", "[] ").split() if w not in ("final", "static", "default", "abstract", "synchronized")][0]
    dims, kind = kind.count("[]"), kind.replace("[]", "")
    if re.fullmatch("[A-Z]", kind):
        return "[" * dims + "*"
    full = rename(kind.replace(".", "/"))
    return "[" * dims + (base.PRIMITIVES.get(kind) or "L" + full.rsplit("/", 1)[-1] + ";")


class Forge:
    def __init__(self, folder, mc, rename):
        self.classes, self.members, self.extended = {}, collections.defaultdict(set), collections.defaultdict(set)
        with zipfile.ZipFile(next(folder.glob(f"forge-{mc}-*-universal.jar"))) as z:
            for n in z.namelist():
                if n.startswith("net/minecraftforge/") and n.endswith(".class"):
                    name, sup, ifs, methods, fields = parsed(z.read(n))
                    self.classes[name] = [sup, *ifs]
                    self.members[name] |= {(m, d) for m, d in methods} | {(f, d) for f, d in fields}
        with zipfile.ZipFile(next(folder.glob(f"forge-{mc}-*-userdev.jar"))) as z:
            for n in z.namelist():
                if not n.endswith(".java.patch"):
                    continue
                owner = n[n.index("net/minecraft/") if "net/minecraft/" in n else n.index("com/mojang/"):-len(".java.patch")]
                added = "\n".join(l[1:] for l in z.read(n).decode("utf-8").splitlines() if l.startswith("+") and not l.startswith("+++"))
                self.extended[owner] |= set(re.findall(r"(net\.minecraftforge\.common\.(?:extensions|capabilities)\.\w+|net\.minecraftforge\.client\.extensions\.\w+)", added))
                for m in re.finditer(r"^\s*(?:@\w+\s+)*(?:public|protected)\s+([^=;(){}]*?)\s(\w+)\s*\(([^()]*(?:\([^()]*\)[^()]*)*)\)\s*(?:throws [\w., ]+)?[{;]", added, re.M):
                    args = [java_type(x, rename) for x in plain(m.group(3)).split(",") if x.strip()]
                    self.members[owner].add((m.group(2), "(" + "".join(args) + ")" + java_type(plain(m.group(1)) + " _", rename)))
        for name in self.classes:
            self.members[name] = {(m, simple(d, rename)) for m, d in self.members[name]}
        for owner, faces in self.extended.items():
            for face in faces:
                self.members[owner] |= self.all(face.replace(".", "/"))

    def all(self, name, seen=None):
        """The class's members with those of its Forge super types."""
        seen = set() if seen is None else seen
        if name in seen:
            return set()
        seen.add(name)
        out = set(self.members.get(name, ()))
        for s in self.classes.get(name, ()):
            out |= self.all(s, seen) if s else set()
        return out


def parsed(data):
    """name, super, interfaces, methods, fields; the public and protected members only."""
    _, name, sup, ifs, fields, methods = read_class(data)
    return name, sup, ifs, [(n, d) for a, n, d in methods if a & 5], [(n, d) for a, n, d in fields if a & 5]


def class_rows(stage):
    return {r[0]: r[1] for r in base.rows(stage, "forge-classes.tsv") if len(r) > 1}


def rewritten(key, chain):
    return any(row[0] == f"{key[0]}.{key[1]}{key[2]}" for s in chain for row in base.rows_cached(s, "forge-call-rewrites.tsv"))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("jars", type=pathlib.Path)
    ap.add_argument("--check", action="store_true", help="exit 1 when there are any")
    ap.add_argument("--apply", metavar="MC", help="append this version's findings to its tables (then run dedup_forward_tables.py --apply)")
    a = ap.parse_args()
    now, up, n, moved = base.host(), base.supers(), 0, collections.defaultdict(list)

    def later_than(stage):
        return [v for v in reversed(STAGES[STAGES.index(stage) + 1:]) if v in LATER]

    curated = {r[0]: r[1] for r in base.rows("1.20.1", "forge-curated-renames.tsv") + base.rows("1.20.1", "forge-event-renames.tsv") if len(r) > 1}
    forge = {v: Forge(a.jars, v, renamer(v, curated)) for v in LATER}
    for v, f in forge.items():   # call rows name a Forge class as 1.21.1 does
        for name in list(f.classes):
            last = name
            for s in STAGES[STAGES.index(v):]:
                last = class_rows(s).get(last, last)
            last = curated.get(last, re.sub("^net/minecraftforge/", "net/neoforged/neoforge/", last))
            f.members[last] |= f.all(name)
            f.members["legacyconnector/v1_20_1/" + name] |= f.all(name)
    for stage in STAGES[:-1]:
        for old, new in class_rows(stage).items():
            v = next((v for v in later_than(stage) if old in forge[v].classes), None)
            if v and old != new and not any(old in class_rows(s) for s in STAGES[STAGES.index(v):]):
                n += 1
                moved[v, "forge-classes.tsv"].append("\t".join([old, new, "hand"]))
                print(f"{v} class: still there, row only in {stage}: {old} -> {new}")
        for r in base.rows(stage, "forge-members.tsv"):
            name = r[1].split("(")[0]
            owners = {r[0], class_rows(stage).get(r[0], r[0])}
            for v in later_than(stage):
                hit = next((o for o in forge[v].classes if (o in owners or o.rsplit("/", 1)[-1] == r[0].rsplit("/", 1)[-1])
                            and any(m == name for m, _ in forge[v].all(o))), None)
                if hit:
                    known = any(x[0] in owners | {hit} and x[1].split("(")[0] == name for s in STAGES[STAGES.index(v):] for x in base.rows_cached(s, "forge-members.tsv"))
                    if not known:
                        n += 1
                        moved[v, "forge-members.tsv"].append("\t".join([hit, *r[1:]]))
                        print(f"{v} member: still there, row only in {stage}: {hit}.{r[1]} -> {r[2]}")
                    break
        for table in ("mc-calls.tsv", "mc-fields.tsv", "mc-bridges.tsv", "forge-call-rewrites.tsv"):
            for r in base.rows(stage, table):
                line = r
                if table == "forge-call-rewrites.tsv":   # owner.name(descriptor) TAB helper.method
                    owner, _, name = r[0][:r[0].index("(")].rpartition(".")
                    r = [owner, name, r[0][r[0].index("("):], *r[1].rsplit(".", 1)]
                if len(r) < 5 or r[0].startswith("org/kylebeep"):
                    continue
                field = table == "mc-fields.tsv" or r[1].startswith("$")
                name = r[1][5:] if r[1].startswith(("$get$", "$set$")) else r[1]
                key = (r[0], r[1], r[2].split("@")[0])
                if name == "<init>" or r[0].startswith("net/minecraft/") and base.inherits(key, now, up):
                    continue
                family = base.ancestry(r[0], up) if r[0].startswith("net/minecraft/") else [r[0]]
                for v in later_than(stage):
                    have = set().union(*(forge[v].members.get(o, set()) for o in family))
                    kind = r[2] if table == "mc-fields.tsv" else key[2][2:] if r[1].startswith("$get$") else key[2][1:-2] if field else key[2]
                    if has(have, name, kind):
                        chain = STAGES[STAGES.index(v):]
                        done = base.bridged(key, chain, up) or table != "mc-bridges.tsv" and (base.covered(key, chain, up) or rewritten(key, chain))
                        if not done:
                            n += 1
                            if table == "forge-call-rewrites.tsv":
                                r = line
                            if table == "mc-calls.tsv" and "/" not in r[3] and not r[3].startswith("="):
                                r = r[:3] + [f"org/kylebeep/legacyconnector/v{stage.replace('.', '_')}/migrate/{r[3]}"] + r[4:]
                            moved[v, table].append("\t".join(r))
                            print(f"{v} {table}: still there, row only in {stage}: " + "\t".join(r))
                        break
    print(n, "findings", file=sys.stderr)
    for (v, table), lines in moved.items():
        if v == a.apply:
            path = TABLES / v / table
            text = path.read_text(encoding="utf-8").rstrip("\n") if path.exists() else "# see forward/1.16.5/" + table
            path.write_text(text + f"\n# what Forge for {v} still had, whose rows stood in an older stage only (tools/dev/audit_forge_rows.py)\n" + "\n".join(dict.fromkeys(lines)) + "\n",
                            encoding="utf-8", newline="\n")
    if a.check and n:
        sys.exit(1)


if __name__ == "__main__":
    main()
