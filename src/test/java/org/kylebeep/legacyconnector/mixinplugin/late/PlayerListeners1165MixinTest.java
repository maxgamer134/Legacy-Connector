package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A 1.16.5 mod's menu finds the player among its listeners and reaches the client through it, on the game's own player with the mixin applied. */
class PlayerListeners1165MixinTest {
    private static final String LISTENER = "net.minecraft.server.level.ServerPlayer$2";

    @TempDir
    static Path dir;
    private static List<String> with, without;

    @BeforeAll
    static void run() throws Exception {
        Path root = FakePlayers1201MixinTest.root(dir), made = dir.resolve("listener.class"), at = root.resolve(LISTENER.replace('.', '/') + ".class");
        without = FakePlayers1201MixinTest.run(dir, "without", root, "-Dfile.encoding=UTF-8", PlayerListenersRun.class.getName());
        Files.writeString(root.resolve("listener.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"required\":true,\"compatibilityLevel\":\"JAVA_21\","
                + "\"mixins\":[\"PlayerListener1165Mixin\"]}");
        FakePlayers1201MixinTest.run(dir, "apply", root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(), made.toString(),
                "listener.json", LISTENER);
        Files.createDirectories(at.getParent());
        Files.copy(made, at);
        with = FakePlayers1201MixinTest.run(dir, "with", root, "-Dfile.encoding=UTF-8", PlayerListenersRun.class.getName());
    }

    private static void says(List<String> said, String line) {
        assertTrue(said.contains(line), () -> line + " expected in " + String.join(" | ", said));
    }

    @Test
    void theMenuFindsItsPlayer() {
        says(without, "the menu finds its player false []");
        says(with, "the menu finds its player true []");
        says(with, "another listener is no player true []");
    }

    @Test
    void whatTheMenuTellsThePlayerIsSent() {
        says(without, "number []");
        says(with, "number [number 3=70]");
        says(with, "slot [slot 0]");
        says(with, "result slot []");
    }

    /** {@code player.containerMenu = menu; menu.addSlotListener(player)}: the client gets the menu's contents. */
    @Test
    void aMenuOpenedByHandIsSent() {
        says(with, "opened by hand [Content]");
    }

    /** A mod's menu that overrides the method and calls super, and a second one above it: each class's code runs once, and the contents go out once. */
    @Test
    void aMenusOwnListenerMethodRunsOnce() {
        says(with, "a menu of two classes [Content]");
        says(with, "such a menu by hand [Content]");
        says(with, "no longer heard []");
        assertEquals(List.of("heard [Upper.add, Lower.add]", "heard [Upper.add, Lower.add]", "heard [Upper.remove, Lower.remove]"),
                with.stream().filter(l -> l.startsWith("heard ")).toList());
    }
}
