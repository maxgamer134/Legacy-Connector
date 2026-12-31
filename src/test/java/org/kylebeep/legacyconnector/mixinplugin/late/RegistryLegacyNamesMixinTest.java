package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Something a mod made and never registered, in what is saved: with mods of 1.20.1 hosted, and in the game alone. The codec of item stacks those mods use refuses
 * it, as 1.20.1's did, so that a mod does not save air over what it had. The game's own savers must lose no more for it than that one thing.
 */
class RegistryLegacyNamesMixinTest {
    @Test
    void oneUnregisteredThingCostsNothingElse(@TempDir Path dir) throws Exception {
        String target = "net.minecraft.core.Registry";
        Path own = Files.createDirectory(dir.resolve("mixin")), root = dir.resolve("game"), type = root.resolve(target.replace('.', '/') + ".class");
        PutBackHooks1165MixinTest.applied(own, "RegistryLegacyNamesMixin", target);
        Files.createDirectories(type.getParent());
        Files.copy(own.resolve("out.class"), type);

        assertEquals(String.join("\n", List.of(
                "hosted: true",
                "chunk of registered blocks: minecraft:dirt beside minecraft:air",
                "chunk with one never registered: minecraft:dirt beside minecraft:air",
                "villager of such a profession: {level:3,profession:\"minecraft:none\",type:\"minecraft:desert\"}",
                "memories, one of such a kind: minecraft:dummy minecraft:universal_anger",
                "chest with one such item: not saved, a handler: not saved, a 1.20.1 mod's own: 5 minecraft:apple beside none",
                "item never registered: error, with a tag error, with a component error",
                "what the mod had saved: 5 minecraft:apple",
                "registered: {Count:5,id:\"minecraft:apple\"}",
                "renamed: 3 minecraft:short_grass written minecraft:short_grass",
                "empty: {Count:0,id:\"minecraft:air\"}",
                "list with an unknown item: 1 minecraft:apple, none, 2 minecraft:stick")), run(dir, root, "-Dlegacyconnector.forge1201.mods=example\n"));
        // the game alone: it loses the whole chunk, the villager's trade and every memory
        assertEquals(String.join("\n", List.of(
                "hosted: false",
                "chunk of registered blocks: minecraft:dirt beside minecraft:air",
                "chunk with one never registered: not saved",
                "villager of such a profession: not saved",
                "memories, one of such a kind: not saved",
                "chest with one such item: not saved, a handler: not saved, a 1.20.1 mod's own: 5 minecraft:apple beside none",
                "item never registered: error, with a tag error, with a component error",
                "what the mod had saved: 5 minecraft:apple",
                "registered: {Count:5,id:\"minecraft:apple\"}",
                "renamed: 3 minecraft:short_grass written minecraft:short_grass",
                "empty: {Count:0,id:\"minecraft:air\"}",
                "list with an unknown item: error")), run(dir, root, ""));
    }

    private static String run(Path dir, Path root, String flag) throws Exception {
        Path out = dir.resolve("lines.txt"), log = dir.resolve("lines.log"), argFile = dir.resolve("lines.args");
        String cp = (root + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx1g\n" + flag + "-cp\n\"" + cp + "\"\n");
        Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile, RegistryLegacyNamesRun.class.getName(),
                out.toString()).directory(dir.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(240, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        assertEquals(0, p.exitValue(), Files.readString(log));
        return String.join("\n", Files.readAllLines(out));
    }
}
