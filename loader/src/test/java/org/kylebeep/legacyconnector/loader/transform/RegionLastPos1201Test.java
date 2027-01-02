package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Structure mods read a world generation region's first and last chunk through accessors to stay inside it. The first one had a helper, the last one
 * answered null, which the caller then asked for its block coordinates while the world generated.
 */
class RegionLastPos1201Test {
    @Test
    void bothCornersOfTheRegionHaveHelpers() {
        Mc1201Tables tables = Mc1201Tables.forSource("1.19.2");
        for (String corner : new String[] {"firstPos", "lastPos"}) {
            var row = tables.calls.get("net/minecraft/server/level/WorldGenRegion.$get$" + corner + "()Lnet/minecraft/world/level/ChunkPos;");
            assertTrue(row != null && row.toString().contains("RemovedCalls1201"), corner + ": " + row);
        }
    }
}
