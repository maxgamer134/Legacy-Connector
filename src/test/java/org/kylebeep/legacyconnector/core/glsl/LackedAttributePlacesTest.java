package org.kylebeep.legacyconnector.core.glsl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** What a program reads and a draw does not give per vertex has a place of its own, never one of the draw's arrays. */
class LackedAttributePlacesTest {
    @Test
    void lightIsNotReadFromTheTextureCoordinates() {
        Map<String, Integer> places = LegacyProgramShader.placesOfLacked(List.of("Position", "UV0", "Color"));
        assertEquals(Set.of("Normal", "UV2"), places.keySet(), "the format has the others");
        assertTrue(places.get("UV2") >= 3, "0 to 2 are the format's arrays: " + places);
    }

    @Test
    void positionsAloneLeaveFourDifferentPlaces() {
        Map<String, Integer> places = LegacyProgramShader.placesOfLacked(List.of("Position"));
        assertEquals(Set.of("Color", "Normal", "UV0", "UV2"), places.keySet());
        assertEquals(4, new HashSet<>(places.values()).size(), places.toString());
        assertTrue(places.values().stream().allMatch(p -> p >= 1 && p <= 15), "every driver has 16: " + places);
    }

    @Test
    void aFullFormatKeepsItsPlaces() {
        List<String> many = java.util.stream.IntStream.range(0, 15).mapToObj(i -> "Own" + i).toList();
        assertEquals(Map.of("Color", 15), LegacyProgramShader.placesOfLacked(many), "15 arrays leave one place");
        assertEquals(Map.of(), LegacyProgramShader.placesOfLacked(List.of("Position", "Color", "UV0", "UV1", "UV2", "Normal")));
    }
}
