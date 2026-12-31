package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockDragonEgg;
import legacyconnector.v1_7_10.net.minecraft.block.BlockFalling;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.GridWorld1710;

/** A mod's own dragon egg (a subclass of the 1.7.10 block): it falls, and jumps away from a click. */
class DragonEgg1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    static class MyEgg extends BlockDragonEgg {
    }

    private GridWorld1710 world;
    private final MyEgg egg = new MyEgg();

    @BeforeEach
    void freshWorld() throws Exception {
        world = Allocated.of(GridWorld1710.class).reset();
        world.rand = new Random(5);
    }

    private int[] find() {
        int[] at = null;
        for (int x = -15; x <= 15; x++) for (int y = 50; y <= 78; y++) for (int z = -15; z <= 15; z++) {
            if (world.getBlock(x, y, z) != egg) continue;
            assertNull(at, "two eggs");
            at = new int[] {x, y, z};
        }
        assertNotNull(at, "no egg within reach");
        return at;
    }

    @Test
    void aClickSendsItAway() {
        world.setBlock(0, 64, 0, egg, 2, 3);
        assertTrue(egg.onBlockActivated(world, 0, 64, 0, null, 1, 0, 0, 0));
        assertSame(Blocks.air, world.getBlock(0, 64, 0));
        int[] at = find();
        assertTrue(Math.abs(at[1] - 64) <= 7);
        assertEquals(2, world.getBlockMetadata(at[0], at[1], at[2]), "its metadata goes with it");
        egg.onBlockClicked(world, at[0], at[1], at[2], null);
        assertSame(Blocks.air, world.getBlock(at[0], at[1], at[2]));
    }

    @Test
    void theClientOnlySeesTheWay() {
        world.isRemote = true;
        world.setBlock(0, 64, 0, egg, 0, 3);
        egg.onBlockClicked(world, 0, 64, 0, null);
        assertSame(egg, world.getBlock(0, 64, 0));
        assertEquals(128, world.log.stream().filter(line -> line.startsWith("portal ")).count());
    }

    @Test
    void itFallsToTheGround() {
        boolean before = BlockFalling.mcc$get$fallInstantly();
        BlockFalling.mcc$set$fallInstantly(true);
        try {
            world.setBlock(0, 60, 0, Blocks.stone, 0, 3);
            world.setBlock(0, 64, 0, egg, 0, 3);
            egg.updateTick(world, 0, 64, 0, world.rand);
            assertSame(Blocks.air, world.getBlock(0, 64, 0));
            assertSame(egg, world.getBlock(0, 61, 0));
            egg.updateTick(world, 0, 61, 0, world.rand);
            assertSame(egg, world.getBlock(0, 61, 0), "it rests on the stone");
        } finally {
            BlockFalling.mcc$set$fallInstantly(before);
        }
    }

    @Test
    void itsLook() {
        assertEquals(27, egg.getRenderType());
        assertFalse(egg.isOpaqueCube());
        assertFalse(egg.renderAsNormalBlock());
        assertEquals(5, egg.tickRate(world));
        assertEquals(0.0625, egg.getBlockBoundsMinX());
        assertEquals(0.9375, egg.getBlockBoundsMaxZ());
        assertEquals(1.0, egg.getBlockBoundsMaxY());
        Block plain = Blocks.dragon_egg;
        assertNotSame(egg, plain);
    }
}
