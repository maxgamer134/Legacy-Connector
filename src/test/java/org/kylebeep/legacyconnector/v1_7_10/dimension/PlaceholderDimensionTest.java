package org.kylebeep.legacyconnector.v1_7_10.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.world.WorldProvider;
import legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A provider type without a dimension of its own id: the level it got is hidden from the mods, also once the type has dimensions of other ids. */
class PlaceholderDimensionTest {
    private static final int TYPE = 710771, AGE = 710772;

    public static class AgeProvider extends WorldProvider {
        @Override
        public String getDimensionName() {
            return "age";
        }
    }

    @BeforeAll
    static void registries() {
        GameForTests.boot();
    }

    @Test
    void thePlaceholderStaysOneWhenTheTypeGetsADimension() {
        assertFalse(LegacyDimensions.placeholderId(TYPE));
        assertTrue(DimensionManager.registerProviderType(TYPE, AgeProvider.class, false));
        try {
            assertTrue(LegacyDimensions.placeholderId(TYPE));
            DimensionManager.registerDimension(AGE, TYPE);
            try {
                assertTrue(LegacyDimensions.placeholderId(TYPE), "with a dimension of another id");
                assertEquals(AgeProvider.class, DimensionManager.mcc$typeWithoutDimension(TYPE));
                assertFalse(LegacyDimensions.placeholderId(AGE));
                DimensionManager.registerDimension(TYPE, TYPE);
                try {
                    assertFalse(LegacyDimensions.placeholderId(TYPE), "a dimension of the type's own id is a real one");
                } finally {
                    DimensionManager.unregisterDimension(TYPE);
                }
            } finally {
                DimensionManager.unregisterDimension(AGE);
            }
        } finally {
            DimensionManager.unregisterProviderType(TYPE);
        }
        assertFalse(LegacyDimensions.placeholderId(TYPE));
    }

    @Test
    void theGamesOwnDimensionsAreNone() {
        for (int id : new int[] {-1, 0, 1}) assertNull(DimensionManager.mcc$typeWithoutDimension(id));
    }
}
