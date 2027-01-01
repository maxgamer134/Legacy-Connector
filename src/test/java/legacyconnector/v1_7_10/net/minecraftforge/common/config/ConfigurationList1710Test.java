package legacyconnector.v1_7_10.net.minecraftforge.common.config;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Forge 1.7.10 reads a blank line inside a list as an empty entry; only a list with no line at all is empty. */
class ConfigurationList1710Test {
    @TempDir
    Path directory;

    @Test
    void aBlankedListKeepsItsEmptyEntry() throws java.io.IOException {
        Path file = directory.resolve("blanked.cfg");
        Files.writeString(file, "# Configuration file\n\ncrafting {\n    # names\n    S:Blanked <\n        \n     >\n    S:Empty <\n     >\n"
                + "    S:Mixed <\n        first\n\n        last\n     >\n    I:Numbers <\n        4\n\n        7\n     >\n}\n");
        var config = new Configuration(file.toFile());
        config.load();
        assertArrayEquals(new String[] {""}, config.get("crafting", "Blanked", new String[] {"default"}).getStringList());
        assertArrayEquals(new String[0], config.get("crafting", "Empty", new String[] {"default"}).getStringList());
        assertArrayEquals(new String[] {"first", "", "last"}, config.get("crafting", "Mixed", new String[0]).getStringList());
        // an entry that is no number makes the whole list invalid: Forge takes the default
        assertArrayEquals(new int[] {1}, config.get("crafting", "Numbers", new int[] {1}).getIntList());
    }

    @Test
    void emptyEntriesSurviveSavingAndReloading() {
        var file = directory.resolve("lists.cfg").toFile();
        var config = new Configuration(file);
        config.get("spawns", "unrestricted", new String[] {""});
        config.get("spawns", "mixed", new String[] {"first", "", "last", ""});
        config.get("spawns", "disabled", new String[0]);
        config.save();

        var loaded = new Configuration(file);
        loaded.load();
        assertArrayEquals(new String[] {""}, loaded.get("spawns", "unrestricted", new String[] {"default"}).getStringList());
        assertArrayEquals(new String[] {"first", "", "last", ""}, loaded.get("spawns", "mixed", new String[0]).getStringList());
        assertArrayEquals(new String[0], loaded.get("spawns", "disabled", new String[] {"default"}).getStringList());
    }
}
