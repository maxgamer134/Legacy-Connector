package org.kylebeep.legacyconnector.v1_7_10.block;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.block.BlockWall;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.GridWorld1710;

/** A 1.7.10 wall joins itself, fence gates and solid blocks, and no other wall. */
class WallJoins1710Test {
    static final class ModWall extends BlockWall {
        ModWall() {
            super(Blocks.stone);
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void onlyTheSameWall() throws Exception {
        var world = Allocated.of(GridWorld1710.class).reset();
        var one = new ModWall();
        var other = new ModWall();
        world.setBlock(0, 10, 0, one);
        world.setBlock(1, 10, 0, other);
        world.setBlock(2, 10, 0, Blocks.cobblestone_wall);
        world.setBlock(3, 10, 0, Blocks.fence_gate);
        world.setBlock(4, 10, 0, Blocks.stone);
        assertTrue(one.canConnectWallTo(world, 0, 10, 0));
        assertFalse(one.canConnectWallTo(world, 1, 10, 0));
        assertFalse(one.canConnectWallTo(world, 2, 10, 0));
        assertTrue(one.canConnectWallTo(world, 3, 10, 0));
        assertTrue(one.canConnectWallTo(world, 4, 10, 0));
    }
}
