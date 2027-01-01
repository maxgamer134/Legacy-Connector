#!/usr/bin/env python3
"""Link rate of a gap report (detail.tsv: jar, kind, symbol) split like docs/wiki/Legacy-1.19.2-Estimate.md: a jar 'links' when it has no unresolved
Minecraft/Forge symbol (what is left references other mods or libraries not in the sample); 'fully' when it has no unresolved symbol at all.

Two symbol groups are counted apart (since 2026-12-17, docs/wiki/Legacy-1.16.5-Estimate.md "Tooling gaps"):
- **layer gaps**: a missing member of the layer's own stand-ins and facades (owner `legacyconnector/...` or `org/kylebeep/...`). The layer is not
  "another mod": such a jar does not link. Before, these were counted as other mods.
- **Fabric intermediary**: `net/minecraft/class_NNNN`, `method_NNNN`, `field_NNNN`, `comp_NNNN` and `net/fabricmc/...` references of multi-loader jars
  (Minecraft Comes Alive, The Impossible Library, ...). That code never runs on Forge; it is left out of every count and reported on its own line,
  like the 2026-11-24 analysis (gap_stage_analyze.py, gap1192_analyze.py) did.

--jars <dir> (repeatable; best the translated jars that gap* -Pgap.translated.dir=<dir> keeps) adds the per-class proof of
tools/compat/multiloader_soft.py: with it, Fabric intermediary references count as gaps unless proven unreachable, and a jar whose remaining gaps all sit in classes Forge never runs (no @Mod, event subscriber,
service or Forge-listed mixin class reaches them: another loader's side of a multi-loader jar, a multi-version library's other branches) counts as
linking and is reported as "soft" on its own line. Without the jar the verdict is hard (nothing is ruled out); a member the scan cannot find in
the jar's classes (class or member) is hard too.

--legacy prints the old counting (layer gaps as other mods, intermediary as missing Minecraft symbols), so figures written before 2026-12-17 can be
reproduced from the same detail file.

usage: link_rate_1192.py [--legacy] [--json] <detail.tsv> [more detail.tsv ...]"""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import argparse
import json
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

MC = ("net/minecraft/", "com/mojang/", "net/minecraftforge/", "net/neoforged/", "org/spongepowered/", "cpw/mods/")
LAYER = ("legacyconnector/", "org/kylebeep/")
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


MCP_NAMED = re.compile(r"net/minecraft/(?:block|entity|item|tileentity|fluid|potion|enchantment|particles|pathfinding|profiler|scoreboard|state|village|"
                       r"dispenser|inventory/container|util/math|util/text|util/registry|world/server)/|net/minecraft/nbt/\w*NBT|"
                       r"net/minecraft/world/I?World[;$\s]|net/minecraft/world/I?World$|com/mojang/blaze3d/matrix/")


def is_mcp_named(sym):
    """A pre-1.17 MCP class name (left untranslated: a multi-version library's other branch, or a jar of another version)."""
    return bool(MCP_NAMED.search(sym.lstrip("L[")))


def soft_symbols(lines, jar_dirs, meta_dirs=()):
    """{(jar, symbol)} of the Minecraft/Forge, layer and intermediary gaps proven unreachable on Forge class by class (multiloader_soft), for the jars
    found by file name in jar_dirs; empty without dirs."""
    if not jar_dirs:
        return set()
    import multiloader_soft
    per = {}
    for l in lines:
        l = l.rstrip("\n")
        if not l:
            continue
        jar, kind, sym = l.split("\t", 2)
        if kind != "refs" and classify(sym) in ("mc", "layer", "intermediary"):
            per.setdefault(jar, set()).add((kind, sym))
    out = set()
    for jar, syms in per.items():
        path = multiloader_soft.find(jar, jar_dirs)
        if path:
            s = multiloader_soft.scan(path, multiloader_soft.find(jar, meta_dirs))
            out |= {(jar, sym) for kind, sym, soft, _, _ in multiloader_soft.verdict(s, sorted(syms)) if soft}
    return out


def launcher_jars(lines, jar_dirs, meta_dirs=()):
    """{jar: service} of the detail's jars that are launcher services, not mods (multiloader_soft.launcher_service; the original jar decides when
    meta_dirs has it, as a translation may have added files)."""
    import multiloader_soft
    out = {}
    for jar in {l.split("\t", 1)[0] for l in lines if l.strip()}:
        path = multiloader_soft.find(jar, list(meta_dirs)) or multiloader_soft.find(jar, list(jar_dirs))
        s = multiloader_soft.launcher_service(path) if path else None
        if s:
            out[jar] = s
    return out


def rate_lines(lines, legacy=False, jar_dirs=(), meta_dirs=()):
    """Counts of one detail file. legacy=True: the counting used before 2026-12-17 (only the MC prefix of the symbol decides).
    With jar_dirs, intermediary references count like Minecraft gaps unless proven unreachable, and proven-unreachable Minecraft/layer gaps are soft."""
    checked = bool(jar_dirs) and not legacy
    engine = launcher_jars(lines, jar_dirs, meta_dirs) if checked else {}
    if engine:
        lines = [l for l in lines if l.split("\t", 1)[0] not in engine]
    soft_syms = soft_symbols(lines, jar_dirs, meta_dirs) if checked else set()
    soft_jar_cands = set()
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
        if checked and (jar, sym) in soft_syms:
            any_unres.add(jar)
            soft_jar_cands.add(jar)
            if c == "intermediary":
                inter_jars.add(jar)
                inter_syms.add(sym)
            continue
        if c == "intermediary" and not checked:
            inter_jars.add(jar)
            inter_syms.add(sym)
            continue
        if c == "intermediary":
            c = "mc"   # checked and reachable on Forge (or not found): a real gap
        any_unres.add(jar)
        if c == "layer":
            layer_jars.add(jar)
            layer_syms.add(sym)
        if c in ("mc", "layer"):
            bad.add(jar)
    soft = soft_jar_cands - bad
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
                    "intermediaryJars": len(inter_jars), "intermediarySymbols": len(inter_syms), "softJars": len(soft), "checked": checked,
                    "engineJars": len(engine)})
    return out


def rate(path, legacy=False, jar_dirs=(), meta_dirs=()):
    with open(path, encoding="utf-8") as f:
        return rate_lines(f.readlines(), legacy, jar_dirs, meta_dirs)


def line(path, r, legacy):
    n = r["jars"]
    pct = 100 * r["links"] / n if n else 0.0
    s = f"{path}: {n} jars with code; link fully {r['fully']}; link except for other mods/libraries {r['otherOnly']} (total {r['links']}, {pct:.1f}%)"
    if legacy:
        return s + " [legacy counting: layer gaps as other mods, Fabric intermediary as missing]"
    s += (f"\n  layer gaps (missing members of the layer's stand-ins/facades): {r['layerSymbols']} symbols in {r['layerJars']} jars,"
          f" {r['layerOnlyJars']} of them blocked by nothing else (counted as linking before 2026-12-17)")
    if r.get("checked"):
        s += f"\n  Fabric intermediary references proven unreachable on Forge (class by class): {r['intermediarySymbols']} symbols in {r['intermediaryJars']} jars; the rest count as gaps"
    else:
        s += f"\n  Fabric intermediary references left out: {r['intermediarySymbols']} symbols in {r['intermediaryJars']} jars (NOT checked: pass --jars for the per-class proof)"
    if r.get("engineJars"):
        s += f"\n  engine: {r['engineJars']} jars left out (no mod metadata, only a modlauncher service: a launcher part NeoForge 1.21.1 replaces, not a mod)"
    if r.get("softJars"):
        s += f"\n  soft: {r['softJars']} jars link because every Minecraft/layer/intermediary gap left sits in classes Forge cannot reach (counted in 'link', not in 'fully')"
    return s


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("detail", nargs="+")
    ap.add_argument("--legacy", action="store_true", help="the counting before 2026-12-17")
    ap.add_argument("--json", action="store_true", help="one JSON object per file")
    ap.add_argument("--jars", action="append", default=[], help="folder with the surveyed (best: translated) jars, for the soft verdict")
    ap.add_argument("--meta", action="append", default=[], help="folder with the original jars when --jars holds translations (fabric.mod.json, names the translation replaced)")
    a = ap.parse_args(argv)
    for p in a.detail:
        r = rate(p, a.legacy, a.jars, a.meta)
        print(json.dumps({"file": p, **r}) if a.json else line(p, r, a.legacy))


if __name__ == "__main__":
    sys.exit(main())
