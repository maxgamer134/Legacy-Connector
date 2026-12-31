package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.codechicken.nei.SearchField;
import org.junit.jupiter.api.Test;

/** NEI's SearchField.getPattern: small and capital letters are the same, of every alphabet, and a line's ends count. */
class SearchPattern1710Test {
    @Test
    void theSearchDoesNotAskForCapitals() {
        assertTrue(SearchField.getPattern("iron").matcher("Iron Ingot").find());
        assertTrue(SearchField.getPattern("\u00e4rz").matcher("\u00c4RZ").find());
        assertFalse(SearchField.getPattern("gold").matcher("Iron Ingot").find());
    }
}
