#!/usr/bin/env python3
"""Writes src/main/resources/legacyconnector/old-items.tsv: which of today's items 1.7.10 and 1.12.2 had (read by core/recipe/OldItems).

  python tools/gen_old_items.py <neoforge-*-sources.jar> <*-client-extra-*.jar> <1.7.10 client jar>

The old block and item names come from the vanilla oracles' tables, today's name of each metadata value from the game's own 1.13 converter
(ItemStackTheFlatteningFix), later renames from RENAMED. A 1.7.10 name must be a string constant of 1.7.10's Block or Item class, and the values its
language file does not name are listed in LATER_VALUES. Anything that cannot be placed stops the script.
"""
import json
import re
import sys
import zipfile
from pathlib import Path

RES = Path(__file__).resolve().parent.parent / "src/main/resources/legacyconnector"
# names of the 1.13 converter that changed again
RENAMED = {"grass": "short_grass", "sign": "oak_sign", "clownfish": "tropical_fish", "cactus_green": "green_dye", "rose_red": "red_dye", "dandelion_yellow": "yellow_dye",
           "stone_slab": "smooth_stone_slab", "scute": "turtle_scute"}
# old names without values that are called something else today (the 1.13 converter's list of names, checked against today's language file)
NAMES = {"cooked_fished": "cooked_cod", "melon_block": "melon", "melon": "melon_slice", "mob_spawner": "spawner", "speckled_melon": "glistering_melon_slice",
         "chorus_fruit_popped": "popped_chorus_fruit", "grass_path": "dirt_path", "sign": "oak_sign", "purpur_double_slab": "purpur_block",
         "end_bricks": "end_stone_bricks", "magma": "magma_block", "red_nether_brick": "red_nether_bricks", "silver_shulker_box": "light_gray_shulker_box",
         "silver_glazed_terracotta": "light_gray_glazed_terracotta", "slime": "slime_block", "book": "book"}
# block forms that never were items, and items that became one per kind (spawn eggs: a recipe never made one)
NO_ITEM = {"double_stone_slab", "double_stone_slab2", "double_wooden_slab", "flowing_lava", "flowing_water", "lit_furnace", "lit_redstone_lamp", "lit_redstone_ore",
           "piston_extension", "piston_head", "portal", "powered_comparator", "powered_repeater", "unpowered_comparator", "unpowered_repeater", "unlit_redstone_torch", "wall_sign",
           "standing_sign", "spawn_egg", "standing_banner", "wall_banner", "daylight_detector_inverted", "purpur_double_slab", "water", "lava", "fire", "air", "end_portal", "end_gateway",
           "redstone_wire", "tripwire", "cocoa", "carrots", "potatoes", "beetroots", "melon_stem", "pumpkin_stem", "frosted_ice", "cake_block"}
# values 1.7.10 did not have (its en_US.lang names none of them)
LATER_VALUES = {"stone": {1, 2, 3, 4, 5, 6}, "sponge": {1}, "skull": {5}, "bed": set(range(16)) - {14}}

# items of 1.7.10 the tables above do not lead to: the second cooked fish (its table row has the misspelt name 1.7.10 registered), the splash potions (a value of the
# potion), and what later versions split off from one of its items (the uncarved pumpkin, four dyes that were ink sac, cocoa, lapis and bone meal)
ALSO_1710 = ("cooked_salmon", "splash_potion", "pumpkin", "black_dye", "brown_dye", "blue_dye", "white_dye")


def names(table):
    return sorted({l.split("\t")[1][10:] for l in table.read_text(encoding="utf-8").splitlines() if l and l[0] != "#" and l.split("\t")[1].startswith("minecraft:")})


def constants(jar):
    """Every class-file string of the jar's classes that is a plain lower-case name."""
    out = set()
    with zipfile.ZipFile(jar) as z:
        for n in z.namelist():
            if n.endswith(".class") and "/" not in n:
                out.update(m.decode() for m in re.findall(rb"\x01\x00[\x01-\x40]([a-z][a-z_0-9]+)", z.read(n)))
    return out


def main():
    sources, extra, client = sys.argv[1:4]
    fix = zipfile.ZipFile(sources).read("net/minecraft/util/datafix/fixes/ItemStackTheFlatteningFix.java").decode()
    values = {}
    for name, value, today in re.findall(r'put\("minecraft:([a-z_0-9]+)\.(\d+)",\s*"minecraft:([a-z_0-9]+)"\)', fix):
        values.setdefault(name, {})[int(value)] = today
    lang = json.loads(zipfile.ZipFile(extra).read("assets/minecraft/lang/en_us.json"))
    today = {k.split(".")[-1] for k in lang if re.fullmatch(r"(block|item)\.minecraft\.[a-z_0-9]+", k)}
    known1710 = constants(client)
    first, bad, dropped = {i: "1.7.10" for i in ALSO_1710}, [i for i in ALSO_1710 if i not in today], []
    for version, table in (("1.7.10", RES / "v1_7_10/vanilla-objects.tsv"), ("1.12.2", RES / "vanilla-1122.tsv")):
        for name in names(table):
            if name in NO_ITEM and name not in values:
                continue
            if version == "1.7.10" and name not in known1710:
                dropped.append(name)
                continue
            found = values.get(name) or {0: NAMES.get(name, name)}
            for value, now in found.items():
                if version == "1.7.10" and value in LATER_VALUES.get(name, ()):
                    continue
                now = RENAMED.get(now, now) if name in values else now
                if now not in today:
                    bad.append(f"{version} {name}:{value} -> {now}")
                else:
                    first.setdefault(now, version)
    if bad:
        sys.exit("no item of today:\n" + "\n".join(bad))
    lines = ["# Today's items that 1.7.10 or 1.12.2 had, with the older of the two versions. Written by tools/gen_old_items.py; read by core/recipe/OldItems."]
    lines += [f"{k}\t{v}" for k, v in sorted(first.items())]
    (RES / "old-items.tsv").write_text("\n".join(lines) + "\n", encoding="utf-8", newline="\n")
    print(len(first), "items;", sum(v == "1.7.10" for v in first.values()), "of 1.7.10; names of the table 1.7.10 did not have:", dropped)


if __name__ == "__main__":
    main()
