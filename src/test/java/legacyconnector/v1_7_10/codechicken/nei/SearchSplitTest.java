package legacyconnector.v1_7_10.codechicken.nei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class SearchSplitTest {
    @Test
    void separatorsOutsideQuotesSplit() {
        assertEquals(List.of("iron", "ingot"), SearchTokenParser.split("  iron  ingot ", ' '));
        assertEquals(List.of("\"iron ingot\"", "-dust"), SearchTokenParser.split("\"iron ingot\" -dust", ' '));
        assertEquals(List.of("iron", "gold"), SearchTokenParser.split("iron|gold|", '|'));
    }

    @Test
    void aSingleQuoteIsACharacter() {
        assertEquals(List.of("12\"", "pipe"), SearchTokenParser.split("12\" pipe", ' '));
        assertEquals(List.of(), SearchTokenParser.split("", ' '));
    }

    @Test
    void upperAndLowerCaseAreAlike() {
        assertTrue(SearchField.getPattern("iron").matcher("Iron Ingot").find());
        assertTrue(SearchField.getPattern("IRON").matcher("iron ingot").find());
        assertTrue(SearchField.getPattern("\u00e4rz").matcher("\u00c4rz").find());
        assertFalse(SearchField.getPattern("gold").matcher("Iron Ingot").find());
    }
}
