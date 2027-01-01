#!/usr/bin/env python3
"""Finds forward-table class, call, field and bridge rows that sit in a too old stage: the member was still there in a LATER source version, so a jar of that version never
gets the row (a 1.19.2 jar starts at the 1.19.2 tables, a row of forward/1.16.5 is not asked) and ends as an unresolved reference.

usage: audit_stage_rows.py [--check | --apply]      (needs loader/build/mojang-mappings/<ver>-client.txt: ./gradlew :loader:genSrgMojang1201 and the others)

For every call, static field or bridge row of an older table: the newest version whose Mojang mappings declare the member (types renamed to the final names through mc-classes.tsv),
unless a table that version does pass has a row for it or renames it, or 1.21.1 still has it. A name is the one the loader gives the jar: an SRG id that
1.20.1 kept is read as 1.20.1's name at once (SrgMojangTable.loadChain), so a member that was only renamed is no finding.

Descriptors are erased: a List, Set, Supplier or Object may hold another element type in the later version (LoomScreen.resultBannerPatterns: patterns up to 1.18.2,
holders since 1.19). Read the helper of every such finding before --apply; where the meaning changed, the later version needs its own row.
"""
import argparse, collections, gzip, pathlib, re, sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
TABLES = ROOT / "loader/src/main/resources/legacyconnector/forward"
MAPPINGS = ROOT / "loader/build/mojang-mappings"
STAGES = ["1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1"]
# members a later version still had, but made final or no longer called there: an older stage's bridge row of an override is complete (read in the client jars)
OVERRIDES_END = {
    ("net/minecraft/world/level/block/Block", "canOcclude"): "1.15.2",
    ("net/minecraft/world/level/block/Block", "getLootTable"): "1.16.5",
    ("net/minecraft/world/level/block/FallingBlock", "getTickDelay"): "1.16.5",
    ("net/minecraft/world/level/block/BasePressurePlateBlock", "getTickDelay"): "1.16.5",
    ("net/minecraft/world/level/LevelAccessor", "gameEvent"): "1.19.2",   # a default there that calls the form with a Vec3 and a context, which 1.20.1's bridge has
}
PRIMITIVES = {"void": "V", "boolean": "Z", "byte": "B", "char": "C", "short": "S", "int": "I", "long": "J", "float": "F", "double": "D"}


def rows(stage, name):
    path = TABLES / stage / name
    if not path.exists():
        return []
    return [line.split("\t") for line in path.read_text(encoding="utf-8").splitlines() if line.strip() and not line.startswith("#")]


def class_renames(stage):
    """Old name -> final name for a jar that enters at the stage."""
    out = {}
    for s in STAGES[STAGES.index(stage):]:
        table = {r[0]: r[1] for r in rows(s, "mc-classes.tsv") if len(r) > 1}
        out = {old: table.get(new, new) for old, new in out.items()}
        for old, new in table.items():
            out.setdefault(old, new)
    return out


def srg_names(version):
    path = ROOT / ("loader/build/generated/srg-mojang" + ("" if version == "1.20.1" else "-" + version.replace(".", ""))) / "legacyconnector/mappings" / version
    table = dict(line.split("\t") for line in (path / "srg-mojang.tsv").read_text(encoding="utf-8").splitlines() if line)
    changes = path / "srg-identity-changes.tsv"
    return table, set(changes.read_text(encoding="utf-8").split()) if changes.exists() else set()


def chain_names(stage):
    """SRG id -> the name the loader gives it in a jar that enters at the stage (SrgMojangTable.loadChain)."""
    chain = STAGES[STAGES.index(stage):]
    merged = {}
    for s in chain:
        merged.update(srg_names(s)[0])
    for s in reversed(chain[:-1]):
        table, changed = srg_names(s)
        merged.update({i: table[i] for i in changed if i in table})
    return merged


def srg_ids(stage):
    """(obfuscated owner, name, descriptor or None for a field) -> SRG id, from MCPConfig's joined.tsrg."""
    out, owner = {}, None
    for line in (ROOT / f"loader/build/tmp/mcpconfig{stage.replace('.', '')}/joined.tsrg").read_text(encoding="utf-8").splitlines()[1:]:
        if line.startswith("\t\t"):
            continue
        f = line.split()
        if not line.startswith("\t"):
            owner = f[0]
        elif len(f) > 2 and f[1].startswith("("):
            out[(owner, f[0], f[1])] = f[2]
        else:
            out[(owner, f[0], None)] = f[1]
    return out


def members(stage):
    """{(owner, name, desc)} one version declares, under the names the translation gives them (final class names, chained SRG names); fields as $get$name ()T."""
    renames, names, ids = class_renames(stage), chain_names(stage), srg_ids(stage)
    lines = [line for line in (MAPPINGS / f"{stage}-client.txt").read_text(encoding="utf-8").splitlines() if not line.startswith("#")]
    obf = {}
    for line in lines:
        if not line.startswith(" "):
            left, right = line.split(" -> ")
            obf[left.replace(".", "/")] = right.rstrip(":").replace(".", "/")

    def desc(java, table):
        dims = java.count("[]")
        java = java.replace("[]", "")
        internal = java.replace(".", "/")
        return "[" * dims + (PRIMITIVES.get(java) or "L" + table.get(internal, internal) + ";")

    out, owner, source = set(), None, None
    for line in lines:
        if not line.startswith(" "):
            source = line.split(" -> ")[0].replace(".", "/")
            owner = renames.get(source, source)
            continue
        left, short = line.strip().split(" -> ")
        kind, name, args = re.match(r"(?:\d+:\d+:)?(\S+) ([^\s(]+)(?:\((.*)\))?", left).groups()
        if args is None:
            name = names.get(ids.get((obf[source], short, None)), name)
            out.add((owner, "$get$" + name, "()" + desc(kind, renames)))
            out.add((owner, "$set$" + name, "(" + desc(kind, renames) + ")V"))
        else:
            args = [x for x in args.split(",") if x]
            old = "(" + "".join(desc(x, obf) for x in args) + ")" + desc(kind, obf)
            name = names.get(ids.get((obf[source], short, old)), name)
            out.add((owner, name, "(" + "".join(desc(x, renames) for x in args) + ")" + desc(kind, renames)))
    return out


def supers():
    """1.21.1 class -> its direct super types."""
    out = {}
    with gzip.open(TABLES / "1.20.1/mc-hierarchy.tsv.gz", "rt", encoding="utf-8") as f:
        for line in f:
            c = line.rstrip("\n").split("\t") + ["", ""]
            out[c[0]] = [c[1]] + [i for i in c[2].replace(",", " ").split() if i]
    return out


def inherits(key, now, up):
    """Whether the member set (now: a version's) has the member in the class or a super type by 1.21.1's hierarchy (a constructor: the class only)."""
    todo = [key[0]]
    while todo:
        c = todo.pop()
        if (c,) + key[1:] in now:
            return True
        if key[1] != "<init>":
            todo += up.get(c, [])
    return False


# class rows that stay in their stage although a later version has the class and 1.21.1 lacks it: the stand-in has the older shape only
KEPT_CLASSES = {
    **dict.fromkeys(["JigsawFeature", "OceanMonumentFeature", "SwamplandHutFeature", "WoodlandMansionFeature", "NetherFortressFeature", "StrongholdFeature",
                     "DesertPyramidFeature", "JunglePyramidFeature", "EndCityFeature"], "1.18.2 structures are piece generators (StructureFeature1182), not 1.17's starts"),
    **dict.fromkeys(["ChunkStatus$GenerationTask", "ChunkStatus$LoadingTask", "ChunkStatus$SimpleGenerationTask"], "doWork takes other arguments in every version"),
    "WorldGenSettingsComponent": "1.18.2 and 1.19.2 build it from other world data",
    "EndIslandPlacementDecorator": "1.16.5's is made with a codec, 1.15's stand-in with a deserializer; 1.16.5 mods name FeatureDecorator.END_ISLAND, not the class",
    "AbstractTreeFeature": "1.15's tree feature is another class",
}


def find_classes():
    """{version: [(stage the row is in, row)]}: class rows of an older stage whose class a later version still declares, 1.21.1 does not, and no table that version passes renames."""
    declared = {s: {line.split(" -> ")[0].replace(".", "/") for line in (MAPPINGS / f"{s}-client.txt").read_text(encoding="utf-8").splitlines() if line and line[0] not in " #"}
                for s in STAGES}
    now = {key[0] for key in host()} | set(supers())
    out, seen = collections.defaultdict(list), set()
    for index in range(len(STAGES) - 2, -1, -1):
        for row in rows(STAGES[index], "mc-classes.tsv"):
            if len(row) < 2 or row[0] == row[1] or row[0] in now or row[0] in seen or row[0].rsplit("/", 1)[-1] in KEPT_CLASSES:
                continue
            later = next((v for v in reversed(STAGES[index + 1:]) if row[0] in declared[v]), None)
            if later and not any(r[0] == row[0] for s in STAGES[STAGES.index(later):] for r in rows_cached(s, "mc-classes.tsv")):
                seen.add(row[0])
                out[later].append((STAGES[index], row))
    return out


def host():
    out = set()
    with gzip.open(TABLES / "1.20.1/mc-members.index.gz", "rt", encoding="utf-8") as f:
        for line in f:
            owner, methods, fields = (line.rstrip("\n").split("\t") + ["", ""])[:3]
            for m in methods.split():
                out.add((owner, m[:m.index("(")], m[m.index("("):]))
            for x in fields.split():
                name, kind = x.split(":", 1)
                out.add((owner, "$get$" + name, "()" + kind))
                out.add((owner, "$set$" + name, "(" + kind + ")V"))
    return out


def ancestry(owner, up):
    seen, todo = [], [owner]
    while todo:
        c = todo.pop()
        if c not in seen:
            seen.append(c)
            todo += up.get(c, [])
    return seen


def covered(key, chain, up, special=False):
    """Whether a table of the chain already answers the member: a call row or a rename of the class or of a super type. special: only by an @special row
    or by a row that rewrites the call in place."""
    owners = [key[0]] if key[1] == "<init>" else ancestry(key[0], up)
    name = key[1][5:] if key[1].startswith(("$get$", "$set$")) else key[1]
    for s in chain:
        for table in ("mc-calls.tsv", "lib-calls.tsv"):
            if any(r[0] in owners and r[1] == key[1] and r[2].split("@")[0] == key[2] and (not special or "@special" in r[2] or r[3].startswith("="))
                   for r in rows_cached(s, table) if len(r) > 3):
                return True
        for table in ("mc-members.tsv", "mc-fields.tsv"):
            if any(r[0] in owners and r[1] == name for r in rows_cached(s, table) if len(r) > 1):
                return True
    return False


def super_answered(key, chain, up):
    """Whether a super call of the member is answered in the chain. A plain row or a bridge does it for a method (SuperCalls marks the call), a factory row
    cannot for a constructor: a mod's subclass keeps super(...) of a constructor 1.21.1 does not have."""
    return covered(key, chain, up, True) or key[1] != "<init>" and (covered(key, chain, up) or bridged(key, chain, up))


def bridged(key, chain, up):
    """Whether a bridge of the chain already answers an override of the member (of the class or a super type)."""
    owners = ancestry(key[0], up)
    if any(r[0] in owners and r[1] == key[1] for s in chain for r in rows_cached(s, "mc-members.tsv") if len(r) > 1):
        return True
    return any(r[0] in owners and r[1] == key[1] and r[2] == key[2] for s in chain for t in ("mc-bridges.tsv", "lib-bridges.tsv") for r in rows_cached(s, t) if len(r) > 7)


def find():
    """{(table, newest version that still has the member): [(stage the row is in, row)]}; of several stages' rows for a member the newest stage's."""
    declared = {s: members(s) for s in STAGES[1:]}   # the oldest stage has no older rows
    now, up = host(), supers()
    found, taken = collections.defaultdict(list), {}
    for table, width, answered in (("mc-calls.tsv", 5, covered), ("mc-fields.tsv", 6, covered), ("mc-bridges.tsv", 8, bridged)):
        for index in range(len(STAGES) - 2, -1, -1):
            stage = STAGES[index]
            for row in rows(stage, table):
                if len(row) < width:
                    continue
                key = (row[0], "$get$" + row[1], "()" + row[2]) if table == "mc-fields.tsv" else (row[0], row[1], row[2].split("@")[0])
                if not key[0].startswith(("net/minecraft/", "com/mojang/")) or inherits(key, now, up):   # a class of the layer answers its members itself
                    continue
                later = next((v for v in reversed(STAGES[index + 1:]) if inherits(key, declared[v], up)), None)   # a row names the receiver: the member may be a super type's
                special = table == "mc-calls.tsv" and row[2].endswith("@special")
                chain = STAGES[STAGES.index(later):] if later else []
                if later is None or taken.setdefault((table, key, special), stage) != stage:
                    continue
                if super_answered(key, chain, up) if special else answered(key, chain, up) or bridged(key, chain, up):
                    continue
                if table == "mc-bridges.tsv" and STAGES.index(stage) < STAGES.index(OVERRIDES_END.get(key[:2], STAGES[0])):
                    continue
                if table == "mc-calls.tsv" and "/" not in row[3] and not row[3].startswith("="):
                    row = row[:3] + [f"org/kylebeep/legacyconnector/v{stage.replace('.', '_')}/migrate/{row[3]}"] + row[4:]
                found[table, later].append((stage, row))
    return found


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--apply", action="store_true", help="append the rows to the table of that version (then run dedup_forward_tables.py --apply, which drops the old copies)")
    ap.add_argument("--check", action="store_true", help="exit 1 when there are any")
    a = ap.parse_args()
    found = find()
    for later, moved in find_classes().items():
        found["mc-classes.tsv", later] = moved
    for (table, later), moved in sorted(found.items()):
        for stage, row in moved:
            print(f"{later} {table}: still there, row only in {stage}: " + (f"{row[0]} -> {row[1]}" if table == "mc-classes.tsv"
                  else f"{row[0]}.{row[1]}{row[2]} -> {row[3].rsplit('/', 1)[-1]}.{row[4]}"))
        if a.apply:
            path = TABLES / later / table
            text = path.read_text(encoding="utf-8").rstrip("\n") if path.exists() else "# see forward/1.20.1/" + table
            text += f"\n# members {later} still had, whose rows stood in an older stage only (tools/dev/audit_stage_rows.py)\n"
            path.write_text(text + "\n".join("\t".join(row) for _, row in moved) + "\n", encoding="utf-8", newline="\n")
    print({f"{v} {t}": len(m) for (t, v), m in sorted(found.items())}, file=sys.stderr)
    if a.check and found:
        sys.exit(1)


_cache = {}


def rows_cached(stage, name):
    if (stage, name) not in _cache:
        _cache[(stage, name)] = rows(stage, name)
    return _cache[(stage, name)]


if __name__ == "__main__":
    main()
