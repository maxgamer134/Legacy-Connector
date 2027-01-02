package org.kylebeep.legacyconnector.core;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * User settings, read from {@code config/legacyconnector.properties}. The file is written with its defaults and comments on
 * first start; missing or malformed keys fall back to the defaults. It is a plain properties file (not a NeoForge config)
 * because the resource pack is generated before NeoForge configs are loaded.
 */
public final class LegacyConfig {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Config");
    private static final String FILE = "legacyconnector.properties";
    /** The default of {@code dimensions.replacedNetherAdditions}, for the file and for a file without the line. */
    static final boolean REPLACED_NETHER_ADDITIONS = true;

    private static final String DEFAULTS = """
            # Legacy Connector settings. Delete a line to restore its default.

            # Replace the old stone / netherrack / end stone behind legacy ore textures with a modern block texture.
            oreBackgrounds.enabled = true
            # The vanilla block texture (textures/block/<name>.png) that replaces each old host rock, or "legacy" to keep it.
            # Any block texture works, e.g. deepslate, tuff, andesite, blackstone, basalt_side.
            oreBackgrounds.stone = stone
            oreBackgrounds.netherrack = netherrack
            oreBackgrounds.endStone = end_stone

            # Replace old vanilla art inside legacy mod textures with the modern vanilla textures: exact copies of old block, item
            # and GUI textures, and old backgrounds (smooth stone, cobblestone, planks, ...) that mods painted their art on.
            modernizeTextures = true
            # Rebuild legacy leaf textures that are recolours of the old vanilla leaves (most mod trees) from the modern vanilla
            # leaves, in the mod's colours (fancy and fast variants). Hand-drawn leaves and animated textures stay as they are.
            textures.modernLeaves = true

            # Legacy worlds ended at y=0. When enabled, legacy world generators (ores, caves, ...) run a second time shifted
            # down so that they also fill the modern world below y=0 (legacy y=0 is modern y=-64).
            deepLayer.enabled = true
            # Comma separated class name prefixes of legacy world generators that must not run below y=0.
            deepLayer.excludeGenerators =
            # How the deep layer is generated. shifted (default): each ore generator runs ONE extra full-height pass with legacy y=0 at the
            # world bottom (-64), and the normal pass keeps everything but the ores, so a vein is never cut by a pass boundary. split: the
            # older two-pass scheme (a pass for y>=0, one below it, ores of the shared band chosen per 8x8x8 cell).
            deepLayer.mode = shifted
            # Per-mod overrides, comma separated mod ids or generator class prefixes: these use the other mode than deepLayer.mode.
            deepLayer.splitMods =
            deepLayer.shiftedMods =
            # Shifted mode only: spread the ores of legacy y 0-63 over the whole world (-64..63) instead of moving them all down: each ore vein is
            # kept as a whole either at its own height or moved down to the bottom, and veins that start at or above y=64 stay where they are.
            # false: every ore moves down by 64 (the older behaviour; ores meant for y 64+ then sit 64 lower).
            deepLayer.spread = true
            # How many heights a vein can land at (2-9): 2 = its own height or the bottom of the world, more = evenly spaced heights between (each
            # one is another run of the mod's generator per chunk, which costs generation time; see World-Generation.md).
            deepLayer.spreadSteps = 5
            # Comma separated mod ids (or generator class prefixes) whose ores are not spread: all of them move down by 64, whole. For a mod whose
            # veins are far longer than ten blocks or whose heights you set yourself (Custom Ore Generation always moves this way).
            deepLayer.unspreadMods =

            # What legacy world generators build in place (shrines, towers, huts) is recorded as a modern structure where it is
            # built, so /locate structure <mod>:<name> finds the ones in chunks that have generated.
            structures.locatable = true

            # What old mods build in code (they have no files of their structures) is also written as structure files into the world's data pack
            # old_mod_structures: data/<mod>/structure/<name>.nbt, for structure viewers, structure blocks and /place template.
            structures.files = true

            # true: a background job also builds each of these structures once on throwaway ground, so that it has its file before anyone comes near one.
            # Large buildings make the server wait for that job (long pauses) and take much memory. false: a structure gets its file when it is built.
            structures.previews = false

            # A legacy mod that denies a kind of terrain feature for a chunk (Forge's PopulateChunkEvent.Populate: dungeons, lava lakes, ice, a new chunk's animals;
            # DecorateBiomeEvent.Decorate: trees, flowers, grass, springs, sand and clay disks, ...) stops the game's features of that kind there;
            # such mods mostly make their own instead. false: the game's are made as well.
            worldgen.deniedKinds = true

            # Land a legacy mod shapes itself (cliffs, plateaus) is known before its chunks exist: villages, other structures, maps and distant terrain
            # ask for the height of the ground early. false: they are told the height of the game's own land there. The land itself is the same.
            worldgen.oldLandAhead = true

            # The ground under a legacy biome has the height and the relief the biome had in its own version (a swamp half under water, high hills), passes
            # into the game's land at the border, and the biomes get back the share of the land that modern rivers, shores and slopes take from them.
            # new: in worlds created with this only; a world from before keeps its ground and its biome map. all: in every world; in one from before, new chunks
            # go over from the explored land to the biome's own ground within 7 chunks, steps can remain there, and biomes can end at the edge of the explored land.
            # false: in none. (true is read as all.) Only new chunks change.
            worldgen.oldBiomeGround = new

            # A legacy mod's generators run once the trees and plants of all four chunks they build in stand, as up to 1.12 (the generators look for
            # trees, or for open ground). false: they run at the end of their own chunk's features, when three quarters of that land may still be bare.
            worldgen.latePopulation = true

            # Legacy block subtypes (metadata variants with an item of their own) become blocks of their own, as in the 1.13
            # flattening: the item mod:name_3 places and names the block mod:name_3, so modern mods that use an item's block
            # (display stands, framed and copycat blocks) get the right subtype. false: one block per legacy block, as before
            # (the subtype blocks stay registered, and their blocks in saved worlds turn back into the base block on chunk load).
            blocks.flattenSubtypes = true

            # The game's raw ores (raw iron, gold, copper) count as ores for legacy machines: in the ore dictionary (oreIron, ...) of 1.12.2 and
            # older mods, and in the ore inputs of the recipe files of 1.13.2 to 1.16.5 mods, which take them like the ore block: a pulverizer makes 2 dust of each raw ore, on top of the extra raw ores Fortune drops. false: raw ores only
            # smelt 1:1 in legacy furnaces (deepslate and copper ores count as ores either way).
            oreDictionary.rawOresAsOres = true

            # true: a legacy mod's plant, flower, sapling, leaves, log, planks, food or seed and another mod's (or the game's) of the same
            # kind with the same English name share a tag (legacyconnector:same/<kind>/<name>), and legacy recipes that ask for one of them
            # take any of them. Tools, armor, machines, ores and materials are never joined. false (default): each mod's item stays its own.
            oreDictionary.sameThings = false

            # A legacy recipe and another recipe with the same crafting grid: a fixed order decides what the grid makes (vanilla's recipe first,
            # then the older mod's), one log line names each case, and an item that no grid makes any more is crafted from the item its grid
            # makes now. false: the order is the game's, which is chance, and the other item cannot be crafted.
            recipes.sameGrid = true

            # Recipes of an old mod's NEI page that differ only by one item (the same upgrade for every armor or tool, or from any of several materials) share one page of JEI or
            # EMI, whose item and result change together; looking one item up shows that item's recipe. Only the pages change, not the recipes.
            # false: a page for each.
            recipes.groupPages = true

            # The same thing from different mods counts as one, as packs did with the ore dictionary: a legacy mod's plant, flower, sapling,
            # leaves, log, planks, food or seed and another mod's (or vanilla's) with the same English name share a tag
            # (legacyconnector:same/<kind>/<name>), and legacy recipes take any of them. Tools, armor, machines, ores and materials are never
            # joined (no progression changes). false: each mod's item stays its own.

            # Texture style. modern: legacy mods' copies of old vanilla art become the modern textures (modernizeTextures, oreBackgrounds,
            # textures.modernLeaves). legacy: the reverse, legacy textures keep their old art and modern mods' ores get Programmer Art's
            # stone behind them. auto (default): legacy while the Programmer Art resource pack is on, modern otherwise.
            textures.style = auto

            # Legacy emulation mode: vanilla 1.21 features that 1.7.10 and 1.12.2 did not have, turned back for every mod (keyed on the c: tags
            # and the game's own world generation, so modern mods' ores follow too). Off by default; each switch below needs it on. New chunks
            # only; restart after a change.
            legacyEmulation.enabled = false
            # Ores (c:ores) drop themselves instead of raw materials, and smelt like their raw material did; ore veins have no raw ore blocks.
            legacyEmulation.noRawOres = true
            # World generation makes stone instead of deepslate, and stone-layer ores instead of deepslate ores (an ore without a stone version
            # keeps its deepslate ore). Structures such as ancient cities keep their deepslate.
            legacyEmulation.noDeepslate = true
            # No tuff blobs or tuff in ore veins (trial chambers keep theirs).
            legacyEmulation.noTuff = true
            # No vanilla copper: no copper ores or veins, recipes that make or use the game's copper items, copper in loot or the creative tabs.
            # Mods' own copper stays.
            legacyEmulation.noCopper = true

            # A mod that replaced the End's world provider (an End overhaul) generates the End: the central area is the mod's own,
            # the game's outer islands and end cities stay, and the vanilla dragon fight is off. false: the game's End.
            dimensions.replacedEnd = true

            # A mod that replaced the Nether's world provider and brings a chunk generator makes the Nether: chunks that exist stay as they are,
            # new ones are the mod's (with a hard border between the two in a world that is already explored). The modern Nether biomes cannot stand beside the
            # mod's own. false: the game's Nether, with its biomes.
            dimensions.replacedNether = true

            # New land of such a Nether also gets what the mod's version of the game did not have yet: ancient debris, blackstone, nether gold ore, bastions,
            # ruined portals, its newer mobs (piglins, striders), and the ores, structures and mobs that modern mods add to the Nether. false: only what the mod's generator and the
            # generators of old mods make. The blocks of land that exists stay as they are; the mobs come in all land the mod's generator made, also in what
            # it made earlier. Land of a 1.12.2 mod that has the game's own Nether biome keeps that biome's mobs of today (piglins, striders) either way.
            dimensions.replacedNetherAdditions =\s""" + REPLACED_NETHER_ADDITIONS + """


            # The climate a mod of 1.12.2 or older writes into a vanilla biome (a mod that makes the forests snowy: temperature, rainfall, setEnableSnow) is applied to the
            # game's biome (grass colour, snow and ice follow). Only biomes a mod changed are touched. false: vanilla biomes keep the game's climate.
            legacy.biomeClimate = true

            # Legacy mod dimensions have weather of their own (their own rain and thunder cycle, saved with the dimension; /weather run
            # there sets it). false: they rain when the overworld does, as secondary dimensions do in vanilla.
            dimensions.ownWeather = true

            # true (default): worn 1.7.10 armor pieces reduce damage by their own rule, as Forge 1.7.10 did (a flat 4% per armor point, up to all of
            # it, limited by the pieces' durability; 1.8.9 armor by the same 4% rule), and only the other armor goes through the current formula (capped at 30 points, weaker
            # against big hits). Mods balanced for 1.7.10 armor (a boss hitting for 350 against 42 armor points) need it. false: all armor
            # uses the current formula.
            combat.legacyArmor = true

            # true (default): a vanilla brewing stand brews without blaze powder what a mod from before 1.9 put into it by its machine, pipe or
            # code, as it did then. Filling by hand, by hoppers and by newer mods needs fuel.
            brewing.legacyMachines = true

            # How legacy swords and tools (1.7.10 and older mods) fight. true (default): they follow the current game's combat, fitted the
            # way 1.9 fitted vanilla's: an attack cooldown with the recharge bar (sword 1.6 attacks per second and 1 less damage, pickaxe 1.2,
            # axe and shovel 1.0) and the sword's sweep attack. false: the old game's combat, see combat.legacyAttacks below.
            # It also decides whether drawing a mod's bow narrows the view as the game's bow does, for mods of 1.11.2 and older that do not do it
            # themselves (their game did it for its own bow only; false: no change of the view).
            items.modernCombat = true

            # Only read while items.modernCombat = false. true (default): legacy weapons (swords, tools and any other item that deals damage,
            # from 1.7.10 and older mods) hit as they did in the old game: full damage on every click, no attack cooldown or recharge bar, no
            # sweep attack (the victim's own 10 tick invulnerability after a hit still limits the hit rate, as it did). Vanilla and modern
            # items keep the current rules either way. false: legacy weapons swing at the bare hand's speed with the current recharge.
            combat.legacyAttacks = true

            # Names of legacy mod dimensions, comma separated modid:dimensionId:name entries: lotr:100:middle_earth makes LOTR's dimension 100
            # the dimension lotr:middle_earth. Dimensions without a name are legacyconnector:dim/<id>. "default" stands for the built-in names
            # of popular mods (their default ids); "none" names nothing. The older key legacyconnector:dim_<id> keeps working everywhere
            # (commands, existing worlds). Client and server need the same setting.
            dimensions.names = default

            # Fixed numbers of modern dimensions for 1.12.2 mods, which know dimensions by number only: comma separated modid:dimension=number
            # entries, e.g. "othermod:mars=201". For mods whose own files name a dimension by number (a planet list). Dimensions not listed get a free
            # number that the world remembers. A number a 1.12.2 mod registers for a dimension of its own stays that mod's (see the log).
            # Client and server need the same setting.
            dimensions.modernNumbers =

            # Names of legacy mod biomes (biomes.names) and blocks/items (blocks.names), the same way: comma separated
            # modid:legacyIdOrName:name entries rename one mod's biome or block (and its item) to <mod namespace>:<name>; "default" stands
            # for the shipped mapping lists (legacyconnector/names/*.tsv, docs/wiki/Name-Mappings.md), "none" uses the mods' own names.
            # The names used before stay aliases, so existing worlds keep their biomes, blocks and items. Client and server need the same setting.
            # Every server start writes the names in force (all kinds, with their legacy ids) to config/legacyconnector/names.txt.
            biomes.names = default
            blocks.names = default
            # Status effects of legacy potions (<mod>:legacy_potion_<id> without a name): modid:potionId:name entries.
            effects.names = default
            # Enchantments of mods for 1.12.2 and older: modid:formerPath:name entries. Without one an enchantment is named after its English name in
            # the mod's jar, else after its translation key; "none" keeps the ids earlier versions gave. The other ids stay aliases.
            enchantments.names = default

            # Modern terrain for legacy mod dimensions: the terrain is built from the game's modern noise, driven by each legacy biome's
            # heights and surface blocks, with heights blended smoothly across biome borders and chunks generated in parallel. The
            # mod's biome layout, decoration, structures and world generators stay as they are. Existing chunks keep their old terrain.
            # false (default): every dimension keeps its mod's own terrain. eligible: dimensions whose generator follows the standard
            # height-noise algorithm (checked at startup); map-driven or hand-shaped ones keep their own terrain. true: every mod
            # dimension, also map-driven or hand-shaped ones, which then lose their own shape. The log line "modern terrain" gives each
            # dimension's verdict.
            worldgen.modernDimensionTerrain = false
            # Per-dimension overrides, comma separated legacy dimension ids: "7=off" keeps that dimension's own terrain, "7" or "7=on"
            # turns it on when the dimension's generator qualifies, "7=force" also when not.
            worldgen.modernDimensionTerrain.dimensions =
            # Extra relief for legacy mod dimensions that keep their own terrain: the mod's terrain rises and falls by up to N blocks over
            # smooth hills, before its decoration runs (water fills back to the water line). default: the built-in table
            # (legacyconnector/dimension-relief.tsv); otherwise comma separated "<dimension id>=<blocks>" entries that replace it,
            # 0 turns one off; empty (the default): no extra relief. New chunks only.
            worldgen.dimensionRelief =

            # Library bridges replace an outdated legacy library by its modern equivalent when that mod is installed.
            # Set one to false to load the legacy library itself instead (read by the loader at startup).
            bridges.baubles.enabled = true
            bridges.waila.enabled = true
            bridges.nei.enabled = true
            bridges.cofhEnergy.enabled = true
            bridges.patchouli.enabled = true

            # Runtime diagnostics ledgers (counters and first-occurrence records written to logs/legacyconnector-degraded.txt and the bug
            # report bundle; near-zero cost; see docs/wiki/Diagnostics.md). diag.ledgers = false turns all off; a single ledger
            # (diag.swallowed, diag.census, diag.worldgen, diag.render, diag.gaps) set to true or false overrides it.
            diag.ledgers = true

            # Performance. perf.* switches of Legacy Connector's own work are on by default (they change nothing but its speed);
            # see docs/wiki/Performance.md.
            # The generated legacy data and asset packs are not built when the game only reads their metadata (once per pack scan).
            perf.lazyPackMetadata = true
            # The vanilla biome templates and biome tags that legacy biomes are generated from are read from the game's jars once per
            # session instead of on every data pack build.
            perf.biomeJarCache = true
            # The diagnostic sample of legacy biomes around spawn ("Biome sample around spawn" in the log) runs in the background
            # instead of on the server thread while the player joins.
            perf.asyncBiomeSample = true

            # Scales the land legacy mod biomes take in the overworld (1.0 is about their 1.7.10 share, 0.5 half as much, 0 none).
            legacyBiomeFrequency = 1.0

            # Legacy mods (Minecraft 1.4.7 to 1.12.2 and Forge 1.20.1 jars) found directly in mods/ are moved into mods/<version>/ on
            # launch (read by the loader at startup).
            legacy.autoSortMods = true
            # A 1.7.10 or 1.12.2 mod may unload the Nether and the End, as it could in those versions; they load again when somebody goes there.
            # WARNING: a mod may then also DELETE EVERYTHING that is saved in that dimension, buildings of players and content of other mods
            # included, when its original did so (e.g. a ritual that resets the End). Such chunks are gone for good. false: both dimensions stay
            # loaded, and no legacy mod can delete them that way.
            legacy.unloadGameDimensions = true
            # A 1.7.10 or 1.12.2 mod that reads or changes blocks of a chunk in the events of that chunk's unload gets the chunk that goes. Off: the server
            # reads the chunk from its file again for some of these calls, and that older copy can later be saved over the newer one.
            legacy.unloadEventChunk = true
            # Which of Legacy Connector's own lines the console shows: all, warnings (and errors), errors, or none. Of lines that repeat it shows
            # 20 of a kind a minute. The log file always has all of them, and what mods and the game print is not touched.
            log.console = all
            # Forge 1.20.1 mods are remapped in place and loaded as NeoForge mods (alpha; read by the loader at startup).
            experimental.forge1201 = true
            # Minecraft 1.2.5 mods (mods/1.2.5/; ModLoader and early Forge, translated to the 1.4.7 layer; alpha). false leaves such jars alone
            # (read by the loader at startup; the older key experimental.minecraft125 is still read when this one is absent).
            versions.minecraft125 = true
            # Minecraft 1.3.2 mods (mods/1.3.2/; ModLoader and Forge 4, translated to the 1.4.7 layer; alpha). false leaves such jars alone
            # (read by the loader at startup).
            versions.minecraft132 = true
            # Game textures that a mod of Minecraft 1.5.2 or older brings under the game's own names (mob/pig.png, tiles of terrain.png) replace them,
            # as they did when the mod was copied into the game. Resource packs still go above (read by the loader at startup).
            assets.oldTextureReplacements = true
            # Minecraft 1.1 mods (mods/1.1/) and 1.0 mods (mods/1.0/; ModLoader and early Forge, renamed to 1.4.7 like 1.2.5; alpha). false leaves such jars alone (read by the loader at startup).
            versions.minecraft11 = true
            versions.minecraft10 = true
            # Minecraft 1.11.2 mods (mods/1.11.2/; translated as 1.12.2 with the 1.11.2 names and signatures; alpha). false runs such jars as plain
            # 1.12.2 (read by the loader at startup).
            versions.minecraft1112 = true
            # Minecraft 1.10.2 mods (mods/1.10.2/; translated as 1.12.2 with the 1.11.2 and 1.10.2 names, signatures and null-as-empty ItemStack rules; alpha). false
            # runs such jars as plain 1.12.2 (read by the loader at startup).
            versions.minecraft1102 = true
            # Minecraft 1.9.4 mods (mods/1.9.4/; 1.9, 1.9.2 and 1.9.4; translated as 1.12.2 with the 1.9.4 names and signatures; alpha). false runs such
            # jars as plain 1.12.2 (read by the loader at startup).
            versions.minecraft194 = true
            # Minecraft 1.8.9 mods (mods/1.8.9/; 1.8 and 1.8.8 too; translated as 1.12.2 through the forward tables 1.8.9 to 1.12.2; alpha). false runs such jars as plain
            # 1.12.2 (read by the loader at startup).
            versions.minecraft189 = true
            # Forge and NeoForge mods of Minecraft 1.20.2 to 1.20.6 (mods/1.20.2/ ... mods/1.20.6/; translated in place with the changes made after their
            # release; alpha). false leaves the mods of that release alone (read by the loader at startup; needs experimental.forge1201).
            versions.minecraft1202 = true
            versions.minecraft1203 = true
            versions.minecraft1204 = true
            versions.minecraft1205 = true
            versions.minecraft1206 = true
            # Minecraft 1.19.2 Forge mods (mods/1.19.2/; translated in place with the 1.19.2 to 1.20.1 tables, then as Forge 1.20.1 mods; alpha). false
            # translates such jars as if they were 1.20.1 jars, as before (read by the loader at startup; needs experimental.forge1201).
            versions.minecraft1192 = true
            # Minecraft 1.18.2 Forge mods (mods/1.18.2/; translated in place with the 1.18.2 to 1.19.2 and 1.19.2 to 1.20.1 tables, then as Forge
            # 1.20.1 mods; alpha). false translates such jars as if they were 1.20.1 jars (read by the loader at startup; needs experimental.forge1201).
            versions.minecraft1182 = true
            # Minecraft 1.17.1 Forge mods (mods/1.17.1/; translated in place with the 1.17.1 to 1.18.2 tables, then as Forge 1.18.2 mods;
            # alpha). false translates such jars as if they were 1.18.2 jars (read by the loader at startup; needs experimental.forge1201).
            versions.minecraft1171 = true
            # Minecraft 1.16.5 Forge mods (mods/1.16.5/; MCP names renamed to Mojang's, translated in place with the 1.16.5 to 1.17.1 tables, then
            # as Forge 1.17.1 mods; alpha). false leaves such jars alone (read by the loader at startup; needs experimental.forge1201).
            versions.minecraft1165 = true
            # Minecraft 1.15.2 Forge mods (mods/1.15.2/; MCP names renamed to Mojang's, translated in place with the 1.15.2 to 1.16.5 tables, then
            # as Forge 1.16.5 mods; alpha). false hands such jars to the 1.16.5 rule (read by the loader at startup; needs experimental.forge1201).
            versions.minecraft1152 = true
            # Minecraft 1.14.4 Forge mods (mods/1.14.4/; MCP names renamed to Mojang's, translated in place with the 1.14.4 to 1.15.2 tables, then
            # as Forge 1.15.2 mods; alpha). false hands such jars to the 1.16.5 rule (read by the loader at startup; needs experimental.forge1201).
            versions.minecraft1144 = true
            # Minecraft 1.13.2 Forge mods (mods/1.13.2/; MCP names renamed to Mojang's 1.14.4 names, translated in place with the 1.13.2 to 1.14.4 tables,
            # then as Forge 1.14.4 mods; first tables only, most mods do not load yet). false hands such jars to the later versions' rules (read by the
            # loader at startup; needs experimental.forge1201).
            versions.minecraft1132 = true
            # Fabric mods of Minecraft 1.20.1 (mods/fabric-1.20.1/; Fabric 1.20.1 jars in mods/ are moved there): translated for 1.21.1 and handed to Sinytra
            # Connector. On by default; needs Sinytra Connector and Forgified Fabric API in mods/. Experimental (read by the loader at startup).
            versions.fabric1201 = true
            # Fabric mods of Minecraft 1.19.2, 1.19.1 and 1.19 (mods/fabric-1.19.2/; such jars in mods/ are moved there), the same way.
            # On by default; needs Sinytra Connector and Forgified Fabric API. Experimental, few mods tried (read by the loader at startup).
            versions.fabric1192 = true
            # Fabric mods of Minecraft 1.18.2, 1.18.1 and 1.18 (mods/fabric-1.18.2/; such jars in mods/ are moved there), the same way.
            # On by default; needs Sinytra Connector and Forgified Fabric API. Experimental, few mods tried (read by the loader at startup).
            versions.fabric1182 = true
            # Fabric mods of Minecraft 1.16.5 to 1.16.2 (mods/fabric-1.16.5/; 1.16 jars in mods/ that do not admit 1.21.1 are moved there), the same way.
            # On by default; needs Sinytra Connector and Forgified Fabric API. Experimental, few mods tried (read by the loader at startup).
            versions.fabric1165 = true
            # A Fabric mod that ended a start of the game (Connector stops the whole game for one mod) is left out of the next one (of every Fabric version, despite the name), unless it has worked
            # in this game folder before (.legacyconnector/fabric-failed.tsv; read by the loader at startup).
            versions.fabric1201.leaveOutFailed = true
            # A reference to a missing Minecraft 1.21.1 class, method or field no longer keeps a Forge 1.20.1 mod from loading; the
            # stand-in throws only when it runs (read by the loader at startup).
            experimental.forge1201.softlink = true
            # A legacy library that clashes with a native 1.21.1 jar (Citadel) or another legacy version's copy runs next to it as an isolated
            # unit (own mod id, relocated packages) instead of being skipped. experimental.forge1201.sideBySideLibraries is an alias.
            # Per-library overrides: experimental.sideBySideLibraries.include / .exclude = comma separated mod ids (read by the loader at startup).
            experimental.sideBySideLibraries = true
            # A 1.12.2 mod whose mod id a native 1.21.1 mod of the pack also holds (the same mod, ported) is not run and serves its 1.12.2 add-ons
            # as the native mod's API library from where it is, answered with the native mod's content (native bridging; Twilight Forest has an
            # adapter). false runs both copies and only reports the clash. The jar is not moved (read by the loader at startup).
            experimental.nativeApiLibraries = true

            # Pack maker switches, read by the loader at startup.
            # Legacy mods to leave out entirely (their legacy ids, comma separated; the whole jar is skipped when all its mods are listed).
            # mods.skip = examplemod, othermod
            # Mods that only bring features of newer Minecraft versions to an old one are not loaded when Minecraft 1.21.1 has all of those features
            # (the game's own versions are used). true loads them all, a comma separated list of legacy ids only those.
            mods.loadBackports = false
            # Et Futurum Requiem brings content of its own (deepslate and raw ores of other mods' metals, metal shulker boxes) beside copies of what
            # Minecraft 1.21.1 has. true: it loads and the copies are off, the game's own blocks, items, mobs and rules are used. ONE WAY for a saved
            # world: copies placed or stored in it become the game's when their chunk or player loads, and setting this to false later does not turn
            # them back (the world still opens). false: both exist. A comma separated list of the mod's own switches (enableConcrete, enableBees) keeps
            # only those on. Client and server need the same value. The mod's config files are not changed.
            mods.disableBackportCopies = true
            # Treat a dependency on one legacy id as satisfied by another (ordering and the generated mod metadata), e.g. when a mod was
            # renamed or a library is provided under another id. One line per id.
            # mods.alias.oldid = newid

            # Energy conversion for legacy tiles and items exposed as NeoForge energy (FE). RF is 1:1 with FE.
            # FE per IC2 EU (IC2 machines accept energy from modern cables at this rate).
            energy.fePerEu = 4
            # FE per BuildCraft MJ (BuildCraft's own rule: 1 MJ = 10 RF).
            energy.fePerMj = 10
            # Per direction (each defaults to the single key above; 0 turns that direction off). "in" = FE received by a legacy tile
            # or item (modern cables/generators powering legacy machines), "out" = FE extracted from one (legacy generators feeding
            # modern cables). Stored/capacity readouts keep using the single key.
            # energy.fePerEu.in = 4
            # energy.fePerEu.out = 4
            # energy.fePerMj.in = 10
            # energy.fePerMj.out = 10

            # Memory optimizations (see the Performance page of the wiki). Each can be switched off on its own.
            # Release the legacy views of unloaded levels and stopped servers (old client levels after a dimension change).
            perf.releaseUnloadedLevels = true
            # Release the legacy views of players that died or left (after two sweeps, so a respawn in progress keeps its view).
            perf.sweepRemovedPlayers = true
            # Release cached legacy views of closed connections and 1.12.2 views of the game's block entities that were removed or unloaded.
            perf.sweepDeadViews = true
            # 1.12.2 mods can read and change blocks below y=0 (down to the modern world bottom): a quarry mines the deepslate layers. Off: 1.12's world floor at y=0
            # (a mod that indexes chunk sections with y>>4 then never sees a negative y).
            legacy.deepWorld1122 = true
            # Java deserialization (ObjectInputStream) in hosted legacy mods may only read the JDK's value types, the mod's own classes and its
            # dependencies' (a crafted stream naming another class can run code while it is read; old mods read such data from the network).
            # enforce: refuse the rest (one warning per class); log: allow everything but report what would be refused; off: no filter.
            legacy.deserializationFilter = enforce
            # The loader drops its translation tables after mod discovery (read by the loader at startup).
            perf.releaseLoaderData = true
            # One loading warning listing translated mods with unresolved references or heavy stub use, shown once per set of mods.
            warnings.riskyMods = true
            # One loading warning naming the files of the mods folders that were not loaded, each with the reason.
            warnings.refusedFiles = true
            # A message to the operator (console, and chat on joining) when a mod needs a library whose installed 1.21.1 build lacks much of what the mod
            # uses: which mod, which library and which version to install. Shown once per change of the mods concerned.
            warnings.nativeLibraries = true
            # Tick performance of the legacy layer. Each switch turns one optimization off (false) if it ever misbehaves;
            # all of them are on by default because they keep 1.7.10/1.12.2 behaviour. See the Performance wiki page.
            # Legacy tile entities that never tick (1.7.10 canUpdate() false or no updateEntity, 1.12.2 not ITickable) get no ticker.
            perf.staticTileEntities = true
            # The legacy block (and vanilla metadata) of a modern block state is remembered on the block and the state.
            perf.blockLookupCache = true
            # The legacy item of a modern item (every legacy view of a vanilla or modern-mod stack) is remembered on the item.
            perf.itemLookupCache = true
            # The legacy world view of a level is remembered on the level.
            perf.worldViewCache = true
            # The legacy entity view of a modern entity is remembered on the entity.
            perf.entityViewCache = true
            # Legacy block reads (getBlock, getBlockMetadata) reuse one position object per thread instead of allocating one.
            perf.reuseBlockPos = true
            # The block and biome reads of one 1.7.10 world generator run share its region, height shift and chunks instead of looking them up again.
            perf.generationReads = true
            # "Does this legacy entity class override hook X" answers are cached per class without allocating per call.
            perf.hookOverrideCache = true
            # Some 1.7.10 and 1.12.2 mods count how long an overlay, a title or an animation lasts in drawn frames. true (default): such a time gets at
            # most 60 steps a second, so it lasts as long on a 144 Hz display as at 60 frames a second, and what moves by a fixed fraction in each frame
            # moves by the time that passed. At 60 frames a second and fewer nothing changes. false: a step in each frame, as in the old game.
            render.steadyFrameCounters = true
            # Client performance switches (see the Performance page of the wiki). Each can be turned off on its own.
            # Plain rectangles a 1.7.10 screen draws one after the other (a map painted cell by cell) go to the graphics card together.
            perf.screenRectangles = true
            # Legacy particles drawn by the built-in particle classes are skipped outside the view (they look the same).
            perf.cullLegacyParticles = true
            # The same for particles that mods draw themselves (beams can reach into the view from outside: off by default).
            perf.cullModParticles = false
            # Legacy code reads the vanilla particle setting (All / Decreased / Minimal) as 1.7.10's particleSetting.
            perf.particleSetting = true
            # Metadata values of a legacy block whose models are identical share one model (baked once, not per value).
            perf.shareBlockModels = true
            # Legacy items with identical item models keep one baked model (skipped with ModernFix, which bakes on demand).
            perf.shareItemModels = true
            # Generated resource and data pack files are kept on disk (.legacyconnector/pack-spill) once read, not in memory.
            perf.packSpill = true
            # A legacy mod texture location remembers the modern one it binds (no new location per bind and frame).
            perf.cacheTextureLocations = true
            # Common tags for legacy content, derived from what the legacy objects say: c:bosses (and the capture and teleport exclusions) for
            # bosses, minecraft:undead / arthropod / aquatic for mobs of those kinds, c:foods and its kinds, c:tools/*, c:buckets, c:gaseous,
            # c:milk, c:honey, c:experience. Data only; false leaves the legacy items, mobs and fluids out of these tags.
            tags.common.enabled = true
            # Legacy commands and 1.12.2 permission nodes are NeoForge permission nodes (a permission mod such as LuckPerms or FTB Ranks can grant or
            # deny them; without one the answer is the legacy check). Commands registered after the server started become nodes from the next start.
            permissions.native.enabled = true
            # Better Combat data for legacy swords, axes and pickaxes (weapon_attributes files naming Better Combat's presets; inert without it).
            compat.betterCombatWeapons = true
            # Automatically quarantine translated 1.16.5-1.20.1 mods that fail during loading into .legacyconnector/quarantine.tsv so the next launch skips them.
            # Off by default; set to true to skip broken mods automatically on subsequent launches.
            quarantine.enabled = false
            """;
    private static volatile Properties values;
    /** {@link #deepWorld1122}, which every block 1.12.2 code reads asks for; null until read, and again after a change. */
    private static volatile Boolean deepWorld1122;
    private static volatile long modAliasRevision;

    /** Changes whenever a live config edit changes a mod dependency alias. */
    static long modAliasRevision() {
        return modAliasRevision;
    }

    private LegacyConfig() {}

    /** One setting of the file for the in-game editor: its key, default and the comment text above it in the template. */
    public record Entry(String key, String defaultValue, String description) {
        public boolean isBoolean() {
            return defaultValue.equals("true") || defaultValue.equals("false");
        }
    }

    /** The settings the template defines (uncommented {@code key = value} lines, with the comment block above each). */
    public static List<Entry> entries() {
        List<Entry> out = new ArrayList<>();
        StringBuilder comment = new StringBuilder();
        for (String line : DEFAULTS.split("\n")) {
            String t = line.strip();
            if (t.isEmpty()) {
                comment.setLength(0);
            } else if (t.startsWith("#")) {
                String text = t.substring(1).strip();
                // "# key = value" example lines are not settings
                if (!text.matches("[A-Za-z0-9_.]+ = .*")) comment.append(comment.length() == 0 ? "" : " ").append(text);
            } else {
                int eq = t.indexOf('=');
                if (eq > 0) {
                    out.add(new Entry(t.substring(0, eq).strip(), t.substring(eq + 1).strip(), comment.toString()));
                    comment.setLength(0);
                }
            }
        }
        return out;
    }

    /** The current value of a setting (the file's, else the given default). */
    public static String currentValue(String key, String defaultValue) {
        return string(key, defaultValue);
    }

    /**
     * Writes settings to the file (replacing the key's line, else appending it) and updates the values read from now on. Many are
     * read once at startup, so the editor tells the player to restart.
     */
    public static synchronized void save(java.util.Map<String, String> changes) throws IOException {
        Path file = FMLPaths.CONFIGDIR.get().resolve(FILE);
        List<String> lines = Files.exists(file) ? new ArrayList<>(Files.readAllLines(file)) : new ArrayList<>(List.of(DEFAULTS.split("\n")));
        for (var change : changes.entrySet()) {
            String key = change.getKey();
            boolean done = false;
            for (int i = 0; i < lines.size(); i++) {
                String t = lines.get(i).strip();
                if (!t.startsWith("#") && t.startsWith(key) && t.substring(key.length()).strip().startsWith("=")) {
                    lines.set(i, key + " = " + change.getValue());
                    done = true;
                    break;
                }
            }
            if (!done) lines.add(key + " = " + change.getValue());
            Object previous = values().setProperty(key, change.getValue());
            deepWorld1122 = null;
            if (key.startsWith("mods.alias.") && !java.util.Objects.equals(previous, change.getValue())) modAliasRevision++;
        }
        Files.write(file, lines);
    }

    private static Properties values() {
        Properties read = values;
        return read != null ? read : read();
    }

    private static synchronized Properties read() {
        if (values != null) return values;
        Properties p = new Properties();
        try {
            Path file = FMLPaths.CONFIGDIR.get().resolve(FILE);
            if (Files.exists(file)) {
                try (Reader r = Files.newBufferedReader(file)) {
                    p.load(r);
                }
            } else {
                Files.writeString(file, DEFAULTS);
            }
        } catch (IOException | RuntimeException e) {
            LOG.warn("Could not read {}; using the defaults: {}", FILE, e.toString());
        }
        return values = p;
    }

    private static String string(String key, String fallback) {
        String v = values().getProperty(key);
        return v == null || v.isBlank() ? fallback : v.trim();
    }

    /** {@code diag.<ledger>} (on; {@code diag.ledgers = false} switches every diagnostics ledger off): see {@code Degraded.Ledger}. */
    public static boolean diagLedger(String name) {
        return bool("diag." + name, bool("diag.ledgers", true));
    }

    /** {@code legacy.deepWorld1122} (on): 1.12.2 code can access blocks below y=0 (see World.isOutsideBuildHeight). */
    public static boolean deepWorld1122() {
        Boolean known = deepWorld1122;
        if (known == null) deepWorld1122 = known = bool("legacy.deepWorld1122", true);
        return known;
    }

    /** {@code permissions.native.enabled} (on): legacy commands and 1.12.2 permission nodes are NeoForge permission nodes (LuckPerms, FTB Ranks). */
    public static boolean nativePermissions() {
        return bool("permissions.native.enabled", true);
    }

    /**
     * {@code scripts.kubejs} (on): with KubeJS installed, legacy ZenScript files ({@code legacy-scripts/1.7.10}, {@code 1.12.2}) are translated
     * to KubeJS server scripts and run by KubeJS (compat/kubejs), instead of being read as recipe data by core/scripts/LegacyScripts.
     */
    public static boolean kubeJsScripts() {
        return bool("scripts.kubejs", true);
    }

    /** {@code tags.common.enabled} (on): common and vanilla category tags for legacy bosses, mobs, foods, tools, buckets and fluids. */
    public static boolean commonTags() {
        return bool("tags.common.enabled", true);
    }

    private static boolean bool(String key, boolean fallback) {
        String v = string(key, null);
        if (v == null) return fallback;
        if (v.equalsIgnoreCase("true")) return true;
        if (v.equalsIgnoreCase("false")) return false;
        LOG.warn("{}: '{}' is not true or false; using {}", key, v, fallback);
        return fallback;
    }

    /**
     * {@code compat.<name>}: a switch of one mod's compatibility code (code under a {@code compat/} package reads its own key, so the mod's
     * name stays out of the core). Documented in docs/wiki/Configuration.md.
     */
    public static boolean compat(String name, boolean fallback) {
        return bool("compat." + name, fallback);
    }

    /** {@code bridges.<name>.enabled}: whether a library bridge (see {@code LibraryBridges} in the loader) is switched on; default true. */
    public static boolean bridgeEnabled(String name) {
        return bool("bridges." + name + ".enabled", true);
    }

    private static int positiveInt(String key, int fallback) {
        String v = string(key, null);
        if (v == null) return fallback;
        try {
            int n = Integer.parseInt(v);
            if (n > 0) return n;
        } catch (NumberFormatException e) {
            // reported below
        }
        LOG.warn("{}: '{}' is not a positive whole number; using {}", key, v, fallback);
        return fallback;
    }

    /**
     * {@code perf.<name>}: one tick-performance optimization (see {@code core.perf.Perf}, which reads these once). Unknown or
     * malformed values keep the default.
     */
    public static boolean perf(String name, boolean fallback) {
        return bool("perf." + name, fallback);
    }

    /** {@code mods.alias.<id> = <other id>}: a legacy dependency on the first id is satisfied by the second (the id itself when none). */
    public static String modAlias(String legacyId) {
        String other = string("mods.alias." + legacyId.toLowerCase(java.util.Locale.ROOT), null);
        return other != null ? other : legacyId;
    }

    /** FE per IC2 EU for the energy capability of IC2 tiles and items. */
    public static int fePerEu() {
        return positiveInt("energy.fePerEu", 4);
    }

    /** FE per BuildCraft MJ for the energy capability of BuildCraft power receptors. */
    public static int fePerMj() {
        return positiveInt("energy.fePerMj", 10);
    }

    /** FE per EU for FE received by a legacy IC2 tile or item (modern -> legacy); 0 = off. Defaults to {@link #fePerEu()}. */
    public static int fePerEuIn() {
        return nonNegativeInt("energy.fePerEu.in", fePerEu());
    }

    /** FE per EU for FE extracted from a legacy IC2 tile or item (legacy -> modern); 0 = off. Defaults to {@link #fePerEu()}. */
    public static int fePerEuOut() {
        return nonNegativeInt("energy.fePerEu.out", fePerEu());
    }

    /** FE per MJ for FE received by a BuildCraft power receptor; 0 = off. Defaults to {@link #fePerMj()}. */
    public static int fePerMjIn() {
        return nonNegativeInt("energy.fePerMj.in", fePerMj());
    }

    /** FE per MJ for FE extracted from a BuildCraft tile; 0 = off. Defaults to {@link #fePerMj()}. */
    public static int fePerMjOut() {
        return nonNegativeInt("energy.fePerMj.out", fePerMj());
    }

    private static int nonNegativeInt(String key, int fallback) {
        String v = string(key, null);
        if (v == null) return fallback;
        try {
            int n = Integer.parseInt(v.trim());
            if (n >= 0) return n;
        } catch (NumberFormatException e) {
            // reported below
        }
        LOG.warn("{}: '{}' is not a whole number of 0 or more; using {}", key, v, fallback);
        return fallback;
    }

    public static boolean modernizeTexturesEnabled() {
        return bool("modernizeTextures", true) && !org.kylebeep.legacyconnector.core.pack.TextureStyle.old();
    }

    /** Whether legacy leaf textures that recolour the old vanilla leaves are rebuilt in the modern leaf pattern. */
    public static boolean modernLeavesEnabled() {
        return bool("textures.modernLeaves", true) && !org.kylebeep.legacyconnector.core.pack.TextureStyle.old();
    }

    public static boolean oreBackgroundsEnabled() {
        return bool("oreBackgrounds.enabled", true) && !org.kylebeep.legacyconnector.core.pack.TextureStyle.old();
    }

    /** Vanilla block texture name (no folder or extension) replacing the given legacy host, or null to keep the old rock. */
    public static String oreBackground(String key, String fallback) {
        String v = string("oreBackgrounds." + key, fallback).toLowerCase(Locale.ROOT);
        if (v.equals("legacy")) return null;
        if (!v.matches("[a-z0-9_/]+")) {
            LOG.warn("oreBackgrounds.{}: '{}' is not a texture name; using {}", key, v, fallback);
            return fallback;
        }
        return v;
    }

    /**
     * {@code events.skip}: legacy event handlers that are not registered, comma separated, as {@code full.ClassName#method} or
     * {@code full.ClassName#*} (for finding which legacy handler draws or does something unwanted).
     */
    public static java.util.Set<String> skippedEventHandlers() {
        java.util.Set<String> out = new java.util.HashSet<>();
        for (String s : string("events.skip", "").split(",")) if (!s.isBlank()) out.add(s.trim());
        return out;
    }

    /** A name mapping list ({@code dimensions.names}, {@code biomes.names}, {@code blocks.names}; {@code default}), see {@link NameMappings}. */
    public static String names(String key) {
        return string(key, "default");
    }

    /** {@code dimensions.modernNumbers} (empty): fixed numbers of modern dimensions for 1.12.2 mods (v1_12_2/dimension/ModernNumbers1122). */
    public static String modernNumbers() {
        return string("dimensions.modernNumbers", "");
    }

    /** {@code textures.style}: auto (default), modern or legacy; see core/pack/TextureStyle. */
    public static String textureStyle() {
        return string("textures.style", "auto");
    }

    /** {@code legacyEmulation.enabled} (off): legacy emulation mode (core/emulation/LegacyEmulation). */
    public static boolean legacyEmulation() {
        return bool("legacyEmulation.enabled", false);
    }

    /** One switch of legacy emulation mode, {@code legacyEmulation.<name>} (on; only counts with the mode on). */
    public static boolean legacyEmulation(String name) {
        return bool("legacyEmulation." + name, true);
    }

    /** {@code worldgen.deniedKinds} (on): a legacy mod's denied population or decoration event stops the modern feature of that kind (DeniedKinds) or the chunk's animals (RefusedAnimals). */
    public static boolean deniedKinds() {
        return bool("worldgen.deniedKinds", true);
    }

    /** The worlds in which old biomes have their old ground and their old share of the land. */
    public enum OldBiomeGround { NEW, ALL, OFF }

    /** {@code worldgen.oldBiomeGround} (new): old biomes lie on ground of their own height and relief (OldGround), in which worlds. */
    public static OldBiomeGround oldBiomeGround() {
        return oldBiomeGround(string("worldgen.oldBiomeGround", "new"));
    }

    static OldBiomeGround oldBiomeGround(String v) {
        switch (v.toLowerCase(java.util.Locale.ROOT)) {
            case "new": return OldBiomeGround.NEW;
            case "all", "true": return OldBiomeGround.ALL;
            case "false": return OldBiomeGround.OFF;
            default:
                LOG.warn("worldgen.oldBiomeGround: '{}' is not new, all or false; using new", v);
                return OldBiomeGround.NEW;
        }
    }

    /** {@code worldgen.oldLandAhead} (on): structures and maps are told the height of the land old mods shape, before its chunks exist (OldLand). */
    public static boolean oldLandAhead() {
        return bool("worldgen.oldLandAhead", true);
    }

    /** {@code worldgen.latePopulation} (on): a chunk's legacy generators wait for the features of the chunks they build in (LatePopulation). */
    public static boolean latePopulation() {
        return bool("worldgen.latePopulation", true);
    }

    /** {@code dimensions.replacedEnd} (on): a mod that replaced the End's world provider generates the End (ReplacedEnd). */
    public static boolean replacedEnd() {
        return bool("dimensions.replacedEnd", true);
    }

    /** {@code dimensions.replacedNether} (on): a mod that replaced the Nether's world provider has the Nether (ReplacedNether). */
    public static boolean replacedNether() {
        return bool("dimensions.replacedNether", true);
    }

    /** {@code dimensions.replacedNetherAdditions}: new land of a replaced Nether also gets what the modern game and modern mods have for it (NetherAdditions). */
    public static boolean replacedNetherAdditions() {
        return bool("dimensions.replacedNetherAdditions", REPLACED_NETHER_ADDITIONS);
    }

    /** {@code legacy.biomeClimate} (on): the climate a legacy mod wrote into a vanilla biome (temperature, rainfall, snow) is applied to the modern biome by a biome modifier, and its {@code BiomeEvent} colour listeners are asked. */
    public static boolean biomeClimate() {
        return bool("legacy.biomeClimate", true);
    }

    /**
     * {@code worldgen.modernDimensionTerrain}: false (default), eligible or true. For {@code ModernTerrain1710} false is "off", true
     * is "all" (every mod dimension); "off" and "all" are read as such. Anything unrecognised is the default.
     */
    public static String modernDimensionTerrain() {
        String v = string("worldgen.modernDimensionTerrain", "off").trim().toLowerCase(Locale.ROOT);
        if (v.equals("true") || v.equals("on") || v.equals("yes") || v.equals("all")) return "all";
        if (v.equals("false") || v.equals("off") || v.equals("no")) return "off";
        return v.equals("eligible") ? "eligible" : "off";
    }

    private static volatile java.util.Map<String, Integer> relief;

    /** {@code worldgen.dimensionRelief}: the extra relief (blocks) of a dimension, by its modern id; 0 for none. */
    public static int dimensionRelief(String dimension) {
        java.util.Map<String, Integer> table = relief;
        if (table == null) {
            table = new java.util.HashMap<>();
            String v = string("worldgen.dimensionRelief", "").trim();
            if (v.equalsIgnoreCase("default")) {
                try (var in = LegacyConfig.class.getResourceAsStream("/legacyconnector/dimension-relief.tsv")) {
                    if (in != null) {
                        for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                            if (line.isBlank() || line.startsWith("#")) continue;
                            String[] cols = line.split("\t");
                            if (cols.length >= 2) putRelief(table, cols[0], cols[1]);
                        }
                    }
                } catch (java.io.IOException e) {
                    // no built-in relief
                }
            } else {
                for (String part : v.split(",")) {
                    int eq = part.indexOf('=');
                    if (eq > 0) putRelief(table, part.substring(0, eq), part.substring(eq + 1));
                }
            }
            relief = table;
        }
        return table.getOrDefault(dimension, 0);
    }

    private static void putRelief(java.util.Map<String, Integer> table, String id, String blocks) {
        try {
            table.put(id.trim(), Math.max(0, Math.min(32, Integer.parseInt(blocks.trim()))));
        } catch (NumberFormatException e) {
            // ignored entry
        }
    }

    /**
     * The per-dimension override of {@code worldgen.modernDimensionTerrain.dimensions} for a legacy dimension id: "on", "force",
     * "off", or null when the dimension is not listed.
     */
    public static String modernDimensionTerrain(int dimension) {
        for (String part : string("worldgen.modernDimensionTerrain.dimensions", "").split(",")) {
            String t = part.trim();
            if (t.isEmpty()) continue;
            int eq = t.indexOf('=');
            String id = (eq < 0 ? t : t.substring(0, eq)).trim();
            String mode = eq < 0 ? "on" : t.substring(eq + 1).trim().toLowerCase(Locale.ROOT);
            try {
                if (Integer.parseInt(id) != dimension) continue;
            } catch (NumberFormatException e) {
                continue;
            }
            return mode.equals("force") || mode.equals("off") ? mode : "on";
        }
        return null;
    }

    /** {@code oreDictionary.rawOresAsOres} (on): raw iron, gold and copper count as ores: ore dictionary (VanillaOres, OreDictBridge), old recipe files (RawOreIngredients1165). */
    public static boolean rawOresAsOres() {
        return bool("oreDictionary.rawOresAsOres", true);
    }

    /**
     * {@code oreDictionary.sameThings} (off): a legacy mod's plant, sapling, leaves, log, planks, food or seed and another mod's (or vanilla's) with the
     * same name share a tag, and legacy recipes take any of them (core/recipe/SameThings).
     */
    public static boolean sameThings() {
        return bool("oreDictionary.sameThings", false);
    }

    /** {@code recipes.sameGrid} (on): legacy recipes that share their crafting grid with another recipe get a fixed order and an exchange (SameGridRecipes). */
    public static boolean sameGridRecipes() {
        return bool("recipes.sameGrid", true);
    }

    /**
     * {@code registry.overrides} (on): a legacy mod that registers its own object under a name vanilla holds (Forge 36-47 registry overrides, on by
     * default there) takes that name and id, as on Forge (RegistryOverrides1201). Off: the vanilla entry stays and the mod's object is left out.
     */
    public static boolean registryOverrides() {
        return bool("registry.overrides", true);
    }

    /**
     * {@code registry.overrideStatics} (on): with an accepted block or item override, the {@code Blocks}/{@code Items} field that held the vanilla object
     * holds the replacement, as Forge 43/47's vanilla object holders did. Off: the fields keep the vanilla object (it still answers its name and id).
     */
    public static boolean registryOverrideStatics() {
        return bool("registry.overrideStatics", true);
    }

    /** {@code combat.legacyArmor} (on): worn 1.7.10 and 1.8 armor pieces reduce damage by their version's rule (LegacyArmor1710, ArmorBridge1122). */
    public static boolean legacyArmor() {
        return bool("combat.legacyArmor", true);
    }

    /** {@code brewing.legacyMachines} (on): what a mod from before 1.9 put into a brewing stand brews without fuel ({@link FreeBrew}). */
    public static boolean freeBrewing() {
        return bool("brewing.legacyMachines", true);
    }

    /**
     * {@code combat.legacyAttacks} (on): legacy weapons hit with the old game's rules, no attack cooldown (ItemBridge). Ignored while
     * {@link #modernWeaponCombat()} is on, which is the default: the old combat is the opt-in ({@code items.modernCombat = false}).
     */
    public static boolean legacyAttacks() {
        return bool("combat.legacyAttacks", true);
    }

    /** {@code dimensions.ownWeather} (on): legacy mod dimensions keep weather of their own (core/DimensionWeather). */
    public static boolean dimensionOwnWeather() {
        return bool("dimensions.ownWeather", true);
    }

    /** Whether legacy block subtypes are flattened into blocks of their own (see BlockFlattening1710). */
    public static boolean flattenBlockSubtypes() {
        return bool("blocks.flattenSubtypes", true);
    }

    /**
     * {@code structures.locatable}: what legacy world generators build in place is recorded as modern structure starts, so
     * {@code /locate structure <mod>:<name>} finds it (LegacyGeneratorStructures).
     */
    public static boolean structuresLocatable() {
        return bool("structures.locatable", true);
    }

    /** {@code structures.files}: what old mods build is written as structure files into the world (LegacyStructureFiles). */
    public static boolean structureFiles() {
        return bool("structures.files", true);
    }

    /** {@code structures.previews}: structures get their files ahead of time, built by a background job (StructurePreviews). It can hold up the server. */
    public static boolean structurePreviews() {
        return org.kylebeep.legacyconnector.core.flags.Flags.STRUCTURE_PREVIEWS.on() || bool("structures.previews", false);
    }

    /**
     * {@code villagers.jobSites}: job site blocks for the professions of 1.7.10 mods, {@code <profession id>=<block id>,...} (for example
     * {@code 243=minecraft:lectern}). 1.7.10 professions declare no block, so without an entry a modded villager has no job site (it keeps
     * its profession through its experience but does not work at one).
     */
    public static java.util.Map<Integer, String> villagerJobSites() {
        java.util.Map<Integer, String> out = new java.util.LinkedHashMap<>();
        for (String entry : string("villagers.jobSites", "").split(",")) {
            int eq = entry.indexOf('=');
            if (eq <= 0) continue;
            try {
                out.put(Integer.parseInt(entry.substring(0, eq).trim()), entry.substring(eq + 1).trim());
            } catch (NumberFormatException e) {
                // ignored entry
            }
        }
        return out;
    }

    /** {@code villages.legacyBuildings}: legacy mods' village buildings join the vanilla village house pools. */
    public static boolean villageLegacyBuildings() {
        return bool("villages.legacyBuildings", true);
    }

    /**
     * {@code legacyBiomeFrequency}: scales how much land legacy mod biomes take in the overworld (their weight
     * and their share of the vanilla biome they are modelled on). 1.0 is roughly their 1.7.10 share; 0 removes them from new chunks.
     */
    public static double legacyBiomeFrequency() {
        try {
            return Math.max(0.0, Math.min(10.0, Double.parseDouble(string("legacyBiomeFrequency", "1.0").trim())));
        } catch (NumberFormatException e) {
            return 1.0;
        }
    }

    /** {@code compat.rocketnautics.plasmaEveryTicks}: how often Rocketnautics' star plasma texture is rebuilt (1 = every tick, as the mod does). */
    public static int rocketnauticsPlasmaEveryTicks() {
        try {
            return Math.max(1, Integer.parseInt(string("compat.rocketnautics.plasmaEveryTicks", "4").trim()));
        } catch (NumberFormatException e) {
            return 4;
        }
    }

    /** {@code compat.hbm.fastTagStacks}: HBM's TagStack lists a tag's items from the tag, not by scanning the whole item registry. */
    public static boolean hbmFastTagStacks() {
        return bool("compat.hbm.fastTagStacks", true);
    }

    /** {@code compat.auroras.irisPackCheck}: Auroras asks Iris whether a shader pack is in use instead of whether shaders are switched on. */
    public static boolean aurorasIrisPackCheck() {
        return bool("compat.auroras.irisPackCheck", true);
    }

    /**
     * {@code render.irisCompat}: legacy rendering adapts to an Iris shader pack in use (sky, particle and glow geometry through
     * the programs Iris has for them, overlays and glows left out of the shadow map, no particles spawned by the shadow pass).
     */
    public static boolean renderIrisCompat() {
        return bool("render.irisCompat", true);
    }

    /**
     * {@code render.legacyShaders}: the GLSL programs of legacy mods are translated to GLSL 1.50 core and run (see
     * docs/wiki/Rendering.md, "Legacy shader programs"). Off: programs "link" but are never used and legacy code is told the
     * context has no shader support (the old behaviour).
     */
    public static boolean renderLegacyShaders() {
        return bool("render.legacyShaders", true);
    }

    public static boolean deepLayerEnabled() {
        return bool("deepLayer.enabled", true);
    }

    /** How a generator's deep layer is produced. */
    public enum DeepMode { OFF, SPLIT, SHIFTED }

    /** The deep layer mode of one generator (its mod id may be null): {@code deepLayer.mode} with the per-mod override lists applied. */
    public static DeepMode deepLayerMode(String modId, String generatorClass) {
        return deepLayerMode(modId, generatorClass, false);
    }

    /** As above; {@code numericIdVersion}: a 1.4.7 to 1.6.4 generator, which defaults to split unless {@code deepLayer.shiftedMods} lists it. */
    public static DeepMode deepLayerMode(String modId, String generatorClass, boolean numericIdVersion) {
        if (!deepLayerEnabled() || !deepLayerAllows(generatorClass)) return DeepMode.OFF;
        boolean shifted = !numericIdVersion && !"split".equalsIgnoreCase(string("deepLayer.mode", "shifted").trim());
        if (listed("deepLayer.splitMods", modId, generatorClass)) shifted = false;
        else if (listed("deepLayer.shiftedMods", modId, generatorClass)) shifted = true;
        return shifted ? DeepMode.SHIFTED : DeepMode.SPLIT;
    }

    private static boolean listed(String key, String modId, String generatorClass) {
        for (String s : string(key, "").split(",")) {
            s = s.trim();
            if (s.isEmpty()) continue;
            if (modId != null && s.equalsIgnoreCase(modId) || generatorClass.startsWith(s)) return true;
        }
        return false;
    }

    /** {@code deepLayer.spreadSteps}: see {@code OreSpread}. */
    public static int deepSpreadSteps() {
        return nonNegativeInt("deepLayer.spreadSteps", 5);
    }

    /** {@code deepLayer.spread} (on): see {@code OreSpread}. */
    public static boolean deepSpread() {
        return bool("deepLayer.spread", true);
    }

    /** {@code deepLayer.unspreadMods}: mod ids or generator class prefixes whose ores all move down by the world's floor, whole. */
    public static boolean deepUnspread(String modId, String generatorClass) {
        return org.kylebeep.legacyconnector.compat.DeepGenerationPolicy.movesOresAsOnePiece(modId) || listed("deepLayer.unspreadMods", modId, generatorClass);
    }

    public static boolean deepLayerAllows(String generatorClass) {
        for (String prefix : excluded()) if (generatorClass.startsWith(prefix)) return false;
        return true;
    }

    private static List<String> excluded;

    private static synchronized List<String> excluded() {
        if (excluded == null) {
            List<String> out = new ArrayList<>();
            for (String s : string("deepLayer.excludeGenerators", "").split(",")) if (!s.isBlank()) out.add(s.trim());
            excluded = out;
        }
        return excluded;
    }

    // ------------------------------------------------------------------ perf.* (memory and speed switches)

    /** {@code log.console}: which of the layer's own log lines the console shows (ConsoleLines). */
    public static String consoleLines() {
        return string("log.console", "all");
    }

    /** {@code legacy.unloadGameDimensions}: legacy mods may unload the Nether and the End, and then delete their chunks (LevelUnloads, DimensionFolders). */
    public static boolean unloadGameDimensions() {
        return bool("legacy.unloadGameDimensions", true);
    }

    /** {@code legacy.unloadEventChunk}: hosted handlers of a chunk's unload and saving event get the chunk that goes ({@link UnloadingChunk}). */
    public static boolean unloadEventChunk() {
        return bool("legacy.unloadEventChunk", true);
    }

    /** {@code perf.releaseUnloadedLevels}: legacy views of unloaded levels and stopped servers are released (see LevelReleases). */
    public static boolean perfReleaseUnloadedLevels() {
        return bool("perf.releaseUnloadedLevels", true);
    }

    /** {@code perf.sweepRemovedPlayers}: views of players removed for good (died and respawned, logged out) are swept. */
    public static boolean perfSweepRemovedPlayers() {
        return bool("perf.sweepRemovedPlayers", true);
    }

    /** {@code recipes.groupPages}: recipes of an old mod that differ only by one item share a page of the recipe viewer (RecipeGroups). */
    public static boolean groupRecipePages() {
        return bool("recipes.groupPages", true);
    }

    /** {@code perf.sweepDeadViews}: views of closed connections and 1.12.2 views of removed block entities are swept. */
    public static boolean perfSweepDeadViews() {
        return bool("perf.sweepDeadViews", true);
    }

    /** Legacy particles of the built-in particle classes are not drawn outside the view frustum. */
    public static boolean perfCullLegacyParticles() {
        return perf("cullLegacyParticles", true);
    }

    /** Mod particles that draw themselves are culled too (a beam from outside the view may disappear: off by default). */
    public static boolean perfCullModParticles() {
        return perf("cullModParticles", false);
    }

    /** 1.7.10's {@code GameSettings.particleSetting} follows the vanilla particle option. */
    public static boolean perfParticleSetting() {
        return perf("particleSetting", true);
    }

    /** Identical generated block models of a legacy block's metadata values are written once and shared. */
    public static boolean perfShareBlockModels() {
        return perf("shareBlockModels", true);
    }

    /** Legacy items with identical generated item models share one baked model. */
    public static boolean perfShareItemModels() {
        return perf("shareItemModels", true);
    }

    /** A legacy mod texture location keeps the modern location it binds. */
    public static boolean perfCacheTextureLocations() {
        return perf("cacheTextureLocations", true);
    }

    /**
     * {@code debug.dumpPacks} (JVM flag {@code -Dlegacyconnector.dumpPacks=<folder>}, which wins): every generated resource and data pack is
     * written to {@code <folder>/<pack id>/} each time it is built (assets, recipes, tags, ...), for checking what the layer generated.
     * {@code true} means {@code .legacyconnector/pack-dump} in the game folder; empty or {@code false}: off (default).
     */
    public static java.nio.file.Path dumpPacksDir() {
        String v = org.kylebeep.legacyconnector.core.flags.Flags.DUMP_PACKS.get();
        if (v == null || v.isBlank()) v = string("debug.dumpPacks", "");
        v = v.trim();
        if (v.isEmpty() || v.equalsIgnoreCase("false")) return null;
        if (v.equalsIgnoreCase("true")) return java.nio.file.Path.of(".legacyconnector", "pack-dump");
        return java.nio.file.Path.of(v);
    }

    /** Generated pack files move to a disk file once read instead of staying in memory for the session. */
    public static boolean perfPackSpill() {
        return perf("packSpill", true);
    }

    // ------------------------------------------------------------------ perf.* (world load and other performance switches)

    /**
     * {@code perf.lazyPackMetadata}: the generated packs opened only for their metadata (once per pack repository scan) generate no
     * content (they built every file each time: about 0.2 to 0.7 s per scan for the data pack in ATM10).
     */
    public static boolean perfLazyPackMetadata() {
        return bool("perf.lazyPackMetadata", true);
    }

    /**
     * {@code perf.biomeJarCache}: the vanilla biome templates and the vanilla/NeoForge biome tags legacy biomes are generated from are
     * read from the jars once per session (every data pack build read them again: about 0.2 to 0.4 s per build in ATM10).
     */
    public static boolean perfBiomeJarCache() {
        return bool("perf.biomeJarCache", true);
    }

    /** {@code render.steadyFrameCounters}: times that mods count in drawn frames get at most 60 steps a second ({@link FrameSteps}). */
    public static boolean steadyFrameCounters() {
        return bool("render.steadyFrameCounters", true);
    }

    /**
     * {@code items.modernCombat}: legacy swords and tools join 1.21's attack cooldown as 1.9 fitted vanilla's (a sword swings at 1.6 and
     * deals 1 less, pickaxes 1.2, shovels and axes 1.0). On by default since 0.6.1; off: {@link #legacyAttacks()} decides (the old game's
     * combat without a cooldown, or the bare hand's speed).
     */
    public static boolean modernWeaponCombat() {
        return bool("items.modernCombat", true);
    }

    /**
     * {@code perf.asyncBiomeSample}: the "Biome sample around spawn" diagnostic (1089 biome source lookups after the server started)
     * runs on a background worker instead of the server thread that the joining player waits for.
     */
    public static boolean perfAsyncBiomeSample() {
        return bool("perf.asyncBiomeSample", true);
    }

    /**
     * {@code quarantine.enabled}: when true, translated 1.16.5-1.20.1 mods that fail during loading are written to
     * {@code .legacyconnector/quarantine.tsv} and skipped on the next launch. Off by default.
     */
    public static boolean quarantineEnabled() {
        return bool("quarantine.enabled", false);
    }
}
