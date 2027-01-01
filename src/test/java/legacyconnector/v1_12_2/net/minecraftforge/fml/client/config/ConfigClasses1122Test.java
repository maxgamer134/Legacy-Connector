package legacyconnector.v1_12_2.net.minecraftforge.fml.client.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraftforge.common.config.Config;
import legacyconnector.v1_12_2.net.minecraftforge.common.config.ConfigManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** What the config screen of a mod's {@code @Config} classes lists, as Forge 1.12.2's GuiConfig.collectConfigElements and ConfigElement.from have it. */
class ConfigClasses1122Test {
    @TempDir
    Path configDir;

    @BeforeEach
    void folder() {
        GameForTests.boot();
        ConfigManager.mcc$configDir(configDir.toFile());
    }

    @AfterEach
    void folderBack() {
        ConfigManager.mcc$configDir(new File("config"));
    }

    private static List<IConfigElement> screen(String modid, Class<?>... classes) {
        for (Class<?> c : classes) ConfigManager.mcc$register(c);
        ConfigManager.sync(modid, Config.Type.INSTANCE);
        return GuiConfig.collectConfigElements(ConfigManager.getModConfigClasses(modid));
    }

    private static List<String> names(List<IConfigElement> elements) {
        return elements.stream().map(IConfigElement::getName).toList();
    }

    @Test
    void severalClassesHaveOneButtonEachByName() {
        List<IConfigElement> all = screen("lcscreen_three", World.class, Graphics.class, Open.class);
        assertEquals(List.of("lcscreen_a_world", "lcscreen_graphics", "lcscreen_open"), names(all));
        for (IConfigElement e : all) assertFalse(e.isProperty());
        assertEquals("lcscreen.title.world", all.get(0).getLanguageKey(), "the class's own LangKey");
        assertEquals(List.of("ore", "trees"), names(all.get(0).getChildElements()).stream().sorted().toList());
        assertEquals(List.of("sub"), names(all.get(2).getChildElements()), "an empty category lists the file's groups");
        assertEquals(List.of("depth"), names(((IConfigElement) all.get(2).getChildElements().get(0)).getChildElements()));
    }

    @Test
    void oneClassShowsItsEntriesSorted() {
        assertEquals(List.of("alpha", "beta", "gamma"), names(screen("lcscreen_one", One.class)));
        List<IConfigElement> groups = screen("lcscreen_group", Group.class);
        assertEquals(List.of("only"), names(groups), "the one group of an empty category is a button, not opened by itself");
        assertTrue(groups.get(0).requiresMcRestart());
    }

    @Test
    void theClassesTheModNamesCount() {
        screen("lcscreen_three", World.class, Graphics.class, Open.class);
        assertEquals(List.of("fancy"), names(GuiConfig.collectConfigElements(new Class<?>[] {Graphics.class})));
    }

    @Config(modid = "lcscreen_three", name = "lcscreen_a_world")
    @Config.LangKey("lcscreen.title.world")
    public static final class World {
        public static boolean trees = true;
        public static int ore = 3;
    }

    @Config(modid = "lcscreen_three", name = "lcscreen_graphics", category = "looks")
    public static final class Graphics {
        public static boolean fancy = true;
    }

    @Config(modid = "lcscreen_three", name = "lcscreen_open", category = "")
    public static final class Open {
        public static final Sub sub = new Sub();
    }

    public static final class Sub {
        public int depth = 1;
    }

    @Config(modid = "lcscreen_one")
    public static final class One {
        public static int gamma = 1;
        public static int alpha = 2;
        public static int beta = 3;
    }

    @Config(modid = "lcscreen_group", category = "")
    public static final class Group {
        @Config.RequiresMcRestart
        public static final Sub only = new Sub();
    }
}
