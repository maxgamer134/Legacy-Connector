package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A player breaks a 1.7.10 mod's block through the game's own {@code ServerPlayerGameMode} with the real Mixin's change in it ({@link RemovalHooks1710Run}): the
 * hooks a coremod put around 1.7.10's {@code removeBlock} and {@code harvestBlock} run around the same two things, in the same order.
 */
class RemovalHooks1710MixinTest {
    private static final String TARGET = "net.minecraft.server.level.ServerPlayerGameMode";

    @TempDir
    static Path dir;
    private static List<String> out;

    @BeforeAll
    static void run() throws Exception {
        Path root = FakePlayers1201MixinTest.root(dir), made = dir.resolve("made.class"), target = root.resolve(TARGET.replace('.', '/') + ".class");
        Files.writeString(root.resolve("one.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"required\":true,\"compatibilityLevel\":\"JAVA_21\","
                + "\"injectors\":{\"defaultRequire\":1},\"mixins\":[\"BlockRemovalHook1710Mixin\"]}");
        FakePlayers1201MixinTest.run(dir, "apply", root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(), made.toString(),
                "one.json", TARGET, root.toString());
        Files.createDirectories(target.getParent());
        Files.move(made, target);
        out = FakePlayers1201MixinTest.run(dir, "ask", root, "-Dfile.encoding=UTF-8", RemovalHooks1710Run.class.getName());
    }

    private static void has(String line) {
        assertTrue(out.contains(line), () -> line + " expected in " + String.join(" | ", out));
    }

    @Test
    void theRemovalAndTheHarvestAreBothBetweenTheirHooks() {
        has("survival: start 2 70 3 here, removed, end 2 70 3 here, harvest starts, harvested, harvest done");
    }

    @Test
    void aBlockThatStaysIsNotHarvested() {
        has("refused: start 2 70 3 here, removed, end 2 70 3 here");
    }

    @Test
    void aCreativePlayersBlockIsRemovedTheSameWay() {
        has("creative: start 2 70 3 here, removed, end 2 70 3 here");
    }

    /** A player who was in another world before: the manager names the world the block is in. */
    @Test
    void theManagerNamesTheWorldOfTheBlock() {
        has("other world: start 2 70 3 here, removed, end 2 70 3 here, harvest starts, harvested, harvest done");
    }

    @Test
    void nothingIsAskedWithoutACoremod() {
        has("no hook: removed, harvested");
    }
}
