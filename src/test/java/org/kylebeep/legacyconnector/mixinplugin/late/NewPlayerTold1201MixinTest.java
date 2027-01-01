package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The game's own loader of a player, asked for one without a file: mods that run in place are told of him, and no one is when there are none. */
class NewPlayerTold1201MixinTest {
    @Test
    void aPlayerWithoutAFileIsAnnouncedToModsInPlace(@TempDir Path dir) throws Exception {
        String target = "net.minecraft.world.level.storage.PlayerDataStorage";
        PutBackHooks1165MixinTest.applied(dir, "PlayerDataStorageNewPlayerMixin", target);
        Path game = dir.resolve("game"), type = game.resolve(target.replace('.', '/') + ".class");
        Files.createDirectories(type.getParent());
        Files.copy(dir.resolve("out.class"), type);
        Path players = Files.createDirectory(dir.resolve("players")), out = dir.resolve("lines.txt"), log = dir.resolve("lines.log"), argFile = dir.resolve("lines.args");
        // the class path is longer than a Windows command line takes
        String cp = (game + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx1g\n-cp\n\"" + cp + "\"\n");
        Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile, NewPlayerTold1201Run.class.getName(), out.toString(),
                players.toString()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(240, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        assertEquals(0, p.exitValue(), Files.readString(log));
        assertEquals(List.of("no mods in place: []", "mods in place: [the player, his folder, " + NewPlayerTold1201Run.ID + ".mod]"), Files.readAllLines(out), Files.readString(log));
    }
}
