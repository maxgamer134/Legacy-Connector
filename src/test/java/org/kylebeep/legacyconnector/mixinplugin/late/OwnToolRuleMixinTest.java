package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The game's tools on blocks of 1.7.10 and 1.12.2 mods that answer Forge's isToolEffective themselves, with the {@code ItemStack} the real Mixin makes
 * ({@link OwnToolRuleRun}). Forge's ItemTool dug at its material's speed on a yes: iron 6, stone 4. No tag is bound here, so the game alone answers 1. */
class OwnToolRuleMixinTest {
    private static final String TARGET = "net.minecraft.world.item.ItemStack";

    @TempDir
    static Path dir;
    private static List<String> out;

    @BeforeAll
    static void run() throws Exception {
        Path root = FakePlayers1201MixinTest.root(dir), made = dir.resolve("made.class"), target = root.resolve(TARGET.replace('.', '/') + ".class");
        Files.writeString(root.resolve("one.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"required\":true,\"compatibilityLevel\":\"JAVA_21\","
                + "\"injectors\":{\"defaultRequire\":1},\"mixins\":[\"ItemStackOwnToolRuleMixin\"]}");
        FakePlayers1201MixinTest.run(dir, "apply", root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(), made.toString(),
                "one.json", TARGET, root.toString());
        Files.createDirectories(target.getParent());
        Files.move(made, target);
        out = FakePlayers1201MixinTest.run(dir, "ask", root, "-Dfile.encoding=UTF-8", OwnToolRuleRun.class.getName());
    }

    private static void has(String line) {
        assertTrue(out.contains(line), () -> line + " expected in " + String.join(" | ", out.stream().filter(l -> l.contains("axe=")).toList()));
    }

    @Test
    void theToolABlockNamesDigsAtFullSpeed() {
        has("1.7.10 axe=6.0 pickaxe=1.0 sword=1.0 stick=1.0 stone axe=4.0");
        has("1.12.2 axe=6.0 pickaxe=1.0 sword=1.0 stick=1.0 stone axe=4.0");
    }

    @Test
    void aModsOwnViewOfTheGamesToolSaysTheSame() {
        has("1.7.10 asked by a mod axe=6.0 pickaxe=1.0");
    }

    @Test
    void aBlockWithoutAnAnswerIsAsBefore() {
        has("plain axe=1.0 pickaxe=1.0 sword=1.0 stick=1.0 stone axe=1.0");
        has("stone axe=1.0 pickaxe=1.0 sword=1.0 stick=1.0 stone axe=1.0");
    }

    @Test
    void theGameLoadsTheMixin() throws Exception {
        try (var in = OwnToolRuleMixinTest.class.getResourceAsStream("/legacyconnector.mixins.json")) {
            assertTrue(new String(in.readAllBytes(), StandardCharsets.UTF_8).contains("\"ItemStackOwnToolRuleMixin\""));
        }
    }
}
