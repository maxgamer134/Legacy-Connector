package org.kylebeep.legacyconnector.core.glsl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/** The textures a mod's program finds on its units. */
class ProgramUnitsTest {
    /** The game binds its lightmap to the unit in use when it is asked for it. */
    @Test
    void findingTheLightmapDoesNotTakeThePlaceOfTheTexture() {
        for (List<Integer> units : List.of(List.of(0, 1), List.of(1, 0), List.of(0, 3, 1))) {
            Map<Integer, Integer> bound = new TreeMap<>();
            int[] active = {0};
            LegacyProgramShader.bindUnits(units, unit -> {
                if (unit == 1) bound.put(active[0], 101);
                return 100 + unit;
            }, (unit, texture) -> {
                active[0] = unit;
                bound.put(unit, texture);
            });
            Map<Integer, Integer> wanted = new TreeMap<>();
            for (int unit : units) wanted.put(unit, 100 + unit);
            assertEquals(wanted, bound, units.toString());
        }
    }
}
