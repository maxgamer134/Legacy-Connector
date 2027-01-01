package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.BlockFluidClassic;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.BlockFluidFinite;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.GridWorld1710;

/** An empty bucket is filled only where a whole bucket of the fluid stands. */
class FluidBucket1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** A finite fluid can always be drained, but its lowest layer is an eighth of a block. */
    @Test
    void aLayerOfAFiniteFluidGivesNoBucket() throws Exception {
        var world = Allocated.of(GridWorld1710.class);
        world.reset();
        var pool = new BlockFluidFinite(new Fluid("bucket_pool"), Material.water);
        world.setBlock(0, 64, 0, pool, 0, 3);
        assertTrue(pool.canDrain(world, 0, 64, 0));
        assertEquals(125, pool.drain(world, 0, 64, 0, false).amount);
        assertFalse(EventBridge1710.mcc$givesABucket(pool, world, 0, 64, 0));
        assertSame(pool, world.getBlock(0, 64, 0), "asking takes nothing");
        world.setBlock(0, 64, 0, pool, 7, 3);
        assertTrue(EventBridge1710.mcc$givesABucket(pool, world, 0, 64, 0));
    }

    @Test
    void theSourceOfARiverGivesOne() throws Exception {
        var world = Allocated.of(GridWorld1710.class);
        world.reset();
        var river = new BlockFluidClassic(new Fluid("bucket_river"), Material.water);
        world.setBlock(0, 64, 0, river, 0, 3);
        assertTrue(EventBridge1710.mcc$givesABucket(river, world, 0, 64, 0));
        world.setBlock(0, 64, 0, river, 1, 3);
        assertFalse(EventBridge1710.mcc$givesABucket(river, world, 0, 64, 0));
    }
}
