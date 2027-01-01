"""Writes src/main/resources/legacyconnector/legacy/vanilla-lang-keys.tsv: every vanilla language key of 1.7.10 and 1.12.2 that 1.21.1 no longer has,
with the modern key that carries the same text (so the name follows the player's language), or "=text" in this project's own words where the modern game
has no such text. No text of the game is copied: the file holds keys and the texts in OWN / the names derived from the key itself.

  py -3 tools/gen_vanilla_lang_keys.py <1.7.10 client.jar> <1.12.2 client.jar> <1.21.1 client resources jar>
"""
import collections
import json
import pathlib
import re
import sys
import zipfile

OUT = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/legacyconnector/legacy/vanilla-lang-keys.tsv"

# where the text of an old family lives now, best first
PREFER = {
    "tile": ("block.minecraft.", "item.minecraft."), "item": ("item.minecraft.", "block.minecraft.", "color.minecraft."),
    "entity": ("entity.minecraft.", "entity."), "enchantment": ("enchantment.minecraft.",),
    "potion": ("effect.minecraft.", "item.minecraft.potion", "item.minecraft.", "effect."), "effect": ("effect.minecraft.",),
    "splash_potion": ("item.minecraft.splash_potion",), "lingering_potion": ("item.minecraft.lingering_potion",), "tipped_arrow": ("item.minecraft.tipped_arrow",),
    "attribute": ("attribute.name.",), "stat": ("stat.minecraft.", "stat_type.minecraft.", "stat."), "achievement": ("advancements.",),
    "generator": ("generator.",), "container": ("container.", "entity.minecraft."), "options": ("options.",), "gui": ("gui.",), "key": ("key.",)}

MOVED = {  # the text was reworded
    "tile.bed.noSleep": "block.minecraft.bed.no_sleep", "tile.bed.tooFarAway": "block.minecraft.bed.too_far_away",
    "tile.bed.notSafe": "block.minecraft.bed.not_safe", "tile.bed.notValid": "block.minecraft.spawn.not_valid",
    "item.monsterPlacer.name": "legacyconnector.spawn_egg_prefix", "entity.PigZombie.name": "entity.minecraft.zombified_piglin",
    "entity.zombie_pigman.name": "entity.minecraft.zombified_piglin", "entity.PrimedTnt.name": "entity.minecraft.tnt", "entity.tnt.name": "entity.minecraft.tnt",
    "enchantment.sweeping": "enchantment.minecraft.sweeping_edge", "gui.achievements": "gui.advancements", "potion.empty": "effect.none",
    "potion.effects.whenDrank": "potion.whenDrank", "options.music": "soundCategory.music", "options.sound": "options.sounds",
    "stat.playOneMinute": "stat.minecraft.play_time", "stat.leaveGame": "stat.minecraft.leave_game", "stat.diveOneCm": "stat.minecraft.walk_under_water_one_cm",
    "stat.pigOneCm": "stat.minecraft.pig_one_cm", "stat.deaths": "stat.minecraft.deaths", "stat.drop": "stat.minecraft.drop",
    "tile.wood.name": "block.minecraft.oak_planks", "tile.stoneMoss.name": "block.minecraft.mossy_cobblestone", "tile.reeds.name": "block.minecraft.sugar_cane",
    "tile.portal.name": "block.minecraft.nether_portal", "tile.blockLapis.name": "block.minecraft.lapis_block", "tile.trapdoor.name": "block.minecraft.oak_trapdoor",
    "tile.doorWood.name": "block.minecraft.oak_door", "tile.enchantmentTable.name": "block.minecraft.enchanting_table", "tile.crops.name": "block.minecraft.wheat",
    "tile.anvil.slightlyDamaged.name": "block.minecraft.chipped_anvil", "tile.anvil.veryDamaged.name": "block.minecraft.damaged_anvil",
    "tile.daylightDetector.name": "block.minecraft.daylight_detector", "tile.quartzBlock.lines.name": "block.minecraft.quartz_pillar",
    "tile.grassPath.name": "block.minecraft.dirt_path", "tile.redNetherBrick.name": "block.minecraft.red_nether_bricks",
    "tile.pressurePlateWood.name": "block.minecraft.oak_pressure_plate", "tile.weightedPlate_light.name": "block.minecraft.light_weighted_pressure_plate",
    "tile.weightedPlate_heavy.name": "block.minecraft.heavy_weighted_pressure_plate", "tile.doublePlant.grass.name": "block.minecraft.tall_grass",
    "tile.tallgrass.shrub.name": "block.minecraft.dead_bush", "tile.stoneSlab.wood.name": "block.minecraft.petrified_oak_slab",
    "tile.stoneSlab.brick.name": "block.minecraft.brick_slab", "tile.stoneSlab.smoothStoneBrick.name": "block.minecraft.stone_brick_slab",
    "tile.stairsWood.name": "block.minecraft.oak_stairs", "tile.woodSlab.name": "block.minecraft.oak_slab",
    "item.redstone.name": "item.minecraft.redstone", "item.reeds.name": "block.minecraft.sugar_cane", "item.seeds.name": "item.minecraft.wheat_seeds",
    "item.helmetChain.name": "item.minecraft.chainmail_helmet", "item.chestplateChain.name": "item.minecraft.chainmail_chestplate",
    "item.leggingsChain.name": "item.minecraft.chainmail_leggings", "item.bootsChain.name": "item.minecraft.chainmail_boots",
    "item.milk.name": "item.minecraft.milk_bucket", "item.fish.cod.raw.name": "item.minecraft.cod", "item.fish.cod.cooked.name": "item.minecraft.cooked_cod",
    "item.dyePowder.red.name": "item.minecraft.red_dye", "item.dyePowder.green.name": "item.minecraft.green_dye", "item.dyePowder.yellow.name": "item.minecraft.yellow_dye",
    "item.speckledMelon.name": "item.minecraft.glistering_melon_slice", "item.horsearmorgold.name": "item.minecraft.golden_horse_armor",
    "item.doorWood.name": "block.minecraft.oak_door"}
for old, new in {"oak": "oak", "spruce": "spruce", "birch": "birch", "jungle": "jungle", "acacia": "acacia", "big_oak": "dark_oak"}.items():
    MOVED[f"tile.wood.{old}.name"] = f"block.minecraft.{new}_planks"
    MOVED[f"tile.woodSlab.{old}.name"] = f"block.minecraft.{new}_slab"
for old, new in {"Spruce": "spruce", "Birch": "birch", "Jungle": "jungle", "Acacia": "acacia", "DarkOak": "dark_oak"}.items():
    MOVED[f"tile.stairsWood{old}.name"] = f"block.minecraft.{new}_stairs"
for old, new in {"": "stone", ".stone": "stone", ".cobble": "cobblestone", ".brick": "stone_bricks", ".mossybrick": "mossy_stone_bricks",
                 ".crackedbrick": "cracked_stone_bricks", ".chiseledbrick": "chiseled_stone_bricks"}.items():
    MOVED[f"tile.monsterStoneEgg{old}.name"] = f"block.minecraft.infested_{new}"

for key in ("available.title", "folderInfo", "incompatible", "incompatible.confirm.new", "incompatible.confirm.old", "incompatible.confirm.title",
            "incompatible.new", "incompatible.old", "openFolder", "selected.title"):
    MOVED["resourcePack." + key] = "pack." + key

MOVED.update({"entity.Villager.weapon": "entity.minecraft.villager.weaponsmith", "entity.Villager.armor": "entity.minecraft.villager.armorer",
              "entity.Villager.tool": "entity.minecraft.villager.toolsmith"})
for old, new in {"moveSpeed": "swiftness", "moveSlowdown": "slowness", "damageBoost": "strength", "weakness": "weakness", "heal": "healing", "harm": "harming",
                 "jump": "leaping", "regeneration": "regeneration", "fireResistance": "fire_resistance", "waterBreathing": "water_breathing",
                 "invisibility": "invisibility", "nightVision": "night_vision", "poison": "poison"}.items():
    MOVED[f"potion.{old}.postfix"] = f"item.minecraft.potion.effect.{new}"

# this project's words, with the placeholders the old callers fill in
OWN = {
    "commands.generic.exception": "The command failed with an error", "commands.generic.permission": "You are not allowed to use this command",
    "commands.generic.syntax": "The command is not written correctly", "commands.generic.player.notFound": "There is no such player",
    "commands.generic.player.unspecified": "Name the player this command is for", "commands.generic.entity.notFound": "There is no such entity",
    "commands.generic.entity.invalidUuid": "This is not an entity's UUID", "commands.generic.entity.invalidType": "Not an entity type: %s",
    "commands.generic.notFound": "No such command. /help lists the commands", "commands.generic.parameter.invalid": "Not a valid value: %s",
    "commands.generic.num.invalid": "Not a number: %s", "commands.generic.boolean.invalid": "Neither true nor false: %s",
    "commands.generic.num.tooSmall": "%s is too small, the least is %s", "commands.generic.num.tooBig": "%s is too big, the most is %s",
    "commands.generic.double.tooSmall": "%s is too small, the least is %s", "commands.generic.double.tooBig": "%s is too big, the most is %s",
    "commands.generic.usage": "Use: %s", "commands.generic.deprecatedId": "Numeric ids will stop working. Use a name such as %s",
    "commands.give.item.notFound": "There is no item named %s", "commands.give.block.notFound": "There is no block named %s",
    "commands.give.notFound": "There is no item with the id %s", "commands.give.success": "Gave %s x %s to %s", "commands.give.tagError": "The data tag is wrong: %s",
    "commands.summon.usage": "/summon <entity> [x] [y] [z] [data]", "commands.help.header": "Help, page %s of %s (/help <page>)",
    "commands.help.footer": "Press Tab while typing a command to complete it", "commands.enchant.notFound": "There is no enchantment with the id %s",
    "commands.enchant.noItem": "The target holds no item", "commands.enchant.success": "The item was enchanted", "commands.enchant.cantEnchant": "This item cannot take that enchantment",
    "commands.effect.notFound": "There is no effect with the id %s", "commands.locate.failure": "No %s found nearby", "commands.locate.success": "%s is at %s (y?) %s",
    "commands.tp.notSameDimension": "The players are in different dimensions, so nobody was teleported",
    "stat.mineBlock": "%1$s mined", "stat.craftItem": "%1$s crafted", "stat.useItem": "%1$s used", "stat.breakItem": "%1$s worn out",
    "stat.pickup": "%1$s picked up", "stat.entityKills": "Killed %s %s", "stat.entityKilledBy": "%s killed you %s times",
    "stat.entityKills.none": "Never killed %s", "stat.entityKilledBy.none": "Never killed by %s",
    "achievement.get": "Achievement earned!", "achievement.taken": "Earned!", "achievement.unknown": "???", "achievement.requires": "Needs '%1$s'",
    "chat.type.achievement": "%s earned the achievement %s", "chat.type.achievement.taken": "%s lost the achievement %s", "stats.tooltip.type.achievement": "Achievement",
    "multiplayer.status.client_out_of_date": "The server is newer than this game", "multiplayer.status.server_out_of_date": "The server is older than this game",
    "stat.blocksButton": "Blocks", "potion.prefix.grenade": "Splash",
    "tile.log.name": "Wood", "tile.leaves.name": "Leaves", "tile.cloth.name": "Wool", "tile.woolCarpet.name": "Carpet", "tile.bed.name": "Bed", "item.bed.name": "Bed",
    "item.leaves.name": "Leaves", "item.skull.char.name": "Head", "tile.flower1.name": "Flower", "tile.flower2.name": "Flower", "tile.doublePlant.name": "Plant",
    "tile.mushroom.name": "Mushroom", "tile.stainedGlass.name": "Stained Glass", "tile.thinStainedGlass.name": "Stained Glass Pane",
    "tile.clayHardenedStained.name": "Stained Terracotta", "tile.pressurePlate.name": "Pressure Plate", "tile.lockedchest.name": "Locked Chest",
    "itemGroup.materials": "Materials", "itemGroup.misc": "Miscellaneous", "itemGroup.food": "Food", "itemGroup.brewing": "Brewing",
    "itemGroup.decorations": "Decorations", "itemGroup.transportation": "Transportation", "entity.generic.name": "unknown", "key.mouseButton": "Button %1$s",
    "death.fell.accident.water": "%1$s fell out of the water", "title.oldgl1": "This graphics card is old:", "title.oldgl2": "newer versions may not run on it."}
OWN.update({"commands." + key: text for key, text in {  # what the game's commands told (core/commands/OldAnswers)
    "setblock.noChange": "The block there is already as asked",
    "setblock.notFound": "There is no block called %s",
    "setblock.tagError": "The data tag cannot be read: %s",
    "testforblock.usage": "/testforblock <x> <y> <z> <block> [data or state] [data tag]",
    "testforblock.outOfWorld": "That place is not loaded or outside of the world",
    "testforblock.failed.tile": "At %s, %s, %s is %s, not %s",
    "testforblock.failed.data": "The block at %s, %s, %s has the data %s, not %s",
    "testforblock.failed.tileEntity": "The block at %s, %s, %s holds no data",
    "testforblock.failed.nbt": "The block at %s, %s, %s holds other data",
    "testforblock.success": "The block at %s, %s, %s is as asked",
    "setblock.outOfWorld": "That place is not loaded or outside of the world",
    "fill.tooManyBlocks": "%s blocks are too many, the most is %s",
    "fill.outOfWorld": "Not all of that area is loaded and inside of the world",
    "clone.tooManyBlocks": "%s blocks are too many, the most is %s",
    "clone.noOverlap": "The two areas lie over each other",
    "clone.outOfWorld": "Not all of both areas is loaded and inside of the world",
    "summon.outOfWorld": "That place is not loaded or outside of the world",
    "clear.success": "Took from %s this many items: %s",
    "clear.testing": "%s has this many of the items: %s",
    "clear.failure": "%s has none of these items",
    "downfall.success": "The weather was turned",
    "enchant.cantCombine": "%s does not go together with %s",
    "effect.failure.notActive": "%s is not active on %s",
    "weather.clear": "The sky clears up",
    "weather.rain": "It begins to rain",
    "weather.thunder": "A thunderstorm begins",
    "gamerule.norule": "No such game rule: %s",
    "gamerule.success": "The game rule %s is now %s",
    "effect.success": "%s (id %s, level %s) given to %s for %s seconds",
    "effect.success.removed": "%s taken from %s",
    "effect.success.removed.all": "All effects taken from %s",
    "effect.failure.notActive.all": "%s has no effects to take",
    "xp.success": "Gave %s experience to %s",
    "xp.success.levels": "Gave %s levels to %s",
    "xp.success.negative.levels": "Took %s levels from %s",
    "spawnpoint.success": "%s now comes back to life at %s, %s, %s",
    "playsound.success": "The sound %s was played to %s",
    "kill.success": "Killed",
    "time.added": "The time moved on by %s",
    "setblock.usage": "/setblock <x> <y> <z> <block> [data or state] [replace|keep|destroy] [data tag]",
    "fill.usage": "/fill <from x y z> <to x y z> <block> [data or state] [replace|keep|destroy|hollow|outline] [data tag]",
    "clone.usage": "/clone <from x y z> <to x y z> <target x y z> [replace|masked|filtered] [force|move|normal]",
    "give.usage": "/give <player> <item> [amount] [data] [data tag]",
    "clear.usage": "/clear [player] [item] [data] [most] [data tag]",
    "kill.usage": "/kill [player or entity]",
    "tp.usage": "/tp [who] <player> or /tp [who] <x> <y> <z>",
    "teleport.usage": "/teleport <entity> <x> <y> <z> [turn] [tilt]",
    "time.usage": "/time <set|add|query> <value>",
    "weather.usage": "/weather <clear|rain|thunder> [seconds]",
    "gamemode.usage": "/gamemode <mode> [player]",
    "gamerule.usage": "/gamerule <rule> [value]",
    "difficulty.usage": "/difficulty <new difficulty>",
    "enchant.usage": "/enchant <player> <enchantment> [level]",
    "effect.usage": "/effect <player> <effect> [seconds] [level] or /effect <player> clear",
    "xp.usage": "/xp <amount>[L] [player]",
    "spawnpoint.usage": "/spawnpoint [player] [x] [y] [z]",
    "setworldspawn.usage": "/setworldspawn [x] [y] [z]",
    "playsound.usage": "/playsound <sound> <source> <player> [x] [y] [z] [volume] [pitch] [least volume]",
}.items()})

# labels whose key says what they are ("achievement.mineWood" -> "Mine Wood"); messages are not guessed
NAMED = ("achievement", "stat", "options", "itemGroup", "entity", "tile", "item", "selectWorld", "gui", "generator", "attribute", "createWorld", "menu")


def lang(jar, name):
    with zipfile.ZipFile(jar) as z:
        text = z.read(name).decode("utf-8")
    if name.endswith(".json"):
        return json.loads(text)
    return dict(line.split("=", 1) for line in text.splitlines() if "=" in line and not line.startswith("#"))


def named(key):
    parts = key.split(".")
    if key.startswith("potion.") and key.endswith(".postfix"):
        return "Potion of " + words(parts[1])
    if key.startswith("potion.prefix."):
        return words(parts[2])
    if parts[0] not in NAMED or re.search(r"(\.desc|Desc\d*|[Ii]nfo)$", key):
        return None
    if parts[-1] == "name":
        parts = parts[:-1]
    return words(parts[-1])


def words(name):
    text = re.sub(r"([a-z0-9])([A-Z])", r"\1 \2", name).replace("_", " ")
    return text[:1].upper() + text[1:]


def main():
    old7, old12 = lang(sys.argv[1], "assets/minecraft/lang/en_US.lang"), lang(sys.argv[2], "assets/minecraft/lang/en_us.lang")
    modern = lang(sys.argv[3], "assets/minecraft/lang/en_us.json")
    by_text = collections.defaultdict(list)
    for k, v in modern.items():
        by_text[v].append(k)
    rows, none, bad = [], [], [k for k, v in MOVED.items() if v not in modern and not v.startswith("legacyconnector.")]
    for key in sorted(set(old7) | set(old12)):
        if key in modern:
            continue
        target = MOVED.get(key) or ("=" + OWN[key] if key in OWN else None)
        family = key.split(".")[0]
        for text in (old12.get(key), old7.get(key)):
            if target or not text or not text.strip():
                continue
            found = by_text.get(text, [])
            for p in PREFER.get(family, (family + ".",)):
                same = [k for k in found if k.startswith(p)]
                if same:
                    target = min(same, key=lambda k: (k.count("."), len(k), k))
                    break
        if not target and named(key):
            target = "=" + named(key)
        if target:
            rows.append(f"{key}\t{target}")
        else:
            none.append(key)
    OUT.write_text("# written by tools/gen_vanilla_lang_keys.py: vanilla language key of 1.7.10/1.12.2, TAB, modern key or =text\n" + "\n".join(rows) + "\n",
                   encoding="utf-8", newline="\n")
    print(f"{len(rows)} keys, {sum('\t=' in r for r in rows)} with a text; {len(none)} left out: {dict(collections.Counter(k.split('.')[0] for k in none))}")
    if bad:
        sys.exit(f"MOVED names keys 1.21.1 does not have: {bad}")


main()
