package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import legacyconnector.v1_6_4.net.minecraft.util.Ids;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;

/**
 * The tool tables of Forge's {@code ForgeHooks} up to 1.6.4, which mods read by name (IC2's Miner and Railcraft's Tunnel Bore ask them what a head may mine): item to
 * [tool class, harvest level], and [block, metadata, tool class] to harvest level. Up to 1.2.5 items and blocks are their numbers in the keys, from 1.3.2 on the objects. They hold what mods registered and, as in Forge's {@code initTools}, the game's own
 * tools and blocks, put in first.
 */
public final class OldToolTables {
    /** Forge for 1.3.2 to 1.6.4 ({@code net.minecraftforge.common.ForgeHooks}). */
    public static final OldToolTables PACKAGED = new OldToolTables(false);
    /** Forge up to 1.2.5 ({@code forge.ForgeHooks}): the ores' levels come before the pickaxe's block list there, which sets lapis back to 0. */
    public static final OldToolTables FLAT = new OldToolTables(true);

    @SuppressWarnings("rawtypes")
    public final HashMap toolClasses = new HashMap();
    @SuppressWarnings("rawtypes")
    public final HashMap toolHarvestLevels = new HashMap();
    /** The keys of {@link #toolHarvestLevels} whose tool class digs the block at its own speed; every harvest level set makes one. */
    @SuppressWarnings("rawtypes")
    public final HashSet toolEffectiveness = new HashSet();

    private final boolean flat;
    private boolean filled;

    private OldToolTables(boolean flat) {
        this.flat = flat;
    }

    /** With the game's own entries. */
    public synchronized OldToolTables filled() {
        if (filled) return this;
        filled = true;
        Item[][] tools = {
                {Items.wooden_pickaxe, Items.stone_pickaxe, Items.iron_pickaxe, Items.golden_pickaxe, Items.diamond_pickaxe},
                {Items.wooden_axe, Items.stone_axe, Items.iron_axe, Items.golden_axe, Items.diamond_axe},
                {Items.wooden_shovel, Items.stone_shovel, Items.iron_shovel, Items.golden_shovel, Items.diamond_shovel}};
        String[] classes = {"pickaxe", "axe", "shovel"};
        int[] levels = {0, 1, 2, 0, 3};
        for (int c = 0; c < classes.length; c++) {
            for (int i = 0; i < levels.length; i++) putTool(flat ? Ids.itemId(tools[c][i]) : tools[c][i], classes[c], levels[i]);
        }
        if (flat) levels();
        blocks("pickaxe", 0, Blocks.cobblestone, Blocks.double_stone_slab, Blocks.stone_slab, Blocks.stone, Blocks.sandstone, Blocks.mossy_cobblestone,
                Blocks.coal_ore, Blocks.ice, Blocks.netherrack, Blocks.lapis_ore, Blocks.lapis_block);
        if (!flat) blocks("pickaxe", 0, Blocks.rail, Blocks.detector_rail, Blocks.golden_rail, Blocks.activator_rail);
        blocks("shovel", 0, Blocks.grass, Blocks.dirt, Blocks.sand, Blocks.gravel, Blocks.snow_layer, Blocks.snow, Blocks.clay, Blocks.farmland, Blocks.soul_sand,
                Blocks.mycelium);
        blocks("axe", 0, Blocks.planks, Blocks.bookshelf, Blocks.log, Blocks.chest, Blocks.double_stone_slab, Blocks.stone_slab, Blocks.pumpkin, Blocks.lit_pumpkin);
        if (!flat) levels();
        return this;
    }

    private void levels() {
        blocks("pickaxe", 3, Blocks.obsidian);
        if (!flat) blocks("pickaxe", 2, Blocks.emerald_ore);
        blocks("pickaxe", 2, Blocks.diamond_ore, Blocks.diamond_block, Blocks.gold_ore, Blocks.gold_block, Blocks.redstone_ore, Blocks.lit_redstone_ore);
        blocks("pickaxe", 1, Blocks.iron_ore, Blocks.iron_block, Blocks.lapis_ore, Blocks.lapis_block);
        for (Block block : new Block[] {Blocks.redstone_ore, Blocks.obsidian, Blocks.lit_redstone_ore}) {
            for (int meta = 0; meta < 16; meta++) toolEffectiveness.remove(key(flat ? Ids.blockId(block) : block, meta, "pickaxe"));
        }
    }

    private void blocks(String toolClass, int level, Block... blocks) {
        for (Block block : blocks) {
            Object is = flat ? (Object) Ids.blockId(block) : block;
            for (int meta = 0; meta < 16; meta++) putBlock(is, meta, toolClass, level);
        }
    }

    private static List<Object> key(Object block, int metadata, String toolClass) {
        return Arrays.asList(block, metadata, toolClass);
    }

    @SuppressWarnings("unchecked")
    private void putTool(Object item, String toolClass, int level) {
        toolClasses.put(item, Arrays.asList(toolClass, level));
    }

    @SuppressWarnings("unchecked")
    private void putBlock(Object block, int metadata, String toolClass, int level) {
        toolHarvestLevels.put(key(block, metadata, toolClass), level);
        toolEffectiveness.add(key(block, metadata, toolClass));
    }

    /** What stands for the item in this table's keys, or null for an item without a number. */
    private Object of(Item item) {
        if (!flat) return item;
        int id = Ids.claimedItemId(item);
        return id < 0 ? null : (Object) id;
    }

    private Object of(Block block) {
        if (!flat) return block;
        int id = Ids.claimedBlockId(block);
        return id <= 0 ? null : (Object) id;
    }

    /** The tables a mod's call goes into: the one by numbers only from a mod whose numbers those are (up to 1.2.5 mods share 1.4.7's). */
    private static OldToolTables[] told() {
        return "1.4.7".equals(Ids.modVersionOnStack()) ? new OldToolTables[] {PACKAGED, FLAT} : new OldToolTables[] {PACKAGED};
    }

    /** An item's tool class and level; below 0 it has none. */
    public static void tool(Item item, String toolClass, int level) {
        for (OldToolTables t : told()) {
            synchronized (t) {
                t.filled();
                Object is = t.of(item);
                if (is == null) continue;
                if (level < 0) t.toolClasses.remove(is);
                else t.putTool(is, toolClass, level);
            }
        }
    }

    /** A block's harvest level for a tool class and metadata; below 0 it has none. */
    public static void block(Block block, int metadata, String toolClass, int level) {
        for (OldToolTables t : told()) {
            synchronized (t) {
                t.filled();
                Object is = t.of(block);
                if (is == null) continue;
                if (level >= 0) {
                    t.putBlock(is, metadata, toolClass, level);
                } else {
                    t.toolHarvestLevels.remove(key(is, metadata, toolClass));
                    t.toolEffectiveness.remove(key(is, metadata, toolClass));
                }
            }
        }
    }

    /** {@code removeBlockEffectiveness}: the tool class digs the block at the hand's speed, the level it needs stays. */
    public static void notEffective(Block block, int metadata, String toolClass) {
        for (OldToolTables t : told()) {
            synchronized (t) {
                t.filled().toolEffectiveness.remove(key(t.of(block), metadata, toolClass));
            }
        }
    }

    /** The level the block asks of the tool class, or null when the tables have none. */
    public synchronized Integer level(Block block, int metadata, String toolClass) {
        return (Integer) filled().toolHarvestLevels.get(key(of(block), metadata, toolClass));
    }

    /** [tool class, harvest level] of an item, or null. */
    public synchronized List<?> tool(Item item) {
        return (List<?>) filled().toolClasses.get(of(item));
    }

    public synchronized boolean effective(Block block, int metadata, String toolClass) {
        return filled().toolEffectiveness.contains(key(of(block), metadata, toolClass));
    }
}
