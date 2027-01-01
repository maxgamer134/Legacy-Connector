package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The crafting grid's result slot with {@code ResultSlotLeftovers1710Mixin}, applied by the real Mixin: what becomes of an ingredient's container item
 * ({@link CraftedLeftovers1710Run}). 1.7.10's SlotCrafting gave it to the player unless the item said no, and left in the grid what found no room. */
class CraftedLeftovers1710MixinTest {
    private static final String TARGET = "net.minecraft.world.inventory.ResultSlot";

    @TempDir
    static Path dir;
    private static List<String> out;

    @BeforeAll
    static void run() throws Exception {
        Path root = FakePlayers1201MixinTest.root(dir), made = dir.resolve("made.class"), target = root.resolve(TARGET.replace('.', '/') + ".class");
        Files.writeString(root.resolve("one.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"required\":true,\"compatibilityLevel\":\"JAVA_21\","
                + "\"injectors\":{\"defaultRequire\":1},\"mixins\":[\"ResultSlotLeftovers1710Mixin\"]}");
        FakePlayers1201MixinTest.run(dir, "apply", root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(), made.toString(),
                "one.json", TARGET, root.toString());
        Files.createDirectories(target.getParent());
        Files.move(made, target);
        out = FakePlayers1201MixinTest.run(dir, "ask", root, "-Dfile.encoding=UTF-8", CraftedLeftovers1710Run.class.getName());
    }

    private static void has(String line) {
        assertTrue(out.contains(line), () -> line + " expected in " + String.join(" | ", out));
    }

    @Test
    void theContainerItemGoesToThePlayer() {
        has("leaves grid=- bowls=1 dropped=0");
        has("leaves, a pile grid=2 pot bowls=1 dropped=0");
    }

    @Test
    void oneThatMayNotLeaveStays() {
        has("stays grid=1 bowl bowls=0 dropped=0");
    }

    @Test
    void nothingIsLostWithoutRoom() {
        has("leaves, no room grid=1 bowl bowls=0 dropped=0");
        has("leaves, a pile, no room grid=2 pot bowls=0 dropped=1");
    }

    @Test
    void theGamesBucketAndAGridWithoutARecipeAreAsBefore() {
        has("milk grid=1 bucket bowls=0 dropped=0");
        has("no recipe grid=2 pot bowls=0 dropped=0");
    }

    @Test
    void theGameLoadsTheMixin() throws Exception {
        try (var in = CraftedLeftovers1710MixinTest.class.getResourceAsStream("/legacyconnector.mixins.json")) {
            assertTrue(new String(in.readAllBytes(), StandardCharsets.UTF_8).contains("\"ResultSlotLeftovers1710Mixin\""));
        }
    }
}
