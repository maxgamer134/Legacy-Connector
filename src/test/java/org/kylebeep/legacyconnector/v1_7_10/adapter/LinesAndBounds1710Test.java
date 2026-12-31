package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashMap;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.util.Vec3;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A server's {@code World.rayTraceBlocks} through old blocks that set their bounds by their place. */
class LinesAndBounds1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static Vec3 at(double x, double y) {
        return Vec3.createVectorHelper(x, y, 0.5D);
    }

    @Test
    void aSlabStopsTheLineInItsLowerHalfOnly() throws Exception {
        var slab = new Block(Material.rock) {
            @Override
            public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
                setBlockBounds(0, 0, 0, 1, world instanceof World ? 0.5F : 1, 1);
            }
        };
        var blocks = new HashMap<BlockPos, BlockState>();
        blocks.put(new BlockPos(2, 64, 0), LegacyBlockAdapter.create(slab).block().defaultBlockState());
        var world = (World) World.mcc$wrap(BlocksLevel.of(blocks).withWorldData().withServer());
        for (boolean bodied : new boolean[] {false, true}) {
            assertNull(world.rayTraceBlocks(at(0, 64.8D), at(9, 64.8D), false, bodied, false));
            var hit = world.rayTraceBlocks(at(0, 64.2D), at(9, 64.2D), false, bodied, false);
            assertNotNull(hit);
            assertEquals(2, hit.blockX);
        }
    }

    @Test
    void aLayerOfSnowStopsTheLine() throws Exception {
        var blocks = new HashMap<BlockPos, BlockState>();
        blocks.put(new BlockPos(2, 64, 0), Blocks.SNOW.defaultBlockState());
        blocks.put(new BlockPos(2, 70, 0), Blocks.SHORT_GRASS.defaultBlockState());
        var world = (World) World.mcc$wrap(BlocksLevel.of(blocks).withWorldData().withServer());
        assertNotNull(world.rayTraceBlocks(at(0, 64.05D), at(9, 64.05D), false, true, false));
        assertNull(world.rayTraceBlocks(at(0, 70.05D), at(9, 70.05D), false, true, false));
    }
}
