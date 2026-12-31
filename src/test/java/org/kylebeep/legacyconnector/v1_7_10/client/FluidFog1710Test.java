package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Values from the bytecode of 1.7.10's EntityRenderer.setupFog and updateFogColor. */
class FluidFog1710Test {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void onlyAModsWaterAndLavaCount() {
        assertSame(Material.water, FluidFog1710.material(new Block(Material.water) {}));
        assertSame(Material.lava, FluidFog1710.material(new Block(Material.lava) {}));
        assertNull(FluidFog1710.material(new Block(Material.rock) {}));
        assertNull(FluidFog1710.material((Block) null));
    }

    /** ActiveRenderInfo.getBlockAtEntityViewpoint: y + 1 - (getLiquidHeightPercent(meta) - 1/9). */
    @Test
    void aboveTheSurfaceTheAirCounts() {
        assertEquals(65.0F, FluidFog1710.surface(64, 0), 1.0E-4F);
        assertEquals(64 + 1 - 7 / 9.0F, FluidFog1710.surface(64, 7), 1.0E-4F);
        assertEquals(65.0F, FluidFog1710.surface(64, 8), 1.0E-4F);
    }

    @Test
    void theFogOfBothMaterials() {
        assertEquals(0.1F, FluidFog1710.density(Material.water, false, 0));
        assertEquals(0.01F, FluidFog1710.density(Material.water, false, 3), 1.0E-6F);
        assertEquals(0.05F, FluidFog1710.density(Material.water, true, 3));
        assertEquals(2.0F, FluidFog1710.density(Material.lava, true, 3));
        assertArrayEquals(new float[] {0.02F, 0.02F, 0.2F}, FluidFog1710.color(Material.water, 0));
        assertArrayEquals(new float[] {0.42F, 0.42F, 0.6F}, FluidFog1710.color(Material.water, 2), 1.0E-6F);
        assertArrayEquals(new float[] {0.6F, 0.1F, 0.0F}, FluidFog1710.color(Material.lava, 2));
    }
}
