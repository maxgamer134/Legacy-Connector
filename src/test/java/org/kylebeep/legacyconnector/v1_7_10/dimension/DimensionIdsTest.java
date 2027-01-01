package org.kylebeep.legacyconnector.v1_7_10.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DimensionIdsTest {
    @Test
    void firstOwnerKeepsTheIdAndASecondGetsAStableHiddenOne() {
        var t = new DimensionIds.Table("dimension");
        t.first(7, "ModA");
        assertFalse(t.shared(7));
        assertEquals(7, t.resolve(7, null));
        int h = t.hide(7, "ModB", id -> false);
        assertTrue(h >= DimensionIds.HIDDEN_BASE);
        assertTrue(t.shared(7));
        assertEquals(7, t.legacyOf(h));
        assertEquals("modb", t.hiddenOwner(h));
        assertEquals(h, t.resolve(7, "modb"));
        assertEquals(7, t.resolve(7, "moda"));
        // unknown or absent caller: the first owner
        assertEquals(7, t.resolve(7, "modc"));
        assertEquals(h, t.resolve(h, null));
        assertTrue(t.holds(7, "MODB"));
        assertFalse(t.holds(7, "modc"));

        // the same on another start (both sides compute it alike)
        var again = new DimensionIds.Table("dimension");
        again.first(7, "ModA");
        assertEquals(h, again.hide(7, "ModB", id -> false));
    }

    @Test
    void hiddenIdsSkipUsedOnes() {
        var t = new DimensionIds.Table("dimension");
        t.first(3, "a");
        int free = new DimensionIds.Table("x").hide(3, "b", id -> false);
        int h = t.hide(3, "b", id -> id == free);
        assertNotEquals(free, h);
        t.remove(h);
        assertFalse(t.shared(3));
        assertEquals(h, t.legacyOf(h));
    }

    @Test
    void modsOfOneJarAreOneOwner() {
        assertTrue(DimensionIds.sameOwner("ModA", "moda"));
        assertFalse(DimensionIds.sameOwner("moda", "modb"));
        assertFalse(DimensionIds.sameOwner(null, "modb"));
        assertTrue(DimensionIds.oneJar(DimensionIdsTest.class, WorldProviderPocketPlane.class));
        assertFalse(DimensionIds.oneJar(DimensionIdsTest.class, String.class));
        assertFalse(DimensionIds.oneJar(String.class, DimensionIdsTest.class));
    }

    static class WorldProviderPocketPlane {}
    static class LOTRWorldProviderMiddleEarth {}
    static class BedrockWorldProvider {}
    static class ChromaDimensionProvider {}
    static class WorldProviderSubWorldProviderDeep {}

    @Test
    void namesAreInferredFromProviderClasses() {
        assertEquals("pocket_plane", LegacyDimensions.inferredName(WorldProviderPocketPlane.class));
        assertEquals("middle_earth", LegacyDimensions.inferredName(LOTRWorldProviderMiddleEarth.class));
        assertEquals("bedrock", LegacyDimensions.inferredName(BedrockWorldProvider.class));
        assertEquals("chroma_dimension", LegacyDimensions.inferredName(ChromaDimensionProvider.class));
        assertEquals("deep", LegacyDimensions.inferredName(WorldProviderSubWorldProviderDeep.class));
    }
}
