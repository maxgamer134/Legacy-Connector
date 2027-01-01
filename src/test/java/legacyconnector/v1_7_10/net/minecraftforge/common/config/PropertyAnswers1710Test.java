package legacyconnector.v1_7_10.net.minecraftforge.common.config;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** What Forge's own Property answered to the same calls. */
class PropertyAnswers1710Test {
    @Test
    void aSettingThatIsNoNumberIsAnError() {
        assertThrows(NumberFormatException.class, () -> new Property("a", "x", Property.Type.INTEGER).getInt());
        assertThrows(NumberFormatException.class, () -> new Property("a", "x", Property.Type.DOUBLE).getDouble());
        assertThrows(NumberFormatException.class, () -> new Property("a", "", Property.Type.DOUBLE).getDouble());
        assertEquals(3, new Property("a", "x", Property.Type.INTEGER).getInt(3));
        assertEquals(3, new Property("a", " 5", Property.Type.INTEGER).getInt(3), "with a space it is no number");
        assertEquals(2.5, new Property("a", "x", Property.Type.DOUBLE).setDefaultValue("2.5").getDouble());
    }

    @Test
    void theDefaultOfAListNamesItsValues() {
        Property list = new Property("a", new String[] {"x", "y"}, Property.Type.STRING);
        assertEquals("[x], [y]", list.getDefault());
        assertEquals("[1], [2], [3]", list.setDefaultValues(new int[] {1, 2, 3}).getDefault());
        assertEquals("", list.setDefaultValues(new String[0]).getDefault());
    }

    @Test
    void aListLeavesOutWhatIsNoNumber() {
        assertArrayEquals(new int[] {1, 3}, new Property("a", new String[] {"1", " 2", "3"}, Property.Type.INTEGER).getIntList());
        assertArrayEquals(new boolean[] {true, false}, new Property("a", new String[] {"true", " true"}, Property.Type.BOOLEAN).getBooleanList());
    }

    @Test
    void theDefaultStandsInForAValueThatIsNoNumber() {
        assertEquals(5, new Property("a", "5", Property.Type.INTEGER).setDefaultValue("x").getInt());
        assertEquals(7, new Property("a", "y", Property.Type.INTEGER).setDefaultValue("7").getInt());
    }
}
