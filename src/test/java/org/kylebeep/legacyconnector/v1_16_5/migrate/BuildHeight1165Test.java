package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.junit.jupiter.api.Test;

class BuildHeight1165Test {
    @Test
    void aViewOfARunningLevelAnswersItsRange() {
        BlockGetter view = new BlockGetter() {
            @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
            @Override public BlockState getBlockState(BlockPos pos) { return null; }
            @Override public FluidState getFluidState(BlockPos pos) { return null; }
            @Override public int getHeight() { return 384; }
            @Override public int getMinY() { return -64; }
        };
        assertEquals(-64, BuildHeight1165.bottom(view));
        assertEquals(320, BuildHeight1165.top(view));
        assertEquals(319, BuildHeight1165.lastY(view));
    }

    @Test
    void aGenerationViewAndACallerWithoutALevelKeepTheOldRange() {
        Object region = java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {LevelAccessor.class}, (proxy, method, args) ->
                method.getName().equals("getMinBuildHeight") ? -64 : method.getName().equals("getMaxBuildHeight") ? 320 : null);
        for (Object context : new Object[] {region, new Object(), null}) {
            assertEquals(0, BuildHeight1165.bottom(context));
            assertEquals(256, BuildHeight1165.top(context));
            assertEquals(255, BuildHeight1165.lastY(context));
        }
    }
}
