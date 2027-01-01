package legacyconnector.v1_12_2.net.minecraftforge.common.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigManager1122Test {
    private static final String MOD_ID = "legacyconnector_configmanager_test";

    @TempDir
    Path configDir;

    @Test
    void emptyCategoryListsFinalHolderCategoriesAndSyncsNestedValues() {
        ConfigManager.mcc$configDir(configDir.toFile());
        try {
            ConfigManager.mcc$register(OverLastStyleConfig.class);
            ConfigManager.sync(MOD_ID, Config.Type.INSTANCE);

            Set<String> categories = ConfigManager.mcc$categories(MOD_ID).stream()
                    .map(ConfigCategory::getName)
                    .collect(Collectors.toSet());
            assertEquals(Set.of("client", "mechanics"), categories);

            Configuration config = ConfigManager.getConfiguration(MOD_ID, "config-manager-test");
            assertTrue(config.hasCategory("client.display"));
            assertTrue(config.hasKey("client.display", "barPosition"));
            assertTrue(config.hasKey("mechanics", "showDirtyClock"));
            assertEquals("top left", config.get("client.display", "barPosition", "").getString());
        } finally {
            ConfigManager.mcc$configDir(new File("config"));
        }
    }

    @Test
    void aModHasAConfigOnceAnAnnotationNamesItLoadedOrNot() {
        assertFalse(ConfigManager.hasConfigForMod("lcconfig_none"));
        ConfigManager.mcc$declare("lcconfig_declared");
        assertTrue(ConfigManager.hasConfigForMod("lcconfig_declared"), "Forge knew it from the annotation data, before the class was loaded");
        assertEquals(0, ConfigManager.getModConfigClasses("lcconfig_declared").length);
        ConfigManager.mcc$register(Registered.class);
        assertTrue(ConfigManager.hasConfigForMod("lcconfig_registered"));
    }

    @Config(modid = "lcconfig_registered")
    private static final class Registered {
    }

    @Config(modid = MOD_ID, name = "config-manager-test", category = "")
    private static final class OverLastStyleConfig {
        @Config.Name("client")
        public static final Client CLIENT = new Client();

        @Config.Name("mechanics")
        public static final Mechanics MECHANICS = new Mechanics();
    }

    private static final class Client {
        public final Display DISPLAY = new Display();
    }

    private static final class Display {
        public String barPosition = "top left";
    }

    private static final class Mechanics {
        public boolean showDirtyClock = false;
    }

    private static Object held(Class<?> owner, String field) throws ReflectiveOperationException {
        var f = owner.getDeclaredField(field);
        f.setAccessible(true);
        return f.get(null);
    }

    /** What a new start of the game knows: the files alone. */
    private static void startAgain() throws ReflectiveOperationException {
        for (String map : new String[] {"FILES", "CONFIGS", "LAST"}) ((java.util.Map<?, ?>) held(ConfigManager.class, map)).clear();
        ((java.util.Map<?, ?>) held(org.kylebeep.legacyconnector.core.ConfigDefaults.class, "BY_FILE")).clear();
    }

    /** A toggle a mod works out at start (is the other mod there?) follows it as long as the player has not changed it, as it does with {@code Configuration.get}. */
    @Test
    void anUntouchedToggleFollowsTheModsDefault() throws Exception {
        String id = "lcconfig_toggles";
        File file = configDir.resolve(id + ".cfg").toFile();
        ConfigManager.mcc$configDir(configDir.toFile());
        ConfigManager.mcc$register(Toggles.class);
        java.nio.file.Path store = null;
        try {
            Toggles.untouched = false;
            Toggles.edited = true;
            ConfigManager.sync(id, Config.Type.INSTANCE);
            Object record = ((java.util.Map<?, ?>) held(org.kylebeep.legacyconnector.core.ConfigDefaults.class, "BY_FILE")).get(file.getAbsoluteFile().toPath().normalize().toString());
            if (record != null) {
                var f = record.getClass().getDeclaredField("store");
                f.setAccessible(true);
                store = (java.nio.file.Path) f.get(record);
            }
            String text = java.nio.file.Files.readString(file.toPath());
            assertTrue(text.contains("B:edited=true") && text.contains("B:untouched=false"), text);
            java.nio.file.Files.writeString(file.toPath(), text.replace("B:edited=true", "B:edited=false"));

            startAgain();
            Toggles.untouched = true;
            Toggles.edited = true;
            ConfigManager.sync(id, Config.Type.INSTANCE);
            assertTrue(Toggles.untouched, "nobody changed it");
            assertFalse(Toggles.edited, "the player switched it off");
            assertTrue(java.nio.file.Files.readString(file.toPath()).contains("B:untouched=true"));

            // a later sync changes nothing, and what the mod sets itself stays
            Toggles.untouched = false;
            ConfigManager.sync(id, Config.Type.INSTANCE);
            assertFalse(Toggles.untouched);
            assertFalse(Toggles.edited);
        } finally {
            startAgain();
            ConfigManager.mcc$configDir(new File("config"));
            if (store != null) java.nio.file.Files.deleteIfExists(store);
        }
    }

    @Config(modid = "lcconfig_toggles")
    public static final class Toggles {
        public static boolean untouched;
        public static boolean edited = true;
    }

    @Config(modid = "lcconfig_screen", name = "zz_first", category = "values")
    public static final class Values {
        public static int amount = 3;
        public static boolean shown = true;
    }

    @Config(modid = "lcconfig_screen", name = "aa_second", category = "")
    public static final class Sections {
        public static final Mechanics mechanics = new Mechanics();
        public static final Client client = new Client();
    }

    private static Set<String> names(java.util.List<? extends legacyconnector.v1_12_2.net.minecraftforge.fml.client.config.IConfigElement> elements) {
        return elements.stream().map(e -> (String) e.getName()).collect(Collectors.toSet());
    }

    /** The screen of a class lists its entries under the name of its file, one with an empty category the file's sections. */
    @Test
    void aClassIsOneElementNamedAfterItsFile() {
        ConfigManager.mcc$configDir(configDir.toFile());
        try {
            var values = ConfigElement.from(Values.class);
            assertEquals("zz_first", values.getName());
            assertEquals("zz_first", values.getLanguageKey());
            assertEquals(Set.of("amount", "shown"), names(values.getChildElements()));
            var sections = ConfigElement.from(Sections.class);
            assertEquals("aa_second", sections.getName());
            assertEquals(Set.of("mechanics", "client"), names(sections.getChildElements()));
        } finally {
            ConfigManager.mcc$configDir(new File("config"));
        }
    }
}
