package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The sounds a client plays because the server sent them, through the game's {@code ClientPacketListener} and {@code ClientLevel} with the layer's mixins, applied by
 * the real Mixin, in a JVM of its own ({@code sounds.SentSounds}, run by {@link HurtRun}).
 */
class ClientSentSoundsMixinTest {
    @TempDir
    Path dir;

    @Test
    void theServersSoundsAreNotToldToAVersionThatPlayedThemPastItsListeners() throws Exception {
        Path root = Files.createDirectories(dir.resolve("root"));
        config(root, "sounds.json", "ClientLevelTellsMixin", "ClientSentSoundsMixin");
        List<String> out = run("sounds", root, "-Dfixture.run=sounds.SentSounds\n-Dmixin.service=" + FixtureMixinService.class.getName(), HurtRun.class.getName(), "sounds.json");
        has(out, "DONE");
        // told first of the client's own sounds, so that a silence below means something
        has(out, "own place: past=1 through=1");
        has(out, "own entity: past=1 through=1");
        has(out, "sent place: past=0 through=1");
        has(out, "sent entity: past=0 through=1");
        has(out, "sent game event: past=0 through=1");
        has(out, "own after: past=1 through=1");
    }

    private static void has(List<String> out, String line) {
        assertTrue(out.contains(line), () -> line + " expected in " + String.join(" | ", out));
    }

    private List<String> run(String name, Path root, String option, String... main) throws Exception {
        Path log = dir.resolve(name + ".txt"), argFile = dir.resolve(name + ".args");
        // the class path is longer than a Windows command line takes
        String cp = (root + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx512m\n" + option + "\n-cp\n\"" + cp + "\"\n");
        var command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile));
        command.addAll(List.of(main));
        Process p = new ProcessBuilder(command).directory(dir.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(120, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        assertEquals(0, p.exitValue(), Files.readString(log, StandardCharsets.UTF_8));
        return Files.readAllLines(log);
    }

    /** The config of the test holds what the layer's own lists. */
    private static void config(Path root, String name, String... mixins) throws Exception {
        String layer;
        try (var in = FixtureMixinService.class.getResourceAsStream("/legacyconnector.mixins.json")) {
            layer = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        for (String mixin : mixins) assertTrue(layer.contains("\"" + mixin + "\""), mixin + " is not listed");
        Path services = root.resolve("META-INF/services/org.spongepowered.asm.service.IGlobalPropertyService");
        Files.createDirectories(services.getParent());
        Files.writeString(services, FixtureMixinService.Properties.class.getName());
        Files.writeString(root.resolve(name), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"compatibilityLevel\":\"JAVA_21\","
                + "\"mixins\":[\"" + String.join("\",\"", mixins) + "\"],\"injectors\":{\"defaultRequire\":1}}");
    }
}
