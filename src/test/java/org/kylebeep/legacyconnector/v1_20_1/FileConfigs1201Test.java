package org.kylebeep.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfigBuilder;
import com.electronwill.nightconfig.core.file.GenericBuilder;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import legacyconnector.v1_20_1.FileConfigs1201;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A mod's own settings file is written at its save(), not a second later (NightConfig 3.6.4). */
class FileConfigs1201Test {
    @TempDir
    Path folder;

    private static Object field(Object builder, String name) throws Exception {
        Field f = GenericBuilder.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(builder);
    }

    @Test
    void savesWithoutWaiting() throws Exception {
        Path at = folder.resolve("own.toml");
        CommentedFileConfigBuilder builder = FileConfigs1201.commented(at);
        assertEquals(Duration.ZERO, field(builder, "debounceTime"));
        assertEquals(false, field(builder, "sync"));
        CommentedFileConfig config = builder.build();
        config.load();
        config.set("item.starter", true);
        config.save();
        for (int i = 0; i < 100 && Files.size(at) == 0; i++) Thread.sleep(100);
        assertTrue(Files.readString(at).contains("starter = true"), Files.readString(at));
    }

    @Test
    void theModsOwnChoiceStays() throws Exception {
        assertEquals(true, field(FileConfigs1201.commented(folder.resolve("a.toml")).sync(), "sync"));
        assertEquals(Duration.ofSeconds(5), field(FileConfigs1201.file(folder.resolve("b.toml")).asyncWithDebouncing(Duration.ofSeconds(5)), "debounceTime"));
    }
}
