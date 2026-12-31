package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.BlockFluidClassic;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.BlockFluidFinite;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What a boat finds in a 1.7.10 mod's fluid block: water, when the block is of the water material. */
class BoatWater1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aFlowingFluidIsWaterOfItsHeight() {
        var swamp = new BlockFluidClassic(new Fluid("swamp"), Material.water);
        assertTrue(BoatWater1710.of(swamp, 0).isSource());
        assertEquals(5, BoatWater1710.of(swamp, 3).getAmount());
        assertEquals(1, BoatWater1710.of(swamp, 12).getAmount());
    }

    @Test
    void aFiniteFluidCountsItsLayers() {
        var pool = new BlockFluidFinite(new Fluid("pool"), Material.water);
        assertTrue(BoatWater1710.of(pool, 7).isSource());
        assertEquals(1, BoatWater1710.of(pool, 0).getAmount());
    }

    /** Forge up to 1.5.2 had no block class for a liquid, only an interface. */
    @Test
    void aLiquidBlockOfForgeUpTo152IsWater() {
        assertTrue(BoatWater1710.of(new testmod1710.OldAnswers1710.Pool(Material.water, false), 0).isSource());
        assertTrue(BoatWater1710.of(new testmod1710.OldAnswers1710.Pool(Material.water, true), 5).isSource(), "the metadata names the liquid");
        assertNull(BoatWater1710.of(new testmod1710.OldAnswers1710.Pool(Material.lava, false), 0));
    }

    @Test
    void noBoatFloatsOnAnythingElse() {
        assertNull(BoatWater1710.of(new BlockFluidClassic(new Fluid("slag"), Material.lava), 0));
        var none = Fluids.EMPTY.defaultFluidState();
        assertSame(none, BoatWater1710.seen(Blocks.STONE.defaultBlockState(), none));
        var water = Fluids.WATER.getSource(false);
        assertSame(water, BoatWater1710.seen(Blocks.WATER.defaultBlockState(), water));
    }
}
