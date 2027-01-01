package org.kylebeep.legacyconnector.compat.backport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.HashSet;
import java.util.Set;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.GameRegistry;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.flags.Flags;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;

/** The copies of the game's content a back-port mod brings: switched off, and found under their old names as the game's own. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class BackportCopiesTest {
    private static final File BLOCKS = new File("config/etfuturum/blocksitems.cfg"), WORLD = new File("config/etfuturum/world.cfg");

    @BeforeAll
    static void game() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void on() {
        Flags.BACKPORT_COPIES.set("etfuturum");
    }

    @AfterEach
    void off() {
        Flags.BACKPORT_COPIES.clear();
    }

    @Test
    void everyRowNamesSomethingOfTheGameAndASwitchOfTheTable() {
        Set<String> switches = new HashSet<>();
        for (BackportSwitches.Row r : BackportSwitches.table()) switches.add(r.name());
        assertEquals(363, BackportIds.allBlocks().size());
        for (BackportIds.Entry e : BackportIds.allBlocks().values()) {
            for (String s : e.switches.split("[,|]")) assertTrue(switches.contains(s), e.name + ": " + s);
            assertEquals(16, e.states.length);
            for (int m = 0; m < 16; m++) assertNotNull(e.states[m], e.name + " " + m);
        }
        for (BackportIds.Entry e : BackportIds.allItems().values()) {
            for (String s : e.switches.split("[,|]")) assertTrue(switches.contains(s), e.name + ": " + s);
            assertNotNull(e.item(0), e.name);
        }
    }

    @Test
    void theModIsToldNoAndTheFileKeepsItsValue() {
        assertFalse(BackportSwitches.answer(BLOCKS, "enableConcrete", true));
        assertTrue(BackportSwitches.answer(BLOCKS, "enableDeepslate", true), "its own ores need it");
        assertFalse(BackportSwitches.answer(BLOCKS, "enableDeepslate", false), "the player's");
        assertTrue(BackportSwitches.answer(BLOCKS, "enableOldGravel", true), "the mod's own");
        assertEquals(-1, BackportSwitches.answer(WORLD, "deepslateGenerationMode", 0));
        assertEquals(53, BackportSwitches.answer(WORLD, "amethystRarity", 53));
        assertTrue(BackportSwitches.answer(new File("config/other/blocksitems.cfg"), "enableConcrete", true));
        assertTrue(BackportSwitches.answer(null, "enableConcrete", true));
    }

    /** The switches of 2.6.2 and 2.7.12, read from the jars, and what version 2.7.12 brought. */
    private static java.util.List<String[]> switches() throws java.io.IOException {
        java.util.List<String[]> out = new java.util.ArrayList<>();
        try (var in = BackportCopiesTest.class.getResourceAsStream("/legacyconnector/backport-switches.tsv")) {
            for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) if (!line.startsWith("#")) out.add(line.split("\t"));
        }
        return out;
    }

    /** Et Futurum 2.6.68: its planks come with any of the woods ({@code woodVariants}), a cherry fence gate with the cherry wood and the gates. */
    @Test
    void oneWoodTurnedOffLeavesWhatTheOtherWoodsShare() {
        assertFalse(BackportSwitches.answer(new File("config/etfuturum/experiments.cfg"), "enableCrimsonBlocks", false));
        assertFalse(BackportSwitches.answer(new File("config/etfuturum/experiments.cfg"), "enableMangroveBlocks", false));
        assertFalse(BackportSwitches.offBefore("etfuturum", BackportIds.block("etfuturum:wood_planks").switches), "cherry and bamboo are still on");
        assertFalse(BackportSwitches.offBefore("etfuturum", BackportIds.block("etfuturum:sapling").switches));
        assertTrue(BackportSwitches.offBefore("etfuturum", BackportIds.block("etfuturum:crimson_door").switches));
        assertFalse(BackportSwitches.answer(BLOCKS, "enableCherryBlocks", false));
        assertTrue(BackportSwitches.offBefore("etfuturum", BackportIds.block("etfuturum:sapling").switches), "neither wood is on");
    }

    @Test
    void whatTheLaterVersionAddsIsOffWhenTheGameHasItAndOnWhenItIsNewer() throws Exception {
        Set<String> off = new java.util.TreeSet<>(), on = new java.util.TreeSet<>();
        for (String[] s : switches()) {
            if (!s[2].equals("2.7.12")) continue;
            (BackportSwitches.answer(new File("config/etfuturum/" + s[0]), s[1], true) ? on : off).add(s[1]);
        }
        assertEquals(Set.of("enableGlowLichen", "enableGlowBerries", "enableBubbleColumns", "enablePrecipice", "enableCreatorMusicBox", "enableCreator", "enable5", "enableFoxes",
                "enableModernWither", "petDeathMessages", "worldSaveThumbnails", "modernLoadingScreen", "signs", "adjustedLiquidPhysics", "liquidItemFloat", "enableClimbingPlants",
                "enableShipwrecks", "enableRuinedPortals"), off);
        // newer than 1.21.1 (two records, the End's flashes and light, horses that swim with a rider), or the mod's own
        assertEquals(Set.of("enableTears", "enableLavaChicken", "endFlashes", "modernEndAmbientColor", "modernLightmapGamma", "modernBlockLightTint", "modernNightVision",
                "riddenHorsesInWater", "enableCoopersMallet", "barrelIronChest", "baublesMending", "stopBoatRotationLock", "heldLanternPose"), on);
    }

    /** What the name rule makes of switches nobody listed: it has to agree with the list for every switch of the two versions known. */
    @Test
    void aSwitchOfALaterVersionIsJudgedByItsName() throws Exception {
        Set<String> listed = new HashSet<>();
        for (BackportSwitches.Row r : BackportSwitches.table()) listed.add(r.file() + "/" + r.name());
        int named = 0;
        for (String[] s : switches()) {
            String of = BackportSwitches.copied(s[0], s[1]);
            if (of == null) continue;
            named++;
            assertTrue(listed.contains(s[0] + "/" + s[1]), s[1] + " is the mod's own, not " + of);
        }
        assertEquals(67, named);
        assertEquals("fox", BackportSwitches.copied("entities.cfg", "enableFoxes"));
        assertEquals("music_disc_5", BackportSwitches.copied("blocksitems.cfg", "enable5"));
        assertEquals("cherry_planks", BackportSwitches.copied("blocksitems.cfg", "enableCherryBlocks"));
        for (String newer : new String[] {"enableTears", "enableLavaChicken", "enablePaleOakBlocks", "enableCopperGolem", "enableHappyGhasts", "enableLeafLitter"}) {
            assertNull(BackportSwitches.copied("blocksitems.cfg", newer), newer);
            assertTrue(BackportSwitches.answer(BLOCKS, newer, true), newer);
        }
        assertFalse(BackportSwitches.answer(BLOCKS, "enableCrafter", true));
        assertTrue(BackportSwitches.answer(WORLD, "enableCrafter", true), "in the other files a name says too little");
        assertTrue(BackportSwitches.answer(BLOCKS, "crafterSpeed", true));
        Flags.BACKPORT_COPIES.set("etfuturum:enablecrafter");
        assertTrue(BackportSwitches.answer(BLOCKS, "enableCrafter", true), "the pack keeps it");
    }

    @Test
    void theNamesAreThoseOfTheGame() {
        Set<String> missing = new java.util.TreeSet<>();
        for (var registry : java.util.List.of(net.minecraft.core.registries.BuiltInRegistries.BLOCK, net.minecraft.core.registries.BuiltInRegistries.ITEM,
                net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE)) {
            for (var id : registry.keySet()) if (id.getNamespace().equals("minecraft") && !BackportSwitches.names().contains(id.getPath())) missing.add(id.getPath());
        }
        assertEquals(Set.of(), missing);
        for (String newer : new String[] {"music_disc_tears", "music_disc_lava_chicken", "pale_oak_planks", "copper_golem", "happy_ghast"}) assertFalse(BackportSwitches.names().contains(newer));
    }

    @Test
    void aSwitchWithContentOfTheModsOwnStaysOnAndItsCopiesStandForTheGames() {
        assertTrue(BackportSwitches.answer(BLOCKS, "replaceOldBoats", true), "no boats of the mod: the player's value");
        Flags.BACKPORT_COPIES.set("etfuturum:+enableNewBoats,+enableBarrel");
        assertTrue(BackportSwitches.answer(BLOCKS, "enableNewBoats", true));
        assertTrue(BackportSwitches.answer(BLOCKS, "enableBarrel", true));
        assertFalse(BackportSwitches.answer(BLOCKS, "enableNewBoats", false), "the player's");
        assertFalse(BackportSwitches.answer(BLOCKS, "enableConcrete", true));
        assertFalse(BackportSwitches.answer(BLOCKS, "replaceOldBoats", true), "the game's boats stay the game's");
        assertTrue(BackportSwitches.standing("etfuturum", "enableBarrel"));
        assertNotNull(BackportIds.stateOf("etfuturum:barrel", 1), "its wooden barrel is the game's");
        Item boat = new Item();
        assertTrue(BackportStandIns1710.registered(boat, "etfuturum:spruce_boat"));
        assertSame(Items.SPRUCE_BOAT, ItemBridge.toModern(boat, 1, 0).getItem());
        assertFalse(BackportStandIns1710.registered(new Item(), "etfuturum:bop_fir_boat"));
    }

    @Test
    void thePackKeepsAllOrSome() {
        Flags.BACKPORT_COPIES.set("");
        assertTrue(BackportSwitches.answer(BLOCKS, "enableConcrete", true));
        assertEquals(0, BackportSwitches.answer(WORLD, "deepslateGenerationMode", 0));
        assertNull(BackportIds.stateOf("etfuturum:concrete", 3));
        assertNull(GameRegistry.findBlock("etfuturum", "tinted_glass"));
        Flags.BACKPORT_COPIES.set("etfuturum:enableconcrete");
        assertTrue(BackportSwitches.answer(BLOCKS, "enableConcrete", true));
        assertNull(BackportIds.stateOf("etfuturum:concrete", 3));
        assertFalse(BackportSwitches.answer(BLOCKS, "enableStones", true));
        assertNotNull(BackportIds.stateOf("etfuturum:stone", 1));
    }

    private static void is(String expected, String name, int meta) {
        BlockState s = BackportIds.stateOf("etfuturum:" + name, meta);
        String got = net.minecraft.commands.arguments.blocks.BlockStateParser.serialize(s);
        assertTrue(got.startsWith("minecraft:"), got);
        for (String part : expected.split("[\\[\\],]")) assertTrue(got.contains(part), name + " " + meta + ": " + got + " without " + part);
    }

    @Test
    void metadataBecomesTheExactState() {
        is("lime_concrete", "concrete", 5);
        is("stripped_spruce_log[axis=x]", "log_stripped", 5);
        is("mossy_cobblestone_slab[type=top]", "stone_slab", 9);
        is("mossy_cobblestone_slab[type=double]", "double_stone_slab", 1);
        // old stairs: 0 east, 1 west, 2 south, 3 north, 4 upside down
        is("granite_stairs[facing=west,half=top]", "granite_stairs", 5);
        // old doors: 0 west, 1 north, 2 east, 3 south for the way they face away; 4 open; 8 the upper half
        is("spruce_door[half=upper]", "door_spruce", 8);
        is("spruce_door[half=lower,open=true]", "door_spruce", 4);
        is("waxed_oxidized_copper_bulb[lit=true,powered=true]", "powered_copper_bulb", 15);
        is("barrel[facing=up,open=true]", "barrel", 9);
        is("observer[facing=north,powered=true]", "observer", 10);
        is("soul_wall_torch", "soul_torch", 1);
        is("soul_torch", "soul_torch", 5);
        is("bubble_column[drag=true]", "bubble_column_down", 0);
        is("bubble_column[drag=false]", "bubble_column", 0);
        is("bubble_column[drag=true]", "bubble_column", 8);
        is("glow_lichen[up=true,down=false,north=false]", "glow_lichen", 1);
        is("cave_vines[berries=true]", "cave_vine", 1);
        is("cave_vines_plant[berries=false]", "cave_vine_plant", 0);
        is("daylight_detector[inverted=true,power=7]", "daylight_detector_inverted", 7);
        is("large_amethyst_bud[facing=up]", "amethyst_cluster_2", 1);
        is("cherry_leaves[persistent=true]", "leaves", 5);
        is("chipped_anvil", "anvil", 5);
        is("bee_nest[facing=south,honey_level=5]", "bee_nest", 9);
    }

    @Test
    void anotherModFindsTheGamesBlockUnderTheOldName() {
        Block concrete = GameRegistry.findBlock("etfuturum", "concrete");
        assertSame(concrete, GameRegistry.findBlock("etfuturum", "concrete"));
        assertSame(Blocks.LIME_CONCRETE.defaultBlockState(), BlockBridge.toModern(concrete, 5));
        assertSame(concrete, BlockBridge.legacyBlock(Blocks.LIME_CONCRETE.defaultBlockState()));
        assertEquals(5, BlockBridge.legacyMeta(Blocks.LIME_CONCRETE.defaultBlockState()));
        ItemStack stack = new ItemStack(concrete, 3, 5);
        assertSame(Items.LIME_CONCRETE, ItemBridge.toModern(stack.getItem(), 3, 5).getItem());
        assertEquals(5, stack.getItemDamage());
        assertSame(Item.getItemFromBlock(concrete), ItemBridge.legacyItemOf(new net.minecraft.world.item.ItemStack(Items.LIME_CONCRETE)));
        assertEquals(5, ItemBridge.legacyDamage(Item.getItemFromBlock(concrete), new net.minecraft.world.item.ItemStack(Items.LIME_CONCRETE)));

        Block barrel = GameRegistry.findBlock("etfuturum", "barrel");
        assertSame(BlockBridge.legacyBlock(Blocks.BARREL.defaultBlockState()), barrel);
        // one the old game had under another mod's name is the old game's
        assertSame(GameRegistry.findBlock("minecraft", "beacon"), GameRegistry.findBlock("etfuturum", "beacon"));
        Block sensor = GameRegistry.findBlock("etfuturum", "daylight_detector_inverted"), plain = GameRegistry.findBlock("minecraft", "daylight_detector");
        assertTrue(BlockBridge.toModern(sensor, 4).getValue(net.minecraft.world.level.block.DaylightDetectorBlock.INVERTED));
        assertFalse(BlockBridge.toModern(plain, 4).getValue(net.minecraft.world.level.block.DaylightDetectorBlock.INVERTED));
    }

    @Test
    void itemsTooAndStacksSavedInOtherModsMachines() {
        Item dye = GameRegistry.findItem("etfuturum", "dye");
        assertSame(Items.BROWN_DYE, ItemBridge.toModern(dye, 1, 2).getItem());
        // the mod makes them from wool of the same damage (0 is white)
        Item banner = GameRegistry.findItem("etfuturum", "banner");
        assertSame(Items.WHITE_BANNER, ItemBridge.toModern(banner, 1, 0).getItem());
        assertSame(Items.BLACK_BANNER, ItemBridge.toModern(banner, 1, 15).getItem());
        assertSame(Items.MUSIC_DISC_5, ItemBridge.toModern(GameRegistry.findItem("etfuturum", "five_record"), 1, 0).getItem());
        assertNull(BackportIds.item("etfuturum:tears_record"), "newer than the game");
        assertSame(Items.TOTEM_OF_UNDYING, ItemBridge.toModern(GameRegistry.findItem("etfuturum", "totem_of_undying"), 1, 0).getItem());
        NBTTagCompound saved = new NBTTagCompound();
        saved.setString("mcc:legacy", "etfuturum:concrete");
        saved.setString("mcc:item", "etfuturum:concrete_5");
        saved.setShort("id", (short) 4711);
        saved.setByte("Count", (byte) 7);
        saved.setShort("Damage", (short) 5);
        ItemStack read = ItemStack.loadItemStackFromNBT(saved);
        assertSame(Items.LIME_CONCRETE, ItemBridge.toModern(read.getItem(), read.mcc$count(), read.getItemDamage()).getItem());
        assertEquals(7, read.mcc$count());
    }

    @Test
    void whatThePlayerHadTurnedOffIsNotFound() {
        Flags.BACKPORT_COPIES.set("etfuturum:x"); // a state of its own: the answers below are remembered in it
        assertFalse(BackportSwitches.answer(BLOCKS, "enableHoney", false));
        assertNull(GameRegistry.findBlock("etfuturum", "honey_block"));
        assertNotNull(BackportIds.stateOf("etfuturum:honey_block", 0), "one in a saved world is still the game's");
    }

    /** Metadata is 0 for every type and colour (they are in the tag), so standing for the game's box would empty and downgrade a metal one. */
    @Test
    void aShulkerBoxStaysTheModsWhateverItsTypeIs() {
        Block box = new Block(legacyconnector.v1_7_10.net.minecraft.block.material.Material.rock) {};
        BackportStandIns1710.registered(box, "etfuturum:shulker_box");
        assertNull(org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaEquivalents.state(box, 0));
        assertNull(BackportIds.stateOf("etfuturum:shulker_box", 0));
        assertSame(Items.SHULKER_SHELL, BackportIds.item("etfuturum:shulker_shell").item(0));
    }

    @Test
    void aCopyTheModStillRegistersStandsForTheGames() {
        Block ore = new Block(legacyconnector.v1_7_10.net.minecraft.block.material.Material.rock) {};
        BackportStandIns1710.registered(ore, "etfuturum:raw_ore_block");
        assertSame(Blocks.RAW_GOLD_BLOCK.defaultBlockState(), BlockBridge.toModern(ore, 2));
        Item sword = new Item();
        assertTrue(BackportStandIns1710.registered(sword, "etfuturum:netherite_sword"));
        var worn = ItemBridge.toModern(sword, 1, 100);
        assertSame(Items.NETHERITE_SWORD, worn.getItem());
        assertEquals(100, worn.getDamageValue());
        Item raw = new Item();
        assertTrue(BackportStandIns1710.registered(raw, "etfuturum:raw_ore"));
        assertSame(Items.RAW_IRON, ItemBridge.toModern(raw, 1, 1).getItem());
        assertFalse(BackportStandIns1710.registered(new Item(), "etfuturum:modded_raw_ore"));
    }

    @Test
    void theModsTabsDoNotListTheGamesItemsAgain() {
        var game = new net.minecraft.world.item.ItemStack(Items.NETHERITE_SWORD);
        assertTrue(BackportStandIns1710.listedAgain("etfuturum", game));
        assertFalse(BackportStandIns1710.listedAgain("othermod", game));
        assertFalse(BackportStandIns1710.listedAgain(null, game));
        assertFalse(BackportStandIns1710.copy(new ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.diamond_sword, 1, 0)), "an old item, not a copy");
        Flags.BACKPORT_COPIES.set("");
        assertFalse(BackportStandIns1710.listedAgain("etfuturum", game));
    }

    /** The mod names its stacks after their damage, and the layer their ids after that name: with 0 for each, raw iron was called raw copper. */
    @Test
    void aStackTheModMadeKnowsWhichTypeItIs() {
        Item raw = new Item();
        BackportStandIns1710.registered(raw, "etfuturum:raw_ore");
        for (int d = 0; d < 3; d++) assertEquals(d, new ItemStack(raw, 1, d).getItemDamage());
        NBTTagCompound saved = new ItemStack(raw, 5, 2).writeToNBT(new NBTTagCompound());
        assertEquals(2, saved.getShort("Damage"));
        Block wall = new Block(legacyconnector.v1_7_10.net.minecraft.block.material.Material.rock) {};
        BackportStandIns1710.registered(wall, "etfuturum:deepslate_wall");
        var item = new legacyconnector.v1_7_10.net.minecraft.item.ItemBlock(wall);
        for (int m = 0; m < 2; m++) assertEquals(m, new ItemStack(item, 1, m).getItemDamage());
        assertSame(Items.POLISHED_DEEPSLATE_WALL, ItemStack.mcc$toModern(new ItemStack(item, 1, 1)).getItem());
    }
}
