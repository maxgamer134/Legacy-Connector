package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The game's {@code RenderSystem} with the layer's {@code GuiHoldRenderSystemMixin}, applied by the real Mixin, takes a mod's edit of the kept stack over. */
class ModelViewSettleMixinTest {
    private static final String TARGET = "com.mojang.blaze3d.systems.RenderSystem";

    @Test
    void theGamesOwnApplyTakesTheEditOver(@TempDir Path dir) throws Exception {
        try (var in = ModelViewSettleMixinTest.class.getResourceAsStream("/legacyconnector.mixins.json")) {
            String config = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            // a plain entry: Mixin reads it itself, not through the plugin's list
            assertTrue(config.substring(0, config.indexOf("\"legacyconnector_guarded\"")).contains("\"GuiHoldRenderSystemMixin\""));
        }
        Path root = FakePlayers1201MixinTest.root(dir), made = dir.resolve("RenderSystem.class"), file = root.resolve(TARGET.replace('.', '/') + ".class");
        Files.writeString(root.resolve("settle.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"required\":true,\"compatibilityLevel\":\"JAVA_21\","
                + "\"mixins\":[\"GuiHoldRenderSystemMixin\"],\"injectors\":{\"defaultRequire\":1}}");
        FakePlayers1201MixinTest.run(dir, "apply", root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(), made.toString(), "settle.json", TARGET);
        Files.createDirectories(file.getParent());
        Files.move(made, file);
        List<String> out = FakePlayers1201MixinTest.run(dir, "ask", root, "-Dfile.encoding=UTF-8", ModelViewSettleRun.class.getName());
        assertTrue(out.contains("before 0.0 0.0 applied 5.0 -11000.0 kept 5.0 -11000.0"), () -> String.join(" | ", out));
    }
}
