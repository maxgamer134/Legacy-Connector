package legacyconnector.v1_12_2.net.minecraftforge.fml.client.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraftforge.common.config.Config;
import legacyconnector.v1_12_2.net.minecraftforge.common.config.ConfigManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A config screen opened by mod id: the entries of the only config class, or a button for each of several. */
class ConfigScreenEntries1122Test {
    @TempDir
    Path dir;

    @Config(modid = "lcconfig_entries", name = "zz", category = "values")
    public static final class First {
        public static int amount = 3;
    }

    @Config(modid = "lcconfig_entries", name = "aa", category = "general")
    public static final class Second {
        public static int other = 4;
    }

    private static List<Object> names(Class<?>... classes) {
        return GuiConfig.collectConfigElements(classes).stream().map(e -> (Object) e.getName()).toList();
    }

    @Test
    void oneClassIsOpenedSeveralAreListed() {
        ConfigManager.mcc$configDir(dir.toFile());
        try {
            assertEquals(List.of("amount"), names(First.class));
            assertEquals(List.of("aa", "zz"), names(First.class, Second.class), "sorted by the name shown");
        } finally {
            ConfigManager.mcc$configDir(new File("config"));
        }
    }
}
