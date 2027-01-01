package org.kylebeep.legacyconnector.compat.nei;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class ItemGroupsTest {
    @Test
    void aGroupWithoutANameHasWhatMostOfItsNamesShare() {
        assertEquals("Tallow Candle", ItemGroups.nameOf(List.of("White Tallow Candle", "Light Blue Tallow Candle", "Broken Seal")));
        assertEquals("Stone", ItemGroups.nameOf(List.of("Stone", "Dirt", "Sand")));
    }

    @Test
    void titlesAreWords() {
        assertEquals("Resonant", ItemGroups.title("(Resonant)"));
        assertEquals("Cell (Basic)", ItemGroups.title("Cell (Basic)"));
        assertEquals("Augment", ItemGroups.title("Augment:"));
        assertEquals("Cable Facade", ItemGroups.title("Cable Facade -"));
    }
}
