package org.kylebeep.legacyconnector.compat.optionalapi;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class OptionalApiProbeTest {
    private static final String OLD = "dev/example/Old.class";
    /** A class of the newer build whose API the layer bridges. */
    private static final String NEW = "dev/example/New.class";

    private static boolean answer(Map<String, Set<String>> mods) {
        return OptionalApiProbe.answer("lib", List.of(OLD, NEW), (mod, path) -> mods.containsKey(mod) ? mods.get(mod).contains(path) : null);
    }

    @Test
    void aNewerBuildWithoutABridgeReadsAsAbsentAlone() {
        assertFalse(answer(Map.of("lib", Set.of())));
        assertTrue(answer(Map.of("lib", Set.of(OLD))));
        assertTrue(answer(Map.of()));
    }

    @Test
    void theOldCopyIsolatedNextToTheNewerBuildCounts() {
        assertTrue(answer(Map.of("lib", Set.of(), "lib_l1201", Set.of("legacyconnector_relocated/sbs_1_16_5/" + OLD))));
        // an isolated copy of another version has its classes elsewhere: this mod's references are not to it
        assertFalse(answer(Map.of("lib", Set.of(), "lib_l1201", Set.of("legacyconnector_relocated/sbs_1_18_2/" + OLD))));
    }

    @Test
    void aNewerBuildTheLayerBridgesCountsAlone() {
        assertTrue(answer(Map.of("lib", Set.of(NEW))));
    }
}
