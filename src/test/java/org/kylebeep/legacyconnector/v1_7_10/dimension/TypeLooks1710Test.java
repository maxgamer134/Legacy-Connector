package org.kylebeep.legacyconnector.v1_7_10.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The clouds, the horizon and the dark below of a 1.7.10 mod's world type. */
class TypeLooks1710Test {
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
        assertEquals(260.0F, TypeLooks1710.cloudHeight(islands, 192.0F));
        assertEquals(1.0F, TypeLooks1710.voidFogFactor(islands, 0.03125F));
        assertEquals(0.0D, TypeLooks1710.horizon(islands, null));
        assertTrue(WorldType.mcc$anyOfMods());
    }

    @Test
    void whatATypeDoesNotSayStaysTheGames() {
        assertEquals(192.0F, TypeLooks1710.cloudHeight(plain, 192.0F));
        assertEquals(0.03125F, TypeLooks1710.voidFogFactor(plain, 0.03125F));
        assertNull(TypeLooks1710.horizon(plain, null));
        assertEquals(192.0F, TypeLooks1710.cloudHeight((WorldType) null, 192.0F));
    }

    @Test
    void aTypeThatFailsIsNotAskedAgain() {
        assertEquals(192.0F, TypeLooks1710.cloudHeight(broken, 192.0F));
        assertEquals(192.0F, TypeLooks1710.cloudHeight(broken, 192.0F));
        assertEquals(1, ((Broken) broken).asked);
    }
}
