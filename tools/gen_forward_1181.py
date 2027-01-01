#!/usr/bin/env python3
"""Tables of forward stage B0 (1.18.1 -> 1.18.2), loader/src/main/resources/legacyconnector/forward/1.18.1/.

A 1.18.1 jar uses API that 1.18.2 removed or reshaped (tags as objects, above all). Most of it 1.17.1 had too, so the rows are those of
forward/1.17.1 (1.17.1 -> 1.18.2) for what 1.18.2 does not have.
A call or field row only has to name something 1.18.2 lacks; a row that renames or bridges a mod's own methods also needs 1.18.1 to have declared
the member, else a method the mod merely kept from 1.17 would start to be called.
Rows of forward/1.18.1/*.hand.tsv are appended unchanged (curated, and Forge's, which Mojang's mappings do not list).

Usage: py -3 tools/gen_forward_1181.py <1.18.1 client.txt> <1.18.2 client.txt>   (Mojang's official mappings, never committed)
"""
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FORWARD = os.path.join(ROOT, "loader", "src", "main", "resources", "legacyconnector", "forward")
SOURCE = os.path.join(FORWARD, "1.17.1")
OUT = os.path.join(FORWARD, "1.18.1")
PRIMITIVES = {"void": "V", "boolean": "Z", "byte": "B", "char": "C", "short": "S", "int": "I", "long": "J", "float": "F", "double": "D"}


def descriptor(java):
    arrays = java.count("[]")
    base = java.replace("[]", "")
    return "[" * arrays + (PRIMITIVES.get(base) or "L" + base.replace(".", "/") + ";")


def mappings(path):
    """{class: {(name, descriptor)}} of a ProGuard mapping file; a field's descriptor starts with ':'."""
    out, current = {}, None
    for line in open(path, encoding="utf-8"):
        if line.startswith("#"):
            continue
        if not line.startswith(" "):
            current = out.setdefault(line.split(" -> ")[0].replace(".", "/"), set())
            continue
        text = re.sub(r"^(\d+:\d+:)+", "", line.strip().split(" -> ")[0])
        kind, rest = text.split(" ", 1)
        if "(" in rest:
            name, args = rest.split("(", 1)
            args = args.split(")")[0]
            current.add((name, "(" + "".join(descriptor(a) for a in args.split(",") if a) + ")" + descriptor(kind)))
        else:
            current.add((rest, ":" + descriptor(kind)))
    return out


def rows(path):
    if not os.path.exists(path):
        return []
    return [l.rstrip("\n") for l in open(path, encoding="utf-8") if l.strip() and not l.startswith("#")]


def main(old_path, new_path):
    old, new = mappings(old_path), mappings(new_path)
    # the stand-ins a descriptor of the 1.17.1 stage names, back to the Minecraft class each stands for
    stand_ins = {}
    for row in rows(os.path.join(SOURCE, "mc-classes.tsv")) + rows(os.path.join(FORWARD, "1.18.2", "mc-classes.tsv")):
        f = row.split("\t")
        if f[1].startswith("org/kylebeep/") and f[0].startswith("net/minecraft/"):
            stand_ins.setdefault(f[1], f[0])

    def original(desc):
        return re.sub(r"L([^;]+);", lambda m: "L" + stand_ins.get(m.group(1), m.group(1)) + ";", desc)

    def gone(owner, name, desc):
        member = (name, original(desc))
        return member in old.get(owner, ()) and member not in new.get(owner, ())

    def missing(owner, name, desc):
        # a call or field access 1.18.2 cannot link: the row is inert for a jar that does not make it, so what 1.18.1's mappings say does not matter
        # (Forge's own additions such as getTags and createOptional are in neither file)
        return (name, original(desc)) not in new.get(owner, ())

    os.makedirs(OUT, exist_ok=True)
    keep = {
        "mc-classes.tsv": lambda f: f[0] in old and f[0] not in new,
        "mc-calls.tsv": lambda f: missing(f[0], f[1].replace("$get$", "").replace("$set$", ""),
                                       ":" + (f[2][2:] if f[1].startswith("$get$") else f[2][1:].split(")")[0]) if f[1].startswith(("$get$", "$set$")) else f[2]),
        "mc-fields.tsv": lambda f: missing(f[0], f[1], ":" + (f[3] if f[3] != "-" else f[2])) and missing(f[0], f[1], ":" + f[2]),
        "mc-members.tsv": lambda f: gone(f[0], f[1], f[2]),
        "mc-bridges.tsv": lambda f: gone(f[0], f[1], f[2]),
        "mc-defaults.tsv": lambda f: False,
        "mc-overrides.tsv": lambda f: gone(f[0], f[1], f[2]),
    }
    # biomes had numbers of their own, and the names 1.18 changed, up to 1.17.1 only
    ended = ("newbiome/LegacyBiomeIds1165", "world/BiomeNames1165\t", "migrate/LinkGaps1165\tregistryKeyById")
    for name, test in keep.items():
        out = [r for r in rows(os.path.join(SOURCE, name)) if not any(e in r for e in ended) and test(r.split("\t"))]
        total = len(rows(os.path.join(SOURCE, name)))
        out += rows(os.path.join(OUT, name.replace(".tsv", ".hand.tsv")))
        if name == "mc-fields.tsv":
            out = list(dict.fromkeys(out + holder_fields(old, new)))
        write(name, out)
        print("%s: %d of %d rows of 1.17.1" % (name, len(out), total))
    write("stand-in-supers.tsv", rows(os.path.join(SOURCE, "stand-in-supers.tsv")) + rows(os.path.join(OUT, "stand-in-supers.hand.tsv")))
    for name in ("forge-classes.tsv", "forge-members.tsv"):
        write(name, rows(os.path.join(OUT, name.replace(".tsv", ".hand.tsv"))))


def holder_fields(old, new):
    """The vanilla features of 1.18.1's static fields: 1.18.2 wrapped each in a Holder and 1.19.3 made it a ResourceKey (stage C's rows name them)."""
    out = []
    for row in rows(os.path.join(FORWARD, "1.19.2", "mc-fields.tsv")):
        f = row.split("\t")
        if not f[0].startswith(("net/minecraft/data/worldgen/features/", "net/minecraft/data/worldgen/placement/")) or f[4] != "Lnet/minecraft/resources/ResourceKey;":
            continue
        for kind, helper in (("ConfiguredFeature", "configured"), ("PlacedFeature", "placed")):
            desc = "Lnet/minecraft/world/level/levelgen/%s%s;" % ("feature/" if kind == "ConfiguredFeature" else "placement/", kind)
            if (f[1], ":" + desc) in old.get(f[0], ()) and (f[1], ":Lnet/minecraft/core/Holder;") in new.get(f[0], ()):
                out.append("\t".join((f[0], f[1], desc, "-", f[4], "org/kylebeep/legacyconnector/v1_18_1/migrate/Features1181." + helper)))
    return out


def write(name, out):
    header = "# Generated by tools/gen_forward_1181.py (forward stage B0, 1.18.1 -> 1.18.2); edit %s instead.\n" % name.replace(".tsv", ".hand.tsv")
    with open(os.path.join(OUT, name), "w", encoding="utf-8", newline="\n") as f:
        f.write(header + "".join(r + "\n" for r in out))


if __name__ == "__main__":
    main(*sys.argv[1:3])
