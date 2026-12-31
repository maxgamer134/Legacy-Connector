package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import legacyconnector.v1_7_10.net.minecraft.world.WorldProviderSurface;
import legacyconnector.v1_7_10.net.minecraft.world.WorldType;

/** 1.7.10's bottom of the world: who has the dark specks and the close fog, and the numbers of both. */
class VoidFog1710Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static final class Islands extends WorldType {
        Islands() {
            super(14, "islands");
        }

        @Override
        public boolean hasVoidParticles(boolean flag) {
            return false;
        }

        @Override
        public double voidFadeMagnitude() {
            return 1.0D;
        }
    }

    @Test
    void theProviderAsksTheWorldType() {
        var provider = new WorldProviderSurface();
        assertTrue(provider.getWorldHasVoidParticles());
        assertEquals(0.03125D, provider.getVoidFogYFactor());
        provider.terrainType = WorldType.FLAT;
        assertFalse(provider.getWorldHasVoidParticles());
        assertEquals(1.0D, provider.getVoidFogYFactor());
        var before = WorldType.worldTypes[14];
        try {
            provider.terrainType = new Islands();
            assertFalse(provider.getWorldHasVoidParticles());
            assertEquals(1.0D, provider.getVoidFogYFactor());
        } finally {
            WorldType.worldTypes[14] = before;
        }
        provider.terrainType = WorldType.DEFAULT;
        provider.hasNoSky = true;
        assertFalse(provider.getWorldHasVoidParticles());
    }

    @Test
    void theFogClosesInWithoutSkyLight() {
        assertEquals(Float.POSITIVE_INFINITY, VoidFog1710.sight(15, 0.0D));
        assertEquals(Float.POSITIVE_INFINITY, VoidFog1710.sight(0, 28.0D));
        assertEquals(25.0F, VoidFog1710.sight(0, 12.0D));
        assertEquals(5.0F, VoidFog1710.sight(0, 0.0D));
        assertEquals(5.0F, VoidFog1710.sight(0, -60.0D));
    }

    @Test
    void theSpecksAreInTheLowestLayersAndThinOut() {
        var random = new java.util.Random(5);
        int[] seen = new int[9];
        for (int layer = 0; layer < 9; layer++) for (int i = 0; i < 8000; i++) if (VoidFog1710.shows(layer, random)) seen[layer]++;
        assertEquals(7000, seen[0], 200);
        assertEquals(3000, seen[4], 200);
        assertEquals(0, seen[7]);
        assertEquals(0, seen[8]);
    }

    /** The original sets the dense fog of the provider last, over the sky's values too. */
    @Test
    void theDenseFogOfTheProviderIsInTheSkyToo() {
        assertArrayEquals(new float[] {2.0F, 20.0F}, VoidFog1710.planes(true, true, 40.0F));
        assertArrayEquals(new float[] {2.0F, 20.0F}, VoidFog1710.planes(false, true, 40.0F));
        assertArrayEquals(new float[] {0.0F, 40.0F}, VoidFog1710.planes(true, false, 40.0F));
        assertArrayEquals(new float[] {30.0F, 40.0F}, VoidFog1710.planes(false, false, 40.0F));
        assertEquals(96.0F, VoidFog1710.planes(true, true, 200.0F)[1]);
    }
}
