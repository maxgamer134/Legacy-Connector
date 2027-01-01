package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.List;
import org.kylebeep.legacyconnector.core.LegacyModRecord;

/** Runs the biome classes of the given mods, which the game does once for all mods before it writes the biomes' data. */
public final class BiomeClassesForTests {
    private BiomeClassesForTests() {}

    public static void initialize(List<LegacyModRecord> mods) {
        LegacyBiomes.initializeBiomeClasses(mods);
    }
}
