package org.kylebeep.legacyconnector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;

/** Plants that came after 1.12.2 and 1.7.10 are plants to old mods: a mower takes them as it took the old ones. */
class LaterPlantsTest {
    private static final BlockPos AT = new BlockPos(3, 70, -5);
    private static List<Block> plants;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        plants = List.of(Blocks.CRIMSON_ROOTS, Blocks.WARPED_FUNGUS, Blocks.NETHER_SPROUTS, Blocks.CORNFLOWER, Blocks.WITHER_ROSE,
                Blocks.TORCHFLOWER, Blocks.PINK_PETALS, Blocks.SWEET_BERRY_BUSH, Blocks.CHERRY_SAPLING, Blocks.SEAGRASS, Blocks.PITCHER_PLANT);
    }

    private static legacyconnector.v1_12_2.net.minecraft.block.Block newer(Block block) {
        return StatesBridge1122.toLegacy(block.defaultBlockState()).getBlock();
    }

    private static legacyconnector.v1_7_10.net.minecraft.block.Block older(Block block) {
        return BlockBridge.rawLegacyBlock(block.defaultBlockState());
    }

    @Test
    void aLaterPlantIsABushIn1122() {
        for (Block plant : plants) assertInstanceOf(legacyconnector.v1_12_2.net.minecraft.block.BlockBush.class, newer(plant), plant.toString());
        assertInstanceOf(legacyconnector.v1_12_2.net.minecraftforge.common.IShearable.class, newer(Blocks.SEAGRASS));
        assertInstanceOf(legacyconnector.v1_12_2.net.minecraftforge.common.IShearable.class, newer(Blocks.CHERRY_LEAVES));
    }

    @Test
    void aLaterPlantIsABushIn1710() {
        for (Block plant : plants) assertInstanceOf(legacyconnector.v1_7_10.net.minecraft.block.BlockBush.class, older(plant), plant.toString());
        assertInstanceOf(legacyconnector.v1_7_10.net.minecraftforge.common.IShearable.class, older(Blocks.SEAGRASS));
        assertInstanceOf(legacyconnector.v1_7_10.net.minecraft.block.BlockLeavesBase.class, older(Blocks.CHERRY_LEAVES));
        assertInstanceOf(legacyconnector.v1_7_10.net.minecraftforge.common.IShearable.class, older(Blocks.CHERRY_LEAVES));
    }

    /** A mower spares crops, and what reads a crop's age finds none in a later one. */
    @Test
    void laterCropsAndOtherBlocksStayWhatTheyWere() {
        for (Block block : List.of(Blocks.TORCHFLOWER_CROP, Blocks.PITCHER_CROP, Blocks.COPPER_BLOCK, Blocks.KELP)) {
            assertFalse(newer(block) instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockBush, block.toString());
            assertFalse(older(block) instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockBush, block.toString());
        }
    }

    @Test
    void itLeadsBackToItsBlockAndHasItsShapeIn1122() {
        var roots = newer(Blocks.CRIMSON_ROOTS);
        assertSame(roots, newer(Blocks.CRIMSON_ROOTS));
        assertSame(roots, Vanilla1122.blockForModern(Blocks.CRIMSON_ROOTS));
        assertSame(Blocks.CRIMSON_ROOTS, StatesBridge1122.toModern(roots.getDefaultState()).getBlock());
        assertEquals(0, roots.getMetaFromState(roots.getDefaultState()));
        assertTrue(roots.isReplaceable(null, null), "the game lets a block take its place");
        assertFalse(newer(Blocks.CORNFLOWER).isReplaceable(null, null));
        var shape = Blocks.CRIMSON_ROOTS.defaultBlockState().getShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).bounds();
        var box = roots.getBoundingBox(roots.getDefaultState(), null, null);
        assertEquals(shape.maxY, box.maxY, 1.0E-6);
        assertEquals(shape.minX, box.minX, 1.0E-6);
        assertNull(roots.getCollisionBoundingBox(roots.getDefaultState(), null, null));
        assertEquals("Nether", ((legacyconnector.v1_12_2.net.minecraft.block.BlockBush) roots).getPlantType(null, null).name());
        assertEquals("Water", ((legacyconnector.v1_12_2.net.minecraft.block.BlockBush) newer(Blocks.SEAGRASS)).getPlantType(null, null).name());
    }

    /** Crimson roots stand on soul soil, which the old soil rule (grass, dirt, farmland) refused. */
    @Test
    void itStaysWhereTheGameLetsIt() throws Exception {
        var level = BlocksLevel.of(Map.of(AT, Blocks.CRIMSON_ROOTS.defaultBlockState(), AT.below(), Blocks.SOUL_SOIL.defaultBlockState(),
                AT.east(), Blocks.CRIMSON_ROOTS.defaultBlockState(), AT.east().below(), Blocks.STONE.defaultBlockState())).withServer();
        var bush = (legacyconnector.v1_12_2.net.minecraft.block.BlockBush) newer(Blocks.CRIMSON_ROOTS);
        var world = WorldBridge1122.wrap(level);
        var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(AT.getX(), AT.getY(), AT.getZ());
        assertTrue(bush.canBlockStay(world, pos, bush.getDefaultState()));
        assertFalse(bush.canBlockStay(world, pos.east(), bush.getDefaultState()));
        var old = older(Blocks.CRIMSON_ROOTS);
        var oldWorld = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        assertTrue(old.canBlockStay(oldWorld, AT.getX(), AT.getY(), AT.getZ()));
        assertFalse(old.canBlockStay(oldWorld, AT.getX() + 1, AT.getY(), AT.getZ()));
    }

    /** What the mower puts into the inventory: the drops of the game's own table. */
    @Test
    void itGivesWhatTheGameGives() throws Exception {
        var level = BlocksLevel.of(Map.of(AT, Blocks.CORNFLOWER.defaultBlockState())).withDrops(Blocks.CORNFLOWER, net.minecraft.world.item.Items.STICK);
        var flower = newer(Blocks.CORNFLOWER);
        var drops = flower.getDrops(WorldBridge1122.wrap(level), new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(AT.getX(), AT.getY(), AT.getZ()),
                flower.getDefaultState(), 0);
        assertEquals(1, drops.size());
        assertSame(net.minecraft.world.item.Items.STICK, org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(drops.get(0)).getItem());
    }
}
