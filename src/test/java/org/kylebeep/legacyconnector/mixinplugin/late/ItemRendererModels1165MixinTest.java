package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** An item renderer made through 1.16.5's constructor has its models at once, with the real Mixin over the game's class ({@link ItemRendererModelsRun}). */
class ItemRendererModels1165MixinTest {
    private static final String RENDERER = "net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer";

    @TempDir
    Path dir;

    private List<String> renderers(String mixin) throws Exception {
        Path root = FakePlayers1201MixinTest.root(dir);
        Files.writeString(root.resolve("layer.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"required\":true,\"compatibilityLevel\":\"JAVA_21\",\"mixins\":["
                + mixin + "],\"injectors\":{\"defaultRequire\":1}}");
        Path target = root.resolve(RENDERER.replace('.', '/') + ".class");
        Files.createDirectories(target.getParent());
        FakePlayers1201MixinTest.run(dir, "apply", root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(), target.toString(),
                "layer.json", RENDERER);
        return FakePlayers1201MixinTest.run(dir, "ask", root, "-Dfile.encoding=UTF-8", ItemRendererModelsRun.class.getName()).stream()
                .filter(l -> l.startsWith("RENDERER ")).map(l -> l.substring(9)).toList();
    }

    @Test
    void theModelsAreThereFromTheConstructorAndNewAfterEachLoad() throws Exception {
        assertEquals(List.of("old: shield trident", "game: none", "old after a load: new shield, new trident, the load's heads", "game after a load: none",
                "old made after a load: shield trident heads"), renderers("\"BlockEntityWithoutLevelRendererOldModels1165Mixin\""));
    }

    /** The control: the game's class alone gives a mod's renderer nothing, which ended the game when the mod drew its item. */
    @Test
    void theGameAloneLeavesThemEmpty() throws Exception {
        assertEquals(List.of("old: none", "game: none"), renderers("").subList(0, 2));
    }
}
