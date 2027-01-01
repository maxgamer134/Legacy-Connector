package legacyconnector.v1_12_2.net.minecraftforge.common.config;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What Forge's own Property answered to the same calls. */
class PropertyAnswers1122Test {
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

    /** The default has to be a number even when the value is one. */
    @Test
    void theDefaultIsReadFirst() {
        Property odd = new Property("a", "5", Property.Type.INTEGER).setDefaultValue("x");
        assertThrows(NumberFormatException.class, odd::getInt);
        assertThrows(NumberFormatException.class, odd::getLong);
        assertEquals(5L, new Property("a", "5", Property.Type.INTEGER).getLong());
    }

    @Test
    void aSettingWithoutACommentHasAnEmptyOne() {
        assertEquals("", new Property("a", "5", Property.Type.INTEGER).getComment());
        assertEquals("", new Property("a", new String[] {"5"}, Property.Type.INTEGER).getComment());
    }

    @Test
    void theLoadedVersionIsTheFiles(@TempDir Path dir) throws Exception {
        Path none = Files.writeString(dir.resolve("none.cfg"), "general {\n    I:a=1\n}\n"), old = Files.writeString(dir.resolve("old.cfg"), "~CONFIG_VERSION: 1.0\n\ngeneral {\n    I:a=1\n}\n");
        assertNull(new Configuration(none.toFile(), "2.0").getLoadedConfigVersion());
        assertEquals("1.0", new Configuration(old.toFile(), "2.0").getLoadedConfigVersion());
        assertEquals("2.0", new Configuration(dir.resolve("new.cfg").toFile(), "2.0").getLoadedConfigVersion());
        assertNull(new Configuration(dir.resolve("plain.cfg").toFile()).getLoadedConfigVersion());
    }
}
