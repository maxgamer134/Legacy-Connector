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
import net.minecraft.resources.ResourceLocation;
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
    private static final TagKey<Block> DIGGER = BlockTags.create(ResourceLocation.fromNamespaceAndPath("legacyconnector", "forge36_digger_0"));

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
        return made(BuiltInRegistries.ITEM, make);
    }

    private static <T> T made(net.minecraft.core.Registry<?> items, java.util.function.Supplier<T> make) throws Exception {
        java.lang.reflect.Field frozen = net.minecraft.core.MappedRegistry.class.getDeclaredField("frozen");
        frozen.setAccessible(true);
        java.lang.reflect.Field intrusive = net.minecraft.core.MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");
        intrusive.setAccessible(true);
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
        assertEquals(Boolean.TRUE, Harvest1165.levelHarvests(stack(tool, 2), null, Blocks.STONE.defaultBlockState()));
        assertEquals(Boolean.FALSE, Harvest1165.levelHarvests(stack(tool, 2), null, Blocks.OBSIDIAN.defaultBlockState()), "level 2 is below obsidian's 3");
        assertEquals(Boolean.TRUE, Harvest1165.levelHarvests(stack(tool, 3), null, Blocks.OBSIDIAN.defaultBlockState()));
        assertEquals(null, Harvest1165.levelHarvests(stack(tool, 1), null, Blocks.STONE.defaultBlockState()), "a negative level leaves the item's own answer");
        assertEquals(null, Harvest1165.levelHarvests(stack(tool, 2), null, Blocks.OAK_LOG.defaultBlockState()), "a log requires no tool");
        assertEquals(null, Harvest1165.levelHarvests(stack(Items.STICK, 2), null, Blocks.STONE.defaultBlockState()), "no override");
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

    /** A tool type of a mod's own has no mining tag: block and tool find each other by the type alone, for the drops and for the speed. */
    @Test
    void aModsOwnToolType() throws Exception {
        ToolType1165 cutter = ToolType1165.get("cutter");
        var of = Harvest1165.harvestLevel(Harvest1165.harvestTool(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().requiresCorrectToolForDrops(), cutter), 1);
        var glue = made(BuiltInRegistries.BLOCK, () -> new Block(of)).defaultBlockState();
        Item blunt = typed(cutter, 0), sharp = typed(cutter, 1), pick = typed(ToolType1165.PICKAXE, 3);
        assertEquals(Boolean.TRUE, Harvest1165.levelHarvests(stack(sharp, 1), null, glue));
        assertEquals(Boolean.FALSE, Harvest1165.levelHarvests(stack(blunt, 1), null, glue), "level 0 for a block of level 1");
        assertEquals(null, Harvest1165.levelHarvests(stack(pick, 1), null, glue), "has no such type: the item's own answer stays");
        assertEquals(null, Harvest1165.levelHarvests(stack(Items.IRON_PICKAXE, 1), null, glue));

        Item.Properties props = Harvest1165.addToolType(new Item.Properties(), cutter, 1);
        PickaxeItem digger = item(() -> new PickaxeItem(Tiers.IRON, props));
        Harvest1165.itemMade(digger, props);
        assertEquals(Tiers.IRON.getSpeed(), Harvest1165.speed(stack(digger, 1), glue, 1.0F));
        assertEquals(1.0F, Harvest1165.speed(stack(Items.IRON_SHOVEL, 1), glue, 1.0F));
        assertEquals(1.0F, Harvest1165.speed(stack(digger, 1), Blocks.DIRT.defaultBlockState(), 1.0F), "a block the tags describe");
    }

    /** 1.16's {@code PickaxeItem.canHarvestBlock}: a stone block that names another tool than a pickaxe still drops for any pickaxe, and is dug at its speed. */
    @Test
    void aPickaxeTakesAStoneBlockOfAModsOwnToolType() throws Exception {
        var of = Harvest1165.harvestTool(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().requiresCorrectToolForDrops(), ToolType1165.get("mallet"));
        org.kylebeep.legacyconnector.v1_19_2.migrate.Materials1192.setPropertiesMaterial(of, org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyMaterial1192.STONE);
        var rock = made(BuiltInRegistries.BLOCK, () -> new Block(of)).defaultBlockState();
        assertEquals(Boolean.TRUE, Harvest1165.stateHarvests(stack(Items.WOODEN_PICKAXE, 1), null, rock, false));
        assertEquals(Boolean.FALSE, Harvest1165.stateHarvests(stack(Items.IRON_SHOVEL, 1), null, rock, false));
        assertEquals(Tiers.IRON.getSpeed(), Harvest1165.speed(stack(Items.IRON_PICKAXE, 1), rock, 1.0F));
        assertEquals(1.0F, Harvest1165.speed(stack(Items.IRON_SHOVEL, 1), rock, 1.0F));

        var cloth = Harvest1165.harvestTool(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().requiresCorrectToolForDrops(), ToolType1165.get("mallet"));
        org.kylebeep.legacyconnector.v1_19_2.migrate.Materials1192.setPropertiesMaterial(cloth, org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyMaterial1192.WOOL);
        var wool = made(BuiltInRegistries.BLOCK, () -> new Block(cloth)).defaultBlockState();
        assertEquals(Boolean.FALSE, Harvest1165.stateHarvests(stack(Items.IRON_PICKAXE, 1), null, wool, false));
        assertEquals(null, Harvest1165.stateHarvests(stack(Items.IRON_PICKAXE, 1), null, Blocks.STONE.defaultBlockState(), true), "a block the tags describe");
    }

    /** The level decides before the item is asked: an item whose own canHarvestBlock says no (or knows other blocks only) still gets the snow with its shovel type. */
    @Test
    void theLevelDecidesForTheGamesBlocksToo() throws Exception {
        assertEquals(Boolean.TRUE, Harvest1165.levelHarvests(stack(typed(ToolType1165.SHOVEL, 0), 1), null, Blocks.SNOW.defaultBlockState()));
        assertEquals(Boolean.TRUE, Harvest1165.levelHarvests(stack(typed(ToolType1165.PICKAXE, 1), 1), null, Blocks.IRON_ORE.defaultBlockState()));
        assertEquals(Boolean.FALSE, Harvest1165.levelHarvests(stack(typed(ToolType1165.PICKAXE, 1), 1), null, Blocks.DIAMOND_ORE.defaultBlockState()));
        assertEquals(null, Harvest1165.levelHarvests(net.minecraft.world.item.ItemStack.EMPTY, null, Blocks.SNOW.defaultBlockState()));
    }

    private static Item typed(ToolType1165 type, int level) throws Exception {
        Item.Properties props = Harvest1165.addToolType(new Item.Properties(), type, level);
        Item item = item(() -> new Item(props));
        Harvest1165.itemMade(item, props);
        return item;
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
            public net.minecraft.world.item.Tier getTier() {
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
