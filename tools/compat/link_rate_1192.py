#!/usr/bin/env python3
"""Link rate of a gap report (detail.tsv: jar, kind, symbol) split like docs/wiki/Legacy-1.19.2-Estimate.md: a jar 'links' when it has no unresolved
Minecraft/Forge symbol (what is left references other mods or libraries not in the sample); 'fully' when it has no unresolved symbol at all.

Two symbol groups are counted apart (since 2026-12-17, docs/wiki/Legacy-1.16.5-Estimate.md "Tooling gaps"):
- **layer gaps**: a missing member of the layer's own stand-ins and facades (owner `legacyconnector/...` or `org/kylepitcock/...`). The layer is not
  "another mod": such a jar does not link. Before, these were counted as other mods.
- **Fabric intermediary**: `net/minecraft/class_NNNN`, `method_NNNN`, `field_NNNN`, `comp_NNNN` and `net/fabricmc/...` references of multi-loader jars
  (Minecraft Comes Alive, The Impossible Library, ...). That code never runs on Forge; it is left out of every count and reported on its own line,
  like the 2026-11-24 analysis (gap_stage_analyze.py, gap1192_analyze.py) did.

--legacy prints the old counting (layer gaps as other mods, intermediary as missing Minecraft symbols), so figures written before 2026-12-17 can be
reproduced from the same detail file.

usage: link_rate_1192.py [--legacy] [--json] <detail.tsv> [more detail.tsv ...]"""
import argparse
import json
import re
import sys

MC = ("net/minecraft/", "com/mojang/", "net/minecraftforge/", "net/neoforged/", "org/spongepowered/", "cpw/mods/")
LAYER = ("legacyconnector/", "org/kylepitcock/")
INTERMEDIARY = re.compile(r"net/minecraft/class_\d+(?![A-Za-z0-9_])|^net/fabricmc/")
INTERMEDIARY_MEMBER = re.compile(r"^(?:method|field|comp)_\d+$")


def owner(sym):
    """The class a symbol belongs to: the symbol itself for a class, the part before the member for 'owner.name(desc)' / 'owner.name:desc'."""
    s = sym.lstrip("L[")
    paren = s.find("(")
    colon = s.find(":")
    cut = min(x for x in (paren, colon, len(s)) if x >= 0)
    head = s[:cut]
    dot = head.rfind(".")
    return head[:dot] if dot > 0 and ("(" in s or ":" in s) else head.rstrip(";")


def member_name(sym):
    s = sym.lstrip("L[")
    paren = s.find("(")
    colon = s.find(":")
    cut = min(x for x in (paren, colon, len(s)) if x >= 0)
    head = s[:cut]
    dot = head.rfind(".")
    return head[dot + 1:] if dot > 0 and cut < len(s) else None


def is_intermediary(sym):
    """A Fabric intermediary reference (multi-loader jar): the owner, a type in the descriptor or the member name is intermediary."""
    s = sym.lstrip("L[")
    if INTERMEDIARY.search(s):
        return True
    m = member_name(s)
    return bool(m and INTERMEDIARY_MEMBER.match(m))


def classify(sym):
    """'intermediary', 'layer', 'mc' (Minecraft/Forge) or 'other' (another mod or library)."""
    if is_intermediary(sym):
        return "intermediary"
    o = owner(sym)
    if o.startswith(LAYER):
        return "layer"
    if o.startswith(MC):
        return "mc"
    return "other"


def rate_lines(lines, legacy=False):
    """Counts of one detail file. legacy=True: the counting used before 2026-12-17 (only the MC prefix of the symbol decides)."""
    jars, any_unres, bad, layer_jars, inter_jars = set(), set(), set(), set(), set()
    inter_syms, layer_syms = set(), set()
    for l in lines:
        l = l.rstrip("\n")
        if not l:
            continue
        jar, kind, sym = l.split("\t", 2)
        jars.add(jar)
        if kind == "refs":
            continue
        if legacy:
            any_unres.add(jar)
            if sym.lstrip("L[").startswith(MC):
                bad.add(jar)
            continue
        c = classify(sym)
        if c == "intermediary":
            inter_jars.add(jar)
            inter_syms.add(sym)
            continue
        any_unres.add(jar)
        if c == "layer":
            layer_jars.add(jar)
            layer_syms.add(sym)
        if c in ("mc", "layer"):
            bad.add(jar)
    n = len(jars)
    links = n - len(bad)
    out = {"jars": n, "fully": n - len(any_unres), "links": links, "otherOnly": links - (n - len(any_unres))}
    if not legacy:
        # jars whose only Minecraft/Forge-level gap is in the layer's own classes: the old counting had them as linking
        mc_only = set()
        for l in lines:
            l = l.rstrip("\n")
            if not l:
                continue
            jar, kind, sym = l.split("\t", 2)
            if kind != "refs" and classify(sym) == "mc":
                mc_only.add(jar)
        out.update({"layerJars": len(layer_jars), "layerOnlyJars": len(layer_jars - mc_only), "layerSymbols": len(layer_syms),
                    "intermediaryJars": len(inter_jars), "intermediarySymbols": len(inter_syms)})
    return out


def rate(path, legacy=False):
    with open(path, encoding="utf-8") as f:
        return rate_lines(f.readlines(), legacy)


def line(path, r, legacy):
    n = r["jars"]
    pct = 100 * r["links"] / n if n else 0.0
    s = f"{path}: {n} jars with code; link fully {r['fully']}; link except for other mods/libraries {r['otherOnly']} (total {r['links']}, {pct:.1f}%)"
    if legacy:
        return s + " [legacy counting: layer gaps as other mods, Fabric intermediary as missing]"
    s += (f"\n  layer gaps (missing members of the layer's stand-ins/facades): {r['layerSymbols']} symbols in {r['layerJars']} jars,"
          f" {r['layerOnlyJars']} of them blocked by nothing else (counted as linking before 2026-12-17)")
    s += f"\n  Fabric intermediary references left out: {r['intermediarySymbols']} symbols in {r['intermediaryJars']} jars"
    return s


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("detail", nargs="+")
    ap.add_argument("--legacy", action="store_true", help="the counting before 2026-12-17")
    ap.add_argument("--json", action="store_true", help="one JSON object per file")
    a = ap.parse_args(argv)
    for p in a.detail:
        r = rate(p, a.legacy)
        print(json.dumps({"file": p, **r}) if a.json else line(p, r, a.legacy))


if __name__ == "__main__":
    sys.exit(main())
