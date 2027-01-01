package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Blocks an old mod makes before the game closes its registries can be registered when they open for the mods ({@link EarlyBlocksRun}). */
class EarlyBlocksTest {
    @TempDir
    Path dir;

    @Test
    void aBlockMadeBeforeTheRegistriesCloseIsRegisteredWhenTheyOpenAgain() throws Exception {
        Path root = FakePlayers1201MixinTest.root(dir), out = dir.resolve("registry.class");
        Files.writeString(root.resolve("entries.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"compatibilityLevel\":\"JAVA_21\","
                + "\"mixins\":[\"MappedRegistryUnregisteredReportMixin\"]}");
        FakePlayers1201MixinTest.run(dir, "apply", root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(), out.toString(),
                "entries.json", "net.minecraft.core.MappedRegistry");
        Path game = dir.resolve("game"), target = game.resolve("net/minecraft/core/MappedRegistry.class");
        Files.createDirectories(target.getParent());
        Files.write(target, Files.readAllBytes(out));
        assertEquals(List.of("EARLY closed without it, opened, registered example:early", "EARLY closed with it, opened, waiting 1", "EARLY closed again",
                "EARLY the game's own: refused"), FakePlayers1201MixinTest.run(dir, "early", game, "-Dfile.encoding=UTF-8", EarlyBlocksRun.class.getName()).stream()
                .filter(l -> l.startsWith("EARLY ")).toList());
    }
}
