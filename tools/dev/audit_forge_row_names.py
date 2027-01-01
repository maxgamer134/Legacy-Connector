#!/usr/bin/env python3
"""Finds rows for Forge's own members (forge-call-rewrites.tsv, forge-members.tsv and the Forge owners of the mc tables) that name nothing: no Forge of a version
whose jars read the table had that member with that descriptor. The sister of audit_row_names.py, which does the game's own members.

usage: audit_forge_row_names.py --forge DIR [--build DIR] [folder ...]

--forge   a folder with forge-<mc>-<forge>-universal.jar and -userdev.jar (and fmlcore-, fmlloader-, javafmllanguage-<mc>-<forge>.jar from 1.17.1 on), as Forge's
          maven serves them; nothing of it belongs into the repository
--build   a checkout whose loader/build has the name tables; default: this one

A line is a candidate to read, no verdict. Not known here: members Forge's classes inherit from the game's, private members, helper types of the layer in a
descriptor, and owners outside those jars (event bus, forgespi, night-config, java).
"""
import argparse, collections, pathlib, re, sys, zipfile

ROOT = pathlib.Path(__file__).resolve().parents[2]
sys.path[:0] = [str(ROOT / "tools/dev"), str(ROOT / "tools/compat")]
import audit_stage_rows as base  # noqa: E402
import audit_forge_rows as fr  # noqa: E402
import audit_row_names as an  # noqa: E402

TABLES = ("forge-call-rewrites.tsv", "forge-members.tsv", "mc-calls.tsv", "mc-bridges.tsv", "mc-fields.tsv", "mc-overrides.tsv")


def rows_of(folder):
    """(table, line, owner, name, desc); owner None: a rule for any owner."""
    for table in TABLES:
        path = base.TABLES / folder / table
        for line in path.read_text(encoding="utf-8").splitlines() if path.exists() else ():
            r = line.split("\t")
            if not line.strip() or line.startswith("#"):
                continue
            if table == "forge-call-rewrites.tsv":
                owner, _, name = r[0].partition("(")[0].rpartition(".")
                yield table, line, owner, name, r[0][r[0].index("("):] if "(" in r[0] else ""
            elif table == "forge-members.tsv":
                name = r[1].split("(")[0]
                yield table, line, r[0], name, r[1][len(name):]
            elif len(r) > 3 and re.match("net/(minecraftforge|neoforged)/|legacyconnector/", r[0]):
                name, desc = r[1], r[2].split("@")[0]
                if name.startswith(("$get$", "$set$")):
                    name, desc = name[5:], desc[2:] if name[1] == "g" else desc[1:-2]
                yield table, line, r[0], name, desc


def declared(folder, mc, curated):
    """{class under every name it has on its way: {(name, descriptor by simple names)}} of one Forge, inherited Forge members included."""
    mcp = {}
    path = base.ROOT / f"loader/build/generated/srg-mojang-{mc.replace('.', '')}/legacyconnector/mappings/{mc}/mc-classes.tsv"
    if path.exists():
        mcp = dict(l.split("\t")[:2] for l in path.read_text(encoding="utf-8").splitlines() if "\t" in l)
    late = fr.renamer(mc, curated)

    def rename(name):
        return late(mcp.get(name, name))
    forge = fr.Forge(folder, mc, rename)
    for jar in folder.glob(f"*-{mc}-*.jar"):
        if jar.name.startswith(("fmlcore", "fmlloader", "javafml")):
            with zipfile.ZipFile(jar) as z:
                for n in z.namelist():
                    if n.startswith("net/minecraftforge/") and n.endswith(".class"):
                        name, sup, faces, methods, fields = fr.parsed(z.read(n))
                        forge.classes[name] = [sup, *faces]
                        forge.members[name] = {(m, fr.simple(d, rename)) for m, d in methods + fields}
    renamed, out = collections.defaultdict(set), collections.defaultdict(set)
    for stage in an.CHAINS[mc]:
        for r in base.rows(stage, "forge-members.tsv"):
            renamed[r[1].split("(")[0]].add(r[2])
    for c in list(forge.classes):
        have, last = set(forge.all(c)), late(c)
        for _ in range(3):
            have |= {(new, d) for m, d in list(have) for new in renamed.get(m, ())}
        names = {c, last, re.sub("^net/minecraftforge/", "net/neoforged/neoforge/", last), re.sub("^net/minecraftforge/", "net/neoforged/", last), "legacyconnector/v1_20_1/" + c}
        for stage in fr.STAGES[fr.STAGES.index(mc):]:
            names.add(fr.class_rows(stage).get(c, c))
        for n in names:
            out[n] |= have
    return out


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--forge", type=pathlib.Path, required=True)
    ap.add_argument("--build", type=pathlib.Path)
    ap.add_argument("folders", nargs="*", default=an.FOLDERS)
    a = ap.parse_args()
    if a.build:
        base.ROOT, base.MAPPINGS = a.build, a.build / "loader/build/mojang-mappings"
    fr.STAGES = base.STAGES
    curated = {r[0]: r[1] for t in ("forge-curated-renames.tsv", "forge-event-renames.tsv", "forge-fml-renames.tsv") for r in base.rows("1.20.1", t) if len(r) > 1}
    todo = [(f, *row) for f in a.folders for row in rows_of(f)]
    total, near = len(todo), {}
    for mc, chain in an.CHAINS.items():
        if not any(row[0] in chain for row in todo) or not list(a.forge.glob(f"forge-{mc}-*-userdev.jar")):
            continue
        have, left = declared(a.forge, mc, curated), []
        for row in todo:
            folder, table, line, owner, name, desc = row
            if folder in chain and owner in have:
                found = [d for m, d in have[owner] if m == name]
                if found and (not desc or fr.has(have[owner], name, desc)):
                    continue
                if found:
                    near[line] = mc + ": " + " ".join(sorted(found)[:4])
                else:
                    near.setdefault(line, "no such name " + mc)
            left.append(row)
        todo = left
        print(mc, len(todo), file=sys.stderr, flush=True)
    for folder, table, line, *_ in todo:
        print(folder, table, line, "| " + near.get(line, "no such class"), sep="\t")
    print(f"{len(todo)} of {total} rows name nothing", file=sys.stderr)


if __name__ == "__main__":
    main()
