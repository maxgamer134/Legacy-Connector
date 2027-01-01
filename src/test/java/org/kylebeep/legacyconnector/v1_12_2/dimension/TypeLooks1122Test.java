package org.kylebeep.legacyconnector.v1_12_2.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The clouds, the horizon and the dark below of a 1.12.2 mod's world type. */
class TypeLooks1122Test {
    private static WorldType islands, plain, broken;

    private static class Islands extends WorldType {
        Islands() {
            super("looks_islands");
        }

        @Override
        public float getCloudHeight() {
            return 260.0F;
        }

        @Override
        public double getHorizon(World world) {
            return 0.0D;
        }

        @Override
        public double voidFadeMagnitude() {
            return 1.0D;
        }
    }

    private static class Plain extends WorldType {
        Plain() {
            super("looks_plain");
        }
    }

    private static class Broken extends WorldType {
        private int asked;

        Broken() {
            super("looks_broken");
        }

        @Override
        public float getCloudHeight() {
            asked++;
            throw new IllegalStateException("no clouds");
        }
    }

    @BeforeAll
    static void game() {
        GameForTests.boot();
        islands = new Islands();
        plain = new Plain();
        broken = new Broken();
    }

    @Test
    void theTypesOwnAnswersCount() {
        assertEquals(260.0F, TypeLooks1122.cloudHeight(islands, 192.0F));
        assertEquals(1.0F, TypeLooks1122.voidFogFactor(islands, 0.03125F));
        assertEquals(0.0D, TypeLooks1122.horizon(islands, null));
        assertTrue(WorldType.mcc$anyOfMods());
    }

    @Test
    void whatATypeDoesNotSayStaysTheGames() {
        assertEquals(192.0F, TypeLooks1122.cloudHeight(plain, 192.0F));
        assertEquals(0.03125F, TypeLooks1122.voidFogFactor(plain, 0.03125F));
        assertNull(TypeLooks1122.horizon(plain, null));
        assertEquals(192.0F, TypeLooks1122.cloudHeight((WorldType) null, 192.0F));
    }

    @Test
    void aTypeThatFailsIsNotAskedAgain() {
        assertEquals(192.0F, TypeLooks1122.cloudHeight(broken, 192.0F));
        assertEquals(192.0F, TypeLooks1122.cloudHeight(broken, 192.0F));
        assertEquals(1, ((Broken) broken).asked);
    }

    private static final class Surface extends legacyconnector.v1_12_2.net.minecraft.world.WorldProviderSurface {
        private Surface(WorldType type) {
            terrainType = type;
        }
    }

    @Test
    void theProviderHandsTheQuestionOn() {
        assertEquals(1.0D, new Surface(islands).getVoidFogYFactor());
        assertEquals(0.03125D, new Surface(plain).getVoidFogYFactor());
        assertEquals(260.0F, new Surface(islands).getCloudHeight());
    }
}
