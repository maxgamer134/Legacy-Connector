#!/usr/bin/env python3
"""Rows of forward/changed-1.20.3/mc-classes.tsv: NeoForge 20.2 is Forge 1.20.1 under new package names, so each of its classes that 1.21.1 no longer
has is read as its Forge 1.20.1 twin is (the stand-in of legacyconnector/v1_20_1, or the row of forward/1.20.1/forge-*.tsv).

usage: gen_neo202_classes.py <neoforge-20.2-universal.jar> <neoforge-21.1-universal.jar>   (prints the classes that have no twin)"""
import pathlib
import sys
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
FORWARD = ROOT / "loader" / "src" / "main" / "resources" / "legacyconnector" / "forward"
FACADES = "legacyconnector/v1_20_1/"
NEO, FORGE = "net/neoforged/neoforge/", "net/minecraftforge/"
# NeoForge 20.2 renamed these when it left Forge
RENAMED = {"common/capabilities/Capabilities": "common/capabilities/ForgeCapabilities", "common/CommonHooks": "common/ForgeHooks",
           "event/EventHooks": "event/ForgeEventFactory", "common/NeoForgeMod": "common/ForgeMod", "common/NeoForge": "common/MinecraftForge",
           "network/PlayNetworkDirection": "network/NetworkDirection"}
# gone from (or reshaped since) the later 20.2 builds and NeoForge 21.1 alike, or still there under the same name with another shape: mods built
# against the early 20.2 builds name them
EARLY = ("registries/ForgeRegistries", "network/PacketDistributor")
HEADER = "# NeoForge 20.2 classes 1.21.1 does not have, read as their Forge 1.20.1 twins (generated: tools/gen_neo202_classes.py; for 1.20.2 jars only)\n"


def classes(jar):
    with zipfile.ZipFile(jar) as z:
        return {n[:-6] for n in z.namelist() if n.endswith(".class")}


def facades():
    """The stand-in classes, from their sources: top level and nested."""
    import re
    base = ROOT / "src" / "main" / "java" / FACADES
    out = set()
    for f in (base / FORGE).rglob("*.java"):
        top = f.relative_to(base).as_posix()[:-5]
        out.add(top)
        depth, stack = 0, []   # brace depth of each enclosing type
        text = re.sub(r'//[^\n]*|/\*.*?\*/|"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])*\'', " ", f.read_text(encoding="utf-8"), flags=re.S)
        pending = None
        for m in re.finditer(r"\b(?:class|interface|enum|record)\s+([A-Za-z_]\w*)|[{}]", text):
            if m.group(1):
                pending = m.group(1)
            elif m.group() == "{":
                depth += 1
                if pending:
                    stack.append((depth, pending))
                    names = [n for _, n in stack]
                    if len(names) > 1:
                        out.add(top + "$" + "$".join(names[1:]))
                    pending = None
            else:
                if stack and stack[-1][0] == depth:
                    stack.pop()
                depth -= 1
    return out


def renames():
    out = {}
    for name in ("forge-event-renames.tsv", "forge-fml-renames.tsv", "forge-curated-renames.tsv"):
        for line in (FORWARD / "1.20.1" / name).read_text(encoding="utf-8").splitlines():
            a = line.strip().split("\t")
            if len(a) == 2 and not line.startswith("#"):
                out[a[0]] = a[1]
    return out


def main():
    old, new = classes(sys.argv[1]), classes(sys.argv[2])
    stand_ins, table = facades(), renames()
    rows, none = [], []
    for c in sorted(old - new):
        if not c.startswith(NEO) or c.rsplit("$", 1)[-1].isdigit():
            continue
        tail = c[len(NEO):]
        outer, dollar, inner = tail.partition("$")
        twin = FORGE + RENAMED.get(outer, outer) + dollar + inner
        if twin in stand_ins:
            rows.append((c, FACADES + twin))
        elif twin in table and table[twin] != c:
            rows.append((c, table[twin]))
        else:
            none.append(c)
    have = {a for a, _ in rows}
    for c in sorted(stand_ins):
        if c[len(FORGE):].partition("$")[0] in EARLY and NEO + c[len(FORGE):] not in have:
            rows.append((NEO + c[len(FORGE):], FACADES + c))
    rows.append((NEO + "registries/RegistryObject", NEO + "registries/DeferredHolder"))
    rows = sorted(set(rows))
    out = FORWARD / "changed-1.20.3" / "mc-classes.tsv"
    out.write_text(HEADER + "".join(f"{a}\t{b}\n" for a, b in rows), encoding="utf-8", newline="\n")
    print(f"{len(rows)} rows; {len(none)} NeoForge 20.2 classes without a twin:")
    for c in none:
        print("  " + c[len(NEO):])


if __name__ == "__main__":
    main()
