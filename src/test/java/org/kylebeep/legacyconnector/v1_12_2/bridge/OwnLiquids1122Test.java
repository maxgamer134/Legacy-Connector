package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockLiquid;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.OwnLiquid;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122FluidBlock;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock;
import testmod1122.OwnLiquids1122;
import testmod1122.Overrides1122;

/** 1.12.2 went by the material: a mod's {@code BlockLiquid} was water or lava without any Forge fluid (rivers with a current of their own). */
class OwnLiquids1122Test {
    private static final BlockPos AT = new BlockPos(3, 60, 5);
    private static int names;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static Legacy1122FluidBlock host(BlockLiquid legacy) {
        legacy.setRegistryName(new ResourceLocation("ownliquids", "b" + names++));
        var modern = new Legacy1122FluidBlock(legacy, BlockBehaviour.Properties.of().liquid().noCollission().replaceable());
        legacy.mcc$modern = modern;
        return modern;
    }

    private static Legacy1122FluidBlock bound(BlockLiquid legacy) {
        var modern = host(legacy);
        assertTrue(FluidBridge1122.bindGame(legacy, modern));
        return modern;
    }

    private static BlockState level(Legacy1122FluidBlock block, int level) {
        return block.defaultBlockState().setValue(Legacy1122Block.META, level);
    }

    /** What the block itself answers: the states made before the binding keep an older answer, which the game renews when its registries freeze. */
    private static FluidState fluid(Legacy1122FluidBlock block, int level) throws ReflectiveOperationException {
        var m = Legacy1122FluidBlock.class.getDeclaredMethod("getFluidState", BlockState.class);
        m.setAccessible(true);
        return (FluidState) m.invoke(block, level(block, level));
    }

    @Test
    void waterAndLavaByTheMaterialAndTheLevel() throws ReflectiveOperationException {
        var water = bound(new OwnLiquids1122.Pond(Material.WATER));
        assertSame(Fluids.WATER, fluid(water, 0).getType());
        assertTrue(fluid(water, 0).isSource());
        for (int level = 1; level < 8; level++) {
            assertSame(Fluids.FLOWING_WATER, fluid(water, level).getType());
            assertEquals(8 - level, fluid(water, level).getAmount());
            assertFalse(fluid(water, level).getValue(FlowingFluid.FALLING));
        }
        assertTrue(fluid(water, 8).getValue(FlowingFluid.FALLING));
        assertEquals(8, fluid(water, 11).getAmount());
        var lava = bound(new OwnLiquids1122.Pond(Material.LAVA));
        assertSame(Fluids.LAVA, fluid(lava, 0).getType());
        assertSame(Fluids.FLOWING_LAVA, fluid(lava, 2).getType());
        assertEquals(RenderShape.INVISIBLE, water.defaultBlockState().getRenderShape(), "the fluid is drawn, no model over it");
    }

    @Test
    void oneWithAModelOfItsOwnOrAnotherMaterialStaysAsItIs() {
        var modelled = new OwnLiquids1122.Modelled();
        assertFalse(FluidBridge1122.bindGame(modelled, host(modelled)));
        var oil = new OwnLiquids1122.Pond(Material.ROCK);
        assertFalse(FluidBridge1122.bindGame(oil, host(oil)));
    }

    @Test
    void theBlocksOwnCurrentCounts() throws ReflectiveOperationException {
        var river = bound(new OwnLiquids1122.River());
        var pond = bound(new OwnLiquids1122.Pond(Material.WATER));
        var level = BlocksLevel.of(Map.of(AT, level(river, 0), AT.east(), level(pond, 0), AT.west(), Blocks.WATER.defaultBlockState())).withWorldData().withServer();
        BlockState there = OwnLiquid.at(level, AT);
        assertSame(river, there.getBlock());
        assertEquals(new Vec3(0, 0, -1), river.mcc$ownFlow(level, AT, there));
        assertSame(pond, OwnLiquid.at(level, AT.east()).getBlock());
        assertNull(pond.mcc$ownFlow(level, AT.east(), level(pond, 0)), "the game works it out");
        assertNull(OwnLiquid.at(level, AT.west()), "the game's own water is the game's");
    }

    @Test
    void aBucketTakesASourceOnly() throws ReflectiveOperationException {
        var pond = bound(new OwnLiquids1122.Pond(Material.WATER));
        for (int meta : new int[] {0, 3}) level(pond, meta).initCache();
        var level = BlocksLevel.of(Map.of(AT, level(pond, 0), AT.east(), level(pond, 3))).withWorldData().withServer().writable();
        assertTrue(pond.pickupBlock(null, level, AT.east(), level(pond, 3)).isEmpty());
        assertSame(pond, level.getBlockState(AT.east()).getBlock());
        assertSame(Items.WATER_BUCKET, pond.pickupBlock(null, level, AT, level(pond, 0)).getItem());
        assertTrue(level.getBlockState(AT).isAir());
    }

    /** {@code World.updateObservingBlocksAt} told the blocks in the world; the game also asks one that is about to be placed for its shape. */
    @Test
    void aBlockThatDoesNotStandThereYetHearsNothing() throws ReflectiveOperationException {
        var watcher = new Overrides1122.Watcher();
        Block legacy = watcher;
        legacy.setRegistryName(new ResourceLocation("ownliquids", "watcher"));
        var modern = new Legacy1122PlainBlock(legacy, BlockBehaviour.Properties.of());
        legacy.mcc$modern = modern;
        BlockState state = modern.defaultBlockState(), stone = Blocks.STONE.defaultBlockState();
        var empty = BlocksLevel.of(Map.of(AT.east(), stone)).withWorldData().withServer();
        state.updateShape(Direction.EAST, stone, empty, AT, AT.east());
        assertEquals(List.of(), watcher.heard);
        var placed = BlocksLevel.of(Map.of(AT, state, AT.east(), stone)).withWorldData().withServer();
        state.updateShape(Direction.EAST, stone, placed, AT, AT.east());
        assertEquals(List.of("3 60 5 from 4 60 5"), watcher.heard);
    }
}
