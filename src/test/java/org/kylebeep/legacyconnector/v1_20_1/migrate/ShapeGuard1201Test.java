package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.Shapes;
import org.junit.jupiter.api.Test;

class ShapeGuard1201Test {
    /** A level-like getter with no block entity anywhere (a real getter: not the empty one). */
    private static final BlockGetter NO_BLOCK_ENTITIES = new BlockGetter() {
        @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        @Override public BlockState getBlockState(BlockPos pos) { return null; }
        @Override public FluidState getFluidState(BlockPos pos) { return null; }
        @Override public int getHeight() { return 384; }
        @Override public int getMinBuildHeight() { return -64; }
    };

    private static final EntityBlock ENTITY_BLOCK = (pos, state) -> null;

    @Test
    void anEmptyGetterAnswersAnUnloadedBlocksShape() {
        NullPointerException thrown = new NullPointerException("mimic");
        assertSame(Shapes.block(), ShapeGuard1201.fallback(thrown, new Object(), null, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, "getOcclusionShape"));
        assertSame(Shapes.empty(), ShapeGuard1201.fallback(thrown, new Object(), null, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, "getInteractionShape"));
    }

    @Test
    void aBlockWithABlockEntityAskedWhereThereIsNoneAnswersTheDefault() {
        assertSame(Shapes.block(), ShapeGuard1201.fallback(new NullPointerException(), ENTITY_BLOCK, null, NO_BLOCK_ENTITIES, BlockPos.ZERO, "getShape"));
    }

    /** A chunk section renderer's view of the level, as Sodium's level slice is: no LevelReader. */
    private static final BlockAndTintGetter RENDER_VIEW = new BlockAndTintGetter() {
        @Override public float getShade(Direction direction, boolean shade) { return 1; }
        @Override public LevelLightEngine getLightEngine() { return null; }
        @Override public int getBlockTint(BlockPos pos, ColorResolver color) { return -1; }
        @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        @Override public BlockState getBlockState(BlockPos pos) { return null; }
        @Override public FluidState getFluidState(BlockPos pos) { return null; }
        @Override public int getHeight() { return 384; }
        @Override public int getMinBuildHeight() { return -64; }
    };

    /** #727: a shape that casts the getter to Level threw in the chunk worker when Sodium asked it for the side culling. */
    @Test
    void aRenderersViewCullsNoSideOfABlockThatNeedsTheLevel() {
        ClassCastException thrown = new ClassCastException("LevelSlice cannot be cast to Level");
        assertSame(Shapes.empty(), ShapeGuard1201.fallback(thrown, new Object(), null, RENDER_VIEW, BlockPos.ZERO, "getShape"));
        assertSame(Shapes.empty(), ShapeGuard1201.fallback(thrown, ENTITY_BLOCK, null, RENDER_VIEW, BlockPos.ZERO, "getOcclusionShape"));
    }

    @Test
    void inARealLevelTheBlocksOwnExceptionGoesOn() {
        IllegalStateException thrown = new IllegalStateException("the block's own");
        IllegalStateException seen = assertThrows(IllegalStateException.class,
                () -> ShapeGuard1201.fallback(thrown, new Object(), null, NO_BLOCK_ENTITIES, BlockPos.ZERO, "getOcclusionShape"));
        assertSame(thrown, seen, "a block without a block entity, asked in a real getter: rethrown as it was");
    }
}
