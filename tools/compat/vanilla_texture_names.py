#!/usr/bin/env python3
"""Every vanilla texture of the older clients that 1.21.1 has under no such name, checked against the layer's rename tables.

  python tools/compat/vanilla_texture_names.py <1.21.1 client jar> <dir with old client jars, 1.6.4.jar 1.7.10.jar ... 1.20.1.jar>

Prints, per lane, the names no table maps, and the table rows whose target 1.21.1 does not have; exit code 1 when there is one. SERVED lists what
is not a rename but composed in code (with the class), LEFT what has no successor. Sizes and pictures are not compared: a new row needs a look at both
pictures, since a file can keep its name or its size and change its layout (the chests of 1.15). No file of the game is copied, only names are read."""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import os, re, sys, zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
RESOURCES = os.path.join(ROOT, "loader/src/main/resources/legacyconnector/resource")
JAVA = os.path.join(ROOT, "src/main/java/org/kylebeep/legacyconnector")
VERSIONS = "1.6.4 1.7.10 1.8.9 1.9.4 1.10.2 1.11.2 1.12.2 1.13.2 1.14.4 1.15.2 1.16.5 1.17.1 1.18.2 1.19.2 1.20.1".split()
FLAT = VERSIONS.index("1.13.2")  # the first version with today's block/ and item/ folders

# composed in code, not in a table
SERVED = re.compile("|".join((
    r"particle/(particles|footprint)|entity/(explosion|sweep)",  # LegacyParticleSheets
    r"gui/achievement/achievement_(background|icons)|gui/book",  # LegacyGuiTextures
    r"gui/(icons|widgets|toasts|title/minecraft|container/creative_inventory/tabs|container/bundle)",  # LegacyIcons, LegacyWidgets, LegacyToastSheet, LegacyCreativeTabs, LegacyGuiSheets
    r"entity/(bat|zombie_pigman)|painting/paintings_kristoffer_zetterstrand",  # LegacyEntityTextures
    r"map/map_icons|gui/tab_button|gui/light_dirt_background",  # MapIcons1201, TabButtonSheetClient1201, LegacySplitSheets
    r"entity/chest/(normal|trapped|christmas)_double",  # LegacyChestSheets
    r"entity/(villager|zombie_villager)/(zombie_)?(farmer|librarian|priest|smith|butcher)",  # LegacySplitSheets
)))


def textures(path):
    a = "assets/minecraft/textures/"
    with zipfile.ZipFile(path) as z:
        return {n[len(a):-4] for n in z.namelist() if n.startswith(a) and n.endswith(".png")}


def text(path):
    with open(path, encoding="utf-8") as f:
        return f.read()


def rows(path, sep=None):
    return [l.split(sep) for l in text(path).splitlines() if l.strip() and not l.startswith("#")]


def pairs(java, start, end):
    """The string pairs of a map literal in a Java file."""
    body = text(java)
    body = body[body.index(start):]
    names = re.findall(r'"([^"]+)"', re.sub(r"//[^\n]*", "", body[:body.index(end)]))
    return dict(zip(names[::2], names[1::2]))


def left():
    out = {}
    for line in rows(os.path.join(ROOT, "tools/compat/vanilla-textures-left.txt")):
        out[line[0]] = " ".join(line[1:])
    return out


def main():
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    new = textures(sys.argv[1])
    old = {v: textures(os.path.join(sys.argv[2], v + ".jar")) for v in VERSIONS if os.path.exists(os.path.join(sys.argv[2], v + ".jar"))}
    print("compared:", " ".join(old), "(missing: %s)" % (" ".join(v for v in VERSIONS if v not in old) or "none"))
    flat = {f"{k}/{a}": f"{k}/{b}" for k, a, b in rows(os.path.join(RESOURCES, "vanilla-texture-renames.tsv"), "\t")}
    paths = {a[:-4]: b[:-4] for a, b in rows(os.path.join(RESOURCES, "vanilla-texture-paths.tsv"), "\t")}
    mc1710 = {r[0]: r[1] for r in rows(os.path.join(ROOT, "src/main/resources/legacyconnector/legacy/1.7.10/texture-renames.txt"))}
    bound = set(re.findall(r'"textures/([^"]+)\.png"', text(os.path.join(JAVA, "v1_7_10/client/TextureLocations.java"))))
    sheets = text(os.path.join(JAVA, "core/client/LegacySplitSheets.java"))
    moved = pairs(os.path.join(JAVA, "core/client/LegacySplitSheets.java"), "MOVED = moved(", ");")
    composed = set(re.findall(r'new Sheet\("([^"]+)"', sheets)) | set(re.findall(r'"(gui/[a-z0-9_/]+)"', sheets))
    models = pairs(os.path.join(ROOT, "loader/src/main/java/org/kylebeep/legacyconnector/loader/resource/DataConverter1201.java"),
                   "Map<String, String> VANILLA_TEXTURES =", ";\n")
    problems = []
    for table, targets in (("vanilla-texture-renames.tsv", flat), ("vanilla-texture-paths.tsv", paths), ("1.7.10/texture-renames.txt", mc1710),
                           ("LegacySplitSheets.MOVED", moved), ("DataConverter1201.VANILLA_TEXTURES", models)):
        problems += [f"{table}: {a} -> {b}, which 1.21.1 does not have" for a, b in targets.items() if b not in new]
    known = left()
    used = set()
    for lane, versions in (("1.7.10 and older", VERSIONS[:2]), ("1.8.9 to 1.12.2", VERSIONS[2:FLAT]), ("1.13.2 to 1.20.1", VERSIONS[FLAT:])):
        names = {}
        for v in versions:
            for n in old.get(v, set()) - new:
                names.setdefault(n, []).append(v)
        for n, vs in sorted(names.items()):
            if n.startswith("font/"):
                continue  # LegacyFontPages and the glyph pages have their own code
            if SERVED.fullmatch(n) or n in composed or n in moved:
                continue
            if n in known:
                used.add(n)
                continue
            if lane.startswith("1.13"):
                ok = n in models
            elif n.startswith(("blocks/", "items/")):
                f = re.sub(r"^(block|item)s/", r"\1/", n)
                ok = (mc1710.get(n, f) if lane.startswith("1.7") else flat.get(f, f)) in new
            else:
                ok = n in paths or n in bound
            if not ok:
                problems.append(f"{lane}: {n} ({vs[0]} to {vs[-1]}) has no row")
    problems += [f"vanilla-textures-left.txt: {n} is not needed" for n in sorted(set(known) - used)] if len(old) == len(VERSIONS) else []
    print("\n".join(problems) or "every texture has a row, is composed, or is listed as left out")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
