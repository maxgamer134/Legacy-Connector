package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What counts as written into a generator's structure settings. */
class WrittenGrids1171Test {
    @BeforeAll
    static void boot() {
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void onlyWhatChangedIsTaken() {
        var village = new StructureFeatureConfiguration1171(32, 8, 10387312);
        var temple = new StructureFeatureConfiguration1171(32, 8, 14357619);
        var before = Map.<StructureFeature1171<?>, StructureFeatureConfiguration1171>of(StructureFeature1171.VILLAGE, village,
                StructureFeature1171.JUNGLE_TEMPLE, temple);
        var now = new HashMap<StructureFeature1171<?>, StructureFeatureConfiguration1171>();
        now.put(StructureFeature1171.VILLAGE, new StructureFeatureConfiguration1171(32, 8, 10387312));
        now.put(StructureFeature1171.IGLOO, village);
        var changes = Structures1171.changes(before, now);
        assertEquals(2, changes.size());
        assertSame(village, changes.get(StructureFeature1171.IGLOO));
        assertTrue(changes.containsKey(StructureFeature1171.JUNGLE_TEMPLE));
        assertNull(changes.get(StructureFeature1171.JUNGLE_TEMPLE));
    }
}
