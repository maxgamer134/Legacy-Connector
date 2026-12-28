package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Loss rows 8 and 10: the tool component of a Forge 36 item decides drops per tool type and harvest level (one rule per type, never one tier for all
 * types), and a digger's block set gives speed, not drops.
 */
class LegacyTool1165Test {
    private static final TagKey<Block> DIGGER = BlockTags.create(Identifier.fromNamespaceAndPath("legacyconnector", "forge36_digger_0"));

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        // the vanilla meaning of the tags, on a few blocks: stone and iron ore pickaxe blocks, diamond ore needing iron, logs axe blocks
        BuiltInRegistries.BLOCK.bindTags(Map.of(
                BlockTags.MINEABLE_WITH_PICKAXE, holders(Blocks.STONE, Blocks.IRON_ORE, Blocks.DIAMOND_ORE, Blocks.OBSIDIAN),
                BlockTags.MINEABLE_WITH_AXE, holders(Blocks.OAK_LOG),
                BlockTags.INCORRECT_FOR_WOODEN_TOOL, holders(Blocks.IRON_ORE, Blocks.DIAMOND_ORE),
                BlockTags.INCORRECT_FOR_STONE_TOOL, holders(Blocks.DIAMOND_ORE),
                BlockTags.INCORRECT_FOR_IRON_TOOL, holders(),
                BlockTags.NEEDS_DIAMOND_TOOL, holders(Blocks.OBSIDIAN),
                DIGGER, holders(Blocks.DIRT, Blocks.SAND)));
    }

    @AfterAll
    static void unbind() {
        BuiltInRegistries.BLOCK.resetTags();
    }

    @SafeVarargs
    private static List<Holder<Block>> holders(Block... blocks) {
        return java.util.Arrays.stream(blocks).map(b -> (Holder<Block>) b.builtInRegistryHolder()).toList();
    }

    /** An item outside registration: the item registry is open only for the constructor call, then is as it was. */
    private static <T extends Item> T item(java.util.function.Supplier<T> make) throws Exception {
        java.lang.reflect.Field frozen = net.minecraft.core.MappedRegistry.class.getDeclaredField("frozen");
        frozen.setAccessible(true);
        java.lang.reflect.Field intrusive = net.minecraft.core.MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");
        intrusive.setAccessible(true);
        var items = BuiltInRegistries.ITEM;
        boolean wasFrozen = frozen.getBoolean(items);
        Object before = intrusive.get(items);
        frozen.setBoolean(items, false);
        intrusive.set(items, new java.util.IdentityHashMap<>());
        try {
            return make.get();
        } finally {
            intrusive.set(items, before);
            frozen.setBoolean(items, wasFrozen);
        }
    }

    @Test
    void eachToolTypeDropsAtItsOwnLevel() {
        // a 1.16 multi-tool: pickaxe at stone level, axe at diamond level (row 10: no single tier for both)
        Tool tool = Harvest1165.legacyTool(Items.STICK, Map.of(ToolType1165.PICKAXE, 1, ToolType1165.AXE, 3), null);
        assertTrue(tool.isCorrectForDrops(Blocks.STONE.defaultBlockState()));
        assertTrue(tool.isCorrectForDrops(Blocks.IRON_ORE.defaultBlockState()), "stone level mines iron ore");
        assertFalse(tool.isCorrectForDrops(Blocks.DIAMOND_ORE.defaultBlockState()), "stone level does not mine diamond ore");
        assertTrue(tool.isCorrectForDrops(Blocks.OAK_LOG.defaultBlockState()));
        assertFalse(tool.isCorrectForDrops(Blocks.DIRT.defaultBlockState()), "a block of no tool type of the item");
        assertEquals(1.0F, tool.getMiningSpeed(Blocks.STONE.defaultBlockState()), "an item that is no ToolItem keeps its own speed");
    }

    /** A tool whose level depends on the stack: here the stack's count, 1 standing for no head (-1). */
    public static final class HeadedTool extends Item {
        public HeadedTool() {
            super(new Item.Properties());
        }

        public int getHarvestLevel(net.minecraft.world.item.ItemStack stack, ToolType1165 tool, net.minecraft.world.entity.player.Player player,
                net.minecraft.world.level.block.state.BlockState state) {
            return tool == ToolType1165.PICKAXE && stack.getCount() > 1 ? stack.getCount() : -1;
        }
    }

    @Test
    void aToolsOwnHarvestLevelDecidesByStack() throws Exception {
        HeadedTool tool = item(HeadedTool::new);
        assertEquals(Boolean.TRUE, Harvest1165.ownLevelHarvests(stack(tool, 2), null, Blocks.STONE.defaultBlockState()));
        assertEquals(Boolean.FALSE, Harvest1165.ownLevelHarvests(stack(tool, 2), null, Blocks.OBSIDIAN.defaultBlockState()), "level 2 is below obsidian's 3");
        assertEquals(Boolean.TRUE, Harvest1165.ownLevelHarvests(stack(tool, 3), null, Blocks.OBSIDIAN.defaultBlockState()));
        assertEquals(null, Harvest1165.ownLevelHarvests(stack(tool, 1), null, Blocks.STONE.defaultBlockState()), "a negative level leaves the item's own answer");
        assertEquals(null, Harvest1165.ownLevelHarvests(stack(tool, 2), null, Blocks.OAK_LOG.defaultBlockState()), "a log requires no tool");
        assertEquals(null, Harvest1165.ownLevelHarvests(stack(Items.STICK, 2), null, Blocks.STONE.defaultBlockState()), "no override");
    }

    private static net.minecraft.world.item.ItemStack stack(Item item, int count) {
        return new net.minecraft.world.item.ItemStack(item, count);
    }

    @Test
    void aDiggersBlockSetGivesSpeedNotDrops() throws Exception {
        DiggerItem digger = item(() -> new DiggerItem(Tiers.IRON, DIGGER, new Item.Properties()));
        Tool tool = Harvest1165.legacyTool(digger, Map.of(), digger.components().get(DataComponents.TOOL));
        assertEquals(Tiers.IRON.getSpeed(), tool.getMiningSpeed(Blocks.DIRT.defaultBlockState()));
        assertFalse(tool.isCorrectForDrops(Blocks.DIRT.defaultBlockState()), "row 8: Forge 36 left drops to the tool types");
        assertEquals(1.0F, tool.getMiningSpeed(Blocks.STONE.defaultBlockState()));
    }

    @Test
    void aDiggerWithAPickaxeTypeIsNotEffectiveOnObsidian() throws Exception {
        DiggerItem digger = item(() -> new DiggerItem(Tiers.DIAMOND, DIGGER, new Item.Properties()));
        Tool tool = Harvest1165.legacyTool(digger, Map.of(ToolType1165.PICKAXE, 3), digger.components().get(DataComponents.TOOL));
        assertEquals(Tiers.DIAMOND.getSpeed(), tool.getMiningSpeed(Blocks.STONE.defaultBlockState()));
        assertEquals(1.0F, tool.getMiningSpeed(Blocks.OBSIDIAN.defaultBlockState()), "Forge 36's isToolEffective: never the pickaxe on obsidian");
        assertTrue(tool.isCorrectForDrops(Blocks.OBSIDIAN.defaultBlockState()), "the level decides drops");
    }

    @Test
    void aVanillaToolClassKeepsItsOwnTypeNextToTheModsOnes() throws Exception {
        Item.Properties props = Harvest1165.addToolType(new Item.Properties(), ToolType1165.AXE, 2);
        PickaxeItem paxel = item(() -> new PickaxeItem(Tiers.IRON, props));
        Harvest1165.itemMade(paxel, props);
        assertEquals(java.util.Set.of(ToolType1165.PICKAXE, ToolType1165.AXE), Harvest1165.baseToolTypes(paxel, null));
        assertEquals(2, Harvest1165.baseHarvestLevel(paxel, null, ToolType1165.PICKAXE, null, null), "Forge 36 added the tier's level last");
        Tool tool = Harvest1165.legacyTool(paxel, Map.of(ToolType1165.PICKAXE, 2, ToolType1165.AXE, 2), paxel.components().get(DataComponents.TOOL));
        assertEquals(Tiers.IRON.getSpeed(), tool.getMiningSpeed(Blocks.OBSIDIAN.defaultBlockState()), "a PickaxeItem keeps its own pickaxe speed");
        assertTrue(tool.isCorrectForDrops(Blocks.DIAMOND_ORE.defaultBlockState()));
    }

    /** The hook runs at the end of Item's constructor, before TieredItem stores the tier (Psi's ItemPsimetalShovel threw a NullPointerException there). */
    @Test
    void aVanillaToolSeenBeforeItsTierIsSetGetsTheTiersLevelOnceBuilt() throws Exception {
        Item.Properties props = Harvest1165.addToolType(new Item.Properties(), ToolType1165.PICKAXE, 1);
        boolean[] built = {false};
        ShovelItem shovel = item(() -> new ShovelItem(Tiers.DIAMOND, props) {
            @Override
            public legacyconnector.v1_21_1.net.minecraft.world.item.Tier getTier() {
                return built[0] ? super.getTier() : null;
            }
        });
        Harvest1165.itemMade(shovel, props);   // as in the constructor: no tier yet
        built[0] = true;
        assertEquals(java.util.Set.of(ToolType1165.SHOVEL, ToolType1165.PICKAXE), Harvest1165.baseToolTypes(shovel, null));
        assertEquals(3, Harvest1165.baseHarvestLevel(shovel, null, ToolType1165.SHOVEL, null, null), "the diamond tier's level, once the tier is set");
        assertEquals(1, Harvest1165.baseHarvestLevel(shovel, null, ToolType1165.PICKAXE, null, null));
    }
}
