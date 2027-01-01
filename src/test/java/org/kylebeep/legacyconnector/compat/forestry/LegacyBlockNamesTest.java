package org.kylebeep.legacyconnector.compat.forestry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.GameRegistry;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaEquivalents;

/** A mod asks for Forestry 4's blocks by name; blocks the old game did not have stand in for Forestry CE's here. */
class LegacyBlockNamesTest {
    /** Filled once the game has started: nothing of the game may be named before. */
    private static final Map<String, net.minecraft.world.level.block.Block> MODERN = new HashMap<>();

    /** What the game's blocks read as before the names, and the tables that answer it. */
    private static final Map<net.minecraft.world.level.block.Block, Block> BLOCKS_BEFORE = new IdentityHashMap<>();
    private static final Map<net.minecraft.world.level.block.Block, Item> ITEMS_BEFORE = new IdentityHashMap<>();
    private static final Map<Field, Object> TABLES_BEFORE = new HashMap<>();

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        MODERN.putAll(Map.of("forestry:bottler", Blocks.LODESTONE, "forestry:carpenter", Blocks.RESPAWN_ANCHOR, "forestry:centrifuge", Blocks.CRYING_OBSIDIAN,
                "forestry:tin_ore", Blocks.ANCIENT_DEBRIS, "forestry:apatite_ore", Blocks.GILDED_BLACKSTONE, "minecraft:copper_ore", Blocks.COPPER_ORE,
                "forestry:forest_hive", Blocks.SHROOMLIGHT, "forestry:apiary", Blocks.BEEHIVE, "forestry:apiarists_chest", Blocks.BARREL));
        MODERN.putAll(Map.of("legacyconnector:forestry_raintank", Blocks.CAULDRON, "legacyconnector:forestry_engine_electrical", Blocks.BLAST_FURNACE,
                "legacyconnector:forestry_generator", Blocks.SMOKER, "forestry:peat_engine", Blocks.FURNACE, "forestry:worktable", Blocks.CRAFTING_TABLE));
        for (var block : MODERN.values()) {
            BLOCKS_BEFORE.put(block, BlockBridge.legacyBlock(block.defaultBlockState()));
            ITEMS_BEFORE.put(block, ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(block)).getItem());
        }
        for (Field f : VanillaEquivalents.class.getDeclaredFields()) {
            if (f.getType() != Map.class || !Modifier.isVolatile(f.getModifiers())) continue;
            f.setAccessible(true);
            TABLES_BEFORE.put(f, f.get(null));
        }
        install();
    }

    private static void install() {
        assertEquals(7, LegacyBlockNames.install(id -> MODERN.get(id.toString())));
    }

    /** The other tests of this run share the game with this one: its blocks are themselves again. */
    @AfterAll
    static void putBack() throws ReflectiveOperationException {
        for (var table : TABLES_BEFORE.entrySet()) table.getKey().set(null, table.getValue());
        for (String name : LegacyBlockNames.NAMES.keySet()) {
            Object block = table(BlockBridge.class, "BY_NAME").remove("Forestry:" + name);
            if (block == null) continue;
            table(BlockBridge.class, "NAMES").remove(block);
            Object item = table(ItemBridge.class, "BLOCK_ITEMS").remove(block);
            table(ItemBridge.class, "ITEM_BLOCKS").remove(item);
            table(ItemBridge.class, "BY_NAME").remove("Forestry:" + name);
            table(ItemBridge.class, "NAMES").remove(item);
        }
        ItemBridge.standInAdded();
    }

    private static Map<?, ?> table(Class<?> bridge, String name) throws ReflectiveOperationException {
        Field f = bridge.getDeclaredField(name);
        f.setAccessible(true);
        return (Map<?, ?>) f.get(null);
    }

    @Test
    void theNamesLeaveNothingBehind() throws ReflectiveOperationException {
        assertEquals(7, TABLES_BEFORE.size());
        assertNotSame(BLOCKS_BEFORE.get(Blocks.LODESTONE), BlockBridge.legacyBlock(Blocks.LODESTONE.defaultBlockState()));
        putBack();
        try {
            for (var block : MODERN.values()) {
                assertSame(BLOCKS_BEFORE.get(block), BlockBridge.legacyBlock(block.defaultBlockState()), block::toString);
                assertSame(ITEMS_BEFORE.get(block), ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(block)).getItem(), block::toString);
            }
            for (String name : LegacyBlockNames.NAMES.keySet()) {
                assertNull(GameRegistry.findBlock("Forestry", name), name);
                assertNull(GameRegistry.findItem("Forestry", name), name);
            }
        } finally {
            install();
        }
    }

    /** Two names place the apiarist's chest, and a placed one is the chest block, as it was in the old world. */
    @Test
    void theChestReadsAsTheChest() {
        Block chest = GameRegistry.findBlock("Forestry", "apicultureChest"), bees = GameRegistry.findBlock("Forestry", "apiculture");
        assertSame(Blocks.BARREL, BlockBridge.toModern(chest, 0).getBlock());
        assertSame(Blocks.BARREL, BlockBridge.toModern(bees, 1).getBlock());
        var placed = Blocks.BARREL.defaultBlockState();
        assertSame(chest, BlockBridge.legacyBlock(placed));
        assertEquals(0, BlockBridge.legacyMeta(placed));
        ItemStack stack = ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(Blocks.BARREL));
        assertSame(GameRegistry.findItem("Forestry", "apicultureChest"), stack.getItem());
        assertEquals(0, stack.getItemDamage());
        assertSame(bees, BlockBridge.legacyBlock(Blocks.BEEHIVE.defaultBlockState()));
    }

    @Test
    void aNameAndItsMetadataPlaceTheBlock() {
        Block factory = GameRegistry.findBlock("Forestry", "factory");
        assertNotNull(factory);
        assertSame(Blocks.LODESTONE, BlockBridge.toModern(factory, 0).getBlock());
        assertSame(Blocks.RESPAWN_ANCHOR, BlockBridge.toModern(factory, 1).getBlock());
        assertSame(Blocks.SHROOMLIGHT, BlockBridge.toModern(GameRegistry.findBlock("Forestry", "beehives"), 1).getBlock());
        assertEquals("Forestry:factory", GameRegistry.findUniqueIdentifierFor(factory).toString());
    }

    @Test
    void anOriginalWorldsBlocksAndItems() {
        var world = new org.kylebeep.legacyconnector.v1_7_10.bridge.OriginalBlocks1710();
        assertSame(Blocks.GILDED_BLACKSTONE, world.block("Forestry:resources", 0).getBlock());
        assertSame(Blocks.ANCIENT_DEBRIS, world.block("Forestry:resources", 2).getBlock());
        assertNull(world.block("Forestry:resources", 7), "no such ore");
        assertSame(Blocks.SHROOMLIGHT, world.block("Forestry:beehives", 1).getBlock());
        assertNull(world.block("Forestry:factory", 1), "what the carpenter held cannot be taken over, so it is kept as it was");
        // the machines this mod has for them read what Forestry 4's saved
        assertSame(Blocks.CAULDRON, world.block("Forestry:factory2", 1).getBlock());
        assertSame(Blocks.BLAST_FURNACE, world.block("Forestry:engine", 0).getBlock());
        assertSame(Blocks.SMOKER, world.block("Forestry:engine", 3).getBlock());
        assertNull(world.block("Forestry:factory2", 2), "CE's worktable");
        assertNull(world.block("Forestry:engine", 1), "CE's engine");
        var registries = net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
        var old = new net.minecraft.nbt.CompoundTag();
        old.putShort("id", (short) 1);
        old.putByte("Count", (byte) 2);
        old.putShort("Damage", (short) 1);
        assertEquals("minecraft:respawn_anchor", world.item("Forestry:factory", old, registries).getString("id"));
        assertEquals(2, world.item("Forestry:factory", old, registries).getInt("count"));
    }

    @Test
    void thePlacedBlockReadsAsTheOldOne() {
        Block factory = GameRegistry.findBlock("Forestry", "factory");
        var placed = Blocks.CRYING_OBSIDIAN.defaultBlockState();
        assertSame(factory, BlockBridge.legacyBlock(placed));
        assertEquals(2, BlockBridge.legacyMeta(placed));
        // whatever else the modern block's state says (here its charge)
        assertEquals(1, BlockBridge.legacyMeta(Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(net.minecraft.world.level.block.RespawnAnchorBlock.CHARGE, 2)));
    }

    @Test
    void itsStacksAreTheModernItems() {
        Block factory = GameRegistry.findBlock("Forestry", "factory");
        Item item = GameRegistry.findItem("Forestry", "factory");
        assertSame(item, Item.getItemFromBlock(factory));
        assertSame(factory, Block.getBlockFromItem(item));
        var modern = ItemStack.mcc$toModern(new ItemStack(factory, 3, 1));
        assertEquals("3 minecraft:respawn_anchor", modern.toString());
        ItemStack back = ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(Blocks.CRYING_OBSIDIAN));
        assertSame(item, back.getItem());
        assertEquals(2, back.getItemDamage());
    }

    /** Copper ore is the game's own now: Forestry's name gives it, and it stays copper ore to everybody else. */
    @Test
    void theGamesOwnBlockKeepsItsName() {
        Block resources = GameRegistry.findBlock("Forestry", "resources");
        assertSame(Blocks.COPPER_ORE, BlockBridge.toModern(resources, 1).getBlock());
        assertEquals("1 minecraft:copper_ore", ItemStack.mcc$toModern(new ItemStack(resources, 1, 1)).toString());
        assertNotSame(resources, BlockBridge.legacyBlock(Blocks.COPPER_ORE.defaultBlockState()));
        assertNotSame(GameRegistry.findItem("Forestry", "resources"), ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(Blocks.COPPER_ORE)).getItem());
        assertEquals(2, BlockBridge.legacyMeta(Blocks.ANCIENT_DEBRIS.defaultBlockState()));
    }
}
