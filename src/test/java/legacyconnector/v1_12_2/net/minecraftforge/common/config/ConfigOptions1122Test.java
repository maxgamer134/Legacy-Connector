package legacyconnector.v1_12_2.net.minecraftforge.common.config;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The options of a {@code @Config} class in its file, as Forge 1.12.2's own ConfigManager writes and reads them. */
class ConfigOptions1122Test {
    @TempDir
    Path dir;

    @BeforeEach
    void folder() {
        ConfigManager.mcc$configDir(dir.toFile());
    }

    @AfterEach
    void back() {
        ConfigManager.mcc$configDir(new File("config"));
    }

    public enum Mode {FAST, FANCY}

    @Config(modid = "options_written")
    public static final class Written {
        @Config.Comment({"How many", "at once"})
        @Config.RangeInt(min = 1, max = 64)
        public static int count = 8;
        @Config.RangeDouble(min = 0.5, max = 2.0)
        public static double scale = 1.0;
        @Config.RangeInt(min = -5, max = 5)
        public static byte small = 3;
        public static int[] levels = {1, 2, 3};
        public static boolean[] flags = {true, false};
        public static double[] weights = {0.5, 1.5};
        public static String[] names = {"a", "b"};
        public static Mode mode = Mode.FANCY;
        public static final Map<String, Integer> prices = new HashMap<>(Map.of("stone", 4));
        @Config.Comment("The machines")
        public static final Machine machine = new Machine();
    }

    public static final class Machine {
        @Config.Comment("Energy of a use")
        @Config.RangeInt(min = 10, max = 100)
        public int energy = 50;
        @Config.RequiresMcRestart
        public boolean loud = true;
        public float speed = 1.5F;
    }

    @Test
    void theFileHasTheCommentsRangesAndEveryKindOfOption() throws Exception {
        ConfigManager.mcc$register(Written.class);
        ConfigManager.sync("options_written", Config.Type.INSTANCE);
        String file = Files.readString(dir.resolve("options_written.cfg")).replace("\r\n", "\n");
        for (String want : new String[] {
                "# How many\n    # at once\n    # Min: 1\n    # Max: 64\n    I:count=8",
                "# Min: 0.5\n    # Max: 2.0\n    D:scale=1.0",
                "# Min: -5\n    # Max: 5\n    I:small=3",
                "I:levels <\n        1\n        2\n        3\n     >",
                "B:flags <\n        true\n        false\n     >",
                "D:weights <\n        0.5\n        1.5\n     >",
                "S:names <\n        a\n        b\n     >",
                "# Valid values:\n    # FAST\n    # FANCY\n    S:mode=FANCY",
                "prices {\n        I:stone=4",
                "# Energy of a use\n        # Min: 10\n        # Max: 100\n        I:energy=50",
                "# The machines",
                "D:speed=1.5"}) {
            assertTrue(file.contains(want), "missing: " + want + "\nin\n" + file);
        }
        Configuration cfg = ConfigManager.getConfiguration("options_written", "");
        assertEquals("10", cfg.getCategory("general.machine").get("energy").getMinValue());
        assertTrue(cfg.getCategory("general.machine").get("loud").requiresMcRestart());
        assertEquals("options_written.general.count", cfg.getCategory("general").get("count").getLanguageKey());
    }

    @Config(modid = "options_read")
    public static final class Read {
        public static int[] levels = {1};
        public static boolean[] flags = {};
        public static double[] weights = {1.0};
        public static long big = 5L;
        public static Mode mode = Mode.FAST;
        @Config.RangeInt(min = 1, max = 10)
        public static int count = 2;
        public static final Map<String, String> words = new HashMap<>(Map.of("one", "eins"));
        public static final Machine machine = new Machine();
    }

    @Test
    void whatThePlayerWroteIsRead() throws Exception {
        Files.writeString(dir.resolve("options_read.cfg"), """
                general {
                    I:levels <
                        7
                        8
                     >
                    B:flags <
                        true
                     >
                    D:weights <
                        2.5
                        3.5
                     >
                    I:big=4000000000
                    S:mode=FANCY
                    I:count=99

                    words {
                        S:one=un
                        S:two=deux
                    }

                    machine {
                        I:energy=20
                        B:loud=false
                    }
                }
                """);
        ConfigManager.mcc$register(Read.class);
        ConfigManager.sync("options_read", Config.Type.INSTANCE);
        assertArrayEquals(new int[] {7, 8}, Read.levels);
        assertArrayEquals(new boolean[] {true}, Read.flags);
        assertArrayEquals(new double[] {2.5, 3.5}, Read.weights);
        assertEquals(4000000000L, Read.big);
        assertEquals(Mode.FANCY, Read.mode);
        assertEquals(99, Read.count, "Forge states the range and takes the number");
        assertEquals(Map.of("one", "un", "two", "deux"), Read.words);
        assertEquals(20, Read.machine.energy);
        assertFalse(Read.machine.loud);
    }

    @Config(modid = "options_changed")
    public static final class Changed {
        public static int[] levels = {1};
        public static boolean once = true;
    }

    /** A field the mod changed goes to the file at the next sync, one changed in the config screen to the field. */
    @Test
    void aLaterSync() throws Exception {
        ConfigManager.mcc$register(Changed.class);
        ConfigManager.sync("options_changed", Config.Type.INSTANCE);
        Changed.once = false;
        ConfigManager.getConfiguration("options_changed", "").getCategory("general").get("levels").set(new int[] {4, 5});
        ConfigManager.sync("options_changed", Config.Type.INSTANCE);
        assertArrayEquals(new int[] {4, 5}, Changed.levels);
        String file = Files.readString(dir.resolve("options_changed.cfg"));
        assertTrue(file.contains("B:once=false"), file);
    }
}
