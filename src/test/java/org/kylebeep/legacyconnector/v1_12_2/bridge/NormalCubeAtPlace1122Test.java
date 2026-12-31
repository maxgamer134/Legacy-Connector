package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.LayeredCube1122;

/** World.isBlockNormalCube asked Forge's isNormalCube with the position (read from Forge 1.12.2's World). */
class NormalCubeAtPlace1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    @Test
    void theBlockIsAskedForItsPlace() throws ReflectiveOperationException {
        var cube = new LayeredCube1122();
        cube.setRegistryName(new ResourceLocation("cubeatplace", "cube"));
        BlockBridge1122.register(cube);
        var state = BlockBridge1122.modern(cube).defaultBlockState();
        var high = new net.minecraft.core.BlockPos(1, 70, 1);
        var low = new net.minecraft.core.BlockPos(1, 60, 1);
        var glass = new net.minecraft.core.BlockPos(1, 80, 1);
        var level = BlocksLevel.of(Map.of(high, state, low, state, glass, net.minecraft.world.level.block.Blocks.GLASS.defaultBlockState(),
                glass.above(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState())).withServer();
        var world = WorldBridge1122.wrap(level);
        assertTrue(world.isBlockNormalCube(BlockPos.mcc$of(high), false));
        assertFalse(world.isBlockNormalCube(BlockPos.mcc$of(low), false));
        assertFalse(world.isBlockNormalCube(BlockPos.mcc$of(glass), true));
        assertTrue(world.isBlockNormalCube(BlockPos.mcc$of(glass.above()), false));
    }
}
