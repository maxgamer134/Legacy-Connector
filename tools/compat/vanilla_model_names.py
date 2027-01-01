#!/usr/bin/env python3
"""The vanilla block and item models of older versions that 1.21.1 has under no such name, as vanilla-model-names.tsv (read by VanillaModelShims in the
loader and by Assets1122 at runtime).

  python tools/compat/vanilla_model_names.py <1.21.1 client jar> <dir with old client jars, 1.8.9.jar ... 1.20.1.jar> [--write]

The names come from the jars' own model lists, so none is forgotten. A model that only gives a parent textures becomes a row with that parent and the
textures under their 1.21.1 names. A model with a shape of its own is compared with 1.21.1's: the one with the same boxes and the same texture slots is
its parent; HAND names the target where the shape changed a little. What is left has to be built by a rule in VanillaModelShims (RULES) or is an error, so
is a row whose texture or parent 1.21.1 does not have. Without --write the table is only compared with the one in the tree (exit code 1 on a difference).
No file of the game is copied: a row is names."""
import sys as _sys; [_s.reconfigure(encoding="utf-8", errors="replace") for _s in (_sys.stdout, _sys.stderr) if hasattr(_s, "reconfigure")]  # Windows cp1252 consoles
import json, os, re, sys, zipfile

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
RESOURCES = os.path.join(ROOT, "loader/src/main/resources/legacyconnector/resource")
TABLE = os.path.join(RESOURCES, "vanilla-model-names.tsv")
VERSIONS = "1.8.9 1.9.4 1.10.2 1.11.2 1.12.2 1.13.2 1.14.4 1.15.2 1.16.5 1.17.1 1.18.2 1.19.2 1.20.1".split()
FLAT = 5  # VERSIONS[5] is 1.13.2, the first version with today's names

# shapes 1.21.1 changed a little, or drew in another way: the nearest model, with texture slots tied to the old ones where they have new names
HAND = {
    "block/cauldron_empty": "block/cauldron", "block/hopper_down": "block/hopper", "block/lever_off": "block/lever_on", "block/flower_pot_cactus": "block/potted_cactus",
    "block/redstone_dot": "block/redstone_dust_dot", "block/redstone_side": "block/redstone_dust_side", "block/redstone_side_alt": "block/redstone_dust_side_alt",
    "block/redstone_up": "block/redstone_dust_up", "block/tallgrass": "block/short_grass", "block/cocoa_age2_s": "block/cocoa_stage2", "block/flower_pot_fern": "block/potted_fern",
    "block/waterlily": "block/lily_pad", "block/tripwire_hook_attached_powered": "block/tripwire_hook_attached_on", "block/tripwire_hook_attached_suspended": "block/tripwire_hook_attached",
    "block/tripwire_hook_attached_suspended_powered": "block/tripwire_hook_attached_on", "block/light": "block/light_00",
    "block/cauldron_level1": ("block/template_cauldron_level1", {"content": "#water", "water": "block/water_still"}),
    "block/cauldron_level2": ("block/template_cauldron_level2", {"content": "#water", "water": "block/water_still"}),
    "block/cauldron_level3": ("block/template_cauldron_full", {"content": "#water", "water": "block/water_still"}),
    "block/hanging_lantern": ("block/template_hanging_lantern", {"lantern": "#all", "all": "block/lantern"}),
    # drawn in code: 1.21.1's templates hold the display settings
    "item/banner": "item/template_banner", "item/bed": "item/template_bed", "item/skull": "item/template_skull", "item/skull_dragon": "item/dragon_head",
}
HAND.update({"item/skull_" + p: "item/template_skull" for p in ("char", "creeper", "skeleton", "wither", "zombie")})
# layer0 was the tinted liquid and layer1 the bottle, as today
HAND.update({"item/bottle_" + old: ("item/generated", {"layer0": "item/potion_overlay", "layer1": "item/" + now})
             for old, now in (("drinkable", "potion"), ("splash", "splash_potion"), ("lingering", "lingering_potion"))})
# 1.12 trapdoors turn with the block (1.13's templates named orientable have the same slots)
HAND.update({"block/trapdoor_" + p: "block/template_orientable_trapdoor_" + p for p in ("bottom", "top", "open")})
# built by VanillaModelShims
RULES = re.compile(r"block/((fence|wall|pane|bars)_[nsew]+|wall_ns_above|fire_[nsew]+(u[12])?(_flip)?|redstone_(none|[nsewu]+)|tripwire_(attached_)?suspended_[nsew]+"
                   r"|vine_([1-4])?u?(_opposite)?|brewing_stand_(empty|bottles_[123]+)|bed_(head|foot)|pressure_plate_inventory|column_side)")
# textures of 1.13.2 to 1.20.1 that moved (DataConverter1201 renames the same ones in a mod's own files)
TEXTURES = {"block/grass": "block/short_grass", "item/scute": "item/turtle_scute", "item/sign": "item/oak_sign", "item/cactus_green": "item/green_dye",
            "item/rose_red": "item/red_dye", "item/dandelion_yellow": "item/yellow_dye"}


def load(path):
    a = "assets/minecraft/"
    with zipfile.ZipFile(path) as z:
        names = z.namelist()
        models = {n[len(a + "models/"):-5]: json.loads(z.read(n)) for n in names if n.startswith(a + "models/") and n.endswith(".json")}
        return models, {n[len(a + "textures/"):-4] for n in names if n.startswith(a + "textures/") and n.endswith(".png")}


def bare(ref):
    return ref[10:] if ref.startswith("minecraft:") else ref


def renames():
    out = dict(TEXTURES)
    with open(os.path.join(RESOURCES, "vanilla-texture-renames.tsv"), encoding="utf-8") as f:
        for line in f:
            c = line.rstrip("\n").split("\t")
            if len(c) >= 3 and c[0] in ("block", "item"):
                out[c[0] + "/" + c[1]] = c[0] + "/" + c[2]
    return out


def texture(ref, renamed):
    if ref.startswith("#"):
        return ref
    ref = re.sub(r"^(block|item)s/", r"\1/", bare(ref))
    return renamed.get(ref, ref)


def shape(models, name, renamed):
    """The boxes with their slots, and the textures of the slots."""
    boxes, textures, seen = None, {}, 0
    while name and bare(name) in models and seen < 20:
        m = models[bare(name)]
        for k, v in m.get("textures", {}).items():
            textures.setdefault(k, texture(v, renamed))
        if boxes is None and "elements" in m:
            boxes = m["elements"]
        name, seen = m.get("parent"), seen + 1
    if boxes is None:
        return None, None
    nums = lambda l: [round(float(x), 2) for x in l]
    out, slots = [], set()
    for e in boxes:
        faces = []
        for side, f in sorted(e.get("faces", {}).items()):
            slots.add(f["texture"].lstrip("#"))
            faces.append([side, f["texture"].lstrip("#"), nums(f["uv"]) if "uv" in f else None, f.get("rotation", 0)])
        r = e.get("rotation") or {}
        out.append(json.dumps([nums(e["from"]), nums(e["to"]), r if r.get("angle") else None, faces], sort_keys=True))
    return tuple(sorted(out)), tuple(sorted((s, textures.get(s, "")) for s in slots))


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    if len(args) != 2:
        sys.exit(__doc__)
    models, textures = load(args[0])
    renamed = renames()
    shapes = {}
    for n in sorted(models):
        s = shape(models, n, renamed)
        if s[0]:
            shapes.setdefault(s, n)
    old = {}  # name -> newest version that has it, its models; the newest wins
    firsts, lasts = {}, {}
    for i, v in enumerate(VERSIONS):
        ms, _ = load(os.path.join(args[1], v + ".jar"))
        for n in ms:
            if n not in models:
                firsts.setdefault(n, i)
                lasts[n] = i
                old[n] = ms
    rows, problems, rules = {}, [], []

    def add(key, name, ms):
        m = ms[name]
        if RULES.fullmatch(name):
            rules.append(name)
            return
        hand = HAND.get(name)
        if hand:
            parent, tx = hand if isinstance(hand, tuple) else (hand, {})
        elif "elements" in m:
            parent, tx = shapes.get(shape(ms, name, renamed)), {}
        else:
            parent, tx = bare(m.get("parent", "block/block")), {k: texture(t, renamed) for k, t in m.get("textures", {}).items()}
            if parent == "builtin/generated":
                parent = "item/generated"
        if parent is None:
            problems.append(name + ": no model of 1.21.1 has its shape")
            return
        if parent not in models and parent not in old and not parent.startswith("builtin/"):
            problems.append(name + ": parent " + parent + " does not exist")
        for t in tx.values():
            if not t.startswith("#") and t not in textures:
                problems.append(name + ": texture " + t + " does not exist")
        rows[key] = (parent, ",".join(k + "=" + v for k, v in sorted(tx.items())))

    for name in sorted(old):
        add(name, name, old[name])
    # names that meant something else before 1.13: a row of its own for the older versions
    older, _ = load(os.path.join(args[1], VERSIONS[FLAT - 1] + ".jar"))
    for name in sorted(old):
        if firsts[name] < FLAT <= lasts[name] and name in older and "elements" not in older[name] and older[name] != old[name][name]:
            add("1.12:" + name, name, older)
    # not the game's names, but mods' tables have them (from the texture names)
    colours = "white orange magenta light_blue yellow lime pink gray silver cyan purple blue brown green red black".split()
    for name, tx in [("soulsand", "soul_sand"), ("stonebrick_carved", "chiseled_stone_bricks")] + [
            ("hardened_clay_stained_" + c, ("light_gray" if c == "silver" else c) + "_terracotta") for c in colours]:
        rows["block/" + name] = ("block/cube_all", "all=block/" + tx)
    for ticks in range(1, 5):
        rows[f"block/repeater_on_{ticks}tick_locked"] = (f"block/repeater_{ticks}tick_on_locked", "")
    # block/grass was the tinted grass block and is a template of its own
    rows["1.12:block/grass"] = ("block/grass_block", "")
    rows["1.12:item/grass"] = ("item/grass_block", "")
    # a parent that is an old name itself: the model it stands for, so that a row needs no other (one with textures of its own stays a second file)
    for key, (parent, tx) in rows.items():
        up_to_112 = key.startswith("1.12:") or lasts.get(key, FLAT) < FLAT
        for _ in range(9):
            row = up_to_112 and rows.get("1.12:" + parent) or rows.get(parent)
            if row is None or row[1]:
                break
            parent = row[0]
        rows[key] = (parent, tx)
    rows = {k: ("shape:" + p if RULES.fullmatch(p) else p, tx) for k, (p, tx) in rows.items()}
    rows = {k: v for k, v in rows.items() if not k.startswith("1.12:") or rows.get(k[5:]) != v}
    text = ["# Vanilla block and item models of 1.8.9 to 1.20.1 that 1.21.1 has under no such name. Generated by tools/compat/vanilla_model_names.py; do not edit.",
            "# OLD<TAB>PARENT<TAB>SLOT=TEXTURE,...  A name with 1.12: in front is what it meant up to 1.12.2 only.",
            "# A parent with shape: in front is an old name itself, which VanillaModelShims in the loader builds (the runtime leaves such a row out).", "#"]
    text += ["\t".join((k,) + v).rstrip("\t") for k, v in sorted(rows.items())]
    text = "\n".join(text) + "\n"
    for p in problems:
        print(p)
    print(f"{len(old)} old names: {len(rows)} rows, {len(rules)} built by VanillaModelShims, {len(problems)} problems")
    with open(os.path.join(ROOT, "loader/src/test/resources/vanilla-model-names-gone.txt"), "w", encoding="utf-8", newline="\n") if "--write" in sys.argv else open(os.devnull, "w") as f:
        f.write("\n".join(sorted(old)) + "\n")
    if "--write" in sys.argv:
        with open(TABLE, "w", encoding="utf-8", newline="\n") as f:
            f.write(text)
    elif not os.path.exists(TABLE) or open(TABLE, encoding="utf-8").read() != text:
        print("vanilla-model-names.tsv differs; run with --write")
        sys.exit(1)
    sys.exit(1 if problems else 0)


if __name__ == "__main__":
    main()
