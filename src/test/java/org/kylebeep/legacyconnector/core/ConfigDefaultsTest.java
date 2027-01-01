package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The record of defaults is written each time a mod saves its file, and a mod may do that after every value (#919: thousands of values, minutes of writing). */
class ConfigDefaultsTest {
    private static Object held(Object owner, String field) throws ReflectiveOperationException {
        var f = ConfigDefaults.class.getDeclaredField(field);
        f.setAccessible(true);
        return f.get(owner);
    }

    private static Path store(File file) throws ReflectiveOperationException {
        return (Path) held(((Map<?, ?>) held(null, "BY_FILE")).get("1.7.10 " + file.getAbsoluteFile().toPath().normalize().toString()), "store");
    }

    private static void startAgain(File file) throws ReflectiveOperationException {
        ((Map<?, ?>) held(null, "BY_FILE")).remove("1.7.10 " + file.getAbsoluteFile().toPath().normalize().toString());
    }

    @Test
    void aSaveAfterEachValueWritesThatValueOnly(@TempDir Path dir) throws Exception {
        File file = dir.resolve("many.cfg").toFile();
        Path store = null;
        try {
            for (int i = 0; i < 40; i++) ConfigDefaults.created(file, "1.7.10", "Recipes", "first " + i, "true");
            ConfigDefaults.saved(file, "1.7.10");
            store = store(file);
            String text = Files.readString(store);
            for (int i = 0; i < 40; i++) {
                ConfigDefaults.created(file, "1.7.10", "Recipes", "later: \u00e4=" + i, "true");
                ConfigDefaults.saved(file, "1.7.10");
                String now = Files.readString(store);
                assertTrue(now.startsWith(text), "what was written stays as it is");
                assertTrue(now.length() - text.length() < 200, "only the new value is added");
                text = now;
            }

            startAgain(file); // the next start: every default is known, and the last one counts
            assertEquals("false", ConfigDefaults.follow(file, "1.7.10", "Recipes", "first 3", "true", "false"));
            assertEquals("false", ConfigDefaults.follow(file, "1.7.10", "Recipes", "later: \u00e4=39", "true", "false"));
            assertNull(ConfigDefaults.follow(file, "1.7.10", "Recipes", "later: \u00e4=7", "false", "false"), "the player switched it off");
            ConfigDefaults.saved(file, "1.7.10");
            ConfigDefaults.follow(file, "1.7.10", "Recipes", "first 4", "true", "false");
            ConfigDefaults.loaded(); // the mod saves nothing more, and the game may be killed

            startAgain(file);
            assertEquals("true", ConfigDefaults.follow(file, "1.7.10", "Recipes", "first 3", "false", "true"));
            assertEquals("true", ConfigDefaults.follow(file, "1.7.10", "Recipes", "first 4", "false", "true"));
            assertNull(ConfigDefaults.follow(file, "1.7.10", "Recipes", "first 5", "true", "true"));
        } finally {
            startAgain(file);
            if (store != null) Files.deleteIfExists(store);
        }
    }
}
