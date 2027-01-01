package org.kylebeep.legacyconnector.v1_7_10.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashMap;
import legacyconnector.v1_7_10.net.minecraft.util.Vec3;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** What stops a line of 1.7.10's {@code World.rayTraceBlocks}. */
class LinesOfSight1710Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    private static World world() throws ReflectiveOperationException {
        var blocks = new HashMap<BlockPos, BlockState>();
        blocks.put(new BlockPos(2, 64, 0), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 3));
        blocks.put(new BlockPos(4, 64, 0), Blocks.WATER.defaultBlockState());
        blocks.put(new BlockPos(2, 80, 0), Blocks.OAK_FENCE.defaultBlockState());
        return (World) World.mcc$wrap(BlocksLevel.of(blocks).withWorldData().withServer());
    }

    private static Vec3 at(double x, double y) {
        return Vec3.createVectorHelper(x, y, 0.5D);
    }

    @Test
    void runningWaterIsPassed() throws ReflectiveOperationException {
        var hit = world().rayTraceBlocks(at(0, 64.2D), at(9, 64.2D), true);
        assertNotNull(hit);
        assertEquals(4, hit.blockX);
    }

    @Test
    void aFenceIsOneBlockHighToALine() throws ReflectiveOperationException {
        assertNull(world().rayTraceBlocks(at(0, 81.2D), at(9, 81.2D), false, true, false));
        assertNotNull(world().rayTraceBlocks(at(0, 80.9D), at(9, 80.9D), false, true, false));
    }
}
